package com.nuvio.app.features.search

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** NUVIO-BUG-74: a source that never answers must not hold the search skeleton up. */
class SearchSlowSourcesTest {
    @Test
    fun `sources silent past the deadline are cancelled and reported`() = runTest {
        val fast = launch { delay(100) }
        val hung = launch { awaitCancellation() }
        val people = launch { awaitCancellation() }
        val slow = cancelSlowSearchJobs(listOf(fast, hung), listOf(people), SEARCH_SOURCES_DEADLINE_MS)
        assertEquals(listOf(1), slow)
        assertEquals(SEARCH_SOURCES_DEADLINE_MS, currentTime)
        assertTrue(hung.isCancelled && people.isCancelled && fast.isCompleted && !fast.isCancelled)
    }

    @Test
    fun `answering sources finish without waiting for the deadline`() = runTest {
        val jobs = List(3) { i -> launch { delay(100L * (i + 1)) } }
        assertEquals(emptyList(), cancelSlowSearchJobs(jobs, emptyList(), SEARCH_SOURCES_DEADLINE_MS))
        assertEquals(300, currentTime)
    }
}
