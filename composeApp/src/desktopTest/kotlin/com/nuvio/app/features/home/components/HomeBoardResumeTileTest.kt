package com.nuvio.app.features.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The board's side column: Resume and Up next clicks, and which tile fills the column. */
class HomeBoardResumeTileTest {
    @get:Rule
    val compose = createComposeRule()

    private val item = ContinueWatchingItem(
        parentMetaId = "tt-in-the-grey",
        parentMetaType = "movie",
        videoId = "tt-in-the-grey",
        title = "In The Grey",
        subtitle = "",
        imageUrl = null,
        resumePositionMs = 60_000L,
        durationMs = 120_000L,
        progressFraction = 0.5f,
    )

    private val nextUp = item.copy(
        parentMetaId = "tt-severance",
        parentMetaType = "series",
        videoId = "tt-severance:2:2",
        title = "Severance",
        seasonNumber = 2,
        episodeNumber = 2,
        isNextUp = true,
        resumePositionMs = 0L,
        progressFraction = 0f,
    )

    private val resumed = mutableListOf<String>()
    private val options = mutableListOf<String>()
    private val details = mutableListOf<String>()

    private fun setContent() {
        compose.setContent {
            HomeBoard(
                height = 420.dp,
                expanded = false,
                side = HomeBoardSide(resume = item, upNext = emptyList()),
                onResumeClick = { resumed += it.parentMetaId },
                onResumeLongPress = { options += it.parentMetaId },
                onResumeDetails = { details += it.parentMetaId },
            ) { Box(androidx.compose.ui.Modifier) }
        }
    }

    @Test
    fun infoButtonOpensDetailsWithoutResuming() {
        setContent()
        compose.onNodeWithTag("home_board_resume_details").performMouseInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("tt-in-the-grey"), details)
            assertEquals(emptyList(), resumed)
            assertEquals(emptyList(), options)
        }
    }

    @Test
    fun rightClickOnUpNextRowOpensOptions() {
        compose.setContent {
            HomeBoard(
                height = 420.dp,
                expanded = false,
                side = HomeBoardSide(resume = item.copy(parentMetaId = "first", videoId = "first"), upNext = listOf(nextUp)),
                onResumeClick = { resumed += it.parentMetaId },
                onResumeLongPress = { options += it.parentMetaId },
            ) { Box(androidx.compose.ui.Modifier) }
        }
        compose.onNodeWithTag("home_board_up_next_row").performMouseInput { click(center, button = MouseButton.Secondary) }
        compose.runOnIdle {
            assertEquals(listOf("tt-severance"), options)
            assertEquals(emptyList(), resumed)
            assertNotNull(PosterZoomAnchorHolder.consume())
        }
    }

    /** Home design "For you · column states": with nothing partly watched Up next fills the column. */
    @Test
    fun upNextFillsTheColumnWithoutAResumeTitle() {
        compose.setContent {
            HomeBoard(
                height = 420.dp,
                expanded = false,
                side = HomeBoardSide(resume = null, upNext = listOf(nextUp)),
                onResumeClick = { resumed += it.parentMetaId },
                onResumeLongPress = null,
            ) { Box(androidx.compose.ui.Modifier) }
        }
        compose.onAllNodesWithTag("home_board_resume").assertCountEquals(0)
        val board = compose.onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot
        val upNext = compose.onNodeWithTag("home_board_up_next").fetchSemanticsNode().boundsInRoot
        assertTrue(upNext.height > board.height * 0.9f, "Up next should fill the column: ${upNext.height} of ${board.height}")
        compose.onNodeWithTag("home_board_up_next_tag", useUnmergedTree = true).assertTextEquals("NEXT EPISODE")
    }

    /** With nothing up next the Resume tile fills the column (Movies · first screen). */
    @Test
    fun resumeFillsTheColumnWithoutUpNext() {
        setContent()
        compose.onAllNodesWithTag("home_board_up_next").assertCountEquals(0)
        val board = compose.onNodeWithTag("home_board").fetchSemanticsNode().boundsInRoot
        val resume = compose.onNodeWithTag("home_board_resume").fetchSemanticsNode().boundsInRoot
        assertTrue(resume.height > board.height * 0.9f, "Resume should fill the column: ${resume.height} of ${board.height}")
    }

    /**
     * Wheeling past the end of Up next must not scroll Home under it (ui-consistency "A list
     * scrolling inside a tile"). It recurred: the board's list was built without containedScroll().
     */
    @Test
    fun upNextKeepsItsScrollFromThePage() {
        val many = List(9) { nextUp.copy(parentMetaId = "show$it", videoId = "show$it", title = "Show $it") }
        val page = androidx.compose.foundation.ScrollState(0)
        compose.setContent {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.height(500.dp).verticalScroll(page),
            ) {
                HomeBoard(
                    height = 420.dp,
                    expanded = false,
                    side = HomeBoardSide(resume = item, upNext = many),
                    onResumeClick = null,
                    onResumeLongPress = null,
                ) { Box(androidx.compose.ui.Modifier.fillMaxSize().testTag("featured")) }
                Box(androidx.compose.ui.Modifier.height(1200.dp))
            }
        }
        compose.onNodeWithTag("home_board_up_next_list").performMouseInput { enter(center); scroll(200f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(0, page.value, "scrolling Up next moved the page") }
        // The same wheel over the featured tile does scroll the page (so the check above can fail).
        compose.onNodeWithTag("featured").performMouseInput { moveTo(center); scroll(200f, ScrollWheel.Vertical) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(page.value > 0, "the page itself should still scroll") }
    }

    /** Home design "Movies · first screen": saved films carry the list's name; click plays, right-click opens the library menu. */
    @Test
    fun moviesUpNextShowsSavedFilmsWithTheirListName() {
        val revenant = HomeSavedFilm(
            com.nuvio.app.features.library.LibraryItem(id = "tt1663202", type = "movie", name = "The Revenant", releaseInfo = "2015", genres = listOf("Drama"), savedAtEpochMs = 0L),
            listTitle = "Watchlist",
        )
        val played = mutableListOf<String>()
        val menus = mutableListOf<String>()
        compose.setContent {
            HomeBoard(
                height = 420.dp,
                expanded = false,
                side = HomeBoardSide(resume = item, upNext = emptyList(), savedFilms = listOf(revenant)),
                onResumeClick = null,
                onResumeLongPress = null,
                onSavedFilmClick = { played += it.item.id },
                onSavedFilmLongPress = { menus += it.item.id },
            ) { Box(androidx.compose.ui.Modifier) }
        }
        compose.onNodeWithTag("home_board_up_next_tag", useUnmergedTree = true).assertTextEquals("WATCHLIST")
        compose.onNodeWithText("2015 · Drama", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("home_board_up_next_film").performMouseInput { click(center) }
        compose.onNodeWithTag("home_board_up_next_film").performMouseInput { click(center, button = MouseButton.Secondary) }
        compose.runOnIdle {
            assertEquals(listOf("tt1663202"), played)
            assertEquals(listOf("tt1663202"), menus)
            assertNotNull(PosterZoomAnchorHolder.consume())
        }
    }

    /** Up next is never capped: every row is reachable by scrolling the list inside the tile. */
    @Test
    fun upNextListsEveryTitleAndScrolls() {
        val many = List(9) { nextUp.copy(parentMetaId = "show$it", videoId = "show$it", title = "Show $it") }
        compose.setContent {
            HomeBoard(
                height = 420.dp,
                expanded = false,
                side = HomeBoardSide(resume = item, upNext = many),
                onResumeClick = { resumed += it.parentMetaId },
                onResumeLongPress = null,
            ) { Box(androidx.compose.ui.Modifier) }
        }
        compose.onNodeWithTag("home_board_up_next_list").performScrollToIndex(8)
        compose.onNodeWithText("Show 8").assertExists()
    }

    @Test
    fun rightClickOnTileOpensOptionsWithoutResuming() {
        setContent()
        compose.onNodeWithTag("home_board_resume").performMouseInput { click(button = MouseButton.Secondary) }
        compose.runOnIdle {
            assertEquals(listOf("tt-in-the-grey"), options)
            assertEquals(emptyList(), resumed)
            // The anchor is what opens the shared zoomed options menu instead of the bottom sheet.
            assertNotNull(PosterZoomAnchorHolder.consume())
        }
    }

    @Test
    fun leftClickOnTileStillResumes() {
        setContent()
        compose.onNodeWithTag("home_board_resume").performMouseInput { click(center.copy(y = bottom - 20f)) }
        compose.runOnIdle {
            assertEquals(listOf("tt-in-the-grey"), resumed)
            assertEquals(emptyList(), details)
        }
    }
}
