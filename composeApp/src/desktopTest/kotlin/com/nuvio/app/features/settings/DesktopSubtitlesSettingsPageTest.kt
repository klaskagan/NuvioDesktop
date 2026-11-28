package com.nuvio.app.features.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopSubtitlesSettingsPage
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Settings redesign milestone 1 (design doc Pages → Watch → "Subtitles"): the "On this page" list
 * follows the scroll, and the live preview redraws from the current style values.
 * Run with -I scripts/desktop-ui-tests.init.gradle so player settings use isolated storage.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSubtitlesSettingsPageTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes player settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.showPage() {
        setContent {
            AppEnvironment {
                DesktopSubtitlesSettingsPage(topInset = 64.dp, onBack = null, backLabel = "Playback", scrollToTopRequests = emptyFlow())
            }
        }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.previewState(): String =
        onNodeWithTag("subtitle_live_preview").fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun SkikoComposeUiTest.isSelected(tag: String): Boolean =
        onNodeWithTag(tag).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.Selected) { null } == true

    @Test fun onThisPageFollowsScrollAndClicks() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showPage()
        onNodeWithTag("settings_right_column").assertExists()
        onNodeWithTag("settings_toc_languages").assertIsSelected()
        onNodeWithTag("settings_toc_sync").assertIsNotSelected()

        // Wheel down in small steps, as a user would, until Automatic sync reaches the top.
        // (performScrollToKey composes lazy items inside runOnUiThread, where the blocking
        // stringResource load never finishes.)
        repeat(60) {
            if (isSelected("settings_toc_sync") || isSelected("settings_toc_style")) return@repeat
            onNodeWithTag("settings_page_list").performMouseInput { moveTo(Offset(300f, 500f)); scroll(1f) }
            mainClock.advanceTimeBy(250)
            waitForIdle()
        }
        val selectedAfterWheel = listOf("languages", "sync", "style", "rendering").filter { isSelected("settings_toc_$it") }
        assertEquals(listOf("sync"), selectedAfterWheel, "On this page should follow the wheel to Automatic sync")

        // Clicking a name scrolls there and highlights it.
        onNodeWithTag("settings_toc_style").performClick()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("settings_toc_style").assertIsSelected()
        onNodeWithTag("settings_section_style").assertExists()

        onNodeWithTag("settings_toc_languages").performClick()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("settings_toc_languages").assertIsSelected()
    }

    @Test fun styleChangesRedrawThePreview() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        val original = PlayerSettingsRepository.uiState.value.subtitleStyle
        try {
            runOnIdle { PlayerSettingsRepository.setSubtitleStyle(original.copy(bold = false, outlineEnabled = true)) }
            showPage()
            assertTrue("bold=false" in previewState(), previewState())

            onNodeWithTag("settings_toc_style").performClick()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            onNodeWithTag("subtitles_bold").performClick()
            waitForIdle()
            assertTrue(PlayerSettingsRepository.uiState.value.subtitleStyle.bold)
            assertTrue("bold=true" in previewState(), previewState())

            // A swatch sets the text colour the preview draws.
            onNodeWithTag("subtitles_text_color_1").performClick()
            waitForIdle()
            val yellow = PlayerSettingsRepository.uiState.value.subtitleStyle.textColor
            assertTrue("text=${yellow.value}" in previewState(), previewState())

            // Dependent rows hide, never grey: outline colour leaves with Outline off.
            onAllNodesWithTag("subtitles_outline_color_0").fetchSemanticsNodes().let { assertEquals(1, it.size) }
            onNodeWithTag("subtitles_outline").performClick()
            mainClock.advanceTimeBy(600)
            waitForIdle()
            assertEquals(0, onAllNodesWithTag("subtitles_outline_color_0").fetchSemanticsNodes().size)
            assertTrue("outline=false" in previewState(), previewState())
        } finally {
            PlayerSettingsRepository.setSubtitleStyle(original)
        }
    }

    @Test fun narrowWindowUsesPillsAndPreviewStrip() = runDesktopComposeUiTest(width = 1100, height = 850) {
        requireIsolatedStorage()
        showPage()
        onNodeWithTag("settings_right_column").assertDoesNotExist()
        onNodeWithTag("settings_preview_strip").assertExists()
        onNodeWithTag("settings_pill_languages").assertIsSelected()
        onNodeWithTag("subtitle_live_preview").assertExists()
    }
}
