package com.nuvio.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import com.nuvio.app.features.favorites.FavoritesScreen
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Home design "Favorites · empty, no tracker, error": with no tracker connected (a fresh isolated
 * profile) the page shows the shared state card, centred, with Open Tracking. In the app the page
 * is then not in the top bar, so this card is only reached by opening the page directly. No filter
 * row: there is nothing to filter, sort or count.
 * The PNG goes to build/reports/favorites-states for review.
 */
@OptIn(ExperimentalTestApi::class)
class FavoritesStatesUiTest {
    @Test
    fun noTrackerShowsTheConnectCardCentred() = runDesktopComposeUiTest(width = 1360, height = 850) {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        var opened = false
        setContent {
            AppEnvironment {
                FavoritesScreen(
                    topChromePadding = null,
                    onPosterClick = {},
                    onPersonClick = { _, _, _ -> },
                    onConnectTracking = { opened = true },
                    onBrowseHome = {},
                )
            }
        }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Connect a tracker").fetchSemanticsNodes().isNotEmpty() }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        val output = File("build/reports/favorites-states").apply { mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(output, "favorites-no-tracker.png"))

        val card = onNodeWithTag("page_state_card", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val root = onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(abs(card.center.x - root.center.x) < 60f, "card centre ${card.center.x} vs window ${root.center.x}")
        onAllNodesWithText("Sort").assertCountEquals(0)
        onAllNodesWithText("0 favorites").assertCountEquals(0)
        onNodeWithText("Open Tracking").performClick()
        assertTrue(opened, "Open Tracking goes to Settings → Tracking")
    }
}
