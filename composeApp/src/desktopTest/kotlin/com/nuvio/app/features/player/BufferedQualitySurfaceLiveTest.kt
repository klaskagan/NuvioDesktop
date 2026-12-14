package com.nuvio.app.features.player

import androidx.compose.ui.awt.ComposeWindow
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.player.desktop.*
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.*
import kotlinx.coroutines.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities
import kotlin.test.*

/** Production PlayerScreen + AutoSync wrapper + source-key effects, with isolated synthetic sources. */
class BufferedQualitySurfaceLiveTest {
    @Test fun productionSurfaceAdoptsTheBufferedRendererWithoutReloadingIt() = switchQuality(pauseDuringHeldStart = false)

    /** NUVIO-BUG-126: a user pause made during the held start must survive the switch. */
    @Test fun qualitySwitchKeepsAPauseMadeDuringTheHeldStart() = switchQuality(pauseDuringHeldStart = true)

    private fun switchQuality(pauseDuringHeldStart: Boolean) = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1" && DesktopHostOs.current == DesktopHostOs.MACOS)
        MoviePlayerControlsFixture.seedMetadata()
        val high = File("build/qa/quality/720p.mkv").absoluteFile
        val low = File("build/qa/quality/360p.mp4").absoluteFile
        com.nuvio.app.features.player.desktop.DesktopPlaybackLocations.testFolders = listOf(high.parentFile)
        check(high.isFile && low.isFile)
        val sources = listOf(
            StreamItem(name = "720p", url = high.toURI().toString(), addonName = "Local fixture", addonId = "fixture"),
            StreamItem(name = "360p", url = low.toURI().toString(), addonName = "Local fixture", addonId = "fixture"),
        )
        PlayerStreamsRepository.clearAll()
        check(PlayerStreamsRepository.primeSourcesFromSelection("movie", "movie-controls-fixture", null, null,
            StreamsUiState(requestToken = StreamsRepository.requestToken("movie", "movie-controls-fixture"),
                groups = listOf(AddonStreamGroup("Local fixture", "fixture", streams = sources)))))
        lateinit var window: ComposeWindow
        SwingUtilities.invokeAndWait {
            window = ComposeWindow().apply {
                setSize(1100, 750)
                setContent {
                    AppEnvironment {
                        PlayerScreen(profileId = ProfileRepository.activeProfileId, title = "Buffered quality surface fixture",
                            sourceUrl = high.toURI().toString(), providerName = "Local fixture", streamTitle = "720p",
                            streamSubtitle = null, parentMetaId = "movie-controls-fixture", parentMetaType = "movie",
                            contentType = "movie", videoId = "movie-controls-fixture", stream = sources.first(),
                            onBack = { release -> release({}, {}) })
                    }
                }
                isVisible = true
            }
        }
        try {
            val currentController = DesktopPlayerPictureInPicture.javaClass.getDeclaredField("controller").apply { isAccessible = true }
            var player: NativePlayerController? = null
            withTimeout(20_000) {
                while (true) {
                    player = currentController.get(DesktopPlayerPictureInPicture) as? NativePlayerController
                    if (player?.snapshot()?.videoHeight == 720 && player?.snapshot()?.isLoading == false) break
                    delay(100)
                }
            }
            val native = player!!
            val handleField = native.javaClass.getDeclaredField("handle").apply { isAccessible = true }
            NativePlayerBridge.qualitySet(handleField.getLong(native), false, "mute", "yes")
            // NUVIO-BUG-126: a fresh start stays paused in mpv under the opening (NUVIO-BUG-50) and for
            // ~0.4 s after it fades, when Quality can already be picked. The bridge reports that hold
            // as playing, and so must the quality checkpoint: it read mpv's raw pause, and the switch
            // came out paused. A 20 s fixture counts as a status clip, so the hold lasts until the
            // controller's 1.2 s fallback ends and this switch is made inside it.
            val originalHandle = handleField.getLong(native)
            assertEquals("yes", NativePlayerBridge.qualityProperty(originalHandle, false, "pause"), "The switch must start during the held start")
            val sink = native.javaClass.getDeclaredField("eventSink").apply { isAccessible = true }.get(native) as NativePlayerEventSink
            if (pauseDuringHeldStart) {
                // The controls page's play/pause button, through the player screen.
                sink.onPlayerEvent("toggle", 0.0)
                withTimeout(5_000) { while (!NativePlayerBridge.isPaused(originalHandle)) delay(20) }
            }
            assertEquals(pauseDuringHeldStart, native.qualityCheckpoint()!!.paused)
            val controlsField = native.javaClass.getDeclaredField("controlsState").apply { isAccessible = true }
            withTimeout(10_000) {
                while ((controlsField.get(native) as PlayerControlsState).qualityItems.none { it.height == 360 }) delay(100)
            }
            // Any new creation on this controller would mean Compose discarded the promoted renderer.
            val createField = native.javaClass.getDeclaredField("nativeCreate").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST") val originalCreate = createField.get(native) as NativePlayerCreate
            val unexpectedCreates = AtomicInteger()
            val recordingCreate: NativePlayerCreate = { view, url, headers, play, position, controls, decoder, rtx, rtxHdr, sink ->
                unexpectedCreates.incrementAndGet()
                originalCreate(view, url, headers, play, position, controls, decoder, rtx, rtxHdr, sink)
            }
            createField.set(native, recordingCreate)
            sink.onPlayerEvent("selectQuality", 360.0)
            withTimeout(30_000) {
                while (true) {
                    val state = controlsField.get(native) as PlayerControlsState
                    if (native.snapshot().videoHeight == 360 && state.qualityRequestedHeight == 360 && !state.qualityBusy) break
                    delay(100)
                }
            }
            val promotedHandle = handleField.getLong(native)
            delay(1000)
            assertEquals(0, unexpectedCreates.get(), "The buffered renderer must not be recreated by the source-key effects")
            assertEquals(promotedHandle, handleField.getLong(native))
            assertEquals(!pauseDuringHeldStart, native.snapshot().isPlaying)
            assertEquals(if (pauseDuringHeldStart) "yes" else "no", NativePlayerBridge.qualityProperty(promotedHandle, false, "pause"))
            assertTrue(NativePlayerBridge.videoFrameSignature(promotedHandle) != 0L)
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
            PlayerStreamsRepository.clearAll()
        }
    }
}
