package com.nuvio.app.features.player.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A player handle is read on one thread while another thread disposes it. `snapshot()` keeps the
 * handle it read first for a dozen bridge calls, and a buffered quality promotion disposes that
 * handle on the teardown thread in the middle of them. The bridge then retained a freed player
 * and the JVM died with SIGSEGV in `objc_retain` inside `stringProperty` (NUVIO-BUG-125).
 *
 * Readers here keep calling the bridge with the captured handle before, during and after the
 * production teardown path. Unfixed, the test JVM crashes. Fixed, a disposed handle reads as empty.
 */
class NativeBridgeDisposeRaceLiveTest {
    @Test fun readsWithAHandleBeingDisposedOnAnotherThreadNeverTouchTheFreedPlayer() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(System.getProperty("os.name").contains("mac", ignoreCase = true))
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        val file = File("build/qa/quality/720p.mkv").absoluteFile
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }
        repeat(CYCLES) { cycle -> disposeWhileReading(file, cycle) }
    }

    /** Needs no native player, so it runs everywhere: an entry point that reaches the player without PlayerCall fails here. */
    @Test fun everyEntryPointResolvesItsPlayerHandleThroughTheRegistry() {
        val bridge = File("src/desktopMain/native/macos/player_bridge.mm").readText()
        assertTrue(Regex("""__bridge\w*\s+MpvWebPlayer\s*\*\s*\)[^;]*handle""").find(bridge) == null, "a handle is cast to MpvWebPlayer")
        assertTrue("CFBridgingRetain(player)" !in bridge && "return registerPlayer(player);" in bridge)
        val entryPoints = Regex("""extern "C" JNIEXPORT [^{;]*?(Java_\w+)\s*\([^{;]*?\)\s*\{(.*?)\n\}""", RegexOption.DOT_MATCHES_ALL)
            .findAll(bridge).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertTrue(entryPoints.size > 50, "found ${entryPoints.size} entry points")
        val unresolved = entryPoints.filter { (_, body) ->
            "MpvWebPlayer" in body && "PlayerCall call(handle);" !in body && "unregisterPlayer(handle)" !in body
        }.map { it.first }
        assertTrue(unresolved.isEmpty(), "entry points that reach MpvWebPlayer without PlayerCall: $unresolved")
    }

    private suspend fun disposeWhileReading(file: File, cycle: Int) {
        lateinit var frame: JFrame
        lateinit var host: NativePlayerHost
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            host = NativePlayerHost()
            frame = JFrame("Bridge dispose race $cycle").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
            player.attach(file.toURI().toString(), emptyMap(), true, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
        }
        val running = AtomicBoolean(true)
        var readers = emptyList<Thread>()
        try {
            withTimeout(20_000) { while (player.snapshot().isLoading || player.snapshot().videoHeight <= 0) delay(50) }
            val handle = player.field<Long>("handle")
            check(handle != 0L)
            val reads = AtomicLong()
            val failures = CopyOnWriteArrayList<Throwable>()
            readers = List(READERS) { index ->
                Thread({
                    try {
                        while (running.get()) {
                            // The calls snapshot() makes with the handle it captured.
                            NativePlayerBridge.isLoading(handle)
                            NativePlayerBridge.isPaused(handle)
                            NativePlayerBridge.positionMs(handle)
                            NativePlayerBridge.durationMs(handle)
                            NativePlayerBridge.stringProperty(handle, "video-out-params/dw")
                            NativePlayerBridge.stringProperty(handle, "video-params/w")
                            NativePlayerBridge.stringProperty(handle, "track-list")
                            NativePlayerBridge.qualityProperty(handle, false, "time-pos")
                            reads.incrementAndGet()
                        }
                    } catch (error: Throwable) {
                        failures += error
                    }
                }, "bug125-reader-$cycle-$index").apply { isDaemon = true; start() }
            }
            withTimeout(5_000) { while (reads.get() < 50) delay(5) }
            // The production teardown: the handle is detached and disposed on nuvio-player-dispose.
            SwingUtilities.invokeAndWait { player.dispose() }
            player.field<Thread?>("disposeInFlight")?.join(20_000)
            val afterDispose = reads.get()
            withTimeout(5_000) { while (reads.get() < afterDispose + 200) delay(5) }
            running.set(false)
            readers.forEach { it.join(5_000) }
            assertTrue(failures.isEmpty(), "bridge reads failed: $failures")
            assertEquals("", NativePlayerBridge.stringProperty(handle, "video-params/w"), "a disposed handle reads as empty")
            // Only a bridge that knows the handle is gone refuses this. Unfixed, the freed player
            // either crashed here or still moved its surface when its memory was not reused yet.
            var moved = true
            SwingUtilities.invokeAndWait { moved = NativePlayerBridge.reparentSurface(handle, AwtNativeViewResolver.resolveNativeViewPointer(host)) }
            assertTrue(!moved, "a disposed handle still reached its player")
        } finally {
            running.set(false)
            readers.forEach { it.join(5_000) }
            SwingUtilities.invokeAndWait { frame.dispose() }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> NativePlayerController.field(name: String): T =
        javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this) as T

    private companion object {
        const val CYCLES = 4
        const val READERS = 4
    }
}
