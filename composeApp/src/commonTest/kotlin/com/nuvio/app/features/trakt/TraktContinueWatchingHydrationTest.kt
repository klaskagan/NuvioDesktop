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

    private fun WatchProgressEntry.withArtwork() =
        copy(logo = "logo", poster = "poster", background = "background", pauseDescription = "About it")

    private fun episode(number: Int) = WatchProgressEntry(
        contentType = "series",
        parentMetaId = "tt-show",
        parentMetaType = "series",
        videoId = "tt-show:1:$number",
        title = "Show",
        seasonNumber = 1,
        episodeNumber = number,
        lastPositionMs = 600_000L,
        durationMs = 3_000_000L,
        lastUpdatedEpochMs = 500_000L + number,
        progressPercent = 20f,
        source = WatchProgressSourceTraktPlayback,
    )

    // NUVIO-BUG-166: a title whose entries already carry everything the addon metadata adds is not read again.
    @Test
    fun titlesThatAlreadyHaveTheirArtworkAreNotLookedUpAgain() {
        val hydrated = (0 until 100).map { inProgressFilm(it).withArtwork() }
        val fresh = (100 until 130).map(::inProgressFilm)

        val groups = traktHydrationContentGroups(hydrated + fresh, limit = 110)

        assertEquals(fresh.map { it.parentMetaId }, groups.map { group -> group.key.second })
    }

    @Test
    fun aTitleWithOneNewEpisodeIsStillLookedUp() {
        val hydratedEpisode = episode(1).withArtwork().copy(episodeTitle = "One", episodeThumbnail = "still")
        val newEpisode = episode(2)

        val groups = traktHydrationContentGroups(listOf(newEpisode, hydratedEpisode), limit = 110)

        assertEquals(listOf("tt-show"), groups.map { group -> group.key.second })
        assertEquals(2, groups.single().value.size)
    }

    @Test
    fun titlesThatAlreadyHaveTheirArtworkStillCountTowardTheLimit() {
        val entries = (0 until 200).map(::watchedFilm) + (0 until 5).map { inProgressFilm(it).withArtwork() }

        val hydratedIds = traktHydrationContentGroups(entries, limit = 110).map { group -> group.key.second }

        // The five skipped titles keep their places in the limit: history does not reach deeper to replace them.
        assertEquals((0 until 105).map { "tt-watched-$it" }, hydratedIds)
    }
}
