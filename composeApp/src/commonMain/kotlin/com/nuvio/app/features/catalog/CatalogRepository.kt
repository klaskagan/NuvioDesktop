package com.nuvio.app.features.catalog

import com.nuvio.app.core.i18n.userError
import com.nuvio.app.core.i18n.userMessage
import com.nuvio.app.core.poster.CustomPosterUrlRepository
import com.nuvio.app.core.poster.withCustomPosterUrls
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.TmdbCollectionSourceResolver
import com.nuvio.app.features.collection.findCollectionCatalog
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.collection.catalogRouteKey
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.servers.ServerCatalog
import com.nuvio.app.features.servers.serverMessage
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.filterReleasedItems
import com.nuvio.app.features.trakt.TraktPublicListSourceResolver
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

object CatalogRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var activeRequest: CatalogRequest? = null
    private val scrollPositions = linkedMapOf<CatalogRequest, CatalogScrollPosition>()

    fun load(
        target: CatalogTarget,
        force: Boolean = false,
    ) {
        val request = catalogRequest(target)
        if (!force && activeRequest == request && (_uiState.value.items.isNotEmpty() || _uiState.value.isLoading)) {
            return
        }
        activeRequest = request
        if (target is CatalogTarget.Library) {
            observeInternalLibrary(request)
            return
        }
        fetchPage(
            request = request,
            reset = true,
            forceRefresh = force,
        )
    }

    fun loadMore() {
        val request = activeRequest ?: return
        val current = _uiState.value
        if (current.isLoading || current.nextSkip == null) return
        fetchPage(
            request = request,
            reset = false,
            forceRefresh = false,
        )
    }

    fun clear() {
        activeJob?.cancel()
        activeRequest = null
        scrollPositions.clear()
        _uiState.value = CatalogUiState()
    }

    /**
     * A closed page's cleanup: drops [target]'s scroll position, and the shared state only while
     * [target] is still the catalog loaded. Back re-enters the page underneath (a library page under
     * the collection opened from it) before the closed page's cleanup runs, and clearing that page's
     * fresh load left it empty (NUVIO-BUG-175).
     */
    fun clear(target: CatalogTarget) {
        scrollPositions.keys.removeAll { it.target == target }
        if (activeRequest?.target != target) return
        activeJob?.cancel()
        activeRequest = null
        _uiState.value = CatalogUiState()
    }

    fun scrollPosition(
        target: CatalogTarget,
    ): CatalogScrollPosition =
        scrollPositions[catalogRequest(target)]
            ?: CatalogScrollPosition()

    fun saveScrollPosition(
        target: CatalogTarget,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
    ) {
        val request = catalogRequest(target)
        scrollPositions[request] = CatalogScrollPosition(
            firstVisibleItemIndex = firstVisibleItemIndex,
            firstVisibleItemScrollOffset = firstVisibleItemScrollOffset,
        )
    }

    private fun observeInternalLibrary(request: CatalogRequest) {
        activeJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
        )

        activeJob = scope.launch {
            try {
                val target = request.target as CatalogTarget.Library
                LibraryRepository.ensureLoaded()
                LibraryRepository.uiState.libraryCatalogStates(
                    target, LibraryRepository.uiState.libraryCatalogOrders(target),
                ).collect { state ->
                    if (activeRequest != request) return@collect
                    CustomPosterUrlRepository.ensureLoaded()
                    val posterPattern = CustomPosterUrlRepository.patternForScreen(
                        com.nuvio.app.core.poster.CustomPosterScreen.LIBRARY
                    )
                    _uiState.value = state.copy(
                        items = state.items.withCustomPosterUrls(posterPattern)
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (activeRequest != request) return@launch
                _uiState.value = CatalogUiState(
                    errorMessage = error.serverMessage() ?: error.userMessage() ?: getString(Res.string.catalog_load_failed),
                )
            }
        }
    }

    private fun fetchPage(
        request: CatalogRequest,
        reset: Boolean,
        forceRefresh: Boolean,
    ) {
        activeJob?.cancel()
        val current = _uiState.value
        val requestedSkip = if (reset) 0 else current.nextSkip ?: return

        _uiState.value = current.copy(
            items = if (reset) emptyList() else current.items,
            isLoading = true,
            nextSkip = if (reset) null else current.nextSkip,
            errorMessage = null,
        )

        activeJob = scope.launch {
            runCatching {
                fetchCatalogTargetPage(request.target, requestedSkip, forceRefresh)
                    .withUnreleasedFilter(request.hideUnreleasedContent)
            }.fold(
                onSuccess = { page ->
                    if (activeRequest != request) return@fold

                    val mergedItems = if (reset) {
                        dedupeCatalogItems(page.items)
                    } else {
                        mergeCatalogItems(_uiState.value.items, page.items)
                    }
                    val supportsPagination = request.target.supportsPagination || page.rawItemCount >= CATALOG_PAGE_SIZE
                    val loadedNewItems = reset || mergedItems.size > current.items.size
                    val paginationState = nextCatalogPaginationState(
                        supportsPagination = supportsPagination,
                        requestedSkip = requestedSkip,
                        page = page,
                        loadedNewItems = loadedNewItems,
                        consecutiveDuplicatePages = if (reset) 0 else current.consecutiveDuplicatePages,
                    )
                    CustomPosterUrlRepository.ensureLoaded()
                    val posterScreen = when (request.target) {
                        is CatalogTarget.Library -> com.nuvio.app.core.poster.CustomPosterScreen.LIBRARY
                        is CatalogTarget.CollectionSource -> com.nuvio.app.core.poster.CustomPosterScreen.COLLECTIONS
                        else -> com.nuvio.app.core.poster.CustomPosterScreen.HOME
                    }
                    val posterPattern = CustomPosterUrlRepository.patternForScreen(posterScreen)
                    _uiState.value = CatalogUiState(
                        items = mergedItems.withCustomPosterUrls(posterPattern),
                        isLoading = false,
                        nextSkip = paginationState.nextSkip,
                        consecutiveDuplicatePages = paginationState.consecutiveDuplicatePages,
                        errorMessage = null,
                    )
                },
                onFailure = { error ->
                    if (activeRequest != request) return@fold

                    _uiState.value = current.copy(
                        items = if (reset) emptyList() else current.items,
                        isLoading = false,
                        nextSkip = null,
                        errorMessage = error.serverMessage() ?: error.userMessage() ?: getString(Res.string.catalog_load_failed),
                    )
                },
            )
        }
    }

    private fun catalogRequest(target: CatalogTarget): CatalogRequest =
        CatalogRequest(
            target = target,
            hideUnreleasedContent = HomeCatalogSettingsRepository.snapshot().hideUnreleasedContent,
        )
}

/** One page of [target] at [skip] (a page number for TMDB and Trakt sources). Not for Library targets. */
internal suspend fun fetchCatalogTargetPage(
    target: CatalogTarget,
    skip: Int,
    forceRefresh: Boolean = false,
): CatalogPage = when (target) {
    is CatalogTarget.Addon -> fetchCatalogPage(
        manifestUrl = target.manifestUrl,
        type = target.contentType,
        catalogId = target.catalogId,
        genre = target.genre,
        skip = skip.takeIf { it > 0 },
        forceRefresh = forceRefresh,
    )
    is CatalogTarget.CollectionSource -> fetchCollectionSourcePage(target = target, skip = skip, forceRefresh = forceRefresh)
    is CatalogTarget.Seasonal -> com.nuvio.app.features.home.SeasonalSpotlightRepository.page(
        themeId = target.themeId,
        page = skip.takeIf { it > 0 } ?: 1,
    )
    is CatalogTarget.Server -> ServerCatalog.page(target, skip = skip)
    is CatalogTarget.Library -> userError(getString(Res.string.catalog_load_failed))
}

internal fun CatalogPage.withUnreleasedFilter(hideUnreleasedContent: Boolean): CatalogPage {
    if (!hideUnreleasedContent) return this
    val filteredItems = items.filterReleasedItems(CurrentDateProvider.todayIsoDate())
    return if (filteredItems.size == items.size) this else copy(items = filteredItems)
}

/** The collection source a [CatalogTarget.CollectionSource] row reads (with the service's regional variant). */
internal suspend fun resolveCollectionSource(target: CatalogTarget.CollectionSource): com.nuvio.app.features.collection.CollectionSource? {
    CollectionRepository.initialize()
    return CollectionRepository.getCollection(target.collectionId)
        ?.folders
        ?.firstOrNull { it.id == target.folderId }
        ?.resolvedSources
        ?.firstOrNull { it.catalogRouteKey() == target.sourceKey }
        ?.let { com.nuvio.app.features.collection.StreamingCollection.regionalSource(target.collectionId, target.folderId, it) }
}

private suspend fun fetchCollectionSourcePage(
    target: CatalogTarget.CollectionSource,
    skip: Int,
    forceRefresh: Boolean,
): CatalogPage {
    val source = resolveCollectionSource(target) ?: userError(getString(Res.string.catalog_load_failed))

    return when {
        source.isTmdb -> TmdbCollectionSourceResolver.resolve(source = source, page = skip.coerceAtLeast(1))
        source.isTrakt -> TraktPublicListSourceResolver.resolve(source = source, page = skip.coerceAtLeast(1))
        else -> {
            val catalogSource = source.addonCatalogSource() ?: userError(getString(Res.string.catalog_load_failed))
            val resolved = AddonRepository.uiState.value.addons.findCollectionCatalog(catalogSource)
                ?: userError(getString(Res.string.catalog_load_failed))
            fetchCatalogPage(resolved.addon.manifestUrl, catalogSource.type, catalogSource.catalogId,
                genre = catalogSource.genre, skip = skip.takeIf { it > 0 }, forceRefresh = forceRefresh)
        }
    }
}

private data class CatalogRequest(
    val target: CatalogTarget,
    val hideUnreleasedContent: Boolean,
)
