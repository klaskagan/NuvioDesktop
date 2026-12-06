package com.nuvio.app.features.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.settings.desktop.DesktopSettingsRowFocus
import com.nuvio.app.navigation.DesktopNavigationHistory
import com.nuvio.app.navigation.DesktopNavigationLocation
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.TabsRoute
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A Settings hit lands on its row (design doc: a hit opens "a setting's row"): Settings search and
 * the ⌘K palette ([DesktopSettingsRowFocus]) open the page, scroll the row into view and flash it.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSettingsRowLandingTest {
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

    /** Page switch, section scroll, the row's own scroll and its flash. */
    private fun SkikoComposeUiTest.settle(millis: Long = 4_000) {
        var left = millis
        while (left > 0) {
            mainClock.advanceTimeBy(500)
            waitForIdle()
            left -= 500
        }
    }

    /** The row sits wholly inside the page's scrolling viewport, not just in the composed list. */
    private fun SkikoComposeUiTest.assertRowInViewport(tag: String) {
        onNodeWithTag(tag).assertIsDisplayed()
        val row = onNodeWithTag(tag).getBoundsInRoot()
        val list = onNodeWithTag("settings_page_list").getBoundsInRoot()
        assertTrue(row.top >= list.top && row.bottom <= list.bottom, "$tag at ${row.top}..${row.bottom}, viewport ${list.top}..${list.bottom}")
    }

    /** Up next's Skipping rows sit below the fold of a 700 dp window: the page alone opens at the top. */
    private fun SkikoComposeUiTest.assertBelowTheFoldWhenOpenedPlainly(tag: String) {
        runOnIdle { navigator.openDesktopSettings("PlaybackUpNext") }
        settle(1_000)
        onNodeWithTag(tag).assertIsNotDisplayed()
        runOnIdle { navigator.openDesktopSettings("Root") }
        settle(1_000)
    }

    @Test fun aSearchHitFarBelowTheFoldLandsOnItsRow() = runDesktopComposeUiTest(width = 1360, height = 700) {
        requireIsolatedStorage()
        showSettings()
        assertBelowTheFoldWhenOpenedPlainly("upnext_anime_skip")

        onNodeWithTag("settings_rail_search").performTextInput("anime skip")
        settle(1_000)
        onNodeWithTag("settings_search_row_playback-anime-skip").performClick()
        settle()
        assertEquals(SettingsPage.PlaybackUpNext, history.current.settingsPage)
        assertRowInViewport("upnext_anime_skip")
    }

    @Test fun aRowHiddenBehindAnOffSwitchLandsOnThatSwitch() = runDesktopComposeUiTest(width = 1360, height = 700) {
        requireIsolatedStorage()
        showSettings()
        assertBelowTheFoldWhenOpenedPlainly("upnext_submit")

        // The IntoDB key shows only while "Submit intro timestamps" is on (off in a fresh profile).
        onNodeWithTag("settings_rail_search").performTextInput("introdb")
        settle(1_000)
        onNodeWithTag("settings_search_row_playback-introdb-key").performClick()
        settle()
        assertEquals(SettingsPage.PlaybackUpNext, history.current.settingsPage)
        assertRowInViewport("upnext_submit")
    }

    /** The palette's path: a request, then the page opens by an old name, while that page is already open. */
    @Test fun aPaletteHitLandsOnTheRowOfThePageAlreadyOpen() = runDesktopComposeUiTest(width = 1360, height = 700) {
        requireIsolatedStorage()
        showSettings()
        runOnIdle { navigator.openDesktopSettings("PlaybackUpNext") }
        settle(1_000)
        onNodeWithTag("upnext_anime_skip").assertIsNotDisplayed()
        runOnIdle {
            DesktopSettingsRowFocus.request(SettingsPage.PlaybackSkipSegments, "Anime Skip", "Skipping")
            navigator.openDesktopSettings("PlaybackSkipSegments", leavePage = true)
        }
        settle()
        assertEquals(SettingsPage.PlaybackUpNext, history.current.settingsPage)
        assertRowInViewport("upnext_anime_skip")
    }
}
