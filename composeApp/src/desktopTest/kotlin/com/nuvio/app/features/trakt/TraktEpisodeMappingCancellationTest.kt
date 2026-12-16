package com.nuvio.app.features.trakt

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.details.MetaDetailsRepository
import java.lang.management.ManagementFactory
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * NUVIO-BUG-137: TraktEpisodeMappingService shares one in-flight lookup per show. When the
 * coroutine that owns the lookup is cancelled (the player closes a second after an episode
 * starts), the shared lookup must still be completed and removed, so callers already waiting
 * and later callers for the same show return instead of waiting forever. A waiter's own
 * cancellation must stay a cancellation.
 *
 * The owner is parked at a known point by holding a lock it needs (the Trakt auth store or the
 * metadata cache), then cancelled while the test holds the service mutex it needs next. Each
 * coroutine runs on its own single thread, so "the thread ran out of work" tells the test that
 * the coroutine reached its next suspension. Not signed in to Trakt and no addons: no network.
 */
class TraktEpisodeMappingCancellationTest {

    private val service = TraktEpisodeMappingService

    @Test
    fun `a later lookup returns after the first lookup of the show was cancelled`() = runBlocking<Unit> {
        val show = "tt-cancel-later-${System.nanoTime()}"
        requireSignedOut()
        SingleThread("owner").use { ownerThread ->
            val owner = cancelParkedOwner(ownerThread, authStoreLock()) { callGetTraktEpisodes(show) }
            withTimeout(10_000) { owner.join() }

            assertFalse(
                cacheMutex().withLock { show in traktInFlight() },
                "the cancelled lookup must not stay registered as in flight",
            )
            val later = withTimeoutOrNull(10_000) { callGetTraktEpisodes(show) }
            assertNotNull(later, "a later lookup for the same show must return")
        }
    }

    @Test
    fun `a caller waiting on a cancelled Trakt lookup returns`() = runBlocking<Unit> {
        val show = "tt-cancel-waiter-${System.nanoTime()}"
        requireSignedOut()
        SingleThread("owner").use { ownerThread ->
            SingleThread("waiter").use { waiterThread ->
                val waiterReturned = AtomicBoolean(false)
                val owner = cancelParkedOwner(ownerThread, authStoreLock(), beforeCancel = {
                    launch(waiterThread.dispatcher) {
                        callGetTraktEpisodes(show)
                        waiterReturned.set(true)
                    }.also { waiterThread.idle() }
                }) { callGetTraktEpisodes(show) }
                withTimeout(10_000) { owner.join() }

                val returned = withTimeoutOrNull(10_000) { while (!waiterReturned.get()) delay(10) }
                assertNotNull(returned, "the caller waiting on the cancelled lookup must return")
            }
        }
    }

    @Test
    fun `a caller waiting on a Trakt lookup that returns early gets an answer`() = runBlocking<Unit> {
        val show = "tt-early-return-${System.nanoTime()}"
        requireSignedOut()
        SingleThread("owner").use { ownerThread ->
            SingleThread("waiter").use { waiterThread ->
                val gate = MonitorGate(authStoreLock())
                try {
                    val owner = launch(ownerThread.dispatcher) { callGetTraktEpisodes(show) }
                    awaitBlockedOn(ownerThread, gate.monitor)

                    val waiterReturned = AtomicBoolean(false)
                    launch(waiterThread.dispatcher) {
                        callGetTraktEpisodes(show)
                        waiterReturned.set(true)
                    }
                    waiterThread.idle() // the waiter now waits on the owner's lookup
                    gate.release() // signed out: the owner gets no headers and returns early
                    withTimeout(10_000) { owner.join() }

                    val returned = withTimeoutOrNull(10_000) { while (!waiterReturned.get()) delay(10) }
                    assertNotNull(returned, "the caller waiting on a lookup that returned early must return")
                } finally {
                    gate.release()
                }
            }
        }
    }

    @Test
    fun `a waiting caller that is cancelled itself stays cancelled`() = runBlocking<Unit> {
        val show = "tt-cancel-self-${System.nanoTime()}"
        requireSignedOut()
        SingleThread("owner").use { ownerThread ->
            SingleThread("waiter").use { waiterThread ->
                val gate = MonitorGate(authStoreLock())
                try {
                    val owner = launch(ownerThread.dispatcher) { callGetTraktEpisodes(show) }
                    awaitBlockedOn(ownerThread, gate.monitor)

                    val continuedAfterCancel = AtomicBoolean(false)
                    val waiter = launch(waiterThread.dispatcher) {
                        callGetTraktEpisodes(show)
                        continuedAfterCancel.set(true)
                    }
                    waiterThread.idle() // the waiter now waits on the owner's lookup
                    waiter.cancel()
                    withTimeout(10_000) { waiter.join() }
                    assertFalse(continuedAfterCancel.get(), "a cancelled waiter must not go on as if the lookup had returned")

                    gate.release()
                    withTimeout(10_000) { owner.join() }
                } finally {
                    gate.release()
                }
            }
        }
    }

    @Test
    fun `a caller waiting on a cancelled addon episode lookup returns`() = runBlocking<Unit> {
        val id = "cancel-probe-${System.nanoTime()}"
        val type = "cancelprobetype"
        requireNoAddons()
        val metaCacheLock = field(field(MetaDetailsRepository, "cachedMetaByRequestKey")!!, "lock")!!
        SingleThread("owner").use { ownerThread ->
            SingleThread("waiter").use { waiterThread ->
                val waiterReturned = AtomicBoolean(false)
                val owner = cancelParkedOwner(ownerThread, metaCacheLock, beforeCancel = {
                    launch(waiterThread.dispatcher) {
                        service.getAddonEpisodes(id, type)
                        waiterReturned.set(true)
                    }.also { waiterThread.idle() }
                }) { service.getAddonEpisodes(id, type) }
                withTimeout(10_000) { owner.join() }

                val returned = withTimeoutOrNull(10_000) { while (!waiterReturned.get()) delay(10) }
                assertNotNull(returned, "the caller waiting on the cancelled lookup must return")
            }
        }
    }

    /**
     * Starts [lookup] on [ownerThread], parks it on [monitor] after it registered its in-flight
     * lookup, then cancels it while the test holds the service mutex, so its next suspension is
     * a cancelled one. Returns the owner's job once it may run again.
     */
    private suspend fun CoroutineScope.cancelParkedOwner(
        ownerThread: SingleThread,
        monitor: Any,
        beforeCancel: suspend CoroutineScope.() -> Unit = {},
        lookup: suspend () -> Unit,
    ): Job {
        val gate = MonitorGate(monitor)
        val mutex = cacheMutex()
        try {
            val owner = launch(ownerThread.dispatcher) { lookup() }
            awaitBlockedOn(ownerThread, monitor)
            beforeCancel()
            mutex.lock()
            try {
                owner.cancel()
                gate.release()
                ownerThread.idle() // the owner ran until its next suspension
            } finally {
                mutex.unlock()
            }
            return owner
        } finally {
            gate.release()
        }
    }

    private suspend fun awaitBlockedOn(thread: SingleThread, monitor: Any) {
        val threads = ManagementFactory.getThreadMXBean()
        val target = System.identityHashCode(monitor)
        withTimeout(10_000) {
            while (true) {
                val current = thread.thread
                @Suppress("DEPRECATION")
                val info = current?.let { threads.getThreadInfo(it.id) }
                if (current?.state == Thread.State.BLOCKED && info?.lockInfo?.identityHashCode == target) break
                delay(5)
            }
        }
    }

    /** Holds a JVM monitor on a helper thread until [release]. */
    private class MonitorGate(val monitor: Any) {
        private val holding = CountDownLatch(1)
        private val released = CountDownLatch(1)

        init {
            thread(isDaemon = true, name = "mapping-test-monitor") {
                synchronized(monitor) { holding.countDown(); released.await() }
            }
            holding.await()
        }

        fun release() = released.countDown()
    }

    private class SingleThread(name: String) : AutoCloseable {
        @Volatile var thread: Thread? = null
        private val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mapping-test-$name").also { it.isDaemon = true; thread = it }
        }
        val dispatcher = executor.asCoroutineDispatcher()

        /** Returns once every task queued on this thread so far has run. */
        suspend fun idle() = withContext(dispatcher) {}

        override fun close() = executor.shutdownNow().let { }
    }

    /** Signed out, so no lookup can reach Trakt. The lookup then reads the auth store again. */
    private fun requireSignedOut() {
        TraktAuthRepository.clearLocalState()
        TraktAuthRepository.ensureLoaded(1)
        assertFalse(TraktAuthRepository.isAuthenticated.value, "the test profile must not be signed in to Trakt")
        TraktAuthRepository.clearLocalState()
    }

    /** No addons, and ids that are not TMDB ids, so the addon episode lookup makes no request. */
    private fun requireNoAddons() {
        AddonRepository.initialize()
        assertTrue(AddonRepository.uiState.value.addons.isEmpty(), "the test profile must have no addons")
    }

    private fun authStoreLock(): Any = field(DesktopStorage.store("nuvio_trakt_auth"), "lock")!!

    @Suppress("UNCHECKED_CAST")
    private fun traktInFlight() = field(service, "traktEpisodesInFlight") as MutableMap<String, Any?>

    private fun cacheMutex() = field(service, "cacheMutex") as Mutex

    private suspend fun callGetTraktEpisodes(show: String): Any? {
        val method = TraktEpisodeMappingService::class.java
            .getDeclaredMethod("getTraktEpisodes", String::class.java, Continuation::class.java)
            .apply { isAccessible = true }
        return suspendCoroutineUninterceptedOrReturn { continuation ->
            try {
                method.invoke(service, show, continuation)
            } catch (error: InvocationTargetException) {
                throw error.targetException
            }
        }
    }

    private fun field(owner: Any, name: String): Any? =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
}
