package com.nuvio.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopHistoryContactTest {
    @get:Rule val compose = createComposeRule()
    private val phases = MutableSharedFlow<HistoryGesturePhase>(extraBufferCapacity = 16)
    private val actions = mutableListOf<HistorySwipe>()
    private val modalVisible = mutableStateOf(false)
    private val profile = mutableStateOf(0)

    @Test fun holdAndReturnWithoutLiftingCancelsEvenAfterTenSeconds() {
        showHost()
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(-4f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(10_000)
        compose.onNodeWithTag("history_back_overlay").assertExists()
        compose.runOnIdle { assertEquals(emptyList(), actions) }
        compose.onRoot().performMouseInput { advanceEventTime(10_000); scroll(4f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("history_back_overlay").assertDoesNotExist()
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
    }

    @Test fun holdThenLiftAtTheSamePositionNavigatesWithoutAnotherWheelEvent() {
        showHost()
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(-4f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(10_000)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Back), actions) }
        phase(HistoryGesturePhase.Momentum)
        compose.onRoot().performMouseInput { advanceEventTime(10_000); scroll(-20f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Back), actions) }
    }

    @Test fun forwardAlsoWaitsForReleaseAndSystemCancellationDoesNotNavigate() {
        showHost()
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(4f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
        phase(HistoryGesturePhase.Cancelled)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { advanceEventTime(30); scroll(4f, ScrollWheel.Horizontal) }
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Forward), actions) }
    }

    @Test fun modalOpeningAndClosingCancelsHeldGestureBeforeLateRelease() {
        showHost()
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(-4f, ScrollWheel.Horizontal) }
        compose.runOnIdle { modalVisible.value = true }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { modalVisible.value = false }
        compose.mainClock.advanceTimeBy(32)
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { advanceEventTime(600); scroll(-4f, ScrollWheel.Horizontal) }
        phase(HistoryGesturePhase.Ended)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Back), actions) }
    }

    @Test fun profileChangeCancelsHeldGestureBeforeRelease() {
        showHost()
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(-4f, ScrollWheel.Horizontal) }
        compose.runOnIdle { profile.value++ }
        compose.mainClock.advanceTimeBy(32)
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(emptyList(), actions) }
    }

    @Test fun recognisedSwipeKeepsThePageFromScrollingAndVerticalScrollShowsNoArrow() {
        val list = androidx.compose.foundation.lazy.LazyListState()
        showHost {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), state = list) {
                items(100) { androidx.compose.material3.Text("row $it") }
            }
        }
        // An ordinary scroll with a little sideways wobble: no arrow, the page scrolls.
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { enter(center); scroll(1f, ScrollWheel.Vertical) }
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(-0.6f, ScrollWheel.Horizontal) }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithTag("history_back_overlay").assertDoesNotExist()
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        val scrolled = compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        assertTrue(scrolled != (0 to 0), "a vertical scroll still scrolls the page")
        // A sideways swipe, once recognised, keeps the rest of the contact off the page.
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { advanceEventTime(600); scroll(-4f, ScrollWheel.Horizontal) }
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(1f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(scrolled, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) }
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Back), actions) }
        // The swipe's momentum after release doesn't scroll the page either.
        phase(HistoryGesturePhase.Momentum)
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(2f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(scrolled, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) }
        // The next contact scrolls normally again.
        phase(HistoryGesturePhase.Began)
        compose.onRoot().performMouseInput { advanceEventTime(600); scroll(2f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertTrue(scrolled != (list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)) }
    }

    @Test fun sidewaysContactNeverScrollsThePageEvenBeforeTheArrow() {
        val list = androidx.compose.foundation.lazy.LazyListState()
        showHost {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), state = list) {
                items(100) { androidx.compose.material3.Text("row $it") }
            }
        }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { list.scrollToItem(20) } }
        val start = compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        phase(HistoryGesturePhase.Began)
        // Starts sideways, below the arrow threshold, then wobbles down a little.
        compose.onRoot().performMouseInput { enter(center); scroll(-0.3f, ScrollWheel.Horizontal) }
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(0.2f, ScrollWheel.Vertical) }
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(-3f, ScrollWheel.Horizontal) }
        compose.onRoot().performMouseInput { advanceEventTime(16); scroll(0.3f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(start, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) }
        phase(HistoryGesturePhase.Ended)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(listOf(HistorySwipe.Back), actions) }
    }

    private fun phase(phase: HistoryGesturePhase) {
        compose.runOnIdle { assertTrue(phases.tryEmit(phase)) }
        compose.mainClock.advanceTimeBy(32)
    }

    private fun showHost(content: @androidx.compose.runtime.Composable () -> Unit = { Box(Modifier.fillMaxSize()) }) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalHistoryGesturePhaseEvents provides phases) {
                DesktopHistoryNavigationHost(
                    enabled = true,
                    gestureResetKey = profile.value,
                    canGoBack = true,
                    canGoForward = true,
                    onBack = { actions += HistorySwipe.Back },
                    onForward = { actions += HistorySwipe.Forward },
                ) {
                    content()
                    if (modalVisible.value) BlockDesktopHistoryGestures()
                }
            }
        }
        compose.waitForIdle()
    }
}
