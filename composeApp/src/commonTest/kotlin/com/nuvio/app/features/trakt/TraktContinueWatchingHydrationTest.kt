package com.nuvio.app.features.trakt

import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressSourceTraktHistory
import com.nuvio.app.features.watchprogress.WatchProgressSourceTraktPlayback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-64: Trakt progress also holds watched history. Hydrating only the newest 110 titles of
 * that mix skipped older Continue Watching titles, so the cards at the end of the row had no artwork.
 */
class TraktContinueWatchingHydrationTest {
    private fun watchedFilm(index: Int) = WatchProgressEntry(
        contentType = "movie",
        parentMetaId = "tt-watched-$index",
        parentMetaType = "movie",
        videoId = "tt-watched-$index",
        title = "Watched $index",
        lastPositionMs = 0L,
        durationMs = 0L,
        lastUpdatedEpochMs = 2_000_000L - index,
        isCompleted = true,
        progressPercent = 100f,
        source = WatchProgressSourceTraktHistory,
    )

    private fun inProgressFilm(index: Int) = WatchProgressEntry(
        contentType = "movie",
        parentMetaId = "tt-cw-$index",
        parentMetaType = "movie",
        videoId = "tt-cw-$index",
        title = "Partly watched $index",
        lastPositionMs = 600_000L,
        durationMs = 6_000_000L,
        lastUpdatedEpochMs = 1_000_000L - index,
        progressPercent = 10f,
        source = WatchProgressSourceTraktPlayback,
    )

    @Test
    fun everyContinueWatchingTitleIsHydratedEvenBehindNewerHistory() {
        val continueWatching = (0 until 130).map(::inProgressFilm)
        // Newest first, as Trakt publishes them: 200 newer watched films, then the partly watched ones.
        val entries = (0 until 200).map(::watchedFilm) + continueWatching

        val groups = traktHydrationContentGroups(entries, limit = 110)
        val hydratedIds = groups.map { group -> group.key.second }

        // All 130 Continue Watching titles, newest first, even past the limit of 110.
        assertEquals(continueWatching.map { it.parentMetaId }, hydratedIds.take(130))
        assertEquals(130, groups.size, "history fills only what the limit leaves")
    }

    @Test
    fun historyFillsTheRestOfTheLimit() {
        val entries = (0 until 200).map(::watchedFilm) + (0 until 5).map(::inProgressFilm)

        val hydratedIds = traktHydrationContentGroups(entries, limit = 110).map { group -> group.key.second }

        assertEquals(110, hydratedIds.size)
        assertEquals((0 until 5).map { "tt-cw-$it" }, hydratedIds.take(5))
        assertTrue(hydratedIds.drop(5).all { it.startsWith("tt-watched-") })
        assertEquals("tt-watched-0", hydratedIds[5], "newest history next")
    }
}
