package com.nuvio.app.features.details

import androidx.compose.ui.test.*
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.tracking.ensureTrackingProvidersRegistered
import com.nuvio.app.features.details.components.ratingReference
import com.nuvio.app.features.mdblist.MdbListHttpEngine
import com.nuvio.app.features.mdblist.MdbListHttpMethod
import com.nuvio.app.features.mdblist.MdbListHttpRequest
import com.nuvio.app.features.mdblist.MdbListHttpResponse
import com.nuvio.app.features.mdblist.MdbListTokens
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.tracking.TrackingRatings
import com.nuvio.app.features.tracking.TrackingRefreshIntent
import java.util.Collections
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-BUG-116, through the real Details page and Rate control: an MDBList-only profile (answered
 * in memory, nothing reaches the network or a real account) with Inception rated 8.
 * Opening the strip folds Library, Watched and Trailer to icons, so a star slides under the still
 * pointer: it was previewed and the click meant for Rate picked it (2 in the report). And ✕ was Remove, so closing the strip deleted the ★ 8.
 * The design ("Rate B · states") says ✕ or Esc cancels, and the open strip has Clear.
 */
@OptIn(ExperimentalTestApi::class)
class DetailsRateUiTest {
    private class InMemoryMdbList : MdbListHttpEngine {
        val requests: MutableList<MdbListHttpRequest> = Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: MdbListHttpRequest): MdbListHttpResponse {
            requests += request
            val body = when (request.path) {
                "/user" -> """{"user_id":42,"username":"tester"}"""
                "/sync/last_activities" -> """{"watched_at":"2026-12-01T10:00:00Z","episode_watched_at":"2026-12-01T10:00:00Z","journal_at":"2026-12-01T10:00:00Z","rated_at":"2026-11-13T10:00:00Z","server_time":"2026-12-09T10:00:00Z"}"""
                "/sync/ratings" -> if (request.method == MdbListHttpMethod.GET) {
                    """{"movies":[{"rated_at":"2026-11-13T10:00:00Z","rating":8,"movie":{"title":"Inception","year":2010,"ids":{"imdb":"tt1375666","tmdb":27205}}}],"shows":[],"seasons":[],"episodes":[],"pagination":{"limit":1000}}"""
                } else """{"added":{"movies":1},"not_found":{"movies":[]}}"""
                "/sync/ratings/remove" -> """{"deleted":{"movies":1},"not_found":{"movies":[]}}"""
                "/sync/collection", "/sync/watched", "/sync/dropped", "/sync/seasons/dropped" -> """{"movies":[],"shows":[],"seasons":[],"episodes":[],"pagination":{"limit":1000}}"""
                "/sync/playback" -> "[]"
                else -> "{}"
            }
            return MdbListHttpResponse(200, body)
        }

        fun ratingWrites() = requests.toList().filter { it.path.startsWith("/sync/ratings") && it.method != MdbListHttpMethod.GET }
    }

    private val inception = MetaDetails("tt1375666", "movie", "Inception", imdbId = "tt1375666", releaseInfo = "2010", runtime = "148 min")
    private val unrated = MetaDetails("tt0133093", "movie", "The Matrix", imdbId = "tt0133093", releaseInfo = "1999", runtime = "136 min")

    /** Hovering ☆ Rate and clicking where it was opens the strip with nothing picked: "–", ✓ not ready. */
    @Test
    fun clickingRatePicksNoStar() = withMdbListDetails(unrated, expectedRating = null) { server ->
        val idle = onNodeWithTag("detail_board_rate_idle").fetchSemanticsNode().boundsInRoot
        onRoot().performMouseInput { moveTo(idle.center) }
        mainClock.advanceTimeBy(600); waitForIdle()
        onNodeWithTag("detail_board_rate_strip").assertExists()
        // The star that slid under the still pointer is not previewed...
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("–")
        onRoot().performMouseInput { click(idle.center) }
        mainClock.advanceTimeBy(600); waitForIdle()
        // ...nor picked by the click meant for Rate, which keeps the strip open.
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("–")
        onNodeWithTag("detail_board_rate_save").performClick()
        mainClock.advanceTimeBy(600); waitForIdle()
        onNodeWithTag("detail_board_rate_strip").assertExists()
        assertTrue(server.ratingWrites().isEmpty(), "Rate wrote a rating: ${server.ratingWrites().map { it.path }}")

        // Once the mouse moves onto a star, hover and click pick as before.
        val star = onNodeWithTag("detail_board_rate_star_7").fetchSemanticsNode().boundsInRoot
        onRoot().performMouseInput { moveTo(star.center) }
        mainClock.advanceTimeBy(300); waitForIdle()
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("7")
        onRoot().performMouseInput { click(star.center) }
        mainClock.advanceTimeBy(300); waitForIdle()
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("7")
        onNodeWithTag("detail_board_rate_cancel").performClick()
        mainClock.advanceTimeBy(1_000); waitForIdle()
        assertTrue(server.ratingWrites().isEmpty())
    }

    /** NUVIO-BUG-70: the open strip is wider than a narrow board's action row, which then scrolls to ✕, ✓ and ⋯. */
    @Test
    fun aNarrowWindowStillReachesSaveAndCancel() = withMdbListDetails(unrated, expectedRating = null, width = 640) {
        onNodeWithTag("detail_board_more_actions").assertWhole()
        onNodeWithTag("detail_board_rate_idle").performClick()
        mainClock.advanceTimeBy(1_200); waitForIdle()
        listOf("detail_board_rate_cancel", "detail_board_rate_save", "detail_board_more_actions").forEach { onNodeWithTag(it).assertWhole() }
        onNodeWithTag("detail_board_rate_cancel").performClick()
        mainClock.advanceTimeBy(1_200); waitForIdle()
        onNodeWithTag("detail_board_play").assertWhole()
    }

    private fun SemanticsNodeInteraction.assertWhole() {
        assertIsDisplayed()
        assertEquals(getUnclippedBoundsInRoot(), getBoundsInRoot(), "cut off")
    }

    /** A rated title opens on its score; ✕ closes and keeps it; Clear is what removes it. */
    @Test
    fun cancelKeepsTheSavedRatingAndClearRemovesIt() = withMdbListDetails(inception, expectedRating = 8.0) { server ->
        val chip = onNodeWithTag("detail_board_rate_chip").fetchSemanticsNode().boundsInRoot
        onRoot().performMouseInput { moveTo(chip.center) }
        mainClock.advanceTimeBy(600); waitForIdle()
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("8")
        onRoot().performMouseInput { click(chip.center) }
        mainClock.advanceTimeBy(600); waitForIdle()
        onNodeWithTag("detail_board_rate_label", useUnmergedTree = true).assertTextEquals("8")

        onNodeWithTag("detail_board_rate_cancel").performClick()
        mainClock.advanceTimeBy(1_000); waitForIdle()
        onNodeWithTag("detail_board_rate_chip").assertExists()
        assertTrue(server.ratingWrites().isEmpty(), "✕ wrote a rating: ${server.ratingWrites().map { it.path }}")
        assertEquals(8.0, TrackingRatings.current(inception.ratingReference()).rating)

        onNodeWithTag("detail_board_rate_chip").performClick()
        mainClock.advanceTimeBy(600); waitForIdle()
        onNodeWithTag("detail_board_rate_clear").performClick()
        waitUntil(timeoutMillis = 10_000) { server.ratingWrites().any { it.path == "/sync/ratings/remove" } }
        assertEquals(listOf("/sync/ratings/remove"), server.ratingWrites().map { it.path })
    }

    private fun withMdbListDetails(
        meta: MetaDetails,
        expectedRating: Double?,
        width: Int = 1360,
        block: ComposeUiTest.(InMemoryMdbList) -> Unit,
    ) = runDesktopComposeUiTest(width = width, height = 850) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        val server = InMemoryMdbList()
        MdbListTracker.engineOverride = server
        MetaDetailsRepository.clear()
        seedDetails(meta)
        try {
            ensureTrackingProvidersRegistered()
            MdbListTracker.ensureLoaded()
            MdbListTracker.store.authorize(
                MdbListTokens("test-access", "test-refresh", System.currentTimeMillis() + 30L * 24 * 3_600_000),
                MdbListTracker.store.scope(),
            )
            MdbListTracker.ensureLoaded()
            waitUntil(timeoutMillis = 10_000) { TrackingProviderRegistry.connectedProviderIds.value == setOf(TrackingProviderId.MDBLIST) }
            TrackingRatings.setSource(TrackingProviderId.MDBLIST)
            // A forced sync once the connect-time one (which ran without ratings) is done: a refresh
            // asked for while that one runs is folded into it.
            repeat(20) {
                if (MdbListTracker.sync.currentSnapshot()?.ratings != null) return@repeat
                kotlinx.coroutines.runBlocking { MdbListTracker.sync.refresh(TrackingRefreshIntent.USER_INITIATED) }
            }
            val media = meta.ratingReference()
            waitUntil(timeoutMillis = 30_000) {
                TrackingRatings.current(media).let { it.isAvailable && it.rating == expectedRating } &&
                    MdbListTracker.sync.currentSnapshot()?.ratings != null
            }

            setContent { AppEnvironment { MetaDetailsScreen(meta.type, meta.id, onBack = {}) } }
            val tag = if (expectedRating == null) "detail_board_rate_idle" else "detail_board_rate_chip"
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            mainClock.advanceTimeBy(2_000); waitForIdle()
            block(server)
        } finally {
            TrackingRatings.setSource(null)
            MdbListTracker.engineOverride = null
            MetaDetailsRepository.clear()
        }
    }

    private fun seedDetails(meta: MetaDetails) {
        val field = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["${meta.type}:${meta.id}"] = constructor.newInstance(meta, null, null)
    }
}
