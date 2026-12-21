package com.nuvio.app.features.player.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertTrue

/**
 * A paused video must not be drawn again. The half-second controls tick lays the player out, and
 * every layout asked the video layer for a render, so a paused 4K frame was redrawn twice a second
 * for as long as the player stayed paused (NUVIO-BUG-162). Now only a real size, scale, window or
 * resize-state change asks for a render.
 */
class NativePausedRenderLiveTest {
    @Test fun aPausedSettledPlayerDrawsNoFrames() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(DesktopHostOs.current == DesktopHostOs.MACOS)
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        val file = File("build/qa/quality/720p.mkv").absoluteFile
        DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }

        lateinit var frame: JFrame
        lateinit var host: NativePlayerHost
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            host = NativePlayerHost()
            frame = JFrame("Paused render").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
            player.attach(file.toURI().toString(), emptyMap(), true, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
        }
        try {
            withTimeout(20_000) {
                while (true) {
                    val handle = player.field<Long>("handle")
                    if (handle != 0L && NativePlayerBridge.renderedFrameCount(handle) >= 10) break
                    delay(50)
                }
            }
            val playingHandle = player.field<Long>("handle")

            player.pause()
            withTimeout(5_000) { while (!NativePlayerBridge.isPaused(playingHandle)) delay(20) }
            // Real timing behaviour under test: let the pause settle (last frame, controls fade),
            // then count renders over a few controls ticks (one every 0.5 s).
            delay(1_500)
            val before = NativePlayerBridge.renderedFrameCount(playingHandle)
            delay(2_000)
            val renders = NativePlayerBridge.renderedFrameCount(playingHandle) - before
            assertTrue(renders <= 1, "A paused player drew $renders frames in 2 s (the controls tick redraws it)")

            // A real change while paused still redraws the frame at the new size.
            val beforeResize = NativePlayerBridge.renderedFrameCount(playingHandle)
            SwingUtilities.invokeAndWait { frame.setSize(800, 500) }
            withTimeout(5_000) {
                while (NativePlayerBridge.renderedFrameCount(playingHandle) == beforeResize) delay(50)
            }

            // Playing still draws.
            player.play()
            val playingBefore = NativePlayerBridge.renderedFrameCount(playingHandle)
            withTimeout(5_000) {
                while (NativePlayerBridge.renderedFrameCount(playingHandle) - playingBefore < 10) delay(50)
            }
        } finally {
            SwingUtilities.invokeAndWait {
                player.dispose()
                frame.dispose()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> NativePlayerController.field(name: String): T =
        javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this) as T
}
