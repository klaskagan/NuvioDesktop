package com.nuvio.app.features.details

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.watched.WatchedRepository
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Expanding or collapsing the board's trailer moves the open tab's content with the tabs on every
 * frame. The sections' own placement animation used to chase the resize, so the Production logos and
 * the cast were drawn over the trailer and the tabs, then came back late (user, 2026-12-24).
 */
@OptIn(ExperimentalTestApi::class)
class DetailBoardTrailerResizeUiTest {
    private val film = MetaDetails(
        "resize-film", "movie", "Joker", runtime = "122 min",
        cast = listOf(MetaPerson("Todd Phillips", "Director")) + (1..12).map { MetaPerson("Cast member $it", "Role $it") },
        productionCompanies = listOf(MetaCompany("Warner Bros."), MetaCompany("DC Films")),
        trailers = listOf(MetaTrailer("resize-1", "resize-1", "Official Trailer", "YouTube", type = "Trailer")),
    )

    @Test fun theTabsContentMovesWithTheTrailer() = resize(width = 1400)

    /** A narrow board also folds the tiles under the featured tile. */
    @Test fun theTabsContentMovesWithTheTrailerInANarrowWindow() = resize(width = 760)

    private fun resize(width: Int) = runDesktopComposeUiTest(width = width, height = 1000) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        MetaDetailsRepository.clear()
        seedDetails(film)
        try {
            setContent {
                AppEnvironment {
                    MetaDetailsScreen(film.type, film.id, onBack = {}, onPlay = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> })
                }
            }
            waitUntil(timeoutMillis = 10_000) { WatchedRepository.uiState.value.isLoaded }
            mainClock.advanceTimeBy(2_000)
            waitForIdle()
            val gap = checkNotNull(gapUnderTabs()) { "The Production logos should show under the tabs" }
            val collapsed = boardHeight()

            mainClock.autoAdvance = false
            onNodeWithTag("detail_board_trailer").performClick()
            assertFollows("expand", gap)
            assertTrue(boardHeight() > collapsed + 40f, "The board should have grown: $collapsed -> ${boardHeight()}")

            // The fixture's clip can't play, so the tile closes from its message.
            val close = hasText("Close") and hasAnyAncestor(hasTestTag("detail_board_trailer_failed"))
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = 30_000) { onAllNodes(close).fetchSemanticsNodes().isNotEmpty() }
            mainClock.autoAdvance = false
            onNode(close).performClick()
            assertFollows("collapse", gap)
            assertTrue(abs(boardHeight() - collapsed) <= 1f, "The board should be back at $collapsed: ${boardHeight()}")
            assertTrue(gapUnderTabs() != null, "The Production logos should be back")
        } finally {
            MetaDetailsRepository.clear()
        }
    }

    /** Every frame of the 360 ms resize and past its end. Content pushed below the window isn't composed. */
    private fun ComposeUiTest.assertFollows(phase: String, gap: Float) {
        var checked = 0
        repeat(45) { frame ->
            mainClock.advanceTimeByFrame()
            val now = gapUnderTabs() ?: return@repeat
            checked++
            assertTrue(abs(now - gap) <= 1f, "$phase, frame $frame: the logos sit $now px under the tabs, not $gap")
        }
        assertTrue(checked > 3, "$phase: the logos were on screen for only $checked frames")
    }

    private fun ComposeUiTest.gapUnderTabs(): Float? {
        val logos = onAllNodesWithTag("detail_board_networks").fetchSemanticsNodes().singleOrNull() ?: return null
        return logos.positionInRoot.y - onNodeWithTag("detail_board_tabs").fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
    }

    private fun ComposeUiTest.boardHeight(): Float = onNodeWithTag("detail_board").fetchSemanticsNode().size.height.toFloat()

    private fun seedDetails(meta: MetaDetails) {
        val field = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["${meta.type}:${meta.id}"] = constructor.newInstance(meta, null, null)
    }
}
