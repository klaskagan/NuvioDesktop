package com.nuvio.app.features.wetrakr

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.catalog.HomeSeeAllPage

import com.nuvio.app.features.catalog.CatalogUiState
import com.nuvio.app.features.catalog.withDroppedFilter
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tracking.buildTrackingMediaReference
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeTrakrDroppedTitlesTest {
    @Test
    fun matchesTypedAliasesAndKeepsDistinctTitlesWithNoWeTrakrIdYet() {
        val entries = listOf(
            dropped("movie", WeTrakrIds(imdb = "tt0133093", tmdb = 603)),
            dropped("movie", WeTrakrIds(imdb = "tt0234215")),
            dropped("show", WeTrakrIds(imdb = "tt0903747", tvdb = 81189)),
        )
        val filter = WeTrakrDroppedTitles(WeTrakrProjection(WeTrakrSyncSnapshot(1, entries)))
        val matrix = MetaPreview("addon:matrix", "movie", "The Matrix", alternateIds = setOf("tmdb:603"))
        val sequel = MetaPreview("tt0234215", "movie", "The Matrix Reloaded")
        val show = MetaPreview("tvdb:81189", "series", "Breaking Bad")
        val sameNumericIdOtherType = MetaPreview("tmdb:603", "series", "Another show")
        assertEquals(listOf(sameNumericIdOtherType), filter.visible(listOf(matrix, sequel, show, sameNumericIdOtherType)))
    }

    @Test
    fun anEntirelyDroppedPageKeepsTheSourceCursorAndWaitsForLaterResults() {
        val item = MetaPreview("tt0133093", "movie", "The Matrix")
        val next = MetaPreview("tt0234215", "movie", "The Matrix Reloaded")
        val entries = listOf(dropped("movie", WeTrakrIds(imdb = item.id)))
        val filter = WeTrakrDroppedTitles(WeTrakrProjection(WeTrakrSyncSnapshot(1, entries)))
        val source = CatalogUiState(items = listOf(item), nextSkip = 100)
        assertEquals(source, source.withDroppedFilter(null))
        val filtered = source.withDroppedFilter(filter)
        assertTrue(filtered.items.isEmpty())
        assertTrue(filtered.isLoading)
        assertEquals(100, filtered.nextSkip)
        assertFalse(source.copy(nextSkip = null).withDroppedFilter(filter).isLoading)
        val laterPage = source.copy(items = listOf(item, next)).withDroppedFilter(filter)
        assertEquals(listOf(next), laterPage.items)
        assertFalse(laterPage.isLoading)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun desktopCatalogRendersBothFilterStates() = runDesktopComposeUiTest(width = 1200, height = 800) {
        val droppedMovie = MetaPreview("tt0133093", "movie", "Dropped fixture")
        val keptMovie = MetaPreview("tt0234215", "movie", "Visible fixture")
        val entries = listOf(dropped("movie", WeTrakrIds(imdb = droppedMovie.id)))
        val filter = WeTrakrDroppedTitles(WeTrakrProjection(WeTrakrSyncSnapshot(1, entries)))
        val source = CatalogUiState(items = listOf(droppedMovie, keptMovie))
        var enabled by mutableStateOf(false)
        mainClock.autoAdvance = false
        setContent {
            NuvioTheme {
                HomeSeeAllPage(
                    title = "Fixture catalog",
                    target = CatalogTarget.Addon("https://example.invalid/manifest.json", "movie", "test"),
                    uiState = source.withDroppedFilter(filter.takeIf { enabled }),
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
        mainClock.advanceTimeBy(500)
        assertTrue(onAllNodesWithText(droppedMovie.name).fetchSemanticsNodes().isNotEmpty())
        runOnIdle { enabled = true }
        mainClock.advanceTimeBy(500)
        assertTrue(onAllNodesWithText(droppedMovie.name).fetchSemanticsNodes().isEmpty())
        assertTrue(onAllNodesWithText(keptMovie.name).fetchSemanticsNodes().isNotEmpty())
        runOnIdle { enabled = false }
        mainClock.advanceTimeBy(500)
        assertTrue(onAllNodesWithText(droppedMovie.name).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun droppedWritesUseTheMediaTypeAndRespectItemErrorsAndAccountChanges() = runTest {
        val auth = WeTrakrAuthStore(object : WeTrakrAuthPersistence {
            override fun read(profileId: Int): String? = null
            override fun write(profileId: Int, value: String?) = Unit
            override fun clear() = Unit
        })
        auth.authorize(WeTrakrTokens("fixture-token", "fixture-refresh", null, "fixture"), auth.scope())
        val activeProfile = MutableStateFlow(1)
        val requests = mutableListOf<String>()
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/sync/tracking", request.url.encodedPath)
            requests += (request.body as TextContent).text
            when (requests.size) {
                1 -> respond("""{"errored":{"movies":[{"error":"rejected"}]}}""")
                2 -> respond("""{"notFound":{"shows":[{"ids":{"tmdb":1396}}]}}""")
                else -> {
                    activeProfile.value = 2
                    auth.selectProfile(2)
                    respond("""{"added":{"dropped":{"movies":1}}}""")
                }
            }
        }
        HttpClient(engine).use { client ->
            var requestClock = 0L
            val api = WeTrakrApiClient(auth, client) { requestClock += 1000; requestClock }
            val storage = object : WeTrakrSyncStorage {
                override suspend fun load(profileId: Int): String? = null
                override suspend fun save(profileId: Int, payload: String, checkScope: () -> Unit) = checkScope()
                override suspend fun remove(profileId: Int, checkScope: () -> Unit) = checkScope()
            }
            val sync = WeTrakrSyncRepository(storage, auth, api, activeProfile, backgroundScope)
            val writer = WeTrakrTrackingWrites(sync, api)
            val scope = auth.scope()
            val movie = buildTrackingMediaReference("movie", "tt0133093")
            val show = buildTrackingMediaReference("series", "tmdb:1396")
            assertFalse(writer.markDropped(scope, movie))
            assertFalse(writer.markDropped(scope, show))
            assertTrue(sync.currentProjection().listEntries.isEmpty())
            assertFailsWith<CancellationException> { writer.markDropped(scope, movie) }
            assertTrue(sync.currentProjection().listEntries.isEmpty())
            assertTrue(requests[0].contains(""""movies":[{"ids":{"imdb":"tt0133093"},"status":"dropped"}]"""))
            assertTrue(requests[1].contains(""""shows":[{"ids":{"tmdb":1396},"status":"dropped"}]"""))
        }
    }

    private fun dropped(type: String, ids: WeTrakrIds) =
        WeTrakrListEntry(WeTrakrMedia(0, type, ids = ids), WeTrakrStatus.DROPPED)
}
