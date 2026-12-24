package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.network.NetworkStatusUiState
import com.nuvio.app.features.collection.FolderDetailUiState
import com.nuvio.app.features.collection.FolderTab
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaDetailsScreen
import com.nuvio.app.features.details.MetaDetailsUiState
import com.nuvio.app.features.home.components.BottomPill
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The shared pieces every desktop page uses: the load-problem card, dialogs, toasts and the focus ring. */
@OptIn(ExperimentalTestApi::class)
class SharedStatesDialogsFocusUiTest {
    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(owner: Any, name: String) =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner) as MutableStateFlow<T>

    /** The page under test with the real connection check replaced, so no test asks the internet. */
    @Composable
    private fun Page(onCheck: () -> Unit = {}, content: @Composable () -> Unit) {
        AppEnvironment { CompositionLocalProvider(LocalConnectionCheck provides onCheck) { RedesignTypography(content = content) } }
    }

    private fun network(condition: NetworkCondition) {
        flow<NetworkStatusUiState>(NetworkStatusRepository, "_uiState").value = NetworkStatusUiState(condition)
    }

    @Before fun isolated() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        network(NetworkCondition.Online)
    }

    @After fun reset() {
        NuvioToastController.dismiss()
        ControllerManager.forceDeactivateController()
        flow<String?>(ControllerFocusEngine, "_focusedNodeId").value = null
    }

    @Test fun offlineCardHasNoRetryAndLoadsOnceWhenBackOnline() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        network(NetworkCondition.NoInternet)
        var loads = 0
        setContent { Page { RedesignLoadProblem(onRetry = { loads++ }, tag = "card") } }
        mainClock.advanceTimeBy(500)
        onNodeWithTag("card-offline").assertIsDisplayed()
        onNodeWithText("You’re offline").assertIsDisplayed()
        onAllNodesWithText("Retry").assertCountEquals(0)
        assertEquals(0, loads)

        runOnIdle { network(NetworkCondition.Online) }
        mainClock.advanceTimeBy(500)
        assertEquals(1, loads, "the page loads by itself once the connection is back")
        onNodeWithTag("card").assertIsDisplayed()
        onNodeWithText("Couldn’t load this page").assertIsDisplayed()
        onNodeWithText("Retry").assertIsDisplayed()
    }

    @Test fun aPageThatReloadsItselfIsNotLoadedTwice() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        network(NetworkCondition.NoInternet)
        var loads = 0
        setContent { Page { RedesignLoadProblem(onRetry = { loads++ }, reloadsItself = true) } }
        mainClock.advanceTimeBy(500)
        runOnIdle { network(NetworkCondition.Online) }
        mainClock.advanceTimeBy(500)
        assertEquals(0, loads)
    }

    @Test fun aFailureAfterTheConnectionDroppedTurnsIntoTheOfflineCard() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        var checks = 0
        // The app still believes it is online: the card's own check finds out.
        setContent { Page(onCheck = { checks++; network(NetworkCondition.NoInternet) }) { RedesignLoadProblem(onRetry = {}, tag = "card") } }
        mainClock.advanceTimeBy(500)
        onNodeWithTag("card-offline").assertIsDisplayed()
        assertEquals(1, checks)
        mainClock.advanceTimeBy(31_000)
        assertEquals(3, checks, "asks again every 15 s while offline")
    }

    @Test fun detailsShowsTheSharedCardForAnErrorAndForNoInternet() = runDesktopComposeUiTest(width = 1200, height = 800) {
        mainClock.autoAdvance = false
        var backs = 0
        setContent { Page { MetaDetailsScreen("movie", "tt1375666", onBack = { backs++ }) } }
        mainClock.advanceTimeBy(1_000)
        runOnIdle { flow<MetaDetailsUiState>(MetaDetailsRepository, "_uiState").value = MetaDetailsUiState(errorMessage = "None of your addons could load this title.") }
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag("details-error").assertIsDisplayed()
        onNodeWithText("Couldn’t load this title").assertIsDisplayed()
        onNodeWithText("Retry").assertIsDisplayed()
        runOnIdle { network(NetworkCondition.NoInternet) }
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag("details-error-offline").assertIsDisplayed()
        onAllNodesWithText("Retry").assertCountEquals(0)
        onNodeWithTag("details-error-offline-secondary").performClick()
        assertEquals(1, backs)
    }

    @Test fun aFolderOffersRetryOnlyWhenLoadingAgainCanHelp() {
        val missingAddon = FolderTab(label = "A", error = "not installed")
        val failed = FolderTab(label = "B", manifestUrl = "https://example.invalid/manifest.json", error = "failed")
        val all = FolderTab(label = "All", isAllTab = true, error = "failed")
        assertFalse(FolderDetailUiState(tabs = listOf(all, missingAddon)).canRetry(missingAddon))
        assertFalse(FolderDetailUiState(tabs = listOf(all, missingAddon)).canRetry(all))
        assertTrue(FolderDetailUiState(tabs = listOf(all, missingAddon, failed)).canRetry(all))
        assertTrue(FolderDetailUiState(tabs = listOf(failed)).canRetry(failed))
    }

    @Test fun unreachableServersKeepRetry() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        network(NetworkCondition.ServersUnreachable)
        var loads = 0
        setContent { Page { RedesignLoadProblem(onRetry = { loads++ }) } }
        mainClock.advanceTimeBy(500)
        onNodeWithText("Cannot reach servers").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        mainClock.advanceTimeBy(100)
        assertEquals(1, loads)
    }

    @Test fun aClosingDialogKeepsItsTextAndConfirmsOnce() = runDesktopComposeUiTest(width = 900, height = 700) {
        var item by mutableStateOf<String?>("Cinemeta")
        var confirmed = 0
        setContent {
            AppEnvironment {
                NuvioStatusModal(
                    title = "Remove ${item.orEmpty()}?",
                    message = "It leaves Home.",
                    isVisible = item != null,
                    confirmText = "Remove",
                    dismissText = "Cancel",
                    onConfirm = { confirmed++; item = null },
                    onDismiss = { item = null },
                )
            }
        }
        waitForIdle()
        val cancel = onNodeWithText("Cancel").fetchSemanticsNode().boundsInRoot
        val remove = onNodeWithText("Remove").fetchSemanticsNode().boundsInRoot
        val title = onNodeWithText("Remove Cinemeta?").fetchSemanticsNode().boundsInRoot
        assertTrue(cancel.right < remove.left, "the main button is last")
        assertTrue(cancel.left > title.left + 100, "buttons sit at the right at their own width")

        mainClock.autoAdvance = false
        onNodeWithText("Remove").performClick()
        mainClock.advanceTimeBy(64)
        onNodeWithText("Remove Cinemeta?").assertExists("the exit still shows what it said")
        onNodeWithText("Remove").performClick()
        mainClock.advanceTimeBy(600)
        assertEquals(1, confirmed, "a second click during the exit does nothing")
        onAllNodesWithText("Remove Cinemeta?").assertCountEquals(0)
    }

    @Test fun toastsSitAtTheBottomAndMoveAboveThePagesOwnPill() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        var pill by mutableStateOf(false)
        setContent {
            AppEnvironment {
                Box(Modifier.fillMaxSize()) {
                    if (pill) RedesignTypography { BottomPill(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).testTag("undo")) {} }
                    NuvioToastHost(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        runOnIdle { NuvioToastController.show("Added to your watchlist", 60_000) }
        mainClock.advanceTimeBy(1_000)
        val alone = onNodeWithTag("app_toast").fetchSemanticsNode().boundsInRoot
        assertEquals(700f - 26f, alone.bottom, 1f)
        runOnIdle { pill = true }
        mainClock.advanceTimeBy(1_000)
        val lifted = onNodeWithTag("app_toast").fetchSemanticsNode().boundsInRoot
        val undo = onNodeWithTag("undo", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(lifted.bottom < undo.top, "toast ends at ${lifted.bottom}, the pill starts at ${undo.top}")
    }

    @Test fun whosWatchingKeepsItsToastAtTheTop() = runDesktopComposeUiTest(width = 900, height = 700) {
        mainClock.autoAdvance = false
        setContent { AppEnvironment { ClassicLook { Box(Modifier.fillMaxSize()) { NuvioToastHost(Modifier.align(Alignment.TopCenter)) } } } }
        runOnIdle { NuvioToastController.show("Wrong PIN", 60_000) }
        mainClock.advanceTimeBy(1_000)
        onAllNodesWithTag("app_toast").assertCountEquals(0)
        assertTrue(onNodeWithText("Wrong PIN").fetchSemanticsNode().boundsInRoot.bottom < 120f)
    }

    @Test fun ringShowsForTheKeyboardOnly() = runDesktopComposeUiTest(width = 400, height = 200) {
        setContent {
            AppEnvironment {
                RedesignTypography {
                    Box(Modifier.fillMaxSize().background(Color.Black).padding(40.dp)) {
                        RedesignPillButton("Retry", {}, modifier = Modifier.testTag("pill"))
                    }
                }
            }
        }
        fun ringShown(): Boolean {
            waitForIdle()
            val pill = onNodeWithTag("pill").fetchSemanticsNode().boundsInRoot
            // The ring runs from 3 to 5 dp outside the pill.
            return onRoot().captureToImage().toPixelMap()[pill.center.x.toInt(), (pill.top - 4f).toInt()].red > 0.5f
        }
        assertTrue(!ringShown(), "no ring before the keyboard is used")
        runOnIdle { ControllerManager.notifyNavigationInput() }
        onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Tab) }
        assertTrue(ringShown(), "Tab lands on the button and rings it")

        runOnIdle { flow<String?>(ControllerFocusEngine, "_focusedNodeId").value = "poster" }
        assertTrue(!ringShown(), "the controller selection has the only ring")
        runOnIdle { flow<String?>(ControllerFocusEngine, "_focusedNodeId").value = null }
        assertTrue(ringShown())

        onNodeWithTag("pill").performClick()
        assertTrue(!ringShown(), "a mouse click leaves no ring behind")
    }
}
