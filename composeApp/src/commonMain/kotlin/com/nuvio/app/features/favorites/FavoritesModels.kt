package com.nuvio.app.features.favorites

import com.nuvio.app.features.details.PersonDetail
import com.nuvio.app.features.details.creditDate
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.tracking.TrackingFavoriteEntry
import com.nuvio.app.features.tracking.TrackingFavoritePerson
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingProviderId
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Which favorites the page shows (the filter row's All · Films · Shows · People). */
enum class FavoritesFilter { All, Films, Shows, People }

/** Sort for titles; [Rank] needs a source that keeps a rank. */
enum class FavoritesSort { Rank, Added, Title, Release, Rating }

/** One favorite title with the card the page draws. */
data class FavoriteTitle(
    val entry: TrackingFavoriteEntry,
    val preview: MetaPreview,
)

/** One favorite person, filled in from TMDB when the tracker sends only an id. */
data class FavoritePersonCard(
    val person: TrackingFavoritePerson,
    val name: String,
    val photo: String?,
    /** Two known-for titles ("Severance · Parks and Recreation"). */
    val knownFor: String?,
    /** Their next release within six months, or their newest one, for the chip. */
    val next: FromPeopleCard?,
    val detail: PersonDetail? = null,
)

/** A title on the From your people row, with who it is for and why. */
data class FromPeopleCard(
    val preview: MetaPreview,
    val personName: String,
    val personPhoto: String?,
    val reason: FromPeopleReason,
    val date: LocalDate? = null,
)

enum class FromPeopleReason { New, ComingSoon, StartWith }

data class FavoritesUiState(
    val profileId: Int? = null,
    val titlesSource: TrackingProviderId? = null,
    val peopleSource: TrackingProviderId? = null,
    val canRank: Boolean = false,
    val canNote: Boolean = false,
    val titlesLoading: Boolean = false,
    val peopleLoading: Boolean = false,
    val titlesError: Boolean = false,
    val peopleError: Boolean = false,
    val titles: List<FavoriteTitle> = emptyList(),
    val people: List<FavoritePersonCard> = emptyList(),
    val fromPeople: List<FromPeopleCard> = emptyList(),
    val loaded: Boolean = false,
) {
    val available: Boolean get() = titlesSource != null || peopleSource != null
    val isLoading: Boolean get() = !loaded && (titlesLoading || peopleLoading)
}

/** The card for a favorite: the app's content id (IMDb, else tmdb:…) and the tracker's artwork. */
internal fun TrackingFavoriteEntry.toPreview(): MetaPreview {
    val type = if (kind == TrackingMediaKind.MOVIE) "movie" else "series"
    val id = ids.imdb?.takeIf { it.isNotBlank() }
        ?: ids.tmdb?.let { "tmdb:$it" }
        ?: ids.trakt?.let { "trakt:$it" }
        ?: "$type:${title.lowercase()}:${year ?: 0}"
    return MetaPreview(
        id = id,
        type = type,
        name = title,
        poster = poster,
        banner = backdrop,
        logo = logo,
        description = overview,
        releaseInfo = year?.toString(),
        imdbRating = rating?.let { ((it * 10).toInt() / 10.0).toString() },
        sortRating = rating,
        genres = genres,
        catalogRank = rank,
        alternateIds = setOfNotNull(ids.imdb, ids.tmdb?.let { "tmdb:$it" }, ids.trakt?.let { "trakt:$it" }),
    )
}

/** Titles in [filter] sorted by [sort]; rank is the tracker's one order across films and shows (Trakt ranks them as one list). */
internal fun sortedFavorites(titles: List<FavoriteTitle>, filter: FavoritesFilter, sort: FavoritesSort): List<FavoriteTitle> {
    val shown = when (filter) {
        FavoritesFilter.Films -> titles.filter { it.entry.kind == TrackingMediaKind.MOVIE }
        FavoritesFilter.Shows -> titles.filter { it.entry.kind != TrackingMediaKind.MOVIE }
        FavoritesFilter.People -> emptyList()
        FavoritesFilter.All -> titles
    }
    return when (sort) {
        FavoritesSort.Rank -> shown.sortedWith(compareBy({ it.entry.rank ?: Int.MAX_VALUE }, { -(it.entry.listedAtEpochMs ?: 0L) }))
        FavoritesSort.Added -> shown.sortedByDescending { it.entry.listedAtEpochMs ?: 0L }
        FavoritesSort.Title -> shown.sortedBy { it.entry.title.lowercase() }
        FavoritesSort.Release -> shown.sortedByDescending { it.entry.year ?: 0 }
        FavoritesSort.Rating -> shown.sortedByDescending { it.entry.rating ?: 0.0 }
    }
}

/** Your top 10: the highest ranked favorites. */
internal fun topFavorites(titles: List<FavoriteTitle>, limit: Int = 10): List<FavoriteTitle> =
    sortedFavorites(titles, FavoritesFilter.All, FavoritesSort.Rank).take(limit)

/** Unwatched favorites: shows not finished and films not seen, newest favorite first. */
internal fun unwatchedFavorites(titles: List<FavoriteTitle>, isWatched: (MetaPreview) -> Boolean): List<FavoriteTitle> =
    titles.filterNot { isWatched(it.preview) }.sortedByDescending { it.entry.listedAtEpochMs ?: 0L }

/**
 * The new order after moving [moved] to [toIndex] among [ordered] (every favorite in rank order):
 * the list item ids Trakt's reorder takes, first is #1. Trakt reorders the whole list at once, so
 * [ordered] must hold films and shows together.
 */
internal fun reorderedIds(ordered: List<FavoriteTitle>, moved: FavoriteTitle, toIndex: Int): List<Long> {
    val list = ordered.toMutableList()
    val from = list.indexOfFirst { it.entry.listItemId == moved.entry.listItemId }
    if (from < 0) return list.mapNotNull { it.entry.listItemId }
    val item = list.removeAt(from)
    list.add(toIndex.coerceIn(0, list.size), item)
    return list.mapNotNull { it.entry.listItemId }
}

/**
 * What a favorite person has for you: their newest release (within 60 days) first, then their next
 * one within six months, then a released title of theirs to start with.
 */
internal fun personPick(
    person: PersonDetail,
    today: LocalDate,
    comingSoon: MetaPreview?,
    startWith: MetaPreview?,
): Pair<MetaPreview, FromPeopleReason>? {
    val recentFrom = today.minus(DatePeriod(days = 60))
    val newest = (person.movieCredits + person.tvCredits)
        .filter { m -> m.creditDate()?.let { it in recentFrom..today } == true }
        .maxByOrNull { it.creditDate()!! }
    return when {
        newest != null -> newest to FromPeopleReason.New
        comingSoon != null -> comingSoon to FromPeopleReason.ComingSoon
        startWith != null -> startWith to FromPeopleReason.StartWith
        else -> null
    }
}

/** The From your people row: one title per person, new first, then coming soon, then start with; no repeats. */
internal fun fromYourPeople(cards: List<FromPeopleCard>, limit: Int = 12): List<FromPeopleCard> =
    cards.distinctBy { it.preview.stableKey() }
        .sortedBy { it.reason.ordinal }
        .take(limit)
