package com.nuvio.app.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.ScrollToTabsOnHomeTabChange
import kotlinx.serialization.Serializable
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/**
 * "Back sometimes returns to the top of the page". Mirrors the app's NavDisplay setup
 * (single-pane scenes + saveable-state entry decorator), so a covered entry leaves composition and is
 * rebuilt from saved state on Back.
 */
class BackScrollRestoreTest {
    @get:Rule val compose = createComposeRule()

    @Serializable private data object Home : NavKey
    @Serializable private data object Details : NavKey

    private var homeState: LazyListState? = null
    private var homeCompositions = 0
    private val homeTab = mutableStateOf(HomeTab.ForYou)

    private fun show(home: @androidx.compose.runtime.Composable () -> Unit): NavBackStack<NavKey> {
        val stack = NavBackStack<NavKey>(Home)
        compose.setContent {
            NavDisplay(
                backStack = stack,
                onBack = { stack.removeLastOrNull() },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                entryProvider = entryProvider {
                    entry<Home> { home() }
                    entry<Details> { Text("details") }
                },
            )
        }
        return stack
    }

    private fun scrollPushAndBack(stack: NavBackStack<NavKey>, beforeBack: () -> Unit = {}): Int {
        compose.runOnIdle { kotlinx.coroutines.runBlocking { homeState!!.scrollToItem(40) } }
        compose.waitForIdle()
        assertEquals(40, homeState!!.firstVisibleItemIndex)
        val compositionsBefore = homeCompositions
        compose.runOnIdle { stack.add(Details) }
        compose.waitForIdle()
        compose.runOnIdle { beforeBack(); stack.removeAt(stack.lastIndex) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        // The covered entry really was rebuilt, as Home is under Details in the app.
        assertEquals(compositionsBefore + 1, homeCompositions, "Home should be recomposed from scratch on Back")
        return homeState!!.firstVisibleItemIndex
    }

    @Test fun controlPlainListKeepsPositionOnBack() {
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) { homeCompositions++ }
            LazyColumn(state = state) { items((0 until 100).toList()) { Text("row $it") } }
        }
        assertEquals(40, scrollPushAndBack(stack))
    }

    /** Home rebuilt on Back must not treat its restored tab as a tab switch. */
    @Test fun homeKeepsScrollPositionOnBack() {
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) { homeCompositions++ }
            ScrollToTabsOnHomeTabChange(homeTab.value, state)
            LazyColumn(state = state) { items((0 until 100).toList()) { Text("row $it") } }
        }
        assertEquals(40, scrollPushAndBack(stack), "Back to Home must keep Home's scroll position")
    }

    @Test fun switchingHomeTabStillReturnsToTheTabStrip() {
        show {
            val state = rememberLazyListState().also { homeState = it }
            ScrollToTabsOnHomeTabChange(homeTab.value, state)
            LazyColumn(state = state) { items((0 until 100).toList()) { Text("row $it") } }
        }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { homeState!!.scrollToItem(40) } }
        compose.runOnIdle { homeTab.value = HomeTab.Movies }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertEquals(0, homeState!!.firstVisibleItemIndex)
    }

    /**
     * MetaDetailsRepository keeps one shared uiState, so Details A rebuilt after Details B starts with no
     * items and fills a frame later (cache) or after a fetch.
     */
    @Test fun listWhoseDataReloadsAfterBackKeepsPosition() {
        val data = mutableStateOf((0 until 100).toList())
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) {
                homeCompositions++
                if (data.value.isEmpty()) {
                    kotlinx.coroutines.delay(50)
                    data.value = (0 until 100).toList()
                }
            }
            LazyColumn(state = state) { items(data.value) { Text("row $it") } }
        }
        assertEquals(40, scrollPushAndBack(stack, beforeBack = { data.value = emptyList() }),
            "A page whose content reloads after Back must return to where it was")
    }

    /** Home's Continue watching / hero / seasonal items can appear a moment after the rebuild. */
    @Test fun lateItemAboveDoesNotShiftTheRestoredRow() {
        val late = mutableStateOf(true)
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) {
                homeCompositions++
                if (!late.value) {
                    kotlinx.coroutines.delay(50)
                    late.value = true
                }
            }
            com.nuvio.app.core.ui.KeepScrollAnchorOnRebuild(state)
            LazyColumn(state = state) {
                if (late.value) item(key = "late") { Text("continue watching") }
                items((0 until 100).toList(), key = { "row $it" }) { Text("row $it") }
            }
        }
        scrollPushAndBack(stack, beforeBack = { late.value = false })
        assertEquals("row 39", homeState!!.layoutInfo.visibleItemsInfo.first().key,
            "Back must land on the row that was on top, not the one below it")
    }

    /** Playing something adds Continue watching above. */
    @Test fun aRowAddedAboveWhileCoveredKeepsTheRestoredRow() = rowAboveChanges(before = false, after = true, expected = "row 40")

    /** Finishing the last title removes Continue watching. */
    @Test fun aRowRemovedAboveWhileCoveredKeepsTheRestoredRow() = rowAboveChanges(before = true, after = false, expected = "row 39")

    private fun rowAboveChanges(before: Boolean, after: Boolean, expected: String) {
        val above = mutableStateOf(before)
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) { homeCompositions++ }
            com.nuvio.app.core.ui.KeepScrollAnchorOnRebuild(state)
            LazyColumn(state = state) {
                if (above.value) item(key = "continue watching") { Text("continue watching") }
                items((0 until 100).toList(), key = { "row $it" }) { Text("row $it") }
            }
        }
        scrollPushAndBack(stack, beforeBack = { above.value = after })
        assertEquals(expected, homeState!!.layoutInfo.visibleItemsInfo.first().key)
    }

    /**
     * NUVIO-BUG-194: Home's tabs are a sticky header. Pinned, they lead the visible items at any scroll
     * position, so the tabs were saved as the top row, matched at once on Back, and a late item above
     * then moved the page one row down.
     */
    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Test fun lateItemAboveDoesNotShiftTheRestoredRowUnderAPinnedHeader() {
        val late = mutableStateOf(true)
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) {
                homeCompositions++
                if (!late.value) {
                    kotlinx.coroutines.delay(50)
                    late.value = true
                }
            }
            com.nuvio.app.core.ui.KeepScrollAnchorOnRebuild(state)
            LazyColumn(state = state) {
                stickyHeader(key = "tabs") { Text("tabs") }
                if (late.value) item(key = "late") { Text("seasonal spotlight") }
                items((0 until 100).toList(), key = { "row $it" }) { Text("row $it") }
            }
        }
        scrollPushAndBack(stack, beforeBack = { late.value = false })
        val state = homeState!!
        assertEquals("row 38", state.layoutInfo.visibleItemsInfo.first { it.index == state.firstVisibleItemIndex }.key,
            "Back must land on the row that was on top, with the tabs pinned over it")
    }

    /**
     * NUVIO-BUG-41: Details' tab content is one tall item that fills in after the rebuild, so the
     * restored offset inside it was clamped and Back landed near, not at, the spot.
     */
    @Test fun anchorItemThatGrowsAfterRebuildKeepsItsOffset() {
        val grown = mutableStateOf(true)
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) {
                homeCompositions++
                if (!grown.value) {
                    kotlinx.coroutines.delay(200)
                    grown.value = true
                }
            }
            com.nuvio.app.core.ui.KeepScrollAnchorOnRebuild(state)
            LazyColumn(state = state) {
                items(3, key = { "head $it" }) { Text("head $it") }
                item(key = "tab") { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth().height(if (grown.value) 4000.dp else 60.dp)) { Text("tab content") } }
                items(5, key = { "tail $it" }) { Text("tail $it") }
            }
        }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { homeState!!.scrollToItem(3, 1500) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val before = homeState!!.firstVisibleItemScrollOffset
        assertEquals(1500, before)
        compose.runOnIdle { stack.add(Details) }
        compose.waitForIdle()
        compose.runOnIdle { grown.value = false; stack.removeAt(stack.lastIndex) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertEquals(3, homeState!!.firstVisibleItemIndex)
        assertEquals(1500, homeState!!.firstVisibleItemScrollOffset, "Back must land at the exact offset")
    }

    /**
     * NUVIO-BUG-40: Back from Shows to Movies lands where Movies was left, through the real navigator
     * and its history. Picking a tab from the tab bar still returns to the tab strip.
     */
    @Test fun backBetweenHomeTabsReturnsToWhereTheTabWasLeft() {
        val history = DesktopNavigationHistory(DesktopNavigationLocation())
        val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)
        com.nuvio.app.features.home.HomeTabSelection.restoredByHistory = false
        com.nuvio.app.features.home.HomeTabSelection.tab = HomeTab.ForYou
        show {
            val state = rememberLazyListState().also { homeState = it }
            ScrollToTabsOnHomeTabChange(com.nuvio.app.features.home.HomeTabSelection.tab, state)
            LazyColumn(state = state) { items((0 until 100).toList()) { Text("row $it") } }
        }
        fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
        compose.runOnIdle { navigator.selectHomeTab(HomeTab.Movies) }
        settle()
        compose.runOnIdle { kotlinx.coroutines.runBlocking { homeState!!.scrollToItem(40, 12) } }
        settle()
        compose.runOnIdle { navigator.selectHomeTab(HomeTab.Shows) }
        settle()
        assertEquals(0, homeState!!.firstVisibleItemIndex, "Picking Shows from the bar starts at the tab strip")
        compose.runOnIdle { assertEquals(true, navigator.popBackStack()) }
        settle()
        assertEquals(HomeTab.Movies, com.nuvio.app.features.home.HomeTabSelection.tab)
        assertEquals(40, homeState!!.firstVisibleItemIndex, "Back returns to where Movies was left")
        assertEquals(12, homeState!!.firstVisibleItemScrollOffset)
        // Picking another tab is not a Back: it starts at the strip again.
        compose.runOnIdle { navigator.selectHomeTab(HomeTab.MyLists) }
        settle()
        assertEquals(0, homeState!!.firstVisibleItemIndex)
    }
}

/** Pages a Back or Forward can still reach keep their scroll; a fresh open starts at the top. */
class HistorySavedStateTest {
    @get:Rule val compose = createComposeRule()
    private var detailsState: LazyListState? = null

    @Test fun backToADetailsPageLeftThroughTheTopBarKeepsItsScroll() {
        val history = DesktopNavigationHistory(DesktopNavigationLocation())
        val stack = NavBackStack<NavKey>(TabsRoute)
        val navigator = NuvioNavigator(stack, desktopHistory = history)
        val details = DetailRoute("movie", "a")
        compose.setContent {
            NavDisplay(
                backStack = stack,
                onBack = { navigator.popBackStack() },
                entryDecorators = listOf(rememberHistorySavedStateDecorator(history)),
                entryProvider = entryProvider {
                    entry<TabsRoute> { Text("tabs") }
                    entry<DetailRoute> {
                        val state = rememberLazyListState().also { detailsState = it }
                        LazyColumn(state = state) { items((0 until 100).toList()) { Text("detail row $it") } }
                    }
                },
            )
        }
        fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
        compose.runOnIdle { navigator.navigate(details) }
        settle()
        compose.runOnIdle { kotlinx.coroutines.runBlocking { detailsState!!.scrollToItem(30) } }
        settle()
        compose.runOnIdle { navigator.selectDesktopTab(com.nuvio.app.AppScreenTab.Search, resetToRoot = true) }
        settle()
        compose.runOnIdle { assertEquals(true, navigator.popBackStack()) }
        settle()
        assertEquals(30, detailsState!!.firstVisibleItemIndex, "Back reopens Details where it was")
        compose.runOnIdle { navigator.selectDesktopTab(com.nuvio.app.AppScreenTab.Home, resetToRoot = true) }
        settle()
        compose.runOnIdle { navigator.navigate(details) }
        settle()
        assertEquals(0, detailsState!!.firstVisibleItemIndex, "A fresh open starts at the top")
    }
}
