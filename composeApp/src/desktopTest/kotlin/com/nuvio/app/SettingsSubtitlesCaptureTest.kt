package com.nuvio.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Settings → Subtitles in the real app shell (design doc Pages → Watch → "Subtitles" and Window
 * sizes), reached through the real Settings navigation. Writes PNGs to
 * build/reports/settings-subtitles for visual review. Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsSubtitlesCaptureTest {
    private fun SkikoComposeUiTest.openSubtitles() {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Settings, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        mainClock.advanceTimeBy(1_500)
        onAllNodesWithText("Media").onFirst().performClick()
        mainClock.advanceTimeBy(600)
        onAllNodesWithText("Playback").onFirst().performClick()
        mainClock.advanceTimeBy(600)
        onAllNodesWithText("Subtitles").onFirst().performClick()
        mainClock.advanceTimeBy(1_200)
        waitForIdle()
        onNodeWithTag("settings_page_layout").assertExists()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        mainClock.advanceTimeBy(600)
        waitForIdle()
        val image = onRoot().captureToImage().toAwtImage()
        val directory = File("build/reports/settings-subtitles").apply { mkdirs() }
        ImageIO.write(image, "png", File(directory, "$name.png"))
    }

    @Test fun fullWidth() = runDesktopComposeUiTest(width = 1360, height = 850) {
        openSubtitles()
        capture("1360-top")
        onNodeWithTag("settings_toc_style").performClick()
        mainClock.advanceTimeBy(1_000)
        capture("1360-style")
        repeat(30) {
            onNodeWithTag("settings_page_list").performMouseInput { moveTo(Offset(500f, 500f)); scroll(1f) }
            mainClock.advanceTimeBy(120)
        }
        capture("1360-end")
    }

    @Test fun narrowWidth() = runDesktopComposeUiTest(width = 1100, height = 850) {
        openSubtitles()
        capture("1100-top")
        repeat(10) {
            onNodeWithTag("settings_page_list").performMouseInput { moveTo(Offset(500f, 500f)); scroll(1f) }
            mainClock.advanceTimeBy(120)
        }
        capture("1100-scrolled")
    }
}
