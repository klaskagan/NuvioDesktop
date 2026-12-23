package com.nuvio.app.features.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-169 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayabilityLookupsTest {
    @Test
    fun `answers are found or none and a slow title does not hold up the rest`() = runTest {
        val lookups = PlayabilityLookups(concurrency = 2) { id, _ ->
            when (id) {
                1 -> awaitCancellation()
                2 -> null
                else -> { delay(100); "tt$id" }
            }
        }

        val answers = (1..5).map { id -> async { lookups.lookup(id, "movie") } }.awaitAll()

        assertEquals(
            listOf(ImdbLookup.TimedOut, ImdbLookup.None, ImdbLookup.Found("tt3"), ImdbLookup.Found("tt4"), ImdbLookup.Found("tt5")),
            answers,
        )
    }

    @Test
    fun `a silent tmdb holds a page for the deadline and not for one timeout per batch`() = runTest {
        var started = 0
        val lookups = PlayabilityLookups { _, _ -> started++; awaitCancellation() }

        val answers = (1..200).map { id -> async { lookups.lookup(id, "movie") } }.awaitAll()

        assertEquals(setOf<ImdbLookup>(ImdbLookup.TimedOut), answers.toSet())
        assertEquals(3_000L, currentTime)
        assertEquals(16, started, "titles past the deadline are never asked for")
    }
}
