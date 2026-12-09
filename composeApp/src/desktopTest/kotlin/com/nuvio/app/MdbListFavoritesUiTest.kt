package com.nuvio.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.tracking.ensureTrackingProvidersRegistered
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.mdblist.MdbListHttpEngine
import com.nuvio.app.features.mdblist.MdbListHttpMethod
import com.nuvio.app.features.mdblist.MdbListHttpRequest
import com.nuvio.app.features.mdblist.MdbListHttpResponse
import com.nuvio.app.features.mdblist.MdbListTokens
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tracking.TrackingFavorites
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import java.io.File
import java.util.Collections
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-WORK-37: a profile with only MDBList connected (no Trakt, no WeTrakr) gets the top bar's
 * ♥ Favorites, with favorite films and shows from the MDBList collection ("In Library") and
 * favorite people from MDBList's /people/favorites. MDBList is answered in memory: nothing goes to
 * the network or a real account, and the page writes nothing.
 * The PNGs go to build/reports/favorites-states for review.
 */
@OptIn(ExperimentalTestApi::class)
class MdbListFavoritesUiTest {
    private class InMemoryMdbList : MdbListHttpEngine {
        val requests: MutableList<MdbListHttpRequest> = Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: MdbListHttpRequest): MdbListHttpResponse {
            requests += request
            val body = when (request.path) {
                "/user" -> """{"user_id":42,"username":"tester"}"""
                "/sync/last_activities" -> """{"watched_at":"2026-12-01T10:00:00Z","episode_watched_at":"2026-12-01T10:00:00Z","journal_at":"2026-12-01T10:00:00Z","collected_at":"2026-12-08T10:00:00Z","server_time":"2026-12-09T10:00:00Z"}"""
                "/sync/collection" -> when (request.query["mediatype"]) {
                    "movie" -> """{"movies":[{"collected_at":"2026-12-07T10:00:00Z","movie":{"title":"Heat","year":1995,"ids":{"imdb":"tt0113277","tmdb":949}}}],"pagination":{"limit":1000}}"""
                    "show" -> """{"shows":[{"collected_at":"2026-12-08T10:00:00Z","show":{"title":"Severance","year":2022,"ids":{"imdb":"tt11280740","tmdb":95396}}}],"pagination":{"limit":1000}}"""
                    else -> """{"movies":[],"shows":[],"seasons":[],"episodes":[]}"""
                }
                "/people/favorites" -> """{"people":[{"tmdb":31,"name":"Tom Hanks","favorited_at":"2026-12-08T10:00:00Z"},{"tmdb_id":1032,"name":"Martin Scorsese","created_at":"2026-12-07T10:00:00Z"}],"pagination":{"total":2,"has_more":false,"offset":0,"limit":100}}"""
                "/sync/playback" -> "[]"
                else -> "{}"
            }
            return MdbListHttpResponse(200, body)
        }
    }

    @Test
    fun mdbListOnlyProfileShowsFavoritesWithPeopleAndTitles() = runDesktopComposeUiTest(width = 1360, height = 900) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        val server = InMemoryMdbList()
        MdbListTracker.engineOverride = server
        try {
            ensureTrackingProvidersRegistered()
            MdbListTracker.ensureLoaded()
            MdbListTracker.store.authorize(
                MdbListTokens("test-access", "test-refresh", System.currentTimeMillis() + 30L * 24 * 3_600_000),
                MdbListTracker.store.scope(),
            )
            MdbListTracker.ensureLoaded()
            ThemeSettingsRepository.ensureLoaded()
            ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
            HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
            waitUntil(timeoutMillis = 10_000) { TrackingProviderRegistry.connectedProviderIds.value == setOf(TrackingProviderId.MDBLIST) }
            assertEquals(TrackingProviderId.MDBLIST, TrackingFavorites.titlesProvider()?.providerId)
            assertEquals(TrackingProviderId.MDBLIST, TrackingFavorites.peopleProvider()?.providerId)

            setContent {
                AppEnvironment {
                    MainAppContent(initialTab = AppScreenTab.Home, ownsAppRuntime = false, showLaunchOverlay = false)
                }
            }
            // The top bar's ♥ Favorites shows for an MDBList-only profile.
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithContentDescription("Favorites").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithContentDescription("Favorites")[0].performClick()
            waitUntil(timeoutMillis = 60_000) {
                onAllNodesWithText("Heat", substring = true).fetchSemanticsNodes().isNotEmpty() &&
                    onAllNodesWithText("Severance", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("favorites_page").assertExists()
            val output = File("build/reports/favorites-states").apply { mkdirs() }
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(output, "favorites-mdblist-titles.png"))

            onNodeWithTag("favorites_filter_people", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 60_000) {
                onAllNodesWithText("Tom Hanks", substring = true).fetchSemanticsNodes().isNotEmpty() &&
                    onAllNodesWithText("Martin Scorsese", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(output, "favorites-mdblist-people.png"))

            val seen = server.requests.toList()
            assertTrue(seen.any { it.path == "/people/favorites" }, "people read from MDBList")
            assertEquals(setOf("movie", "show"), seen.filter { it.path == "/sync/collection" }.mapNotNull { it.query["mediatype"] }.toSet())
            // Opening the page writes nothing: no collection or favorite-people change.
            assertTrue(seen.none { it.path.startsWith("/sync/collection") && it.method != MdbListHttpMethod.GET }, "no collection write")
            assertTrue(seen.none { it.path.startsWith("/people/") && it.method != MdbListHttpMethod.GET }, "no favorite people write")
        } finally {
            MdbListTracker.engineOverride = null
        }
    }
}
