package com.nuvio.app.features.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.homeBoardHeroHeight
import com.nuvio.app.features.home.homeRowAnimation
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Desktop Home's board and the rows under it (user, 2026-12-08):
 * - expanding the featured tile moves Continue Watching with the board on every frame; the row's
 *   placement animation used to chase each frame, so it trailed the board and drew over the hero;
 * - a tab switch changes the board's side column and the Continue Watching cards at once, with no
 *   fade, fold or slide (the old tab's cards and column used to show through the new ones).
 *
 * Home's LazyColumn needs addon catalogs to draw a hero, so these drive Home's own pieces: its row
 * modifier ([homeRowAnimation]), [animateHeroHeight] for the board and the real [HomeBoard] and
 * [HomeContinueWatchingSection].
 */
@OptIn(ExperimentalTestApi::class)
class HomeHeroResizeUiTest {
    private fun cw(id: String, title: String, type: String = "series") = ContinueWatchingItem(
        parentMetaId = id,
        parentMetaType = type,
        videoId = id,
        title = title,
        subtitle = "",
        imageUrl = null,
        resumePositionMs = 60_000L,
        durationMs = 120_000L,
        progressFraction = 0.5f,
    )

    private val resume = cw("tt-resume", "Resume Title", "movie")
    private val nextUp = cw("tt-next", "Next Show").copy(isNextUp = true, resumePositionMs = 0L, progressFraction = 0f, seasonNumber = 2, episodeNumber = 1)
    private val rowItems = listOf(cw("a", "South Park"), cw("b", "The Last of Us"), cw("c", "Dune", "movie"))

    /** HomeScreen's board item bottom padding: the gap between the board and the first row. */
    private val boardBottomGap = 18.dp

    @Test
    fun continueWatchingMovesWithTheBoardOnEveryFrameOfExpandAndCollapse() = runDesktopComposeUiTest(width = 1360, height = 850) {
        var expanded by mutableStateOf(false)
        var density: Density? = null
        mainClock.autoAdvance = false
        setContent {
            AppEnvironment {
                density = LocalDensity.current
                val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                val heroResize = rememberHeroResizeState()
                val boardHeight by animateHeroHeight(homeBoardHeroHeight(windowHeight, expanded), heroResize, "test_board_height")
                // The worst case: a row move in progress keeps the rows' placement animation on.
                val rowAnimation = homeRowAnimation(desktop = true, reorderMoving = true, heroResize = heroResize)
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "home_hero") {
                        HomeBoard(
                            height = boardHeight,
                            expanded = expanded,
                            side = HomeBoardSide(resume = resume, upNext = listOf(nextUp)),
                            onResumeClick = null,
                            onResumeLongPress = null,
                            modifier = Modifier.padding(horizontal = 32.dp).padding(top = 4.dp, bottom = boardBottomGap),
                        ) { Box(Modifier.fillMaxSize()) }
                    }
                    item(key = "home_continue_watching") {
                        HomeContinueWatchingSection(
                            items = rowItems,
                            style = ContinueWatchingSectionStyle.Wide,
                            dataSourceKey = WatchProgressSource.NUVIO_SYNC,
                            modifier = rowAnimation().testTag("home_cw_row"),
                        )
                    }
                    item(key = "below") { Box(Modifier.padding(top = 2000.dp)) }
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
        val gap = with(checkNotNull(density)) { boardBottomGap.toPx() }
        fun checkFrames(phase: String) {
            // 360 ms resize, checked every 40 ms and past its end.
            repeat(12) { step ->
                mainClock.advanceTimeBy(40)
                val board = onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot
                val row = onNodeWithTag("home_cw_row").fetchSemanticsNode().boundsInRoot
                assertTrue(
                    abs(row.top - (board.bottom + gap)) <= 1f,
                    "$phase, ${(step + 1) * 40} ms: Continue Watching should sit $gap px under the board; board=$board row=$row",
                )
            }
        }
        val collapsed = onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot.height
        runOnIdle { expanded = true }
        checkFrames("expand")
        val grown = onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot.height
        assertTrue(grown > collapsed + 100f, "The board should have grown: $collapsed -> $grown")
        runOnIdle { expanded = false }
        checkFrames("collapse")
    }

    @Test
    fun aTabSwitchChangesTheContinueWatchingCardsInPlace() = runDesktopComposeUiTest(width = 1360, height = 850) {
        var items by mutableStateOf(rowItems)
        mainClock.autoAdvance = false
        setContent {
            AppEnvironment {
                HomeContinueWatchingSection(
                    items = items,
                    style = ContinueWatchingSectionStyle.Wide,
                    dataSourceKey = WatchProgressSource.NUVIO_SYNC,
                )
            }
        }
        mainClock.advanceTimeBy(1_000)
        fun cards() = onAllNodesWithTag("cw_card", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.left }.sorted()
        // For you -> Movies: the series leave and the film moves to the row's start.
        runOnIdle { items = listOf(rowItems[2], cw("d", "Arrival", "movie")) }
        mainClock.advanceTimeByFrame()
        val firstFrame = cards()
        mainClock.advanceTimeBy(1_000)
        val settled = cards()
        assertEquals(2, firstFrame.size, "The old tab's cards should be gone on the first frame: $firstFrame")
        firstFrame.zip(settled).forEach { (now, end) ->
            assertTrue(abs(now - end) <= 1f, "Cards should start at their final places: first=$firstFrame settled=$settled")
        }
    }

    @Test
    fun aTabSwitchShowsTheNewBoardLayoutAtOnce() = runDesktopComposeUiTest(width = 1360, height = 850) {
        var tab by mutableStateOf(HomeTab.Shows)
        mainClock.autoAdvance = false
        setContent {
            AppEnvironment {
                HomeBoard(
                    height = 474.dp,
                    expanded = false,
                    // My lists has no side column; Shows has Resume and Up next.
                    side = if (tab == HomeTab.MyLists) HomeBoardSide.Empty else HomeBoardSide(resume = resume, upNext = listOf(nextUp)),
                    onResumeClick = null,
                    onResumeLongPress = null,
                    upNextKey = tab,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) { Box(Modifier.fillMaxSize().testTag("featured")) }
            }
        }
        mainClock.advanceTimeBy(1_000)
        val board = onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot
        val besideColumn = onNodeWithTag("featured").fetchSemanticsNode().boundsInRoot.width
        assertTrue(besideColumn < board.width - 100f, "Shows should draw the side column: featured=$besideColumn board=${board.width}")

        // Shows -> My lists: the column is gone and the featured tile full width on the first frame.
        runOnIdle { tab = HomeTab.MyLists }
        mainClock.advanceTimeByFrame()
        onAllNodesWithTag("home_board_resume").assertCountEquals(0)
        onAllNodesWithTag("home_board_up_next").assertCountEquals(0)
        val full = onNodeWithTag("featured").fetchSemanticsNode().boundsInRoot.width
        assertTrue(abs(full - board.width) <= 1f, "The featured tile should take the board at once: featured=$full board=${board.width}")

        // And back: the column is there, at its final width, on the first frame.
        runOnIdle { tab = HomeTab.Shows }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("home_board_resume").assertExists()
        val back = onNodeWithTag("featured").fetchSemanticsNode().boundsInRoot.width
        assertTrue(abs(back - besideColumn) <= 1f, "The featured tile should narrow at once: now=$back expected=$besideColumn")
    }

    @Test
    fun aTabSwitchDrawsUpNextsFootFadeFromTheFirstFrame() = runDesktopComposeUiTest(width = 1360, height = 850) {
        // Enough rows that the list runs past the tile, so its last row is faded out.
        fun upNext(prefix: String) = (1..8).map { i ->
            cw("$prefix-$i", "$prefix show $i").copy(isNextUp = true, resumePositionMs = 0L, progressFraction = 0f, seasonNumber = 1, episodeNumber = i)
        }
        var tab by mutableStateOf(HomeTab.ForYou)
        mainClock.autoAdvance = false
        setContent {
            AppEnvironment {
                HomeBoard(
                    height = 474.dp,
                    expanded = false,
                    side = HomeBoardSide(resume = resume, upNext = upNext(if (tab == HomeTab.ForYou) "For you" else "Movies")),
                    onResumeClick = null,
                    onResumeLongPress = null,
                    upNextKey = tab,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) { Box(Modifier.fillMaxSize()) }
            }
        }
        mainClock.advanceTimeBy(1_000)
        // Brightness of the list's bottom eighth, where the foot fade hides the last row.
        fun footBrightness(): Float {
            val pixels = onNodeWithTag("home_board_up_next_list").captureToImage().toPixelMap()
            var sum = 0f
            for (y in pixels.height * 7 / 8 until pixels.height) for (x in 0 until pixels.width) {
                val c = pixels[x, y]
                sum += (c.red + c.green + c.blue) * c.alpha
            }
            return sum
        }
        val settledBefore = footBrightness()
        runOnIdle { tab = HomeTab.Movies }
        mainClock.advanceTimeByFrame()
        val firstFrame = footBrightness()
        mainClock.advanceTimeBy(1_000)
        val settled = footBrightness()
        assertTrue(settledBefore > 0f && settled > 0f, "The foot should draw something: before=$settledBefore settled=$settled")
        assertTrue(
            abs(firstFrame - settled) <= settled * 0.05f,
            "Up next's last row should be faded on the first frame, not flash bright: first=$firstFrame settled=$settled",
        )
    }
}
