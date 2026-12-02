package com.nuvio.app.features.home.components

import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibrarySaveList
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Home design "For you · first screen": the board sorts titles by what they are, never by position. */
class HomeBoardTest {
    private fun partway(id: String, season: Int? = null, episode: Int? = null) = ContinueWatchingItem(
        parentMetaId = id,
        parentMetaType = if (season == null) "movie" else "series",
        videoId = "$id:$season:$episode",
        title = id,
        subtitle = "",
        imageUrl = null,
        seasonNumber = season,
        episodeNumber = episode,
        resumePositionMs = 60_000L,
        durationMs = 120_000L,
        progressFraction = 0.5f,
    )

    private fun nextUp(id: String, season: Int = 1, episode: Int = 2) =
        partway(id, season, episode).copy(isNextUp = true, resumePositionMs = 0L, progressFraction = 0f)

    private fun newSeason(id: String) = nextUp(id, season = 2, episode = 1).copy(isNextUp = false, isReleaseAlert = true, isNewSeasonRelease = true)

    @Test
    fun resumeIsTheLatestPartlyWatchedTitleEvenWhenANextEpisodeIsNewer() {
        // The screenshot case: Continue Watching opens with next episodes, then a film partway through.
        val items = listOf(nextUp("know-what-you-did"), nextUp("visionquest", episode = 3), partway("pleasantville"), partway("outlander", 1, 4))
        val side = homeBoardSide(items, hasSideColumn = true)
        assertEquals("pleasantville", side.resume?.parentMetaId)
        assertEquals(listOf("know-what-you-did", "visionquest"), side.upNext.map { it.parentMetaId })
    }

    @Test
    fun upNextHoldsOnlyTitlesThatStartFreshAndIsNeverCapped() {
        val items = listOf(partway("m0")) + List(7) { nextUp("show$it") } + newSeason("outlander") + partway("m1")
        val side = homeBoardSide(items, hasSideColumn = true)
        assertEquals(8, side.upNext.size)
        assertTrue(side.upNext.none { it.progressFraction > 0f })
        assertEquals("outlander", side.upNext.last().parentMetaId)
    }

    @Test
    fun aShowPartlyWatchedIsNotAlsoInUpNext() {
        val side = homeBoardSide(listOf(nextUp("severance", episode = 3), partway("severance", 1, 2)), hasSideColumn = true)
        assertEquals("severance", side.resume?.parentMetaId)
        assertTrue(side.upNext.isEmpty())
    }

    @Test
    fun theRowCarriesOnFromResumeWithTheRestOfThePartlyWatchedTitles() {
        val items = listOf(nextUp("a"), partway("b"), nextUp("c"), partway("d"), partway("e"))
        val side = homeBoardSide(items, hasSideColumn = true)
        assertEquals(listOf("d", "e"), homeContinueWatchingRowItems(items, side).map { it.parentMetaId })
    }

    @Test
    fun nothingPartlyWatchedLeavesResumeEmptyForUpNextToFillTheColumn() {
        val side = homeBoardSide(listOf(nextUp("a"), newSeason("b")), hasSideColumn = true)
        assertNull(side.resume)
        assertEquals(2, side.upNext.size)
    }

    @Test
    fun withoutTheSideColumnTheBoardIsEmptyAndTheRowKeepsEveryPartlyWatchedTitle() {
        val items = listOf(partway("a"), nextUp("b"), partway("c"))
        val side = homeBoardSide(items, hasSideColumn = false)
        assertTrue(side.isEmpty)
        assertEquals(listOf("a", "c"), homeContinueWatchingRowItems(items, side).map { it.parentMetaId })
    }

    // ---- Movies' Up next (Home design "Movies · first screen")

    private fun film(id: String, type: String = "movie", released: String? = "2015") =
        LibraryItem(id = id, type = type, name = id, releaseInfo = released, savedAtEpochMs = 0L)

    @Test
    fun moviesUpNextIsTheSaveListLessWatchedStartedAndUnreleasedFilms() {
        val list = LibrarySaveList(
            title = "Watchlist",
            items = listOf(
                film("revenant"),
                film("severance", type = "series"),
                film("watched"),
                film("partway"),
                film("next-year", released = "2027"),
                film("next-week", released = "2026-12-08"),
                film("enders-game", released = "2013-11-01"),
            ),
            isLoaded = true,
        )
        val films = homeSavedFilms(
            saveList = list,
            continueWatching = listOf(partway("partway")),
            watchedKeys = setOf(watchedItemKey("movie", "watched")),
            todayIsoDate = "2026-12-01",
        )
        assertEquals(listOf("revenant", "enders-game"), films.map { it.item.id })
        assertEquals(listOf("Watchlist", "Watchlist"), films.map { it.listTitle })
    }

    @Test
    fun aThousandFilmWatchlistShowsOnlyTheFirstFive() {
        val list = LibrarySaveList(title = "Watchlist", items = List(1000) { film("f$it") }, isLoaded = true)
        val films = homeSavedFilms(list, emptyList(), emptySet(), "2026-12-01")
        assertEquals(listOf("f0", "f1", "f2", "f3", "f4"), films.map { it.item.id })
        // For you takes the first three, after its episodes; skipped films don't use up the cap.
        val forYou = homeSavedFilms(list, listOf(partway("f0")), emptySet(), "2026-12-01", limit = HOME_FOR_YOU_UP_NEXT_FILMS)
        assertEquals(listOf("f1", "f2", "f3"), forYou.map { it.item.id })
    }

    @Test
    fun nuviosOwnLibraryHasNoListTitle() {
        val films = homeSavedFilms(LibrarySaveList(title = null, items = listOf(film("a")), isLoaded = true), emptyList(), emptySet(), "2026-12-01")
        assertEquals(listOf(null), films.map { it.listTitle })
    }

    @Test
    fun aFilmOutThisYearWithOnlyAYearCountsAsReleased() {
        assertTrue(film("x", released = "2026").isReleasedBy("2026-12-01"))
        assertFalse(film("x", released = "2026-12-02").isReleasedBy("2026-12-01"))
        assertTrue(film("x", released = null).isReleasedBy("2026-12-01"))
    }

    @Test
    fun savedFilmsAloneFillUpNext() {
        val side = HomeBoardSide(resume = null, upNext = emptyList(), savedFilms = listOf(HomeSavedFilm(film("a"), "Watchlist")))
        assertTrue(side.hasUpNext)
        assertFalse(side.isEmpty)
    }
}
