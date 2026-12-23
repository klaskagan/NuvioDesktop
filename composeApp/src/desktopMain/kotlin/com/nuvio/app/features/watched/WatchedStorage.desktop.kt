package com.nuvio.app.features.watched

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.privateWrite
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText

actual object WatchedStorage {
    private val log = Logger.withTag("WatchedStorage")
    private val store = DesktopStorage.store("nuvio_watched")

    actual fun loadPayload(profileId: Int): String? {
        moveCopyOutOfStore(profileId)
        return store.getString("watched_$profileId")
    }

    actual fun savePayload(profileId: Int, payload: String) {
        store.putString("watched_$profileId", payload)
    }

    /**
     * Keeps [payload] in a file of its own beside the store (NUVIO-BUG-181): in the store it was read at
     * every start and written again with every save. Each different value gets a file with its time in
     * the name, so a second failure never replaces the first copy. The store is used only when no file can be written.
     */
    actual fun keepUnreadablePayload(profileId: Int, payload: String) {
        if (!writeCopy(profileId, payload)) store.putString(storeCopyKey(profileId), payload)
    }

    /** Profile delete: removes every key and unreadable copy kept for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.removeAll(listOf("watched_$profileId", "watched_${profileId}_unreadable"))
        unreadableCopies(profileId).forEach { file -> runCatching { Files.deleteIfExists(file) } }
    }

    /** The kept copies of [profileId]'s unreadable values, oldest first. */
    internal fun unreadableCopies(profileId: Int): List<Path> {
        val name = Regex("""${Regex.escape(copyPrefix(profileId))}(\d+)\.json""")
        return runCatching {
            Files.list(DesktopStorage.rootDir).use { entries -> entries.toList() }
                .mapNotNull { file -> name.matchEntire(file.name)?.let { file to it.groupValues[1].toLong() } }
                .sortedBy { (_, savedAt) -> savedAt }
                .map { (file, _) -> file }
        }.getOrDefault(emptyList())
    }

    /** Builds with NUVIO-BUG-144 but not 181 kept the copy in the store. */
    private fun moveCopyOutOfStore(profileId: Int) {
        val payload = store.getString(storeCopyKey(profileId)) ?: return
        if (writeCopy(profileId, payload)) store.remove(storeCopyKey(profileId))
    }

    private fun writeCopy(profileId: Int, payload: String): Boolean = runCatching {
        val copies = unreadableCopies(profileId)
        // The unreadable value stays stored until the next save, so another start can bring it again.
        if (copies.any { file -> runCatching { file.readText() }.getOrNull() == payload }) return true
        val newest = copies.lastOrNull()?.name?.removePrefix(copyPrefix(profileId))?.removeSuffix(".json")?.toLongOrNull() ?: 0L
        val savedAt = maxOf(System.currentTimeMillis(), newest + 1)
        privateWrite(DesktopStorage.rootDir.resolve("${copyPrefix(profileId)}$savedAt.json"), payload.encodeToByteArray())
    }.onFailure { error ->
        log.e(error) { "The unreadable watched history of profile $profileId could not be kept in its own file" }
    }.isSuccess

    private fun storeCopyKey(profileId: Int) = "watched_${profileId}_unreadable"

    private fun copyPrefix(profileId: Int) = "nuvio_watched_${profileId}_unreadable-"
}
