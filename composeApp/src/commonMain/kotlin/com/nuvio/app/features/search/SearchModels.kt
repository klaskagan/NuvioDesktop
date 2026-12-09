package com.nuvio.app.features.search

import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.HomeCatalogSection

enum class SearchEmptyStateReason {
    NoActiveAddons,
    NoSearchCatalogs,
    NoResults,
    RequestFailed,
}

/**
 * Narrows a search to one kind of title before it is sent. Shows is everything that isn't a movie,
 * the same split as Search's Movies and Shows tabs.
 */
enum class SearchTitleType {
    Movies, Shows;

    fun matches(type: String): Boolean = type.equals("movie", ignoreCase = true) == (this == Movies)
}

data class SearchPerson(
    val tmdbId: Int,
    val name: String,
    val profilePhoto: String? = null,
    val department: String? = null,
    val popularity: Double? = null,
    val originalName: String? = null,
    /** Total TMDB vote count of the person's known-for titles; zero marks an empty same-name stub. */
    val knownForVotes: Int = 0,
    /** Up to three titles TMDB lists the person as known for. */
    val knownForTitles: List<String> = emptyList(),
) {
    val isDirector: Boolean
        get() = department.equals("Directing", ignoreCase = true)
}

data class SearchUiState(
    val isLoading: Boolean = false,
    /** Merged, deduplicated and relevance-ranked movie/series results from every provider. */
    val results: List<MetaPreview> = emptyList(),
    val people: List<SearchPerson> = emptyList(),
    /** Full details (bio, birth) of the top person; fetched anyway for their filmography. */
    val featuredPerson: com.nuvio.app.features.details.PersonDetail? = null,
    val emptyStateReason: SearchEmptyStateReason? = null,
    val errorMessage: String? = null,
    /** Results found but hidden by "Hide unplayable results"; lets an empty search say so instead of "no matches". */
    val hiddenUnplayableCount: Int = 0,
) {
    val hasContent: Boolean
        get() = results.isNotEmpty() || people.isNotEmpty()
}

enum class DiscoverEmptyStateReason {
    NoActiveAddons,
    NoDiscoverCatalogs,
    NoResults,
    RequestFailed,
}

data class DiscoverCatalogOption(
    val key: String,
    val addonName: String,
    val manifestUrl: String,
    val type: String,
    val catalogId: String,
    val catalogName: String,
    val genreOptions: List<String> = emptyList(),
    val genreRequired: Boolean = false,
    val supportsPagination: Boolean = false,
    val server: CatalogTarget.Server? = null,
)

data class DiscoverUiState(
    val typeOptions: List<String> = emptyList(),
    val selectedType: String? = null,
    val catalogOptions: List<DiscoverCatalogOption> = emptyList(),
    val selectedCatalogKey: String? = null,
    val selectedGenre: String? = null,
    val items: List<MetaPreview> = emptyList(),
    val isLoading: Boolean = false,
    val nextSkip: Int? = null,
    val consecutiveDuplicatePages: Int = 0,
    val emptyStateReason: DiscoverEmptyStateReason? = null,
    val errorMessage: String? = null,
) {
    val selectedCatalog: DiscoverCatalogOption?
        get() = catalogOptions.firstOrNull { it.key == selectedCatalogKey }

    val genreOptions: List<String>
        get() = selectedCatalog?.let { if(it.key.startsWith("go3:")) com.nuvio.app.features.go3.Go3Catalog.filters(it.catalogId) else it.genreOptions }.orEmpty()

    val canLoadMore: Boolean
        get() = nextSkip != null
}
