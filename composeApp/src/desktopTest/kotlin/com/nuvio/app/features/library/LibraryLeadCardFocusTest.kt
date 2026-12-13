package com.nuvio.app.features.library

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.MainAppContent
import com.nuvio.app.controller.ControllerDirection
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-BUG-129: with arrow-key navigation, the wide first card of a Library shelf could never be
 * selected when the board's "Recently saved" card showed the same title. Both cards registered the
 * focus id `poster_<image URL hash>`, so the engine kept one node for two cards. Left from the
 * shelf's second card did nothing, Up from the shelf below skipped the lead, and Up never reached
 * the board. Real app, local library in the isolated profile, arrows through
 * [ControllerManager.dispatchKeyboardNavigation]. A failure saves a PNG in build/reports/library-lead-focus.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryLeadCardFocusTest {
    private val reports = File("build/reports/library-lead-focus").apply { mkdirs() }

    @Test
    fun shelfLeadCardIsReachableWithTheArrowsWhenTheBoardShowsTheSameTitle() = runDesktopComposeUiTest(width = 1440, height = 960) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        // The newest save (Film 6) leads the board and its own shelf: the same title, the same art.
        (1..6).forEach { n ->
            LibraryRepository.save(LibraryItem(id = "tt920000$n", type = "series", name = "Show $n", poster = "https://nuvio.invalid/show-$n.jpg", savedAtEpochMs = n * 1_000L))
            LibraryRepository.save(LibraryItem(id = "tt930000$n", type = "movie", name = "Film $n", poster = "https://nuvio.invalid/film-$n.jpg", savedAtEpochMs = 100_000L + n * 1_000L))
        }
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Home, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithTag("desktop_merged_top_bar").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Library").performClick()
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithTag("library-board").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 30_000) { shelfBounds().size >= 2 }
        waitForIdle()

        val board = onAllNodesWithTag("library-board").fetchSemanticsNodes().single().boundsInRoot
        val firstShelf = shelfBounds().first()

        // The board's Recently saved card and the shelf's lead show the same title and art, yet
        // they are two cards: each needs its own engine node (they used to share one id).
        val boardLead = onAllNodesWithTag("library-board-lead").fetchSemanticsNodes().single().boundsInRoot
        val shelfLead = leadBounds().single { it.center.y in firstShelf.top..firstShelf.bottom }
        val boardIds = nodeIdsAt(boardLead)
        val shelfIds = nodeIdsAt(shelfLead)
        assertTrue(boardIds.isNotEmpty() && shelfIds.isNotEmpty() && boardIds.intersect(shelfIds.toSet()).isEmpty(),
            "board lead $boardLead has nodes $boardIds, shelf lead $shelfLead has $shelfIds: they must be separate nodes")

        // Down until a card of the first shelf is selected.
        press(ControllerDirection.Down, until = { focused -> focused.center.y in firstShelf.top..firstShelf.bottom }, label = "down to the first shelf")
        // Right to its second card, then Left back onto the wide lead card.
        press(ControllerDirection.Right, until = { focused -> !isLead(focused, firstShelf) }, label = "right to the second card")
        press(ControllerDirection.Left, times = 1, label = "left from the second card")
        val lead = assertFocusedLead(firstShelf, "Left from the shelf's second card")

        // Up from the lead reaches the board above (the Recently saved card or its buttons).
        press(ControllerDirection.Up, times = 1, label = "up from the lead")
        val onBoard = focusedBounds()
        assertTrue(onBoard != null && onBoard.center.y < lead.top && onBoard.center.y in board.top..board.bottom,
            "Up from the shelf's lead card must reach the board at $board, focused ${ControllerFocusEngine.focusedNodeId.value} at $onBoard")

        // Down to the second shelf, onto its own lead card: Left as far as it goes, then it must be
        // the wide card and fully on screen.
        press(ControllerDirection.Down, until = { focused ->
            shelfBounds().getOrNull(1)?.let { shelf -> focused.center.y in shelf.top..shelf.bottom } == true
        }, label = "down to the second shelf")
        press(ControllerDirection.Left, times = 4, label = "left to the second shelf's lead")
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        val secondLead = focusedBounds()
        val currentSecondShelf = shelfBounds().getOrNull(1)
        assertNotNull(currentSecondShelf, "second shelf disappeared")
        if (secondLead == null || !isLead(secondLead, currentSecondShelf)) {
            snapshot("second-lead")
            fail("Left along the second shelf must end on its wide lead card, focused ${ControllerFocusEngine.focusedNodeId.value} at $secondLead")
        }
        if (secondLead.top < 0f || secondLead.bottom > 960f) {
            snapshot("second-lead-scroll")
            fail("the selected lead card must be scrolled fully into the window, it is at $secondLead")
        }
    }

    private fun ComposeUiTest.press(
        direction: ControllerDirection,
        times: Int = 8,
        until: ((Rect) -> Boolean)? = null,
        label: String,
    ) {
        repeat(times) {
            runOnIdle { ControllerManager.dispatchKeyboardNavigation(direction) }
            mainClock.advanceTimeBy(600)
            waitForIdle()
            val focused = focusedBounds()
            if (until != null && focused != null && until(focused)) return
        }
        if (until != null) {
            snapshot(label.replace(' ', '-'))
            fail("[$label] never reached its target, focused ${ControllerFocusEngine.focusedNodeId.value} at ${focusedBounds()}")
        }
    }

    private fun ComposeUiTest.assertFocusedLead(shelf: Rect, label: String): Rect {
        val focused = focusedBounds()
        if (focused == null || !isLead(focused, shelf)) {
            snapshot("not-lead")
            fail("$label must select the shelf's wide lead card, focused ${ControllerFocusEngine.focusedNodeId.value} at $focused (lead cards: ${leadBounds()})")
        }
        return focused
    }

    /**
     * The focused card is the shelf's wide 16:9 lead card. The semantics bounds include the
     * selection's 1.07 lift, the engine's do not, so the centres are compared.
     */
    private fun ComposeUiTest.isLead(focused: Rect, shelf: Rect): Boolean =
        leadBounds().any { lead ->
            lead.center.y in shelf.top..shelf.bottom && abs(lead.center.x - focused.center.x) < 6f &&
                abs(lead.center.y - focused.center.y) < 6f && focused.width > focused.height * 1.5f
        }

    /** Ids of the engine nodes whose card sits at [bounds] (unscaled). */
    private fun nodeIdsAt(bounds: Rect): List<String> = engineNodes().filter { (_, node) ->
        val b = node.javaClass.getMethod("getUnclippedBoundsInRoot").invoke(node) as Rect
        abs(b.center.x - bounds.center.x) < 6f && abs(b.center.y - bounds.center.y) < 6f && b.width > b.height * 1.5f
    }.keys.toList()

    private fun ComposeUiTest.leadBounds(): List<Rect> =
        onAllNodesWithTag("home_row_lead", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun ComposeUiTest.shelfBounds(): List<Rect> =
        onAllNodes(SemanticsMatcher("Library shelf") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("library-shelf-") == true &&
                node.config.getOrNull(SemanticsProperties.TestTag) != "library-shelf-placeholder"
        }).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }

    private fun ComposeUiTest.snapshot(name: String) {
        runCatching { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "$name.png")) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun engineNodes(): Map<String, Any> {
        val field = ControllerFocusEngine::class.java.getDeclaredField("nodes").apply { isAccessible = true }
        return (field.get(ControllerFocusEngine) as Map<String, Any>).toMap()
    }

    private fun focusedBounds(): Rect? {
        val id = ControllerFocusEngine.focusedNodeId.value ?: return null
        val node = engineNodes()[id] ?: return null
        return node.javaClass.getMethod("getUnclippedBoundsInRoot").invoke(node) as Rect
    }
}
