package com.nuvio.app.features.favorites

import com.nuvio.app.features.tracking.TrackingExternalIds
import com.nuvio.app.features.tracking.TrackingFavoriteEntry
import com.nuvio.app.features.tracking.TrackingMediaKind
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoritesModelsTest {
    private fun title(name: String, kind: TrackingMediaKind, rank: Int, listed: Long, id: Long = rank.toLong() + if (kind == TrackingMediaKind.MOVIE) 0 else 100, rating: Double? = null): FavoriteTitle {
        val entry = TrackingFavoriteEntry(
            kind = kind, title = name, year = 2000 + rank, ids = TrackingExternalIds(imdb = "tt$id"),
            listItemId = id, rank = rank, listedAtEpochMs = listed, rating = rating,
        )
        return FavoriteTitle(entry, entry.toPreview())
    }

    private val interstellar = title("Interstellar", TrackingMediaKind.MOVIE, 1, 10)
    private val darkKnight = title("The Dark Knight", TrackingMediaKind.MOVIE, 2, 30)
    private val godfather = title("The Godfather", TrackingMediaKind.MOVIE, 3, 20)
    private val robot = title("Mr. Robot", TrackingMediaKind.SHOW, 1, 40)
    private val silo = title("Silo", TrackingMediaKind.SHOW, 2, 5)
    private val all = listOf(godfather, silo, interstellar, robot, darkKnight)

    @Test
    fun `films and shows filter the one ranked list`() {
        assertEquals(listOf(interstellar, darkKnight, godfather), sortedFavorites(all, FavoritesFilter.Films, FavoritesSort.Rank))
        assertEquals(listOf(robot, silo), sortedFavorites(all, FavoritesFilter.Shows, FavoritesSort.Rank))
    }

    @Test
    fun `all by rank follows the tracker's order, newer favorite first on a tie`() {
        assertEquals(listOf(robot, interstellar, darkKnight, silo, godfather), sortedFavorites(all, FavoritesFilter.All, FavoritesSort.Rank))
    }

    @Test
    fun `reorder ids cover films and shows together`() {
        val ranked = sortedFavorites(all, FavoritesFilter.All, FavoritesSort.Rank)
        assertEquals(listOf(3L, 101L, 1L, 2L, 102L), reorderedIds(ranked, godfather, 0))
    }

    @Test
    fun `recently added sorts by when it was favorited`() {
        assertEquals(listOf(robot, darkKnight, godfather, interstellar, silo), sortedFavorites(all, FavoritesFilter.All, FavoritesSort.Added))
    }

    @Test
    fun `people filter lists no titles`() {
        assertEquals(emptyList(), sortedFavorites(all, FavoritesFilter.People, FavoritesSort.Rank))
    }

    @Test
    fun `moving a favorite gives the full new order of list item ids`() {
        val films = sortedFavorites(all, FavoritesFilter.Films, FavoritesSort.Rank)
        assertEquals(listOf(3L, 1L, 2L), reorderedIds(films, godfather, 0))
        assertEquals(listOf(2L, 3L, 1L), reorderedIds(films, interstellar, 5))
    }

    @Test
    fun `unwatched favorites leave out watched titles, newest favorite first`() {
        val watched = setOf(robot.preview.id)
        assertEquals(listOf(darkKnight, godfather, interstellar, silo), unwatchedFavorites(all) { it.id in watched })
    }

    @Test
    fun `a favorite opens by its IMDb id with the tracker's artwork`() {
        val preview = robot.preview
        assertEquals("tt101", preview.id)
        assertEquals("series", preview.type)
        assertEquals(1, preview.catalogRank)
    }
}
