package com.nuvio.app.features.reels

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The daily feed is built once a day, a second visit continues it, and the next day starts fresh. */
class TrailerReelsRepositoryTest {
    private var day = "2026-12-12"
    private val backend = FakeReelsBackend(count = 30)

    @Before
    fun setUp() {
        assumeTrue("Needs isolated storage: run through scripts/gradle-locked.sh", System.getProperty("nuvio.test.isolatedHome") == "true")
        TrailerReelsRepository.resetForTests()
        TrailerReelsRepository.backendOverride = backend
        TrailerReelsRepository.todayOverride = { day }
    }

    @After
    fun tearDown() {
        TrailerReelsRepository.backendOverride = null
        TrailerReelsRepository.todayOverride = null
        TrailerReelsRepository.resetForTests()
    }

    @Test
    fun aSecondVisitTheSameDayContinuesAndTheNextDayStartsFresh() = runBlocking {
        val first = TrailerReelsRepository.today()
        assertEquals(0, first.position)
        assertEquals(30, first.feed.size)
        TrailerReelsRepository.savePosition(7)

        // Same day, even after the app restarts (state reloaded from storage).
        reload()
        val again = TrailerReelsRepository.today()
        assertEquals(first.feed, again.feed)
        assertEquals(7, again.position)

        // Start over replays from the top.
        assertEquals(0, TrailerReelsRepository.today(startOver = true).position)
        TrailerReelsRepository.savePosition(3)

        day = "2026-12-13"
        val tomorrow = TrailerReelsRepository.today()
        assertEquals(0, tomorrow.position)
        assertNotEquals(first.feed.map { it.tmdbId }, tomorrow.feed.map { it.tmdbId }, "A new seed each day")
    }

    @Test
    fun seenAndNotInterestedFilmsLeaveTomorrowsFeed() = runBlocking {
        val first = TrailerReelsRepository.today().feed
        TrailerReelsRepository.markSeen(first[0].tmdbId, "k${first[0].tmdbId}")
        TrailerReelsRepository.markNotInterested(first[1], listOf(18))
        reload()
        // Today keeps its feed, but the seen film no longer prepares (unless replayed).
        assertNull(TrailerReelsRepository.prepare(first[0]))
        assertTrue(TrailerReelsRepository.prepare(first[0], allowSeen = true) != null)
        day = "2026-12-13"
        val ids = TrailerReelsRepository.today().feed.map { it.tmdbId }
        assertTrue(first[0].tmdbId !in ids, "seen")
        assertTrue(first[1].tmdbId !in ids, "not interested")
    }

    @Test
    fun theFeedGrowsPageByPageAndKeepsItsPlace() = runBlocking {
        TrailerReelsRepository.backendOverride = FakeReelsBackend(count = 10, morePages = 2)
        val first = TrailerReelsRepository.today().feed
        assertEquals(10, first.size)

        val page2 = TrailerReelsRepository.extend()
        assertEquals(10, page2.size)
        assertTrue(page2.none { it.tmdbId in first.map(ReelCandidate::tmdbId) }, "Nothing already in the feed")
        assertTrue(TrailerReelsRepository.extend().isNotEmpty(), "Page 3")
        assertTrue(TrailerReelsRepository.extend().isEmpty(), "The sources ran out: the end card shows")

        // The grown feed is the day's feed: a later visit today continues in it.
        TrailerReelsRepository.savePosition(25)
        reload()
        val again = TrailerReelsRepository.today()
        assertEquals(30, again.feed.size)
        assertEquals(25, again.position)
        assertEquals(30, again.feed.map { it.tmdbId }.toSet().size, "No film twice")
    }

    @Test
    fun muteIsRemembered() {
        TrailerReelsRepository.setMuted(true)
        reload()
        assertTrue(TrailerReelsRepository.muted())
    }

    /** Forgets the in-memory state, keeping what was saved, as an app restart does. */
    private fun reload() {
        val field = TrailerReelsRepository::class.java.getDeclaredField("loadedFor").apply { isAccessible = true }
        field.set(TrailerReelsRepository, null)
    }
}
