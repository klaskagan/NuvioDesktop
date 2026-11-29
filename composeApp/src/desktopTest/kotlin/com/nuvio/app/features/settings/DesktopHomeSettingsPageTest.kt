package com.nuvio.app.features.settings

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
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
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopHomeSettingsPage
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Settings → Home in the desktop redesign (design doc Pages → Look → "Home"): one page with the
 * hero, every Continue Watching option and the rows. Dependent rows hide rather than grey out, and
 * the live preview follows Show the hero. Writes PNGs to build/reports/settings-look.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopHomeSettingsPageTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes Home settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.showPage() {
        setContent {
            AppEnvironment {
                DesktopHomeSettingsPage(
                    eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                    catalogsLoading = false, catalogsError = null, onCollectionsClick = {},
                )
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

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun heroAndContinueWatchingRowsFollowTheirToggles() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        HomeCatalogSettingsRepository.snapshot()
        ContinueWatchingPreferencesRepository.ensureLoaded()
        val hero = HomeCatalogSettingsRepository.uiState.value.heroEnabled
        val style = ContinueWatchingPreferencesRepository.uiState.value.style
        try {
            runOnIdle {
                HomeCatalogSettingsRepository.setHeroEnabled(true)
                ContinueWatchingPreferencesRepository.setStyle(ContinueWatchingSectionStyle.Wide)
            }
            showPage()
            onNodeWithTag("settings_right_column").assertExists()
            assertTrue("hero=true" in previewState(), previewState())
            assertTrue("cw=Wide" in previewState(), previewState())
            capture("home-1360")

            // Show the hero off: the preview drops the hero.
            onNodeWithTag("home_show_hero").performClick()
            mainClock.advanceTimeBy(600)
            waitForIdle()
            assertFalse(HomeCatalogSettingsRepository.uiState.value.heroEnabled)
            assertTrue("hero=false" in previewState(), previewState())
            assertEquals(0, count("home_hero_catalogs"))

            // Poster cards have no episode still: Episode thumbnails hides.
            assertEquals(1, count("home_cw_thumbnails"))
            onNodeWithTag("home_cw_style_${ContinueWatchingSectionStyle.Poster}").performClick()
            mainClock.advanceTimeBy(600)
            waitForIdle()
            assertEquals(ContinueWatchingSectionStyle.Poster, ContinueWatchingPreferencesRepository.uiState.value.style)
            assertEquals(0, count("home_cw_thumbnails"))
            // The live preview draws Continue Watching in the chosen card style.
            assertTrue("cw=Poster" in previewState(), previewState())
            onNodeWithTag("home_cw_style_${ContinueWatchingSectionStyle.Card}").performClick()
            mainClock.advanceTimeBy(600)
            waitForIdle()
            assertTrue("cw=Card" in previewState(), previewState())
            capture("home-1360-card")
        } finally {
            HomeCatalogSettingsRepository.setHeroEnabled(hero)
            ContinueWatchingPreferencesRepository.setStyle(style)
        }
    }

    @Test fun narrowWindow() = runDesktopComposeUiTest(width = 1100, height = 850) {
        requireIsolatedStorage()
        showPage()
        onNodeWithTag("settings_right_column").assertDoesNotExist()
        onNodeWithTag("settings_pill_hero").assertExists()
        capture("home-1100")
    }
}
