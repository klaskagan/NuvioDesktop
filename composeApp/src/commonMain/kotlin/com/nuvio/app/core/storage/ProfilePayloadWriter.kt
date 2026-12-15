package com.nuvio.app.core.storage

import co.touchlab.kermit.Logger
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Saves the newest snapshot of a per-profile payload off the caller's thread.
 *
 * [submit] only records a snapshot that the caller took under its own lock. Encoding and the write
 * run on [scope], so a caller on the UI thread never waits for either. Each snapshot gets a sequence
 * number: a slow older write never replaces a newer one, and a snapshot that a newer one replaced
 * before its turn is not encoded at all. [flush] writes what is still pending on the calling thread;
 * profile switch, sign-out and app exit ([PendingProfileWrites.flushAll]) call it, so nothing is lost.
 * The sign-out wipe runs inside [discardPendingWhile], so no save lands after it.
 */
internal class ProfilePayloadWriter<S : Any>(
    private val name: String,
    private val scope: CoroutineScope,
    private val encode: (S) -> String,
    private val write: (profileId: Int, payload: String) -> Unit,
) {
    private class Pending<S>(val sequence: Long, val snapshot: S)

    private val log = Logger.withTag("ProfilePayloadWriter")
    private val pendingLock = SynchronizedObject()
    private val writeLock = SynchronizedObject()
    private var lastSequence = 0L
    private var discardedThrough = 0L
    private val pending = mutableMapOf<Int, Pending<S>>()
    private val writtenSequences = mutableMapOf<Int, Long>()

    init {
        PendingProfileWrites.register(this)
    }

    fun submit(profileId: Int, snapshot: S) {
        val entry = synchronized(pendingLock) {
            lastSequence += 1
            Pending(lastSequence, snapshot).also { pending[profileId] = it }
        }
        scope.launch { writeLogged(profileId, entry) }
    }

    /** The snapshot still waiting for the disk, newer than what the stored payload holds. */
    fun pendingSnapshot(profileId: Int): S? = synchronized(pendingLock) { pending[profileId]?.snapshot }

    /** Writes every pending snapshot now, on the calling thread, and returns once it is stored. */
    fun flush() {
        val entries = synchronized(pendingLock) { pending.toList() }
        entries.forEach { (profileId, entry) -> writeLogged(profileId, entry) }
    }

    /**
     * Drops every pending snapshot and runs [block] while no write can start. A write already
     * running finishes first; one that was submitted before is never written.
     */
    fun <T> discardPendingWhile(block: () -> T): T = synchronized(writeLock) {
        synchronized(pendingLock) {
            pending.clear()
            discardedThrough = lastSequence
        }
        block()
    }

    private fun writeLogged(profileId: Int, entry: Pending<S>) {
        try {
            writeIfNewest(profileId, entry)
        } catch (error: Exception) {
            // The snapshot stays pending, so the next save or flush tries again.
            log.e(error) { "Saving $name for profile $profileId failed" }
        }
    }

    private fun writeIfNewest(profileId: Int, entry: Pending<S>) {
        val isNewest = synchronized(pendingLock) { pending[profileId] === entry }
        if (!isNewest) return
        val payload = encode(entry.snapshot)
        synchronized(writeLock) {
            if (entry.sequence > maxOf(writtenSequences[profileId] ?: 0L, discardedThrough)) {
                write(profileId, payload)
                writtenSequences[profileId] = entry.sequence
            }
        }
        synchronized(pendingLock) {
            if (pending[profileId] === entry) pending.remove(profileId)
        }
    }
}

/** Every [ProfilePayloadWriter] in the app, so app exit can write what they still hold. */
internal object PendingProfileWrites {
    private val lock = SynchronizedObject()
    private val writers = mutableListOf<ProfilePayloadWriter<*>>()

    fun register(writer: ProfilePayloadWriter<*>) {
        synchronized(lock) { writers += writer }
    }

    fun flushAll() {
        synchronized(lock) { writers.toList() }.forEach(ProfilePayloadWriter<*>::flush)
    }

    /** Runs [block] (the sign-out wipe) with every writer's pending saves dropped and writes held. */
    fun <T> discardPendingWhile(block: () -> T): T {
        val all = synchronized(lock) { writers.toList() }
        fun holdFrom(index: Int): T =
            if (index == all.size) block() else all[index].discardPendingWhile { holdFrom(index + 1) }
        return holdFrom(0)
    }
}
