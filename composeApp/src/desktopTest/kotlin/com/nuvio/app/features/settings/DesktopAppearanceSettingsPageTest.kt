package com.nuvio.app.features.settings

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.AppTheme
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
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(directory, "$name.png"))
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

    @Test fun narrowWindowShowsThePreviewStrip() = runDesktopComposeUiTest(width = 1100, height = 850) {
        requireIsolatedStorage()
        showPage()
        onNodeWithTag("settings_right_column").assertDoesNotExist()
        onNodeWithTag("settings_preview_strip").assertExists()
        capture("appearance-1100")
    }
}
