package com.nuvio.app.features.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.hasAnyAncestor
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.AppScreenTab
import com.nuvio.app.navigation.DesktopNavigationHistory
import com.nuvio.app.navigation.DesktopNavigationLocation
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.TabsRoute
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.test.performMouseInput
import kotlin.test.assertEquals

/**
 * Settings redesign build step 1 (design doc "Pages"): the rail lists every page with Overview
 * pinned, old page names open their rail page, sub-pages keep Back. Build step 2: the rail's
 * search shows results grouped by page, close spellings, and the ⌘F claim and hand-off. Run with -I scripts/desktop-ui-tests.init.gradle.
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
        onNodeWithTag("settings_overview_grid").assertExists()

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
        // While searching, no rail page is lit and the results are grouped by rail page.
        onNodeWithTag("settings_rail_Overview").assertIsNotSelected()
        onNodeWithTag("settings_search_page_Subtitles").assertExists()
        onNode(hasText("match", substring = true) and hasAnyAncestor(hasTestTag("settings_content"))).assertExists()
        onNodeWithTag("settings_search_hand_off").assertExists()
        onNodeWithTag("settings_rail_search_clear").performClick()
        settle()
        onNodeWithTag("settings_rail_Overview").assertIsSelected()
        onNodeWithTag("settings_overview_grid").assertExists()
    }

    @Test fun searchResultOpensItsPageAndClearsTheQuery() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        onNodeWithTag("settings_rail_search").performTextInput("subtit")
        settle()
        onNodeWithTag("settings_search_page_Subtitles").performClick()
        settle()
        assertEquals(SettingsPage.PlaybackSubtitles, history.current.settingsPage)
        onNodeWithTag("settings_rail_Subtitles").assertIsSelected()
        onNodeWithTag("settings_search_hand_off").assertDoesNotExist()
    }

    @Test fun noMatchOffersCloseSpellings() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        onNodeWithTag("settings_rail_search").performTextInput("subtile")
        settle()
        onNodeWithTag("settings_search_empty").assertExists()
        val suggestion = SemanticsMatcher("a close spelling") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("settings_search_suggestion_subtitle") == true
        }
        onAllNodes(suggestion).onFirst().performClick()
        settle()
        onNodeWithTag("settings_search_empty").assertDoesNotExist()
        onNodeWithTag("settings_search_page_Subtitles").assertExists()
    }

    @Test fun findShortcutFocusesTheFieldThenHandsTheQueryToSearch() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        AppKeyboardShortcuts.consumePendingSearchQuery()
        // ⌘F finds in Settings: the rail's field takes focus.
        runOnIdle { AppKeyboardShortcuts.handleFind() }
        settle()
        onNodeWithTag("settings_rail_search").assertIsFocused()
        onNodeWithTag("settings_rail_search").performTextInput("subtit")
        settle()
        // Esc clears the query first.
        runOnIdle { assertEquals(true, AppKeyboardShortcuts.overlayEscape?.invoke()) }
        settle()
        onNodeWithTag("settings_rail_Overview").assertIsSelected()
        onNodeWithTag("settings_rail_search").performTextInput("audio")
        settle()
        // ⌘F again hands the text to top-bar Search and clears Settings' query.
        runOnIdle { AppKeyboardShortcuts.handleFind() }
        settle()
        assertEquals("audio", AppKeyboardShortcuts.consumePendingSearchQuery())
        onNodeWithTag("settings_rail_Overview").assertIsSelected()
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
            // Settings search: results, then no matches.
            for (query in listOf("subtit", "subtile")) {
                onNodeWithTag("settings_rail_search").performTextClearance()
                onNodeWithTag("settings_rail_search").performTextInput(query)
                settle()
                javax.imageio.ImageIO.write(
                    onRoot().captureToImage().toAwtImage(), "png", java.io.File(directory, "search-$query-$width.png"),
                )
            }
        }
    }

    /** System pages and About's sub-pages host today's bodies on the redesigned layout. */
    @Test fun systemPagesUseTheRedesignedLayoutAndScroll() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        val directory = java.io.File("build/reports/settings-system").apply { mkdirs() }
        listOf("Advanced", "About", "PairedTvs", "LicensesAttributions").forEach { page ->
            runOnIdle { navigator.openDesktopSettings(page) }
            settle()
            onNodeWithTag("settings_page_list").assertExists()
            javax.imageio.ImageIO.write(
                onAllNodes(androidx.compose.ui.test.isRoot())[0].captureToImage().toAwtImage(), "png", java.io.File(directory, "$page.png"),
            )
            // Today's rows compose inside the wheel's scroll handling.
            repeat(6) {
                onNodeWithTag("settings_page_list").performMouseInput { scroll(8f) }
                settle()
            }
        }
    }
}
