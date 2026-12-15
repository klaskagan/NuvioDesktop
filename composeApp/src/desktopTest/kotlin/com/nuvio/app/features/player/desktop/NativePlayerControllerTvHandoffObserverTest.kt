package com.nuvio.app.features.player.desktop

import java.lang.ref.WeakReference
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-143: control callbacks register the player in the app-wide TV handoff observer map.
 * dispose(), the only teardown of a watch-party title switch and of the Native trailer's error,
 * retry and timeout paths, left it there, so every such player stayed in memory until restart.
 * Every exit now unregisters it, and a controller reused for the next source registers again.
 */
class NativePlayerControllerTvHandoffObserverTest {
    private val created = Collections.synchronizedList(mutableListOf<NativePlayerController>())

    @Suppress("UNCHECKED_CAST")
    private fun observers(): Map<Any, Any> {
        val holder = Class.forName("com.nuvio.app.features.handoff.TvHandoffPlatform_desktopKt")
        val field = holder.getDeclaredField("playbackObservers").apply { isAccessible = true }
        return field.get(null) as Map<Any, Any>
    }

    private fun newController(track: Boolean = true): NativePlayerController = NativePlayerController(
        host = NativePlayerHost(),
        nativeCreate = { _, _, _, _, _, _, _, _, _, _ -> error("native create must not run in this test") },
        nativeDispose = {},
        isHostDisplayable = { false },
    ).also { if (track) created += it }

    private fun NativePlayerController.attachCallbacks() = setControlCallbacks(
        onAction = { false },
        onEvent = { _, _ -> false },
        onScrubChange = { false },
        onScrubFinished = { false },
    )

    private fun NativePlayerController.attachSource() = attach(
        sourceUrl = "https://example.invalid/video.mkv",
        sourceHeaders = emptyMap(),
        playWhenReady = false,
        initialPositionMs = 0L,
        decoderPriority = 0,
        nvidiaRtxSuperResolutionEnabled = false,
        onError = {},
    )

    private fun NativePlayerController.releaseAndWait() {
        val released = CountDownLatch(1)
        releaseBeforeNavigation(onReleased = { released.countDown() }, onReleaseFailed = { released.countDown() })
        assertTrue(released.await(5, TimeUnit.SECONDS), "release did not finish")
    }

    /** Waits until the collector clears [ref]; a fixed number of GCs is not enough on a busy machine. */
    private fun awaitCollected(ref: WeakReference<*>) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (ref.get() != null && System.nanoTime() < deadline) {
            System.gc()
            Thread.sleep(20)
        }
    }

    // Leave nothing registered for the other tests in this JVM, whatever an assertion did.
    @AfterTest
    fun unregisterLeftovers() {
        val leftovers = synchronized(created) { created.toList().also { created.clear() } }
        leftovers.filter { observers().containsKey(it) }.forEach { it.releaseAndWait() }
    }

    @Test
    fun disposeUnregistersThePlayerSoItCanBeCollected() {
        var controller: NativePlayerController? = newController(track = false)
        controller!!.attachCallbacks()
        assertTrue(observers().containsKey(controller), "control callbacks register the player")

        controller.dispose()
        val stillRegistered = observers().containsKey(controller)
        // Clean up before asserting so a failure does not leak into later tests.
        if (stillRegistered) controller.releaseAndWait()
        assertFalse(stillRegistered, "dispose() must unregister the player from the TV handoff observers")

        val ref = WeakReference(controller)
        controller = null
        awaitCollected(ref)
        assertNull(ref.get(), "a disposed player must not stay reachable")
    }

    @Test
    fun disposedPlayerWithoutCallbacksIsCollected() {
        // Control for the test above: nothing else keeps a disposed player alive.
        var controller: NativePlayerController? = newController(track = false)
        controller!!.dispose()
        val ref = WeakReference(controller)
        controller = null
        awaitCollected(ref)
        assertNull(ref.get())
    }

    @Test
    fun playerReusedForTheNextSourceObservesAgain() {
        // PlayerEngine keeps the controller while its source goes away and comes back:
        // dispose() runs on the way out and attach() on the way back, callbacks are set only once.
        val controller = newController()
        controller.attachCallbacks()
        controller.dispose()
        assertFalse(observers().containsKey(controller))

        controller.attachSource()
        assertTrue(observers().containsKey(controller), "the reused player must follow TV handoff again")

        controller.dispose()
        assertFalse(observers().containsKey(controller))
    }

    @Test
    fun disposeAndReleaseInEitherOrderLeaveNothingRegistered() {
        val disposedFirst = newController()
        disposedFirst.attachCallbacks()
        disposedFirst.dispose()
        disposedFirst.releaseAndWait()
        assertFalse(observers().containsKey(disposedFirst))

        val releasedFirst = newController()
        releasedFirst.attachCallbacks()
        releasedFirst.releaseAndWait()
        releasedFirst.dispose()
        assertFalse(observers().containsKey(releasedFirst))

        // A released player never registers again, even when late callbacks or sources arrive.
        releasedFirst.attachCallbacks()
        releasedFirst.attachSource()
        assertFalse(observers().containsKey(releasedFirst))
    }

    @Test
    fun playerWithoutControlCallbacksIsNeverRegistered() {
        // The buffered-quality staging player attaches a source but has no controls of its own.
        val controller = newController()
        controller.attachSource()
        assertFalse(observers().containsKey(controller))
        controller.dispose()
    }
}
