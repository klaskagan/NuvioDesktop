package com.nuvio.app.features.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.LocalBackdropContentStartInset
import com.nuvio.app.features.details.components.BoardTabHeader
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watched.WatchedRepository
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * NUVIO-BUG-70: a window under 1000 dp showed the old Details page (centred logo, "Playback
 * unavailable" and "…", round cast) without Library, Watched or Trailer. It keeps the board now.
 * NUVIO_BOARD_SNAPSHOTS=<dir> also saves each size as a picture.
 */
@OptIn(ExperimentalTestApi::class)
class DetailBoardNarrowWindowUiTest {
    private val series = MetaDetails(
        "narrow-series", "series", "Severance",
        description = "Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives. When a mysterious colleague appears outside of work, it begins a journey to discover the truth about their jobs.",
        releaseInfo = "2022-02-18", status = "Returning Series", genres = listOf("Drama", "Mystery", "Sci-Fi"), ageRating = "TV-MA",
        cast = listOf(MetaPerson("Dan Erickson", "Creator"), MetaPerson("Adam Scott", "Mark S.", episodeCount = 19)) +
            (1..12).map { MetaPerson("Cast member $it", "A role with a name $it") },
        trailers = listOf(MetaTrailer("narrow-1", "narrow-1", "Official Trailer", "YouTube", type = "Trailer")),
        videos = (1..2).flatMap { s -> (1..9).map { e -> MetaVideo("narrow-series:$s:$e", "Episode $e of season $s", "202${1 + s}-0$s-0$e", season = s, episode = e) } },
    )

    private val film = MetaDetails(
        "narrow-film", "movie", "Dune: Part Two", runtime = "166 min", collectionName = "Dune",
        collectionItems = listOf(MetaPreview("dune-1", "movie", "Dune", releaseInfo = "2021"), MetaPreview("narrow-film", "movie", "Dune: Part Two", releaseInfo = "2024")),
    )

    @Test fun aShortNarrowWindowKeepsTheBoardAndItsSideColumn() = details(960, 600) {
        assertActionsReachable(960.dp)
        onNodeWithTag("detail_board_side").assertExists()
        onNodeWithTag("detail_board_stacked_side").assertDoesNotExist()
    }

    @Test fun besideTheSidebarTheSideTilesSitUnderTheFeaturedTile() = details(960, 600, sidebar = 192.dp) {
        assertActionsReachable(960.dp)
        assertStacked()
        openEveryTab("sidebar")
    }

    @Test fun theNarrowestBoardStillFits() = details(640, 700) {
        assertActionsReachable(640.dp)
        assertStacked()
        openEveryTab("640")
    }

    @Test fun narrowerThanTheBoardKeepsTheOlderLayout() = details(600, 700) {
        onNodeWithTag("detail_board").assertDoesNotExist()
    }

    @Test fun aFilmsTilesSitUnderTheFeaturedTileToo() = details(700, 900, meta = film) {
        val featured = bounds("detail_board_featured")
        val collection = bounds("detail_board_collection")
        val tonight = bounds("detail_board_tonight")
        assertTrue(collection.top >= featured.bottom)
        assertEquals(collection.top, tonight.top)
        assertEquals(featured.right.value, tonight.right.value, 1f)
    }

    /** Reviews' and More like this' controls: one row where they fit, two where they don't, never cut. */
    @Test fun aTabsControlsWrapWhenTheyDoNotFit() = runDesktopComposeUiTest(width = 1000, height = 300) {
        val width = mutableStateOf(900.dp)
        setContent {
            Box(Modifier.width(width.value)) {
                BoardTabHeader(start = { Box(Modifier.size(400.dp, 40.dp).testTag("start")) }) { Box(Modifier.size(250.dp, 40.dp).testTag("end")) }
            }
        }
        assertEquals(bounds("start").top, bounds("end").top)
        assertEquals(900f, bounds("end").right.value, 1f)
        width.value = 600.dp
        waitForIdle()
        assertTrue(bounds("end").top >= bounds("start").bottom)
    }

    private fun ComposeUiTest.assertStacked() {
        onNodeWithTag("detail_board_side").assertDoesNotExist()
        val featured = bounds("detail_board_featured")
        val progress = bounds("detail_board_progress")
        val upNext = bounds("detail_board_up_next")
        assertTrue(upNext.top >= featured.bottom, "Up next (${upNext.top}) belongs under the featured tile (${featured.bottom})")
        assertEquals(upNext.top, progress.top)
        assertEquals(featured.right.value, progress.right.value, 1f)
        assertEquals(upNext.width.value, progress.width.value, 1f)
    }

    /** Library, Watched and Trailer were behind "…" or gone; each must be whole and inside the featured tile. */
    private fun ComposeUiTest.assertActionsReachable(window: Dp) {
        val featured = bounds("detail_board_featured")
        assertTrue(featured.right <= window)
        listOf("detail_board_play", "detail_board_library", "detail_board_watched", "detail_board_trailer").forEach { tag ->
            val whole = onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertEquals(whole, onNodeWithTag(tag).assertIsDisplayed().getBoundsInRoot(), "$tag is cut off")
            assertTrue(whole.left >= featured.left && whole.right <= featured.right, "$tag $whole is outside $featured")
        }
    }

    /** The tabs row scrolls the picked tab into view between Back and Play. */
    private fun ComposeUiTest.openEveryTab(name: String) {
        // Scrolled past the board, the row is pinned: Back and Play leave the tabs the least room.
        onAllNodes(hasScrollToIndexAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_400f) }
        mainClock.advanceTimeBy(1_200)
        waitForIdle()
        onNodeWithTag("detail_board_pinned_play").assertIsDisplayed()
        val tabs = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and hasAnyAncestor(hasTestTag("detail_board_tabs"))
        val count = onAllNodes(tabs).fetchSemanticsNodes().size
        assertTrue(count > 2, "only $count tabs")
        repeat(count) { index ->
            onAllNodes(tabs)[index].performScrollTo().performClick()
            mainClock.advanceTimeBy(1_200)
            waitForIdle()
            val tab = onAllNodes(tabs)[index]
            tab.assertIsSelected()
            assertEquals(tab.getUnclippedBoundsInRoot(), tab.getBoundsInRoot(), "The selected tab is cut off")
            save("$name-tab$index")
        }
    }

    private fun ComposeUiTest.bounds(tag: String): DpRect = onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun ComposeUiTest.save(name: String) {
        val dir = System.getenv("NUVIO_BOARD_SNAPSHOTS") ?: return
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "narrow-$name.png"))
    }

    private fun details(width: Int, height: Int, sidebar: Dp = 0.dp, meta: MetaDetails = series, check: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = width, height = height) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        MetaDetailsRepository.clear()
        val field = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["${meta.type}:${meta.id}"] = constructor.newInstance(meta, null, null)
        try {
            setContent {
                AppEnvironment {
                    CompositionLocalProvider(LocalBackdropContentStartInset provides sidebar) {
                        MetaDetailsScreen(
                            meta.type, meta.id, onBack = {},
                            onPlay = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                            onPlayManually = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                            onDownload = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 10_000) { WatchedRepository.uiState.value.isLoaded }
            mainClock.advanceTimeBy(2_000)
            waitForIdle()
            save("${meta.type}-$width-${sidebar.value.toInt()}")
            check()
        } finally {
            MetaDetailsRepository.clear()
        }
    }
}
