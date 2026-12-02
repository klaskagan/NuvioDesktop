package com.nuvio.app.features.details

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.details.components.BoardCastGrid
import com.nuvio.app.features.details.components.CastPageSize
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Measurements for NUVIO-BUG-8 (first open of General Hospital, 10,889 episodes) and NUVIO-BUG-9 (Cast tab of a
 * 3,490-person cast). Numbers go to stdout (run with `--info` or read the XML report) and the asserts are only
 * generous ceilings, so a real regression (a cost that grows with the whole list) fails but machine noise does not.
 */
@OptIn(ExperimentalTestApi::class)
class DetailBoardLargeShowMeasureTest {
    private fun people(count: Int) = (1..count).map { MetaPerson("Person $it", "Role $it", episodeCount = it % 50 + 1) }

    private fun series(seasons: Int, perSeason: Int, cast: Int): MetaDetails {
        val videos = (1..seasons).flatMap { s ->
            (1..perSeason).map { e ->
                MetaVideo("big-show:$s:$e", "Episode $s.$e", "20${(10 + s % 15)}-0${1 + e % 9}-1${e % 9}", season = s, episode = e)
            }
        }
        return MetaDetails("big-show", "series", "Big show", videos = videos, cast = people(cast))
    }

    private fun seed(meta: MetaDetails) {
        val field = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["${meta.type}:${meta.id}"] = constructor.newInstance(meta, null, null)
    }

    private fun castGridMillis(count: Int): Long {
        var elapsed = 0L
        runDesktopComposeUiTest(width = 1300, height = 900) {
            val start = System.nanoTime()
            setContent {
                AppEnvironment {
                    Column(Modifier.width(1200.dp).verticalScroll(rememberScrollState())) {
                        BoardCastGrid(cast = people(count), isSeries = true, onCastClick = null)
                    }
                }
            }
            waitForIdle()
            elapsed = (System.nanoTime() - start) / 1_000_000
        }
        return elapsed
    }

    @Test
    fun castTabCostWithAHugeCast() {
        castGridMillis(8) // warm up
        val small = castGridMillis(24)
        val huge = castGridMillis(3_490)
        println("BUG-9 MEASURE cast tab first composition+frame: 24 people=${small} ms, 3490 people=${huge} ms")
        assertTrue(huge < 20_000, "3,490 cast tiles took $huge ms")
    }

    @Test
    fun hugeCastShowsOnePageThenMoreOnRequest() = runDesktopComposeUiTest(width = 1300, height = 900) {
        setContent {
            AppEnvironment {
                Column(Modifier.width(1200.dp).verticalScroll(rememberScrollState())) {
                    BoardCastGrid(cast = people(3_490), isSeries = true, onCastClick = null)
                }
            }
        }
        waitForIdle()
        assertEquals(CastPageSize, onAllNodesWithTag("detail_board_cast_tile").fetchSemanticsNodes().size)
        onNodeWithTag("detail_board_cast_show_more").performScrollTo().performClick()
        waitForIdle()
        assertEquals(CastPageSize * 2, onAllNodesWithTag("detail_board_cast_tile").fetchSemanticsNodes().size)
    }

    @Test
    fun aSmallCastHasNoShowMore() = runDesktopComposeUiTest(width = 1300, height = 900) {
        setContent { AppEnvironment { Column(Modifier.width(1200.dp)) { BoardCastGrid(cast = people(40), isSeries = true, onCastClick = null) } } }
        waitForIdle()
        assertEquals(40, onAllNodesWithTag("detail_board_cast_tile").fetchSemanticsNodes().size)
        onNodeWithTag("detail_board_cast_show_more").assertDoesNotExist()
    }

    private fun openMillis(meta: MetaDetails): Long {
        var elapsed = 0L
        runDesktopComposeUiTest(width = 1360, height = 900) {
            check(System.getProperty("nuvio.test.isolatedHome") == "true")
            MetaDetailsRepository.clear()
            seed(meta)
            val start = System.nanoTime()
            setContent {
                AppEnvironment {
                    MetaDetailsScreen(
                        meta.type, meta.id, onBack = {},
                        onPlay = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                        onPlayManually = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    )
                }
            }
            waitForIdle()
            elapsed = (System.nanoTime() - start) / 1_000_000
            MetaDetailsRepository.clear()
        }
        return elapsed
    }

    @Test
    fun firstOpenCostWithAThousandsOfEpisodes() {
        openMillis(series(seasons = 2, perSeason = 10, cast = 20)) // warm up the screen's classes
        val small = openMillis(series(seasons = 2, perSeason = 10, cast = 20))
        val gh = openMillis(series(seasons = 62, perSeason = 176, cast = 171)) // General Hospital: 10,889 episodes
        println("BUG-8 MEASURE Details first open (compose+first frame): 20 episodes=${small} ms, 10,912 episodes=${gh} ms")
        assertTrue(gh < 30_000, "10,912 episodes took $gh ms")
    }
}
