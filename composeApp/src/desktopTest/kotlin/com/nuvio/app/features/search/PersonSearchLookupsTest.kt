package com.nuvio.app.features.search

import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A person search shows the filmography without asking TMDB for every film's IMDb id first. */
class PersonSearchLookupsTest {
    private fun isolatedProfile() = assumeTrue(
        "Changes settings; use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Test
    fun `a filmography shows without imdb lookups when a source plays imdb ids`() = runBlocking {
        isolatedProfile()
        val addon = PersonSearchFixture.install()
        PersonSearchFixture.http(lookupDelayMs = 300).use { http ->
            val state = SearchRepository.searchTitles(PersonSearchFixture.QUERY, listOf(addon)).last()

            assertEquals(PersonSearchFixture.TOP_RESULT, state.results.first().id)
            assertEquals(PersonSearchFixture.CREDITS, state.results.count { it.id.startsWith("tmdb:") })
            assertEquals(0, http.requests.count { it.url.encodedPath.endsWith("/external_ids") })
        }
    }

    @Test
    fun `films stay hidden when no source plays films`() = runBlocking {
        isolatedProfile()
        val addon = PersonSearchFixture.install(streamTypes = listOf("series"))
        PersonSearchFixture.http().use {
            val state = SearchRepository.searchTitles(PersonSearchFixture.QUERY, listOf(addon)).last()

            assertEquals(emptyList(), state.results.map { it.id })
            assertTrue(state.people.isNotEmpty())
        }
    }
}
