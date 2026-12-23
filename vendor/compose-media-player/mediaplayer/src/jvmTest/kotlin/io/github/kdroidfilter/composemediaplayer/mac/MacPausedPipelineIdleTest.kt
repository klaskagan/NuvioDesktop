package io.github.kdroidfilter.composemediaplayer.mac

import androidx.compose.ui.graphics.toPixelMap
import io.github.kdroidfilter.composemediaplayer.InitialPlayerState
import io.github.kdroidfilter.composemediaplayer.util.CurrentPlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-162: a paused trailer (Details scrolled past its hero trailer, Reels) must not
 * keep the frame pipeline waking ~90 times a second. Paused, the producer, consumer and
 * position loops park until play, a seek or a paused-frame read wakes them.
 */
class MacPausedPipelineIdleTest {
    @Test
    fun pausedPlayerPipelineParksInsteadOfPolling() {
        if (CurrentPlatform.os != CurrentPlatform.OS.MAC) {
            println("Skipping Mac-specific test on non-Mac platform")
            return
        }
        val path = assertNotNull(javaClass.classLoader.getResource("paused_clip.mp4")).toURI().path
        val player = MacVideoPlayerState()
        try {
            runBlocking {
                // The real case: a trailer plays, then pauses (scrolled past, Reels).
                player.openUri(path, InitialPlayerState.PLAY)
                val opened = withTimeoutOrNull(10_000) {
                    while (!player.hasMedia || player.currentFrameState.value == null) delay(20)
                }
                assertNotNull(
                    opened,
                    "Open never showed a frame: hasMedia=${player.hasMedia} error=${player.error}",
                )
                player.pause()
                withTimeout(2_000) { while (player.isPlaying) delay(20) }
                delay(300)

                val before = player.pipelineLoopIterations.get()
                // Real timing behaviour under test: how often the loops wake in one second.
                delay(1_000)
                val wakes = player.pipelineLoopIterations.get() - before
                assertTrue(wakes <= 10, "Paused pipeline woke $wakes times in 1 s (expected parked loops)")

                // Play still resumes the pipeline promptly.
                player.play()
                val playingBefore = player.pipelineLoopIterations.get()
                withTimeout(2_000) {
                    while (player.pipelineLoopIterations.get() - playingBefore < 5) delay(20)
                }
            }
        } finally {
            player.dispose()
        }
    }

    private fun MacVideoPlayerState.shownPixels(): Int? =
        currentFrameState.value?.toPixelMap()?.buffer?.contentHashCode()

    /** A parked, paused trailer still shows the new frame after a seek (the wake must not be spent mid-seek). */
    @Test
    fun seekWhilePausedShowsTheNewFrame() {
        if (CurrentPlatform.os != CurrentPlatform.OS.MAC) {
            println("Skipping Mac-specific test on non-Mac platform")
            return
        }
        val path = assertNotNull(javaClass.classLoader.getResource("paused_clip.mp4")).toURI().path
        val player = MacVideoPlayerState()
        try {
            runBlocking {
                player.openUri(path, InitialPlayerState.PLAY)
                val opened = withTimeoutOrNull(10_000) {
                    while (!player.hasMedia || player.currentFrameState.value == null) delay(20)
                }
                assertNotNull(opened, "Open never showed a frame: error=${player.error}")
                player.pause()
                withTimeout(2_000) { while (player.isPlaying) delay(20) }
                delay(500)

                // Pixels, not the bitmap object: re-reading the old native frame also makes a new
                // bitmap, which hid NUVIO-BUG-192. Every frame of the clip is different.
                listOf(800f, 200f, 600f, 100f).forEach { target ->
                    val shown = player.shownPixels()
                    player.seekTo(target)
                    val changed = withTimeoutOrNull(3_000) {
                        while (player.shownPixels() == shown) delay(20)
                    }
                    assertNotNull(changed, "Paused seek to $target kept the old picture on screen")
                    delay(300)
                }
            }
        } finally {
            player.dispose()
        }
    }
}
