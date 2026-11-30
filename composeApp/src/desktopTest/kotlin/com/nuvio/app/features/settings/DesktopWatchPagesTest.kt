package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopAudioSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDownloadsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopP2pSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopUpNextSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopPlayerSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopStreamsSettingsPage
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import androidx.compose.ui.semantics.SemanticsProperties
import kotlin.test.assertTrue
import com.nuvio.app.features.settings.desktop.DesktopVideoSettingsPage
import com.nuvio.app.features.player.skip.NextEpisodeThresholdMode
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals

/**
 * Settings → Watch in the desktop redesign (design doc Pages → Watch): Audio, Video, Downloads and
 * P2P streaming. Writes PNGs to build/reports/settings-watch.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopWatchPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes player settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { page() } }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        settle()
        val directory = File("build/reports/settings-watch").apply { mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(directory, "$name.png"))
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun audioRemembersDelay() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        val original = PlayerSettingsRepository.uiState.value.rememberAudioDelayPerDevice
        try {
            show { DesktopAudioSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            onNodeWithTag("audio_preferred_language").assertExists()
            capture("audio-1360")
            onNodeWithTag("audio_remember_delay").performClick()
            settle()
            assertEquals(!original, PlayerSettingsRepository.uiState.value.rememberAudioDelayPerDevice)
        } finally {
            PlayerSettingsRepository.setRememberAudioDelayPerDevice(original)
        }
    }

    @Test fun videoShowsDecoderPriority() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopVideoSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        onNodeWithTag("video_decoder_priority").assertExists()
        capture("video-1360")
    }

    @Test fun p2pRowsFollowAllow() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        P2pSettingsRepository.ensureLoaded()
        val original = P2pSettingsRepository.uiState.value.p2pEnabled
        try {
            runOnIdle { P2pSettingsRepository.setP2pEnabled(false) }
            show { DesktopP2pSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            // Hide torrent stats collapses while P2P is off. Clearing the cache stays available.
            assertEquals(0, count("p2p_hide_stats"))
            assertEquals(1, count("p2p_clear_cache"))
            capture("p2p-off-1360")
            runOnIdle { P2pSettingsRepository.setP2pEnabled(true) }
            settle()
            assertEquals(1, count("p2p_hide_stats"))
        } finally {
            P2pSettingsRepository.setP2pEnabled(original)
        }
    }

    @Test fun downloadsShowsFolder() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopDownloadsSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        onNodeWithTag("downloads_folder").assertExists()
        onNodeWithTag("downloads_change").assertExists()
        capture("downloads-1360")
    }

    @Test fun upNextPromptAndSkipping() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        val original = PlayerSettingsRepository.uiState.value
        try {
            runOnIdle {
                PlayerSettingsRepository.setNextEpisodeThresholdMode(NextEpisodeThresholdMode.PERCENTAGE)
                PlayerSettingsRepository.setSkipIntroEnabled(true)
            }
            show { DesktopUpNextSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            capture("up-next-1360")
            // The prompt mode picks which slider shows.
            assertEquals(1, count("upnext_percentage"))
            onNodeWithTag("upnext_prompt_mode_${NextEpisodeThresholdMode.entries.last()}").performClick()
            settle()
            assertEquals(NextEpisodeThresholdMode.entries.last(), PlayerSettingsRepository.uiState.value.nextEpisodeThresholdMode)
            assertEquals(0, count("upnext_percentage"))
            assertEquals(1, count("upnext_minutes"))
            // Skipping off hides the segments that skip by themselves.
            onNodeWithTag("settings_toc_skipping").performClick()
            mainClock.advanceTimeBy(1_000)
            settle()
            assertEquals(1, count("upnext_auto_skip_INTRO"))
            onNodeWithTag("upnext_skip").performClick()
            settle()
            assertEquals(0, count("upnext_auto_skip_INTRO"))
        } finally {
            PlayerSettingsRepository.setNextEpisodeThresholdMode(original.nextEpisodeThresholdMode)
            PlayerSettingsRepository.setSkipIntroEnabled(original.skipIntroEnabled)
        }
    }

    @Test fun playerChaptersAndPreview() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        val original = PlayerSettingsRepository.uiState.value
        try {
            runOnIdle {
                PlayerSettingsRepository.setAndroidExoChaptersEnabled(true)
                PlayerSettingsRepository.setChapterTitleEnabled(true)
            }
            show { DesktopPlayerSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            capture("player-1360")
            fun preview() = onNodeWithTag("player_live_preview").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            assertTrue("chapterName=true" in preview(), preview())
            // The chapter name needs chapters on the bar: it hides with them, and the preview drops both.
            onNodeWithTag("player_chapters").performClick()
            settle()
            assertEquals(0, count("player_chapter_name"))
            assertTrue("chapters=false chapterName=false" in preview(), preview())
        } finally {
            PlayerSettingsRepository.setAndroidExoChaptersEnabled(original.androidExoChaptersEnabled)
            PlayerSettingsRepository.setChapterTitleEnabled(original.chapterTitleEnabled)
        }
    }

    @Test fun streamsRowsAndPreview() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.ensureLoaded()
        val player = PlayerSettingsRepository.uiState.value
        val sizeBadges = StreamBadgeSettingsRepository.uiState.value.showFileSizeBadges
        try {
            runOnIdle {
                PlayerSettingsRepository.setStreamAutoPlayMode(StreamAutoPlayMode.MANUAL)
                PlayerSettingsRepository.setStreamReuseLastLinkEnabled(true)
                StreamBadgeSettingsRepository.setShowFileSizeBadges(true)
            }
            show { DesktopStreamsSettingsPage(eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            capture("streams-1360")
            // Keep the last link for collapses with Reuse.
            assertEquals(1, count("streams_keep_for"))
            onNodeWithTag("streams_reuse").performClick()
            settle()
            assertEquals(0, count("streams_keep_for"))
            // Manual picking: Try the next source can't be turned on.
            assertEquals(0, count("streams_try_next"))
            // File size badges change the Sources preview.
            fun preview() = onNodeWithTag("streams_live_preview").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            assertTrue("size=true" in preview(), preview())
            onNodeWithTag("settings_toc_results").performClick()
            mainClock.advanceTimeBy(1_000)
            settle()
            onNodeWithTag("streams_size_badges").performClick()
            settle()
            assertTrue("size=false" in preview(), preview())
        } finally {
            PlayerSettingsRepository.setStreamAutoPlayMode(player.streamAutoPlayMode)
            PlayerSettingsRepository.setStreamReuseLastLinkEnabled(player.streamReuseLastLinkEnabled)
            StreamBadgeSettingsRepository.setShowFileSizeBadges(sizeBadges)
        }
    }
}
