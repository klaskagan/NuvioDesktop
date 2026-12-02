package com.nuvio.app.features.settings

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.CustomThemeColors
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.features.settings.desktop.DesktopAppearanceSettingsPage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Settings → Appearance in the desktop redesign (design doc Pages → Look → "Appearance"): the theme
 * swatches and Pure black change the settings and the Home live preview. Writes 1360 and 1100 wide
 * PNGs to build/reports/settings-look. Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopAppearanceSettingsPageTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes theme settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.showPage() {
        setContent {
            AppEnvironment {
                DesktopAppearanceSettingsPage(eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow())
            }
        }
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.previewState(): String =
        onNodeWithTag("appearance_live_preview").fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun SkikoComposeUiTest.capture(name: String) {
        mainClock.advanceTimeBy(600)
        waitForIdle()
        val directory = File("build/reports/settings-look").apply { mkdirs() }
        // A popover or dialog is its own root: write each (the page, then the overlay).
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            val suffix = if (i == 0) "" else "-layer$i"
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(directory, "$name$suffix.png"))
        }
    }

    @Test fun themeAndPureBlackRepaintThePreview() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ThemeSettingsRepository.ensureLoaded()
        val originalTheme = ThemeSettingsRepository.selectedTheme.value
        val originalAmoled = ThemeSettingsRepository.amoledEnabled.value
        try {
            runOnIdle {
                ThemeSettingsRepository.setTheme(AppTheme.WHITE)
                ThemeSettingsRepository.setAmoled(false)
            }
            showPage()
            onNodeWithTag("settings_right_column").assertExists()
            onNodeWithTag("appearance_theme_WHITE").assertIsSelected()
            assertTrue("pureBlack=false" in previewState(), previewState())
            capture("appearance-1360")

            // Any named theme other than White: the swatch selects it and the preview takes its accent.
            onNodeWithTag("appearance_theme_${AppTheme.CRIMSON.name}").performClick()
            waitForIdle()
            assertEquals(AppTheme.CRIMSON, ThemeSettingsRepository.selectedTheme.value)
            onNodeWithTag("appearance_theme_${AppTheme.CRIMSON.name}").assertIsSelected()
            val accent = ThemeColors.getColorPalette(AppTheme.CRIMSON).secondary.value
            assertTrue("accent=$accent" in previewState(), previewState())

            onNodeWithTag("appearance_pure_black").performClick()
            waitForIdle()
            assertTrue(ThemeSettingsRepository.amoledEnabled.value)
            assertTrue("pureBlack=true" in previewState(), previewState())
            capture("appearance-1360-crimson-black")
        } finally {
            ThemeSettingsRepository.setTheme(originalTheme)
            ThemeSettingsRepository.setAmoled(originalAmoled)
        }
    }

    @Test fun appIconOpensAsAPopoverAndConfirmsTheRestart() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        AppIconRepository.ensureLoaded()
        val before = AppIconRepository.state.value.selected
        showPage()
        onNodeWithTag("appearance_app_icon").performScrollTo().performClick()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        onNodeWithTag("appearance_app_icon_popover").assertExists()
        onNodeWithTag("appearance_app_icon_${before.key}").assertIsSelected()
        capture("appearance-app-icon-popover")

        // Another icon asks before restarting, and Cancel keeps the current one.
        val other = AppIconOption.entries.first { it != before }
        onNodeWithTag("appearance_app_icon_${other.key}").performClick()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        onNodeWithTag("appearance_app_icon_popover").assertDoesNotExist()
        onNodeWithText("Change and restart").assertExists()
        capture("appearance-app-icon-confirm")
        onNodeWithText("Cancel").performClick()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        onNodeWithText("Change and restart").assertDoesNotExist()
        assertEquals(before, AppIconRepository.state.value.selected)
    }

    @Test fun customThemeDialogPreviewsCancelsAndSaves() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ThemeSettingsRepository.ensureLoaded()
        val originalTheme = ThemeSettingsRepository.selectedTheme.value
        val originalColors = ThemeSettingsRepository.customThemeColors.value
        try {
            runOnIdle { ThemeSettingsRepository.setTheme(AppTheme.WHITE) }
            showPage()
            val white = ThemeColors.getColorPalette(AppTheme.WHITE).secondary.value
            val red = CustomThemeColors.solid(0xFF6B6B)
            val redAccent = ThemeColors.getColorPalette(AppTheme.CUSTOM, red).secondary.value

            onNodeWithTag("appearance_theme_${AppTheme.CUSTOM.name}").performClick()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            onNodeWithTag("custom_theme_dialog").assertExists()
            onNodeWithTag("custom_theme_swatch_0").performClick()
            mainClock.advanceTimeBy(300)
            waitForIdle()
            assertTrue("accent=$redAccent" in previewState(), previewState())
            capture("appearance-custom-theme-dialog")

            // Cancel keeps the saved theme and the preview goes back to it.
            onNodeWithTag("custom_theme_cancel").performClick()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            onNodeWithTag("custom_theme_dialog").assertDoesNotExist()
            assertEquals(AppTheme.WHITE, ThemeSettingsRepository.selectedTheme.value)
            assertTrue("accent=$white" in previewState(), previewState())

            // A typed hex works too, and Save theme applies it.
            onNodeWithTag("appearance_theme_${AppTheme.CUSTOM.name}").performClick()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            onNodeWithTag("custom_theme_hex").performTextReplacement("#ff6b6b")
            onNodeWithTag("custom_theme_save").performClick()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            onNodeWithTag("custom_theme_dialog").assertDoesNotExist()
            assertEquals(AppTheme.CUSTOM, ThemeSettingsRepository.selectedTheme.value)
            assertEquals(0xFF6B6B, ThemeSettingsRepository.customThemeColors.value.second)
            assertTrue("accent=$redAccent" in previewState(), previewState())
        } finally {
            ThemeSettingsRepository.setCustomTheme(originalColors)
            ThemeSettingsRepository.setTheme(originalTheme)
        }
    }

    @Test fun narrowWindowShowsThePreviewStrip() = runDesktopComposeUiTest(width = 1100, height = 850) {
        requireIsolatedStorage()
        showPage()
        onNodeWithTag("settings_right_column").assertDoesNotExist()
        onNodeWithTag("settings_preview_strip").assertExists()
        capture("appearance-1100")
    }
}
