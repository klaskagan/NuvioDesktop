package com.nuvio.app.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppScreenTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-171: every title opened and left through the top bar (not Back) stayed in the desktop
 * history for the whole session, and the saved-state cleanup compared every closed page with every
 * history entry, so each navigation got slower. History now keeps the newest 50 places, the oldest
 * dropped with their saved state; Back and Forward within those 50 work exactly as before.
 */
class DesktopNavigationHistoryCapTest {
    private val history = DesktopNavigationHistory(DesktopNavigationLocation())
    private val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)
    private val visited = mutableListOf(history.current)

    /** Open a title, then leave it through a top bar tab, as in a long browsing session. */
    private fun openTitleThenTopBarTab(cycle: Int) {
        navigator.navigate(DetailRoute("movie", "tt$cycle"))
        visited += history.current
        navigator.selectDesktopTab(if (cycle % 2 == 0) AppScreenTab.Search else AppScreenTab.Home, resetToRoot = true)
        visited += history.current
    }

    @Test fun historyKeepsOnlyTheNewestFiftyPlaces() {
        repeat(400) { openTitleThenTopBarTab(it + 1) }
        // Each cycle leaves two places (the title, the tab), so 50 places hold the last 25 titles.
        val titles = history.returnableRoutes().filterIsInstance<DetailRoute>().toSet()
        assertEquals((376..400).map { DetailRoute("movie", "tt$it") }.toSet(), titles)
    }

    @Test fun backAndForwardWithinTheNewestFiftyPlacesWorkAsBefore() {
        repeat(400) { openTitleThenTopBarTab(it + 1) }
        val last = visited.lastIndex
        for (step in 1..50) {
            assertTrue(navigator.popBackStack(), "Back step $step")
            assertEquals(visited[last - step], history.current, "Back step $step")
            assertEquals(visited[last - step].routes, navigator.routes, "Back step $step")
        }
        assertFalse(navigator.popBackStack(), "places older than the newest 50 are dropped")
        for (step in 49 downTo 0) {
            assertTrue(navigator.goForward(), "Forward to ${last - step}")
            assertEquals(visited[last - step], history.current, "Forward to ${last - step}")
            assertEquals(visited[last - step].routes, navigator.routes, "Forward to ${last - step}")
        }
        assertFalse(navigator.goForward())
    }

    @Test fun aShortSessionKeepsItsWholeHistory() {
        repeat(20) { openTitleThenTopBarTab(it + 1) }
        for (step in 1 until visited.size) {
            assertTrue(navigator.popBackStack())
            assertEquals(visited[visited.lastIndex - step], history.current)
        }
        assertFalse(navigator.popBackStack())
    }
}
