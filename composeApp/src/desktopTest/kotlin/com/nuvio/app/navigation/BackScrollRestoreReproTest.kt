package com.nuvio.app.navigation

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/**
 * Repro for "Back sometimes returns to the top of the page". Mirrors the app's NavDisplay setup
 * (single-pane scenes + saveable-state entry decorator), so a covered entry leaves composition and is
 * rebuilt from saved state on Back.
 */
class BackScrollRestoreReproTest {
    @get:Rule val compose = createComposeRule()

    @Serializable private data object Home : NavKey
    @Serializable private data object Details : NavKey

    private var homeState: LazyListState? = null
    private var homeCompositions = 0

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

    /** HomeScreen.kt: `LaunchedEffect(homeTab) { if (index > 0) animateScrollToItem(0) }`. */
    @Test fun homeTabEffectScrollsHomeToTopOnBack() {
        val homeTab = "ForYou"
        val stack = show {
            val state = rememberLazyListState().also { homeState = it }
            LaunchedEffect(Unit) { homeCompositions++ }
            LaunchedEffect(homeTab) { if (state.firstVisibleItemIndex > 0) state.animateScrollToItem(0) }
            LazyColumn(state = state) { items((0 until 100).toList()) { Text("row $it") } }
        }
        assertEquals(40, scrollPushAndBack(stack), "Back to Home must keep Home's scroll position")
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
}

class HistorySwipeDriftReproTest {
    /** A two-finger swipe that starts with a little vertical drift before turning horizontal. */
    @Test fun horizontalSwipeWithSmallInitialVerticalDriftStillGoesBack() {
        val session = HistorySwipeSession()
        session.onPhase(HistoryGesturePhase.Began)
        session.onScroll(Offset(-0.2f, 0.6f), 0, false)
        session.onScroll(Offset(-0.3f, 0.5f), 16, false)
        repeat(8) { session.onScroll(Offset(-1f, 0.1f), 32L + it * 16, false) }
        assertEquals(HistorySwipe.Back, session.onPhase(HistoryGesturePhase.Ended))
    }
}
