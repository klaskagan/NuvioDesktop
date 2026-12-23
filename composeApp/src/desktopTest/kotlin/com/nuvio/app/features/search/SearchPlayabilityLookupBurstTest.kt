package com.nuvio.app.features.search

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.testing.FakeDesktopHttp
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-169: "Hide unplayable results" asks TMDB for the IMDb id of every result. A service page
 * or a person search started all of those requests at once, and hid every title that TMDB didn't
 * answer for within 2 s. Runs the filter those pages use on the app's real HTTP client.
 */
class SearchPlayabilityLookupBurstTest {
    private fun titles(firstId: Int, count: Int) =
        (firstId until firstId + count).map { MetaPreview(id = "tmdb:$it", type = "movie", name = "Film $it") }

    @Test
    fun `a page of results asks tmdb for a few titles at a time`() = runBlocking {
        val running = AtomicInteger()
        val most = AtomicInteger()
        FakeDesktopHttp { _, _ ->
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            Thread.sleep(40) // Holds the request open long enough for the others to pile up.
            running.decrementAndGet()
            """{"imdb_id":null}"""
        }.use { http ->
            val shown = SearchRepository.filterDiscoveryResults(titles(firstId = 910_000, count = 60))

            assertEquals(60, http.requests.count { "/external_ids" in it.url.encodedPath }, "every title is looked up once")
            assertTrue(most.get() <= 8, "${most.get()} lookups ran at once")
            assertEquals(emptyList(), shown, "a title TMDB has no IMDb id for stays hidden")
        }
    }

    @Test
    fun `titles tmdb does not answer for in time are shown`() = runBlocking {
        FakeDesktopHttp { _, isCanceled ->
            while (!isCanceled()) Thread.sleep(10)
            null
        }.use {
            val titles = titles(firstId = 920_000, count = 40)
            assertEquals(titles.map { it.id }, SearchRepository.filterDiscoveryResults(titles).map { it.id })
        }
    }
}
