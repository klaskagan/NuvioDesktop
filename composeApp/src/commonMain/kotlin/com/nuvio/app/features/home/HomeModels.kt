package com.nuvio.app.features.home

import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.details.MetaExternalRating

data class MetaPreview(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val banner: String? = null,
    val logo: String? = null,
    val posterShape: PosterShape = PosterShape.Poster,
    val description: String? = null,
    val releaseInfo: String? = null,
    val rawReleaseDate: String? = null,
    val popularity: Double? = null,
    val sortRating: Double? = null,
    val canonicalMediaKey: String? = null,
    val voteCount: Int? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    val rawPosterUrl: String? = null,
    val landscapePoster: String? = null,
    val rawLandscapePosterUrl: String? = null,
    val calendarCard: com.nuvio.app.features.trakt.CalendarCard? = null,
    val runtime: String? = null,
    val status: String? = null,
    val ageRating: String? = null,
    val language: String? = null,
    val externalRatings: List<MetaExternalRating> = emptyList(),
    val catalogRank: Int? = null,
    val alternateIds: Set<String> = emptySet(),
    /** TMDB genre ids from a discover result (names via [rememberTmdbGenreNames]), empty elsewhere. */
    val tmdbGenreIds: List<Int> = emptyList(),
)

fun MetaPreview.stableKey(): String = calendarCard?.key ?: "$type:$id"

enum class PosterShape {
    Poster,
    Square,
    Landscape,
}

data class HomeCatalogSection(
    val key: String,
    val title: String,
    val subtitle: String,
    val addonName: String,
    val target: CatalogTarget,
    val items: List<MetaPreview>,
    val availableItemCount: Int = items.size,
    val hasMore: Boolean = false,
    val canExpand: Boolean = true,
    val calendarState: com.nuvio.app.features.trakt.CalendarState? = null,
)

fun HomeCatalogSection.canOpenCatalog(previewLimit: Int): Boolean =
    canExpand && (availableItemCount > previewLimit || hasMore)

data class HomeUiState(
    val isLoading: Boolean = false,
    val heroItems: List<MetaPreview> = emptyList(),
    /** Desktop Home tabs: hero titles for Movies and Shows, from their own hero catalogs. */
    val movieHeroItems: List<MetaPreview> = emptyList(),
    val showHeroItems: List<MetaPreview> = emptyList(),
    val sections: List<HomeCatalogSection> = emptyList(),
    val errorMessage: String? = null,
    /** Keys of the catalogs whose request failed and that have nothing older to show. */
    val failedCatalogKeys: Set<String> = emptySet(),
)

/** The hero a tab shows: its own pool, or For you's while that pool is empty or the tab has none. */
internal fun HomeUiState.heroItemsFor(tab: HomeTab): List<MetaPreview> = when (tab) {
    HomeTab.Movies -> movieHeroItems.ifEmpty { heroItems }
    HomeTab.Shows -> showHeroItems.ifEmpty { heroItems }
    HomeTab.ForYou, HomeTab.MyLists -> heroItems
}

internal fun shouldShowInitialHomeLoading(
    hasRenderableHomeRows: Boolean,
    addonManifestsLoading: Boolean,
    homeCatalogLoading: Boolean,
): Boolean = !hasRenderableHomeRows && (addonManifestsLoading || homeCatalogLoading)

internal fun shouldShowHomeHeroSlot(
    heroEnabled: Boolean,
    hasHeroItems: Boolean,
    isResolvingHeroSources: Boolean,
    hasRenderableHomeRows: Boolean,
): Boolean = heroEnabled && (hasHeroItems || isResolvingHeroSources || hasRenderableHomeRows)

internal data class CatalogRequest(
    val addon: ManagedAddon,
    val catalogId: String,
    val catalogName: String,
    val type: String,
    val supportsPagination: Boolean,
)
