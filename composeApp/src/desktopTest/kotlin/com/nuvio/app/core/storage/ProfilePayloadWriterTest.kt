package com.nuvio.app.core.storage

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** NUVIO-BUG-145: background saves keep the newest snapshot and can be flushed on demand. */
class ProfilePayloadWriterTest {
    private val writes = Collections.synchronizedList(mutableListOf<Triple<Int, String, Thread>>())

    private fun lastWrite(profileId: Int): String? =
        synchronized(writes) { writes.lastOrNull { it.first == profileId }?.second }

    @Test
    fun aSlowOlderSnapshot_neverReplacesANewerOne() {
        val olderEncoding = CountDownLatch(1)
        val releaseOlder = CountDownLatch(1)
        val jobs = SupervisorJob()
        val writer = ProfilePayloadWriter<String>(
            name = "test",
            scope = CoroutineScope(jobs + Dispatchers.Default),
            encode = { snapshot ->
                if (snapshot == "older") {
                    olderEncoding.countDown()
                    releaseOlder.await()
                }
                snapshot
            },
            write = { profileId, payload -> writes += Triple(profileId, payload, Thread.currentThread()) },
        )

        writer.submit(1, "older")
        assertTrue(olderEncoding.await(30, TimeUnit.SECONDS))
        writer.submit(1, "newer")
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (lastWrite(1) != "newer") {
            assertTrue(System.nanoTime() < deadline, "the newer snapshot was never written")
            Thread.sleep(5)
        }
        releaseOlder.countDown()
        // Wait until the older snapshot's turn has finished, then check it wrote nothing.
        runBlocking { jobs.children.forEach { it.join() } }

        assertEquals("newer", lastWrite(1))
        assertEquals(listOf("newer"), synchronized(writes) { writes.map { it.second } })
    }

    @Test
    fun discardPendingWhile_dropsPendingSavesAndOnesAlreadyEncoding() {
        val encoding = CountDownLatch(1)
        val releaseEncode = CountDownLatch(1)
        val jobs = SupervisorJob()
        // One background thread: the second save waits behind the first one's encode.
        val single = Executors.newSingleThreadExecutor()
        val writer = ProfilePayloadWriter<String>(
            name = "test",
            scope = CoroutineScope(jobs + single.asCoroutineDispatcher()),
            encode = { snapshot ->
                if (snapshot == "encoding") {
                    encoding.countDown()
                    releaseEncode.await()
                }
                snapshot
            },
            write = { profileId, payload -> writes += Triple(profileId, payload, Thread.currentThread()) },
        )
        writer.submit(1, "encoding")
        assertTrue(encoding.await(30, TimeUnit.SECONDS))
        writer.submit(2, "pending")

        var ranWhileHeld = false
        writer.discardPendingWhile { ranWhileHeld = true }
        releaseEncode.countDown()
        runBlocking { jobs.children.forEach { it.join() } }
        writer.flush()

        assertTrue(ranWhileHeld)
        assertEquals(emptyList(), synchronized(writes) { writes.toList() }, "a save landed after the wipe")
        // Saves made after the wipe are written as usual.
        writer.submit(1, "after")
        writer.flush()
        assertEquals("after", lastWrite(1))
        single.shutdown()
    }

    @Test
    fun flush_writesWhatIsPendingOnTheCallingThread() {
        val stalled = Executors.newSingleThreadExecutor()
        val releaseBackground = CountDownLatch(1)
        stalled.execute { releaseBackground.await() }
        try {
            val writer = ProfilePayloadWriter<String>(
                name = "test",
                scope = CoroutineScope(SupervisorJob() + stalled.asCoroutineDispatcher()),
                encode = { it },
                write = { profileId, payload -> writes += Triple(profileId, payload, Thread.currentThread()) },
            )
            writer.submit(1, "a")
            writer.submit(2, "b")
            assertEquals("b", writer.pendingSnapshot(2))

            writer.flush()

            assertEquals("a", lastWrite(1))
            assertEquals("b", lastWrite(2))
            assertTrue(synchronized(writes) { writes.all { it.third == Thread.currentThread() } })
            assertEquals(null, writer.pendingSnapshot(2))
        } finally {
            releaseBackground.countDown()
            stalled.shutdown()
        }
        assertTrue(stalled.awaitTermination(30, TimeUnit.SECONDS))
        // The background turn finds nothing left to write.
        assertEquals(2, writes.size)
    }
}
