package com.nuvio.app.features.collection

import nuvio.composeapp.generated.resources.catalog_load_failed
import com.nuvio.app.core.i18n.localizedString
import com.nuvio.app.core.i18n.userMessage
import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.CATALOG_PAGE_SIZE
import com.nuvio.app.features.catalog.CatalogPage
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.catalog.mergeCatalogItems
import com.nuvio.app.features.catalog.nextCatalogPaginationState
import com.nuvio.app.features.catalog.supportsPagination
import com.nuvio.app.core.poster.withCustomPosterUrls
import com.nuvio.app.core.i18n.localizedMediaTypeLabel
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.filterReleasedItems
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.trakt.TraktPublicListSourceResolver
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.collections_folder_addon_not_found
import nuvio.composeapp.generated.resources.collections_folder_trakt_movie_list
import nuvio.composeapp.generated.resources.collections_folder_trakt_series_list
import nuvio.composeapp.generated.resources.collections_tab_all
import nuvio.composeapp.generated.resources.home_catalog_default_title
import org.jetbrains.compose.resources.getString

data class FolderTab(
    val label: String,
    val typeLabel: String = "",
    val source: CollectionSource? = null,
    val sourceKey: String? = null,
    val manifestUrl: String? = null,
    val type: String = "",
    val catalogId: String = "",
    val genre: String? = null,
    val supportsPagination: Boolean = false,
    val items: List<MetaPreview> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val nextSkip: Int? = null,
    val consecutiveDuplicatePages: Int = 0,
    val error: String? = null,
    val isAllTab: Boolean = false,
) {
    val canLoadMore: Boolean
        get() = supportsPagination && nextSkip != null
}

data class FolderDetailUiState(
    val folder: CollectionFolder? = null,
    val collectionTitle: String = "",
    val collectionId: String = "",
    val artworkFolder: CollectionFolder? = null,
    val viewMode: FolderViewMode = FolderViewMode.TABBED_GRID,
    val tabs: List<FolderTab> = emptyList(),
    val selectedTabIndex: Int = 0,
    val isLoading: Boolean = true,
    val showAllTab: Boolean = true,
    val seasonalGrid: SeasonalGridState? = null,
) {
    val selectedTab: FolderTab?
        get() = tabs.getOrNull(selectedTabIndex)

    val selectedTabCanLoadMore: Boolean
        get() {
            if (seasonalGrid != null && viewMode == FolderViewMode.TABBED_GRID) return seasonalGrid.hasMore && seasonalGrid.error == null
            val currentTab = selectedTab ?: return false
            return if (currentTab.isAllTab) {
                tabs.any { !it.isAllTab && it.canLoadMore }
            } else {
                currentTab.canLoadMore
            }
        }

    val selectedTabIsLoadingMore: Boolean
        get() {
            if (seasonalGrid != null && viewMode == FolderViewMode.TABBED_GRID) return seasonalGrid.isLoading
            val currentTab = selectedTab ?: return false
            return if (currentTab.isAllTab) {
                tabs.any { !it.isAllTab && it.isLoadingMore }
            } else {
                currentTab.isLoadingMore
            }
        }
}

object FolderDetailRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val log = Logger.withTag("FolderDetailRepository")

    private val _uiState = MutableStateFlow(FolderDetailUiState())
    val uiState: StateFlow<FolderDetailUiState> = _uiState.asStateFlow()

    private val loadJobs = mutableMapOf<Int, Job>()
    /** Addon tabs whose addon was found, so their titles were asked for. */
    private val requestedAddonTabs = mutableSetOf<Int>()
    private var activeCollectionId: String? = null
    private var activeFolderId: String? = null
    private var loadGeneration = 0
    private var gridGeneration = 0
    private var gridJob: Job? = null
    private var gridPager: SeasonalGridPager? = null
    private var activeShowCatalogType: Boolean? = null

    fun initialize(collectionId: String, folderId: String) {
        val current = _uiState.value
        val showCatalogType = HomeCatalogSettingsRepository.snapshot().showCatalogType
        if (
            activeCollectionId == collectionId &&
            activeFolderId == folderId &&
            activeShowCatalogType == showCatalogType &&
            current.folder?.id == folderId &&
            current.folder == CollectionRepository.getCollection(collectionId)?.folders?.firstOrNull { it.id == folderId } &&
            current.tabs.isNotEmpty()
        ) {
            val viewMode = CollectionRepository.getCollection(collectionId)?.folderViewMode ?: current.viewMode
            _uiState.update { it.copy(viewMode = viewMode) }
            if (current.seasonalGrid != null && viewMode == FolderViewMode.TABBED_GRID && gridPager == null) reloadSeasonalGrid()
            return
        }

        clear()
        activeCollectionId = collectionId
        activeFolderId = folderId
        activeShowCatalogType = showCatalogType

        val collection = CollectionRepository.getCollection(collectionId)
        if (collection == null) {
            _uiState.value = FolderDetailUiState(isLoading = false)
            return
        }

        val folder = collection.folders.find { it.id == folderId }
        if (folder == null) {
            _uiState.value = FolderDetailUiState(isLoading = false)
            return
        }

        // A source that names no catalog gets no tab. Left in, it shifted the sources after it onto each
        // other's tabs, and a folder with nothing else kept loading for good (NUVIO-BUG-197).
        val sources = folder.resolvedSources.filter { it.isTmdb || it.isTrakt || it.addonCatalogSource() != null }
        val showAll = collection.showAllTab && sources.size > 1
        val addons = AddonRepository.uiState.value.addons

        val tabs = buildList {
            if (showAll) {
                add(
                    FolderTab(
                        label = runBlocking { getString(Res.string.collections_tab_all) },
                        isAllTab = true,
                        isLoading = true,
                    ),
                )
            }
            sources.forEachIndexed { sourceIndex, source ->
                if (source.isTmdb) {
                    val mediaType = TmdbCollectionMediaType.fromString(source.mediaType)
                    val type = if (mediaType == TmdbCollectionMediaType.TV) "series" else "movie"
                    add(
                        FolderTab(
                            label = source.title?.takeIf { it.isNotBlank() } ?: "TMDB",
                            typeLabel = "TMDB",
                            source = source,
                            sourceKey = source.catalogRouteKey(),
                            type = type,
                            catalogId = tmdbCatalogId(source),
                            supportsPagination = source.tmdbSourceType !in setOf(
                                TmdbCollectionSourceType.COLLECTION.name,
                                TmdbCollectionSourceType.PERSON.name,
                                TmdbCollectionSourceType.DIRECTOR.name,
                            ),
                            isLoading = true,
                        ),
                    )
                } else if (source.isTrakt) {
                    val mediaType = TmdbCollectionMediaType.fromString(source.mediaType)
                    val type = if (mediaType == TmdbCollectionMediaType.TV) "series" else "movie"
                    val typeLabel = runBlocking {
                        getString(
                            if (mediaType == TmdbCollectionMediaType.TV) {
                                Res.string.collections_folder_trakt_series_list
                            } else {
                                Res.string.collections_folder_trakt_movie_list
                            },
                        )
                    }
                    add(
                        FolderTab(
                            label = source.title?.takeIf { it.isNotBlank() } ?: "Trakt",
                            typeLabel = typeLabel,
                            source = source,
                            sourceKey = source.catalogRouteKey(),
                            type = type,
                            catalogId = traktCatalogId(source),
                            supportsPagination = true,
                            isLoading = true,
                        ),
                    )
                } else {
                    val catalogSource = source.addonCatalogSource() ?: return@forEachIndexed
                    add(addonTab(source, catalogSource, addons.findCollectionCatalog(catalogSource), showCatalogType))
                }
            }
        }

        val artworkFolder = collection.artworkFolder(folder.id)
        // A seasonal theme only counts in a collection that shows configured artwork (Seasonal).
        // Anywhere else (an imported copy, say) the folder is an ordinary one: with a seasonal grid
        // but no artwork it matched no folder page and opened on the old layout (NUVIO-BUG-127).
        val seasonal = folder.seasonalThemeId != null && artworkFolder != null
        _uiState.value = FolderDetailUiState(
            folder = folder,
            collectionTitle = collection.title,
            collectionId = collection.id,
            artworkFolder = artworkFolder,
            viewMode = collection.folderViewMode,
            tabs = tabs,
            selectedTabIndex = 0,
            isLoading = true,
            showAllTab = showAll,
            seasonalGrid = if (seasonal) SeasonalGridState() else null,
        )

        if (seasonal && collection.folderViewMode == FolderViewMode.TABBED_GRID) reloadSeasonalGrid()

        // Load catalog data for each source
        sources.forEachIndexed { sourceIndex, source ->
            val tabIndex = if (showAll) sourceIndex + 1 else sourceIndex
            if (source.isTmdb || source.isTrakt) loadTabPage(tabIndex, reset = true)
        }
        resolveAddonTabs(addons)

        // If no sources, mark as done
        if (sources.isEmpty()) {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    private fun addonTab(
        source: CollectionSource,
        catalogSource: CollectionCatalogSource,
        resolved: ResolvedCollectionCatalog?,
        showCatalogType: Boolean,
    ): FolderTab {
        val typeLabel = localizedMediaTypeLabel(catalogSource.type)
        return FolderTab(
            label = folderCatalogTabLabel(
                catalogName = source.title?.takeIf { it.isNotBlank() } ?: resolved?.catalog?.name ?: catalogSource.catalogId,
                typeLabel = typeLabel,
                genre = catalogSource.genre,
                showCatalogType = showCatalogType,
                withType = { name, type ->
                    runBlocking { getString(Res.string.home_catalog_default_title, name, type) }
                },
            ),
            typeLabel = typeLabel,
            source = source,
            sourceKey = source.catalogRouteKey(),
            manifestUrl = resolved?.addon?.manifestUrl,
            type = catalogSource.type,
            catalogId = catalogSource.catalogId,
            genre = catalogSource.genre,
            supportsPagination = resolved?.catalog?.supportsPagination() == true,
            isLoading = true,
        )
    }

    /**
     * Loads the addon tabs whose addon is known now. The open page calls this for every addon change:
     * a page opened before the addons arrived kept its "addon not found" tabs for good (NUVIO-BUG-205).
     * A tab keeps loading while an addon is still on its way.
     */
    fun resolveAddonTabs(addons: List<ManagedAddon>) {
        val showCatalogType = activeShowCatalogType ?: return
        val addonOnItsWay = addons.any { it.enabled && it.manifest == null && it.isRefreshing }
        _uiState.value.tabs.forEachIndexed { index, tab ->
            val source = tab.source ?: return@forEachIndexed
            if (source.isTmdb || source.isTrakt || index in requestedAddonTabs) return@forEachIndexed
            val catalogSource = source.addonCatalogSource() ?: return@forEachIndexed
            val resolved = addons.findCollectionCatalog(catalogSource)
            when {
                resolved != null -> {
                    requestedAddonTabs += index
                    updateTab(index) { addonTab(source, catalogSource, resolved, showCatalogType) }
                    loadTabPage(index, reset = true)
                }
                addonOnItsWay -> updateTab(index) { it.copy(isLoading = true, error = null) }
                else -> {
                    val error = localizedString(Res.string.collections_folder_addon_not_found, catalogSource.addonId)
                    updateTab(index) { it.copy(isLoading = false, error = error) }
                }
            }
        }
    }

    fun selectTab(index: Int) {
        if (index !in _uiState.value.tabs.indices) return
        _uiState.update { it.copy(selectedTabIndex = index) }
        if (_uiState.value.seasonalGrid != null) reloadSeasonalGrid()
    }

    fun setSeasonalViewMode(mode: FolderViewMode) {
        val current = _uiState.value
        if (current.seasonalGrid == null) return
        val collection = CollectionRepository.getCollection(current.collectionId) ?: return
        CollectionRepository.updateCollection(collection.copy(viewMode = mode.name))
        _uiState.update { it.copy(viewMode = mode) }
        if (mode == FolderViewMode.TABBED_GRID && gridPager == null) reloadSeasonalGrid()
    }

    fun setSeasonalQuery(query: SeasonalGridQuery) {
        _uiState.update { it.copy(seasonalGrid = it.seasonalGrid?.copy(query = query)) }
        reloadSeasonalGrid()
    }

    fun retrySeasonalRows() {
        _uiState.value.tabs.forEachIndexed { index, tab -> if (!tab.isAllTab && tab.error != null) loadTabPage(index, reset = true) }
    }

    fun retrySeasonalGrid() = reloadSeasonalGrid()

    private fun reloadSeasonalGrid() {
        gridJob?.cancel()
        gridGeneration++
        val current = _uiState.value
        val grid = current.seasonalGrid ?: return
        val selected = current.selectedTab
        val sources = if (selected?.isAllTab == true) current.folder?.resolvedSources.orEmpty()
            else listOfNotNull(selected?.source)
        gridPager = SeasonalGridPager(sources, grid.query)
        _uiState.update { it.copy(seasonalGrid = it.seasonalGrid?.copy(items = emptyList(), error = null, hasMore = true, isLoading = false)) }
        loadSeasonalGridPage()
    }

    private fun loadSeasonalGridPage() {
        val grid = _uiState.value.seasonalGrid ?: return
        if (grid.isLoading || !grid.hasMore) return
        val pager = gridPager ?: return
        val generation = gridGeneration
        _uiState.update { it.copy(seasonalGrid = it.seasonalGrid?.copy(isLoading = true, error = null)) }
        gridJob = scope.launch {
            try {
                val items = pager.nextPage()
                if (generation != gridGeneration) return@launch
                _uiState.update { state -> state.copy(seasonalGrid = state.seasonalGrid?.let {
                    it.copy(items = it.items + items, isLoading = false, hasMore = pager.hasMore, error = null)
                }) }
            } catch (error: kotlinx.coroutines.CancellationException) { throw error
            } catch (error: Exception) {
                if (generation != gridGeneration) return@launch
                _uiState.update { it.copy(seasonalGrid = it.seasonalGrid?.copy(isLoading = false, error = error.userMessage() ?: localizedString(Res.string.catalog_load_failed))) }
            }
        }
    }

    fun clear() {
        gridGeneration++
        gridJob?.cancel()
        gridPager = null
        loadGeneration++
        loadJobs.values.forEach { it.cancel() }
        loadJobs.clear()
        requestedAddonTabs.clear()
        activeCollectionId = null
        activeFolderId = null
        activeShowCatalogType = null
        _uiState.value = FolderDetailUiState()
    }

    /**
     * A closed folder page's cleanup: clears only while that folder is still the one loaded. Back
     * re-enters the page underneath before the closed page's cleanup runs (NUVIO-BUG-175).
     */
    fun clear(collectionId: String, folderId: String) {
        if (activeCollectionId == collectionId && activeFolderId == folderId) clear()
    }

    fun loadMoreSelectedTab() {
        val current = _uiState.value
        if (current.seasonalGrid != null && current.viewMode == FolderViewMode.TABBED_GRID) {
            loadSeasonalGridPage()
            return
        }
        val selectedTab = current.selectedTab ?: return
        if (selectedTab.isAllTab) {
            current.tabs.forEachIndexed { index, tab ->
                if (!tab.isAllTab && tab.canLoadMore && !tab.isLoading && !tab.isLoadingMore) {
                    loadTabPage(index, reset = false)
                }
            }
            return
        }

        if (selectedTab.canLoadMore && !selectedTab.isLoading && !selectedTab.isLoadingMore) {
            loadTabPage(current.selectedTabIndex, reset = false)
        }
    }

    /**
     * Changes one tab and rebuilds the All tab from it in the same atomic update. Tabs load in parallel:
     * a rebuild that read the state on its own and wrote it back could undo another tab's update, which
     * then kept spinning with no titles (NUVIO-BUG-174).
     */
    private fun updateTab(index: Int, transform: (FolderTab) -> FolderTab) {
        _uiState.update { current ->
            val updatedTabs = current.tabs.toMutableList()
            if (index !in updatedTabs.indices) return@update current
            updatedTabs[index] = transform(updatedTabs[index])

            val allDone = updatedTabs.none { !it.isAllTab && it.isLoading }
            current.copy(
                tabs = updatedTabs,
                isLoading = !allDone,
            ).withRebuiltAllTab()
        }
    }

    private fun loadTabPage(index: Int, reset: Boolean) {
        val currentTab = _uiState.value.tabs.getOrNull(index) ?: return
        val requestedSkip = if (reset) 0 else currentTab.nextSkip ?: return
        val currentSource = currentTab.source
        if (
            currentSource?.isTmdb != true &&
            currentSource?.isTrakt != true &&
            currentTab.manifestUrl == null
        ) return

        updateTab(index) { tab ->
            if (reset) {
                tab.copy(
                    items = emptyList(),
                    isLoading = true,
                    isLoadingMore = false,
                    nextSkip = null,
                    consecutiveDuplicatePages = 0,
                    error = null,
                )
            } else {
                tab.copy(
                    isLoadingMore = true,
                    error = null,
                )
            }
        }

        loadJobs.remove(index)?.cancel()
        val generation = loadGeneration
        val job = scope.launch {
            runCatching {
                val source = currentTab.source
                when {
                    source?.isTmdb == true -> TmdbCollectionSourceResolver.resolve(
                        source = activeCollectionId?.let { collectionId ->
                            _uiState.value.folder?.let { StreamingCollection.regionalSource(collectionId, it.id, source) }
                        } ?: source,
                        page = if (reset) 1 else requestedSkip,
                    )

                    source?.isTrakt == true -> TraktPublicListSourceResolver.resolve(
                        source = source,
                        page = if (reset) 1 else requestedSkip,
                    )

                    else -> fetchCatalogPage(
                        manifestUrl = requireNotNull(currentTab.manifestUrl),
                        type = currentTab.type,
                        catalogId = currentTab.catalogId,
                        genre = currentTab.genre,
                        skip = requestedSkip.takeIf { it > 0 },
                    )
                }.withUnreleasedFilter()
            }.onSuccess { page ->
                if (generation != loadGeneration) return@onSuccess
                val posterPattern = com.nuvio.app.core.poster.CustomPosterUrlRepository.let { repo ->
                    repo.ensureLoaded()
                    repo.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.COLLECTIONS)
                }
                updateTab(index) { tab ->
                    val mergedItems = if (reset) {
                        page.items
                    } else {
                        mergeCatalogItems(tab.items, page.items)
                    }.withCustomPosterUrls(posterPattern)
                    val supportsPagination = tab.supportsPagination || page.rawItemCount >= CATALOG_PAGE_SIZE
                    val loadedNewItems = reset || mergedItems.size > tab.items.size
                    val paginationState = nextCatalogPaginationState(
                        supportsPagination = supportsPagination,
                        requestedSkip = requestedSkip,
                        page = page,
                        loadedNewItems = loadedNewItems,
                        consecutiveDuplicatePages = if (reset) 0 else tab.consecutiveDuplicatePages,
                    )
                    tab.copy(
                        items = mergedItems,
                        supportsPagination = supportsPagination,
                        isLoading = false,
                        isLoadingMore = false,
                        nextSkip = paginationState.nextSkip,
                        consecutiveDuplicatePages = paginationState.consecutiveDuplicatePages,
                        error = null,
                    )
                }
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException || generation != loadGeneration) return@onFailure
                log.e(error) { "Failed to load source ${currentTab.catalogId}" }
                updateTab(index) { tab ->
                    tab.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        nextSkip = if (reset) null else tab.nextSkip,
                        error = error.userMessage() ?: localizedString(Res.string.catalog_load_failed),
                    )
                }
            }
        }
        loadJobs[index] = job
    }

    /** The All tab merged from every source tab of this state, never from a separate read. */
    private fun FolderDetailUiState.withRebuiltAllTab(): FolderDetailUiState {
        if (!showAllTab) return this
        val sourceTabs = tabs.filter { !it.isAllTab }

        // Round-robin merge
        val merged = mutableListOf<MetaPreview>()
        val seenKeys = mutableSetOf<String>()
        val iterators = sourceTabs.map { it.items.iterator() }
        var hasMore = true
        while (hasMore) {
            hasMore = false
            for (iterator in iterators) {
                if (iterator.hasNext()) {
                    val item = iterator.next()
                    if (seenKeys.add(item.stableKey())) {
                        merged.add(item)
                    }
                    hasMore = true
                }
            }
        }

        val updatedTabs = tabs.toMutableList()
        val allTabIndex = updatedTabs.indexOfFirst { it.isAllTab }
        if (allTabIndex >= 0) {
            val hasInitialLoads = sourceTabs.any { it.isLoading }
            val hasLoadMore = sourceTabs.any { it.isLoadingMore }
            val errorMessage = sourceTabs.firstOrNull { it.error != null }?.error
            updatedTabs[allTabIndex] = updatedTabs[allTabIndex].copy(
                items = merged,
                isLoading = hasInitialLoads,
                isLoadingMore = hasLoadMore,
                error = errorMessage.takeIf { merged.isEmpty() },
            )
        }
        return copy(tabs = updatedTabs)
    }

    fun getCatalogSectionsForRows(): List<HomeCatalogSection> {
        val current = _uiState.value
        val folder = current.folder ?: return emptyList()
        val collectionId = activeCollectionId ?: return emptyList()

        return current.tabs.filter { !it.isAllTab && it.items.isNotEmpty() }.mapNotNull { tab ->
            val sourceKey = tab.sourceKey ?: return@mapNotNull null
            val directSource = current.artworkFolder != null || tab.source?.let { it.isTmdb || it.isTrakt } == true
            val target = if (directSource) {
                CatalogTarget.CollectionSource(
                    collectionId = collectionId,
                    folderId = folder.id,
                    sourceKey = sourceKey,
                    contentType = tab.type,
                    supportsPagination = tab.supportsPagination,
                )
            } else {
                val manifestUrl = tab.manifestUrl ?: return@mapNotNull null
                CatalogTarget.Addon(
                    manifestUrl = manifestUrl,
                    contentType = tab.type,
                    catalogId = tab.catalogId,
                    genre = tab.genre,
                    supportsPagination = tab.supportsPagination,
                )
            }
            HomeCatalogSection(
                key = collectionShelfKey(collectionId, folder.id, sourceKey),
                title = tab.label,
                subtitle = tab.typeLabel,
                addonName = "",
                target = target,
                items = tab.items,
                availableItemCount = tab.items.size,
                hasMore = tab.canLoadMore,
            )
        }
    }
}

private fun Boolean?.orFalse(): Boolean = this == true

private fun CatalogPage.withUnreleasedFilter(): CatalogPage {
    if (!HomeCatalogSettingsRepository.snapshot().hideUnreleasedContent) return this
    val filteredItems = items.filterReleasedItems(CurrentDateProvider.todayIsoDate())
    return if (filteredItems.size == items.size) this else copy(items = filteredItems)
}

private fun tmdbCatalogId(source: CollectionSource): String =
    buildString {
        append("tmdb_")
        append(source.tmdbSourceType?.lowercase().orEmpty())
        source.tmdbId?.let {
            append("_")
            append(it)
        }
        append("_")
        append(source.mediaType?.lowercase().orEmpty())
    }

private fun traktCatalogId(source: CollectionSource): String =
    listOf(
        "trakt",
        "list",
        source.traktListId?.toString().orEmpty(),
        source.mediaType?.lowercase().orEmpty(),
        TraktListSort.normalize(source.sortBy),
        TraktSortHow.normalize(source.sortHow),
    ).joinToString("_")

internal fun collectionShelfKey(collectionId: String, folderId: String, sourceKey: String): String =
    listOf(collectionId, folderId, sourceKey).joinToString(separator = "", prefix = "collection-shelf:") {
        "${it.length}:$it"
    }
/**
 * A folder tab's label: the catalog name and its genre, followed by the type when "Show catalog
 * type" is on. [withType] formats it like a home row title ("Popular · Drama - Movies"), as NuvioTV
 * does in folders.
 */
internal fun folderCatalogTabLabel(
    catalogName: String,
    typeLabel: String,
    genre: String?,
    showCatalogType: Boolean,
    withType: (name: String, type: String) -> String,
): String {
    val name = if (genre != null) "$catalogName · $genre" else catalogName
    return if (showCatalogType && typeLabel.isNotBlank()) withType(name, typeLabel) else name
}
