package com.nuvio.app.features.search

import com.nuvio.app.features.collection.TmdbCollectionSourceResolver
import com.nuvio.app.features.collection.seasonalKeywordIds
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.lang_english
import nuvio.composeapp.generated.resources.lang_french
import nuvio.composeapp.generated.resources.lang_hindi
import nuvio.composeapp.generated.resources.lang_japanese
import nuvio.composeapp.generated.resources.lang_korean
import nuvio.composeapp.generated.resources.lang_spanish
import nuvio.composeapp.generated.resources.search_discovery_alien_invasion
import nuvio.composeapp.generated.resources.search_discovery_cozy_mystery
import nuvio.composeapp.generated.resources.search_discovery_cyberpunk
import nuvio.composeapp.generated.resources.search_discovery_dark_comedy
import nuvio.composeapp.generated.resources.search_discovery_dystopia
import nuvio.composeapp.generated.resources.search_discovery_feel_good
import nuvio.composeapp.generated.resources.search_discovery_found_footage
import nuvio.composeapp.generated.resources.search_discovery_haunted_house
import nuvio.composeapp.generated.resources.search_discovery_heist
import nuvio.composeapp.generated.resources.search_discovery_post_apocalyptic
import nuvio.composeapp.generated.resources.search_discovery_romantic_comedy
import nuvio.composeapp.generated.resources.search_discovery_sitcom
import nuvio.composeapp.generated.resources.search_discovery_slasher
import nuvio.composeapp.generated.resources.search_discovery_space_travel
import nuvio.composeapp.generated.resources.search_discovery_time_travel
import nuvio.composeapp.generated.resources.search_discovery_vampires
import nuvio.composeapp.generated.resources.search_discovery_zombies
import nuvio.composeapp.generated.resources.tmdb_genre_action
import nuvio.composeapp.generated.resources.tmdb_genre_adventure
import nuvio.composeapp.generated.resources.tmdb_genre_animation
import nuvio.composeapp.generated.resources.tmdb_genre_comedy
import nuvio.composeapp.generated.resources.tmdb_genre_crime
import nuvio.composeapp.generated.resources.tmdb_genre_documentary
import nuvio.composeapp.generated.resources.tmdb_genre_drama
import nuvio.composeapp.generated.resources.tmdb_genre_family
import nuvio.composeapp.generated.resources.tmdb_genre_fantasy
import nuvio.composeapp.generated.resources.tmdb_genre_horror
import nuvio.composeapp.generated.resources.tmdb_genre_mystery
import nuvio.composeapp.generated.resources.tmdb_genre_romance
import nuvio.composeapp.generated.resources.tmdb_genre_science_fiction
import nuvio.composeapp.generated.resources.tmdb_genre_thriller
import nuvio.composeapp.generated.resources.tmdb_genre_western
import org.jetbrains.compose.resources.StringResource

/** [Network] is a TV network's page (Details' network logos): shows only, there is no film query for it. */
internal enum class DiscoveryKind { Provider, Genre, Subgenre, Mood, Decade, Language, Studio, Network, Recent }

internal data class SearchDiscovery(
    val kind: DiscoveryKind,
    val name: String,
    val value: String = "",
    val televisionValue: String = value,
    val keywordId: Int? = null,
    val televisionKeywordId: Int? = keywordId,
    /** The chip's localized name; null keeps [name] (service, studio and network names, decades). */
    val labelRes: StringResource? = null,
) {
    suspend fun filters(television: Boolean, country: String?, today: LocalDate): Map<String, String>? {
        val startDate = if (television) "first_air_date" else "primary_release_date"
        return when (kind) {
            DiscoveryKind.Provider -> mapOf(
                "with_watch_providers" to value,
                "watch_region" to (country ?: return null),
                "with_watch_monetization_types" to "flatrate",
            )
            DiscoveryKind.Genre -> {
                val genre = if (television) televisionValue else value
                if (genre.isBlank()) return null
                buildMap {
                    put("with_genres", genre)
                    (if (television) televisionKeywordId else keywordId)?.let {
                        put("with_keywords", it.toString())
                    }
                }
            }
            DiscoveryKind.Subgenre, DiscoveryKind.Mood -> {
                val resolvedKeywordId = keywordId ?: discoveryKeywordId(value)
                buildMap {
                    put("with_keywords", resolvedKeywordId.toString())
                    if (kind == DiscoveryKind.Mood) put("with_genres", televisionValue)
                }
            }
            DiscoveryKind.Decade -> mapOf("$startDate.gte" to "$value-01-01", "$startDate.lte" to "${value.toInt() + 9}-12-31")
            DiscoveryKind.Language -> mapOf("with_original_language" to value)
            DiscoveryKind.Studio -> mapOf("with_companies" to value)
            DiscoveryKind.Network -> if (television) mapOf("with_networks" to value) else null
            DiscoveryKind.Recent -> mapOf(
                "$startDate.gte" to recentDiscoveryStart(today).toString(),
                "$startDate.lte" to today.toString(),
                "sort_by" to "$startDate.desc",
            )
        }
    }
}

private suspend fun discoveryKeywordId(keyword: String): Int =
    seasonalKeywordIds[keyword] ?: TmdbCollectionSourceResolver.searchKeywords(keyword).entries
        .firstOrNull { it.value.equals(keyword, ignoreCase = true) }?.key
        ?: error("TMDB keyword unavailable: $keyword")

internal fun discoveryToday() = LocalDate.parse(CurrentDateProvider.todayIsoDate())
internal fun recentDiscoveryStart(today: LocalDate) = today.minus(DatePeriod(days = 29))

private fun discovery(
    kind: DiscoveryKind,
    name: String,
    value: String,
    vararg aliases: String,
    televisionValue: String = value,
    keywordId: Int? = null,
    televisionKeywordId: Int? = keywordId,
    label: StringResource? = null,
) = (listOf(name.lowercase()) + aliases) to SearchDiscovery(
    kind, name, value, televisionValue, keywordId, televisionKeywordId, label,
)

private val discoveryAliases = listOf(
    discovery(DiscoveryKind.Provider, "Apple TV", "350", "apple", "apple tv+", "apple tv plus"),
    discovery(DiscoveryKind.Provider, "Netflix", "8"),
    discovery(DiscoveryKind.Provider, "Disney+", "337", "disney", "disney plus"),
    discovery(DiscoveryKind.Provider, "Prime Video", "9|119", "prime", "amazon prime", "amazon prime video"),
    discovery(DiscoveryKind.Provider, "Hulu", "15"),
    discovery(DiscoveryKind.Provider, "HBO Max", "1899", "max", "hbo"),
    discovery(DiscoveryKind.Provider, "Paramount+", "531", "paramount plus"),
    discovery(DiscoveryKind.Provider, "Peacock", "386"),
    discovery(DiscoveryKind.Provider, "Crunchyroll", "283"),
    discovery(DiscoveryKind.Provider, "Discovery+", "520|524", "discovery", "discovery plus"),
    discovery(DiscoveryKind.Genre, "Comedy", "35", label = Res.string.tmdb_genre_comedy),
    discovery(DiscoveryKind.Genre, "Romantic comedy", "35,10749", "romcom", "rom-com", televisionValue = "35", televisionKeywordId = seasonalKeywordIds.getValue("romance"), label = Res.string.search_discovery_romantic_comedy),
    discovery(DiscoveryKind.Genre, "Dark comedy", "35", "black comedy", keywordId = 10123, label = Res.string.search_discovery_dark_comedy),
    discovery(DiscoveryKind.Genre, "Sitcom", "", "sitcoms", televisionValue = "35", keywordId = 193171, label = Res.string.search_discovery_sitcom),
    discovery(DiscoveryKind.Genre, "Drama", "18", label = Res.string.tmdb_genre_drama),
    discovery(DiscoveryKind.Genre, "Action", "28", televisionValue = "10759", label = Res.string.tmdb_genre_action),
    discovery(DiscoveryKind.Genre, "Adventure", "12", televisionValue = "10759", label = Res.string.tmdb_genre_adventure),
    discovery(DiscoveryKind.Genre, "Animation", "16", label = Res.string.tmdb_genre_animation),
    discovery(DiscoveryKind.Genre, "Documentary", "99", "documentaries", label = Res.string.tmdb_genre_documentary),
    discovery(DiscoveryKind.Genre, "Crime", "80", label = Res.string.tmdb_genre_crime),
    discovery(DiscoveryKind.Genre, "Family", "10751", label = Res.string.tmdb_genre_family),
    discovery(DiscoveryKind.Genre, "Fantasy", "14", televisionValue = "10765", label = Res.string.tmdb_genre_fantasy),
    discovery(DiscoveryKind.Genre, "Science fiction", "878", "sci-fi", "scifi", televisionValue = "10765", label = Res.string.tmdb_genre_science_fiction),
    discovery(DiscoveryKind.Genre, "Horror", "27", televisionValue = "", label = Res.string.tmdb_genre_horror),
    discovery(DiscoveryKind.Genre, "Thriller", "53", televisionValue = "", label = Res.string.tmdb_genre_thriller),
    discovery(DiscoveryKind.Genre, "Romance", "10749", televisionValue = "", label = Res.string.tmdb_genre_romance),
    discovery(DiscoveryKind.Genre, "Mystery", "9648", label = Res.string.tmdb_genre_mystery),
    discovery(DiscoveryKind.Genre, "Western", "37", label = Res.string.tmdb_genre_western),
    discovery(DiscoveryKind.Subgenre, "Time travel", "time travel", "time-travel", label = Res.string.search_discovery_time_travel),
    discovery(DiscoveryKind.Subgenre, "Alien invasion", "alien invasion", "aliens", keywordId = 14909, label = Res.string.search_discovery_alien_invasion),
    discovery(DiscoveryKind.Subgenre, "Space travel", "space travel", "outer space", label = Res.string.search_discovery_space_travel),
    discovery(DiscoveryKind.Subgenre, "Cyberpunk", "cyberpunk", keywordId = 12190, label = Res.string.search_discovery_cyberpunk),
    discovery(DiscoveryKind.Subgenre, "Post-apocalyptic", "post-apocalyptic future", "post apocalypse", keywordId = 4458, label = Res.string.search_discovery_post_apocalyptic),
    discovery(DiscoveryKind.Subgenre, "Dystopia", "dystopia", "dystopian", label = Res.string.search_discovery_dystopia),
    discovery(DiscoveryKind.Subgenre, "Heist", "heist", "heists", keywordId = 10051, label = Res.string.search_discovery_heist),
    discovery(DiscoveryKind.Subgenre, "Zombies", "zombie", "zombie", label = Res.string.search_discovery_zombies),
    discovery(DiscoveryKind.Subgenre, "Haunted house", "haunted house", label = Res.string.search_discovery_haunted_house),
    discovery(DiscoveryKind.Subgenre, "Found footage", "found footage", label = Res.string.search_discovery_found_footage),
    discovery(DiscoveryKind.Subgenre, "Slasher", "slasher", label = Res.string.search_discovery_slasher),
    discovery(DiscoveryKind.Subgenre, "Vampires", "vampire", "vampire", label = Res.string.search_discovery_vampires),
    discovery(DiscoveryKind.Mood, "Feel-good", "friendship", "feel good", televisionValue = "35|10751", label = Res.string.search_discovery_feel_good),
    discovery(DiscoveryKind.Mood, "Cozy mystery", "small town", "cosy mystery", televisionValue = "9648", label = Res.string.search_discovery_cozy_mystery),
    discovery(DiscoveryKind.Language, "Korean", "ko", label = Res.string.lang_korean),
    discovery(DiscoveryKind.Language, "Japanese", "ja", label = Res.string.lang_japanese),
    discovery(DiscoveryKind.Language, "French", "fr", label = Res.string.lang_french),
    discovery(DiscoveryKind.Language, "Spanish", "es", label = Res.string.lang_spanish),
    discovery(DiscoveryKind.Language, "Hindi", "hi", label = Res.string.lang_hindi),
    discovery(DiscoveryKind.Language, "English", "en", label = Res.string.lang_english),
    discovery(DiscoveryKind.Studio, "Pixar", "3"),
    discovery(DiscoveryKind.Studio, "Disney", "2|6125", "walt disney"),
    discovery(DiscoveryKind.Recent, "New releases", "", "recent releases"),
) + (1900..discoveryToday().year step 10).map { year ->
    val short = "${year % 100}".padStart(2, '0')
    discovery(DiscoveryKind.Decade, "${year}s", year.toString(), "${short}s", "${short}’s", "${short}'s")
}

internal fun searchDiscoverySuggestions(query: String): List<SearchDiscovery> {
    val normalized = query.trim().lowercase().replace(Regex("\\s+"), " ")
    val exact = discoveryAliases.filter { normalized in it.first }.map { it.second }
    if (normalized.length < 3) return exact
    val prefixes = discoveryAliases.filter { (aliases, _) -> aliases.any { it.startsWith(normalized) } }.map { it.second }
    val comedyVariants = if (prefixes.any { it.kind == DiscoveryKind.Genre && it.name == "Comedy" }) {
        discoveryAliases.map { it.second }.filter { it.kind == DiscoveryKind.Genre && it.televisionKeywordId != null }
    } else emptyList()
    val relatedSubgenres = when {
        prefixes.any { it.kind == DiscoveryKind.Genre && it.name == "Science fiction" } ->
            setOf("time travel", "alien invasion", "space travel", "cyberpunk", "post-apocalyptic future", "dystopia")
        prefixes.any { it.kind == DiscoveryKind.Genre && it.name == "Horror" } ->
            setOf("zombie", "haunted house", "found footage", "slasher", "vampire")
        else -> emptySet()
    }
    val related = discoveryAliases.map { it.second }.filter {
        it.kind == DiscoveryKind.Subgenre && it.value in relatedSubgenres
    }
    return (exact + prefixes + comedyVariants + related).distinct().take(8)
}

/**
 * Orderings for a tag page's carousels (desktop). Null keeps the tag's own ordering.
 * [Originals] is a service's own productions, which swaps the tag's filters (see [originalsFilters]).
 */
internal enum class SearchShelfSort { Originals, Popular, TopRated, New }

/** The provider tag for a service name or alias ("Apple TV+", "disney plus"); null for anything else. */
internal fun searchProviderDiscovery(name: String): SearchDiscovery? {
    val normalized = name.trim().lowercase()
    return discoveryAliases.firstOrNull { (aliases, tag) -> tag.kind == DiscoveryKind.Provider && normalized in aliases }?.second
}

internal const val SEARCH_SHELF_TOP_RATED_MIN_VOTES = 200
internal const val SEARCH_SHELF_NEW_DAYS = 90

/**
 * Applies a carousel ordering on top of a tag's own discover filters. Top rated needs a vote floor
 * (the same as the entity TOP_RATED rail) so obscure 10/10s don't lead; New keeps the last 90 days.
 */
internal fun Map<String, String>.withShelfSort(sort: SearchShelfSort?, television: Boolean, today: LocalDate): Map<String, String> {
    if (sort == null) return this
    val date = if (television) "first_air_date" else "primary_release_date"
    return this + when (sort) {
        SearchShelfSort.Originals, SearchShelfSort.Popular -> mapOf("sort_by" to "popularity.desc")
        SearchShelfSort.TopRated -> mapOf(
            "sort_by" to "vote_average.desc",
            "vote_count.gte" to SEARCH_SHELF_TOP_RATED_MIN_VOTES.toString(),
        )
        SearchShelfSort.New -> mapOf(
            "sort_by" to "$date.desc",
            "$date.gte" to today.minus(DatePeriod(days = SEARCH_SHELF_NEW_DAYS)).toString(),
            "$date.lte" to today.toString(),
        )
    }
}

internal suspend fun loadSearchDiscoveryMedium(
    television: Boolean,
    page: Int,
    discovery: SearchDiscovery,
    country: String?,
    today: LocalDate,
    sort: SearchShelfSort? = null,
) = (
    if (sort == SearchShelfSort.Originals) discovery.originalsFilters(television)
    else discovery.filters(television, country, today)
    )?.let { filters ->
    TmdbMetadataService.searchDiscoveryPage(television, page, filters.withShelfSort(sort, television, today))
}
