package com.nuvio.app.features.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.hasAnyAncestor
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.navigation.DesktopNavigationHistory
import com.nuvio.app.navigation.DesktopNavigationLocation
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.TabsRoute
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals

/**
 * Settings redesign build step 1 (design doc "Pages"): the rail lists every page with Overview
 * pinned, old page names open their rail page, sub-pages keep Back, and the rail's search shows
 * results in the content column. Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSettingsShellTest {
    private val history = DesktopNavigationHistory(DesktopNavigationLocation(tab = AppScreenTab.Settings))
    private val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)

    private fun requireIsolatedStorage() = assumeTrue(
        "Reads profile settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.showSettings() {
        setContent {
            AppEnvironment {
                SettingsScreen(
                    desktopPageName = history.current.settingsPage.name,
                    desktopCategoryName = history.current.settingsCategory.name,
                    onDesktopPageChange = { navigator.openDesktopSettings(it) },
                    onDesktopCategoryChange = { navigator.openDesktopSettings("Root", it) },
                    onDesktopBack = { navigator.popBackStack() },
                )
            }
        }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test fun railOpensPagesAndMapsOldNames() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        // Settings opens on Overview, pinned under search.
        onNodeWithTag("settings_rail").assertExists()
        onNodeWithTag("settings_rail_Overview").assertIsSelected()
        onNodeWithTag("settings_overview_Appearance").assertExists()

        onNodeWithTag("settings_rail_Appearance").performClick()
        settle()
        assertEquals(SettingsPage.Appearance, history.current.settingsPage)
        onNodeWithTag("settings_rail_Appearance").assertIsSelected()
        onNodeWithTag("settings_rail_Overview").assertIsNotSelected()

        // An old name opens the merged page, and the rail scrolls it into view.
        runOnIdle { navigator.openDesktopSettings("PlaybackSkipSegments") }
        settle()
        assertEquals(SettingsPage.PlaybackUpNext, history.current.settingsPage)
        onNodeWithTag("settings_rail_UpNextSkipping").assertIsSelected().assertIsDisplayed()

        // A sub-page lights its parent, which sits at the very end of the rail, and keeps Back.
        runOnIdle { navigator.openDesktopSettings("LicensesAttributions") }
        settle()
        onNodeWithTag("settings_rail_About").assertIsSelected().assertIsDisplayed()
        onNodeWithTag("settings_page_back").performClick()
        settle()
        assertEquals(SettingsPage.About, history.current.settingsPage)
    }

    @Test fun railSearchShowsResultsAndClearsBackToThePage() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        onNodeWithTag("settings_rail_search").performTextInput("subtit")
        settle()
        // While searching, no rail page is lit and the content column holds the results.
        onNodeWithTag("settings_rail_Overview").assertIsNotSelected()
        onNode(hasText("subtit") and hasAnyAncestor(hasTestTag("settings_content"))).assertExists()
        onNodeWithTag("settings_rail_search_clear").performClick()
        settle()
        onNodeWithTag("settings_rail_Overview").assertIsSelected()
        onNodeWithTag("settings_overview_Appearance").assertExists()
    }

    /** Writes PNGs of the shell to build/reports/settings-shell for a visual check. */
    @Test fun captureShell() {
        for (width in listOf(1360, 1100)) runDesktopComposeUiTest(width = width, height = 850) {
            requireIsolatedStorage()
            showSettings()
            val directory = java.io.File("build/reports/settings-shell").apply { mkdirs() }
            for (name in listOf("Root", "PlaybackPlayer", "PlaybackSubtitles", "About")) {
                runOnIdle { navigator.openDesktopSettings(name) }
                settle()
                javax.imageio.ImageIO.write(
                    onRoot().captureToImage().toAwtImage(), "png", java.io.File(directory, "$name-$width.png"),
                )
            }
        }
    }
}
