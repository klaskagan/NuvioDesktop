package com.nuvio.app.features.catalog

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * See all's Genre menu once counted only the loaded pages ("Horror 4", then 16 of 199, then
 * 36 of 598). Its counts now show only when every page is loaded (NUVIO-BUG-72).
 */
@OptIn(ExperimentalTestApi::class)
class HomeSeeAllCountsTest {
    private val items = (1..3).map { MetaPreview("tt000000$it", "series", "Horror fixture $it", genres = listOf("Horror")) } +
        MetaPreview("tt0000009", "series", "Drama fixture", genres = listOf("Drama"))

    private fun genreMenuShowsCounts(state: CatalogUiState): Boolean {
        var shown = false
        runDesktopComposeUiTest(width = 1200, height = 900) {
            setContent {
                NuvioTheme {
                    HomeSeeAllPage(
                        title = "Fixture catalog",
                        target = CatalogTarget.Addon("https://example.invalid/manifest.json", "series", "test"),
                        uiState = state,
                        gridState = rememberLazyGridState(),
                        watchedKeys = emptySet(),
                        fullyWatchedSeriesKeys = emptySet(),
                        networkCondition = NetworkCondition.Online,
                        onBack = {},
                        onRetry = {},
                        onLoadMore = {},
                        onPosterClick = {},
                        onPosterLongClick = null,
                    )
                }
            }
            waitForIdle()
            onAllNodesWithText("Genre")[0].performClick()
            waitForIdle()
            assertTrue(onAllNodesWithText("Horror").fetchSemanticsNodes().isNotEmpty(), "the Genre menu should be open")
            shown = onAllNodesWithText("3").fetchSemanticsNodes().isNotEmpty()
        }
        return shown
    }

    @Test
    fun genreCountsWaitForTheLastPage() {
        assertTrue(!genreMenuShowsCounts(CatalogUiState(items = items, nextSkip = 50)), "partial counts must not show")
        assertTrue(genreMenuShowsCounts(CatalogUiState(items = items, nextSkip = null)), "complete counts should show")
    }
}
