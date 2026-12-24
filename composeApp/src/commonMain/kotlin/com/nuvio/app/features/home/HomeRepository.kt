package com.nuvio.app.features.home

import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.catalog.CatalogPage
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.catalog.mergeCatalogItems
import com.nuvio.app.core.poster.CustomPosterUrlRepository
import com.nuvio.app.core.poster.reapplyCustomPosterUrls
import com.nuvio.app.core.poster.withCustomPosterUrls
import com.nuvio.app.features.collection.StreamingAddonFolders
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSource
import com.nuvio.app.features.collection.TmdbCollectionSourceResolver
import com.nuvio.app.features.collection.catalogRouteKey
import com.nuvio.app.features.collection.findCollectionCatalog
import com.nuvio.app.features.servers.ServerCatalog
import com.nuvio.app.features.trakt.TraktPublicListSourceResolver
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.isDesktop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.math.absoluteValue
import kotlin.random.Random

object HomeRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var activeRequestKey: String? = null
    private var currentRequestKey: String? = null
    private var currentDefinitions: List<HomeCatalogDefinition> = emptyList()
    private var cachedSections: Map<String, HomeCatalogSection> = emptyMap()
    /**
     * Desktop rows shown with their first page whose other pages are still to come, by cache key. Kept
     * across loads: a load that is replaced (an addon manifest arrives) leaves its rows to the next one.
     */
    @Volatile
    private var rowContinuations: Map<String, DesktopRowContinuation> = emptyMap()
    /** Titles in the first page of a row that got more pages. The heroes pick from these, so a growing row never changes them. */
    @Volatile
    private var firstPageSizes: Map<String, Int> = emptyMap()
    /** The enabled addons of the last [refresh]. */
    private var lastAddons: List<ManagedAddon> = emptyList()
    /** Cache keys of the rows the last load did not fetch: switched off and feeding no hero. */
    private var leftOutKeys: Set<String> = emptySet()
    /** The reload the last load was started with. A reload cut short by the next refresh is finished by that one. */
    @Volatile
    private var reload = RowReload(emptySet())
    private var cachedCollectionHeroItems: List<MetaPreview> = emptyList()
    private var collectionHeroJob: Job? = null
    private var collectionHeroRequestKey: String? = null
    private var lastPublishedCatalogHeroEmpty: Boolean = true
    private var lastErrorMessage: String? = null

    fun refresh(addons: List<ManagedAddon>, force: Boolean = false) {
        val activeAddons = addons.enabledAddons()
        val requests = buildHomeCatalogDefinitions(activeAddons)
        // An addon that was removed or switched off still reloads every row, as any addon change did before.
        val addonUrls = activeAddons.mapTo(mutableSetOf(), ManagedAddon::manifestUrl)
        val addonRemoved = lastAddons.any { it.manifestUrl !in addonUrls }
        lastAddons = activeAddons
        currentDefinitions = requests
        val requestCacheKeys = requests.mapTo(mutableSetOf(), HomeCatalogDefinition::cacheKey)
        cachedSections = cachedSections.filterKeys(requestCacheKeys::contains)
        rowContinuations = rowContinuations.filterKeys(requestCacheKeys::contains)
        firstPageSizes = firstPageSizes.filterKeys(requestCacheKeys::contains)
        val requestKey = requests.joinToString(separator = "|", transform = HomeCatalogDefinition::cacheKey)
        currentRequestKey = requestKey

        if (!force && activeRequestKey == requestKey && _uiState.value.isLoading) return
        activeRequestKey = requestKey
        val load = RowReload(
            stale = if (force || addonRemoved) cachedSections.keys.toSet() else reload.left.intersect(requestCacheKeys),
        )
        reload = load

        if (requests.isEmpty()) {
            activeJob?.cancel()
            activeJob = null
            activeRequestKey = null
            cachedSections = emptyMap()
            leftOutKeys = emptySet()
            lastErrorMessage = null
            publishCurrentState(
                isLoading = false,
                requestKey = requestKey,
            )
            ensureCollectionHeroFallback(
                addons = activeAddons,
                forceRefresh = force,
                refreshSources = true,
                requestKey = requestKey,
            )
            return
        }

        activeJob?.cancel()
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        activeJob = scope.launch {
            val loadedSections = linkedMapOf<String, HomeCatalogSection>().apply {
                putAll(cachedSections)
            }
            // Rows this load has nothing left to ask for: fetched or tried here, or loaded before.
            // Addon manifests arrive one by one and each one calls refresh, so a row that is already
            // loaded is not fetched again unless a reload asked for it (NUVIO-BUG-168).
            val settledKeys = (loadedSections.keys - load.stale).toMutableSet()
            var firstErrorMessage: String? = null

            // Usually one pass. A row switched on while the others load is picked up by the next one.
            while (true) {
                if (activeRequestKey != requestKey || reload !== load) return@launch
                val settingsSnapshot = HomeCatalogSettingsRepository.snapshot()
                val wantedRequests = wantedDefinitions(
                    definitions = requests,
                    snapshot = settingsSnapshot,
                )
                val heroSourceKeys = wantedRequests
                    .filter { definition ->
                        settingsSnapshot.heroEnabled &&
                            settingsSnapshot.preferences[definition.key]?.heroSourceEnabled != false
                    }
                    .mapTo(mutableSetOf(), HomeCatalogDefinition::cacheKey)
                val pending = wantedRequests.filter { it.cacheKey !in settledKeys }
                if (pending.isEmpty()) break

                // HOME_CATALOG_FETCH_LIMIT rows at once, started in Home's order. Each row is shown
                // when it lands: a slow addon holds back its own rows only.
                val queue = Channel<HomeCatalogDefinition>(Channel.UNLIMITED)
                pending.forEach { queue.trySend(it) }
                queue.close()
                val results = Channel<Pair<HomeCatalogDefinition, Result<LoadedRow>>>(Channel.UNLIMITED)
                repeat(minOf(HOME_CATALOG_FETCH_LIMIT, pending.size)) {
                    launch {
                        for (request in queue) {
                            val result = runCatching { request.toRow(forceRefresh = force) }
                            ensureActive()
                            results.send(request to result)
                        }
                    }
                }

                var remaining = pending.size
                while (remaining > 0) {
                    // The row that just landed, with any others that landed meanwhile.
                    val landed = mutableListOf(results.receive())
                    while (true) {
                        landed += results.tryReceive().getOrNull() ?: break
                    }
                    remaining -= landed.size
                    if (activeRequestKey != requestKey || reload !== load) {
                        coroutineContext.cancelChildren()
                        return@launch
                    }

                    landed.forEach { (request, result) ->
                        result.getOrNull()?.let { row ->
                            loadedSections[request.cacheKey] = row.shownOver(loadedSections[request.cacheKey])
                            rowContinuations = rowContinuations.with(request.cacheKey, row.continuation)
                            firstPageSizes = firstPageSizes.with(
                                request.cacheKey,
                                row.section.items.size.takeIf { row.continuation != null },
                            )
                        }
                        if (firstErrorMessage == null) firstErrorMessage = result.exceptionOrNull()?.message
                        settledKeys += request.cacheKey
                    }
                    load.fetched = load.fetched + landed.map { (request, _) -> request.cacheKey }
                    cachedSections = loadedSections.toMap()
                    lastErrorMessage = firstErrorMessage
                    publishCurrentState(
                        isLoading = true,
                        requestKey = requestKey,
                        heroSourcesResolved = settledKeys.containsAll(heroSourceKeys),
                    )
                }
            }

            // A row the reload did not fetch (it is switched off) keeps no older copy either.
            loadedSections.keys.removeAll(load.left)
            load.fetched = load.stale
            cachedSections = loadedSections.toMap()
            lastErrorMessage = firstErrorMessage
            leftOutKeys = requestCacheKeys - settledKeys
            activeRequestKey = null
            publishCurrentState(
                isLoading = false,
                requestKey = requestKey,
            )
            ensureCollectionHeroFallback(
                addons = activeAddons,
                forceRefresh = force,
                refreshSources = true,
                requestKey = requestKey,
            )
            loadNewlyWantedRows()
            completeRows(requests, requestKey, load)
        }
    }

    /**
     * Adds the later pages of the rows that show their first one, in Home's order. A row whose next
     * page fails keeps what it has. Stops when a newer load starts, which takes over the rest.
     */
    private suspend fun completeRows(
        definitions: List<HomeCatalogDefinition>,
        requestKey: String,
        load: RowReload,
    ) = coroutineScope {
        val waiting = rowContinuations
        val queue = Channel<HomeCatalogDefinition>(Channel.UNLIMITED)
        wantedDefinitions(definitions, HomeCatalogSettingsRepository.snapshot())
            .filter { it.cacheKey in waiting }
            .forEach { queue.trySend(it) }
        queue.close()
        val results = Channel<Pair<String, CatalogPage?>>(Channel.UNLIMITED)
        val workers = List(HOME_CATALOG_FETCH_LIMIT) {
            launch {
                for (definition in queue) {
                    val key = definition.cacheKey
                    val shown = firstPageSizes[key] ?: continue
                    val page = runCatching { definition.fetchLaterPages(waiting.getValue(key), shown) }.getOrNull()
                    ensureActive()
                    results.send(key to page)
                }
            }
        }
        launch {
            workers.joinAll()
            results.close()
        }
        for ((key, page) in results) {
            if (currentRequestKey != requestKey || reload !== load) {
                coroutineContext.cancelChildren()
                return@coroutineScope
            }
            rowContinuations = rowContinuations - key
            val section = cachedSections[key] ?: continue
            if (page == null) continue
            cachedSections = cachedSections + (key to section.firstPage(key).extendedWith(page))
            publishCurrentState(isLoading = false, requestKey = requestKey)
        }
    }

    /** This row without the pages added after its first. */
    private fun HomeCatalogSection.firstPage(cacheKey: String): HomeCatalogSection =
        firstPageSizes[cacheKey]?.let { copy(items = items.take(it)) } ?: this

    fun applyCurrentSettings() {
        currentDefinitions = currentDefinitions.filterNot { it.key == com.nuvio.app.features.trakt.TRAKT_CALENDAR_KEY } + traktCalendarDefinitions()
        publishCurrentState(
            isLoading = _uiState.value.isLoading,
            requestKey = currentRequestKey,
        )
        ensureCollectionHeroFallback(
            addons = AddonRepository.uiState.value.addons.enabledAddons(),
            forceRefresh = false,
            refreshSources = false,
            requestKey = currentRequestKey,
        )
        loadNewlyWantedRows()
    }

    /**
     * Fetches the rows the last load left out that are wanted now: a row switched on in the Home
     * settings, or picked as a hero catalog. While a load runs, its next pass takes them.
     */
    private fun loadNewlyWantedRows() {
        if (activeRequestKey != null || leftOutKeys.isEmpty()) return
        val snapshot = HomeCatalogSettingsRepository.snapshot()
        if (wantedDefinitions(currentDefinitions, snapshot).any { it.cacheKey in leftOutKeys }) {
            refresh(lastAddons)
        }
    }

    fun clear() {
        activeJob?.cancel()
        activeJob = null
        activeRequestKey = null
        currentRequestKey = null
        currentDefinitions = emptyList()
        lastAddons = emptyList()
        leftOutKeys = emptySet()
        reload = RowReload(emptySet())
        cachedSections = emptyMap()
        rowContinuations = emptyMap()
        firstPageSizes = emptyMap()
        cachedCollectionHeroItems = emptyList()
        collectionHeroJob?.cancel()
        collectionHeroJob = null
        collectionHeroRequestKey = null
        lastPublishedCatalogHeroEmpty = true
        lastErrorMessage = null
        _uiState.value = HomeUiState()
    }

    private fun publishCurrentState(
        isLoading: Boolean,
        requestKey: String?,
        heroSourcesResolved: Boolean = !isLoading,
    ) {
        val snapshot = HomeCatalogSettingsRepository.snapshot()
        val preferences = snapshot.preferences
        val todayIsoDate = if (snapshot.hideUnreleasedContent) CurrentDateProvider.todayIsoDate() else null
        CustomPosterUrlRepository.ensureLoaded()
        val posterPattern = CustomPosterUrlRepository.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.HOME)
        fun HomeCatalogSection.withReleaseFilter(): HomeCatalogSection =
            if (todayIsoDate == null) this else filterReleasedItems(todayIsoDate)
        fun HomeCatalogSection.withPosterOverlay(): HomeCatalogSection =
            copy(items = items.reapplyCustomPosterUrls(posterPattern))

        fun heroPool(definition: HomeCatalogDefinition): HomeCatalogSection? =
            cachedSections[definition.cacheKey]?.firstPage(definition.cacheKey)

        val calendarState = com.nuvio.app.features.trakt.TraktCalendarRepository.uiState.value
        val sections = currentDefinitions
            .sortedBy { definition -> preferences[definition.key]?.order ?: Int.MAX_VALUE }
            .mapNotNull { definition ->
                val preference = preferences[definition.key]
                if (preference?.enabled == false) return@mapNotNull null

                if (definition.key == com.nuvio.app.features.trakt.TRAKT_CALENDAR_KEY) {
                    return@mapNotNull definition.calendarSection(calendarState).copy(
                        title = preference?.customTitle?.ifBlank { definition.catalogName } ?: definition.catalogName,
                    )
                }
                val section = cachedSections[definition.cacheKey]
                    ?.withPosterOverlay()
                    ?.withReleaseFilter()
                    ?: return@mapNotNull null
                if (section.items.isEmpty()) return@mapNotNull null
                val customTitle = preference?.customTitle.orEmpty()
                section.copy(
                    title = customTitle.ifBlank { definition.titleFor(snapshot.showCatalogType) },
                )
            }

        if (snapshot.heroEnabled && !heroSourcesResolved) {
            _uiState.value = HomeUiState(
                isLoading = isLoading,
                heroItems = _uiState.value.heroItems,
                movieHeroItems = _uiState.value.movieHeroItems,
                showHeroItems = _uiState.value.showHeroItems,
                sections = sections,
                errorMessage = if (sections.isEmpty()) lastErrorMessage else null,
            )
            return
        }

        val catalogHeroItems = if (snapshot.heroEnabled) {
            val heroRandom = Random((requestKey?.hashCode() ?: 0).absoluteValue + 1)
            currentDefinitions
                .filter { it.supportsHero }
                .filter { definition -> preferences[definition.key]?.heroSourceEnabled != false }
                .mapNotNull(::heroPool)
                .map { section -> section.withPosterOverlay().withReleaseFilter() }
                .flatMap { section -> section.items }
                .distinctBy { item -> "${item.type}:${item.id}" }
                .shuffled(heroRandom)
                .take(HOME_HERO_ITEM_LIMIT)
        } else {
            emptyList()
        }
        // Desktop Home tabs: Movies and Shows get a hero of their own type from their own catalogs.
        fun tabHeroItems(tab: HomeTab): List<MetaPreview> {
            if (!snapshot.heroEnabled) return emptyList()
            val ordered = currentDefinitions.sortedBy { preferences[it.key]?.order ?: Int.MAX_VALUE }
            val sourceKeys = resolveTabHeroSourceKeys(
                tab = tab,
                orderedCatalogs = ordered.map { definition ->
                    HomeHeroSourceCandidate(
                        key = definition.key,
                        type = definition.type,
                        enabled = preferences[definition.key]?.enabled != false,
                        forYouSource = preferences[definition.key]?.heroSourceEnabled != false,
                        supportsHero = definition.supportsHero,
                    )
                },
                chosen = snapshot.heroTabSources[tab.heroSourceId].orEmpty(),
            )
            val tabRandom = Random((requestKey?.hashCode() ?: 0).absoluteValue + 2 + tab.ordinal)
            return ordered
                .filter { it.key in sourceKeys }
                .mapNotNull(::heroPool)
                .map { section -> section.withPosterOverlay().withReleaseFilter() }
                .flatMap { section -> section.items }
                .filter { item -> item.type.homeMediaTab() == tab }
                .distinctBy { item -> "${item.type}:${item.id}" }
                .shuffled(tabRandom)
                .take(HOME_HERO_ITEM_LIMIT)
        }
        lastPublishedCatalogHeroEmpty = snapshot.heroEnabled && catalogHeroItems.isEmpty()
        val heroItems = if (snapshot.heroEnabled) {
            catalogHeroItems.ifEmpty { cachedCollectionHeroItems }
        } else {
            emptyList()
        }

        val nextState = HomeUiState(
            isLoading = isLoading,
            heroItems = heroItems,
            movieHeroItems = tabHeroItems(HomeTab.Movies),
            showHeroItems = tabHeroItems(HomeTab.Shows),
            sections = sections,
            errorMessage = if (sections.isEmpty()) lastErrorMessage else null,
        )
        if (_uiState.value != nextState) _uiState.value = nextState
    }

    private suspend fun HomeCatalogDefinition.toRow(forceRefresh: Boolean): LoadedRow {
        if (key == com.nuvio.app.features.trakt.TRAKT_CALENDAR_KEY) {
            if (forceRefresh && HomeCatalogSettingsRepository.snapshot().preferences[key]?.enabled != false)
                com.nuvio.app.features.trakt.TraktCalendarRepository.load(force = true)
            return LoadedRow(calendarSection(com.nuvio.app.features.trakt.TraktCalendarRepository.uiState.value))
        }
        serverConnectionId?.let { connectionId -> return LoadedRow(toServerSection(connectionId)) }
        CustomPosterUrlRepository.ensureLoaded()
        val pattern = CustomPosterUrlRepository.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.HOME)
        val page = fetchCatalogPage(
            manifestUrl = manifestUrl,
            type = type,
            catalogId = catalogId,
            maxItems = if (isDesktop) DESKTOP_HOME_ROW_ITEM_LIMIT else HOME_CATALOG_PREVIEW_FETCH_LIMIT,
            forceRefresh = forceRefresh,
        )
        val continuation = if (isDesktop) desktopRowContinuation(supportsPagination, page, forceRefresh) else null
        val items = if (pattern.isNotBlank()) page.items.withCustomPosterUrls(pattern) else page.items
        val section = HomeCatalogSection(
            key = key,
            title = defaultTitle,
            subtitle = addonName,
            addonName = addonName,
            target = CatalogTarget.Addon(
                manifestUrl = manifestUrl,
                contentType = type,
                catalogId = catalogId,
                supportsPagination = supportsPagination,
            ),
            items = items,
            availableItemCount = page.rawItemCount,
            hasMore = supportsPagination && page.nextSkip != null,
        )
        // Without titles and with nothing more to ask for, the row has nothing to open either.
        if (items.isEmpty() && continuation == null) {
            return LoadedRow(section.copy(availableItemCount = 0, hasMore = false))
        }
        return LoadedRow(section, continuation)
    }

    /** The pages of a desktop row after its first, up to the row's limit. */
    private suspend fun HomeCatalogDefinition.fetchLaterPages(
        continuation: DesktopRowContinuation,
        shownItemCount: Int,
    ): CatalogPage {
        var items = emptyList<MetaPreview>()
        var rawItemCount = 0
        var nextSkip: Int? = continuation.nextSkip
        var pagesFetched = 1
        while (
            nextSkip != null && shownItemCount + items.size < DESKTOP_HOME_ROW_ITEM_LIMIT &&
            pagesFetched < DESKTOP_HOME_ROW_MAX_PAGES
        ) {
            val page = fetchCatalogPage(
                manifestUrl = manifestUrl,
                type = type,
                catalogId = catalogId,
                skip = nextSkip,
                maxItems = DESKTOP_HOME_ROW_ITEM_LIMIT - shownItemCount - items.size,
                forceRefresh = continuation.forceRefresh,
            )
            items = mergeCatalogItems(items, page.items)
            rawItemCount += page.rawItemCount
            nextSkip = page.nextSkip
            pagesFetched++
        }
        val pattern = CustomPosterUrlRepository.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.HOME)
        return CatalogPage(
            items = if (pattern.isNotBlank()) items.withCustomPosterUrls(pattern) else items,
            rawItemCount = rawItemCount,
            nextSkip = nextSkip,
        )
    }

    private suspend fun HomeCatalogDefinition.toServerSection(connectionId: String): HomeCatalogSection {
        val target = CatalogTarget.Server(connectionId, catalogId, type)
        val page = ServerCatalog.page(target, skip = 0, limit = HOME_CATALOG_PREVIEW_FETCH_LIMIT)
        return HomeCatalogSection(
            key = key,
            title = defaultTitle,
            subtitle = addonName,
            addonName = addonName,
            target = target,
            items = page.items,
            availableItemCount = page.rawItemCount,
            hasMore = page.nextSkip != null,
        )
    }

    private fun ensureCollectionHeroFallback(
        addons: List<ManagedAddon>,
        forceRefresh: Boolean,
        refreshSources: Boolean,
        requestKey: String?,
    ) {
        if (!lastPublishedCatalogHeroEmpty) return
        val snapshot = HomeCatalogSettingsRepository.snapshot()
        if (!snapshot.heroEnabled) return
        val collections = enabledCollectionsForHero(snapshot)
        if (collections.isEmpty()) {
            cachedCollectionHeroItems = emptyList()
            collectionHeroRequestKey = null
            return
        }

        val nextRequestKey = collectionHeroRequestKey(
            collections = collections,
            addons = addons,
            snapshot = snapshot,
            requestKey = requestKey,
        )
        if (!refreshSources && collectionHeroRequestKey == nextRequestKey) return

        collectionHeroJob?.cancel()
        collectionHeroRequestKey = nextRequestKey
        cachedCollectionHeroItems = emptyList()
        publishCurrentState(
            isLoading = _uiState.value.isLoading,
            requestKey = requestKey,
        )

        collectionHeroJob = scope.launch {
            val sources = collectionHeroSources(collections)
            val sourceResults = sources.map { source ->
                async {
                    runCatching {
                        source.resolveCollectionHeroItems(
                            addons = addons,
                            forceRefresh = forceRefresh,
                        )
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
            val random = Random((nextRequestKey.hashCode()).absoluteValue + 7)
            cachedCollectionHeroItems = roundRobinCollectionHeroItems(sourceResults)
                .distinctBy { item -> item.stableKey() }
                .shuffled(random)
                .take(HOME_HERO_ITEM_LIMIT)
            publishCurrentState(
                isLoading = _uiState.value.isLoading,
                requestKey = requestKey,
            )
        }
    }

    private fun enabledCollectionsForHero(snapshot: HomeCatalogSettingsSnapshot): List<Collection> {
        val preferences = snapshot.preferences
        return CollectionRepository.collections.value
            .filter { collection ->
                collection.folders.isNotEmpty() &&
                    preferences["collection_${collection.id}"]?.enabled != false
            }
            .sortedBy { collection ->
                preferences["collection_${collection.id}"]?.order ?: Int.MAX_VALUE
            }
    }

    private fun collectionHeroSources(collections: List<Collection>): List<CollectionSource> =
        collections
            .flatMap { collection -> collection.folders.map { folder -> collection.id to folder } }
            .flatMap { (collectionId, folder) -> StreamingAddonFolders.pageSources(collectionId, folder) }
            .take(HOME_COLLECTION_HERO_SOURCE_LIMIT)

    private suspend fun CollectionSource.resolveCollectionHeroItems(
        addons: List<ManagedAddon>,
        forceRefresh: Boolean,
    ): List<MetaPreview> {
        val page = when {
            isTmdb -> TmdbCollectionSourceResolver.resolve(source = this, page = 1)
            isTrakt -> TraktPublicListSourceResolver.resolve(source = this, page = 1)
            else -> {
                val catalogSource = addonCatalogSource() ?: return emptyList()
                val resolvedCatalog = addons.findCollectionCatalog(catalogSource) ?: return emptyList()
                fetchCatalogPage(
                    manifestUrl = resolvedCatalog.addon.manifestUrl,
                    type = catalogSource.type,
                    catalogId = catalogSource.catalogId,
                    genre = catalogSource.genre,
                    maxItems = HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT,
                    forceRefresh = forceRefresh,
                )
            }
        }
        val items = page.items
        return if (HomeCatalogSettingsRepository.snapshot().hideUnreleasedContent) {
            items.filterReleasedItems(CurrentDateProvider.todayIsoDate())
        } else {
            items
        }
    }

    private fun roundRobinCollectionHeroItems(sourceResults: List<List<MetaPreview>>): List<MetaPreview> {
        val iterators = sourceResults.filter { it.isNotEmpty() }.map { it.iterator() }
        if (iterators.isEmpty()) return emptyList()
        val merged = mutableListOf<MetaPreview>()
        var hasMore = true
        while (hasMore && merged.size < HOME_COLLECTION_HERO_SOURCE_LIMIT * HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT) {
            hasMore = false
            iterators.forEach { iterator ->
                if (iterator.hasNext()) {
                    merged.add(iterator.next())
                    hasMore = true
                }
            }
        }
        return merged
    }

    private fun collectionHeroRequestKey(
        collections: List<Collection>,
        addons: List<ManagedAddon>,
        snapshot: HomeCatalogSettingsSnapshot,
        requestKey: String?,
    ): String = buildString {
        append(requestKey.orEmpty())
        append("|hideUnreleased=")
        append(snapshot.hideUnreleasedContent)
        append("|collections=")
        collections.forEach { collection ->
            val preference = snapshot.preferences["collection_${collection.id}"]
            append(collection.id)
            append(":")
            append(preference?.order ?: Int.MAX_VALUE)
            append(":")
            collection.folders.forEach { folder ->
                append(folder.id)
                append("[")
                StreamingAddonFolders.pageSources(collection.id, folder).forEach { source ->
                    append(collectionSourceKey(source))
                    append(",")
                }
                append("]")
            }
            append(";")
        }
        append("|addons=")
        addons.forEach { addon ->
            append(addon.manifest?.id.orEmpty())
            append(":")
            append(addon.manifestUrl)
            append(":")
            append(addon.manifest?.catalogs?.size ?: 0)
            append(";")
        }
    }

    private fun collectionSourceKey(source: CollectionSource): String =
        source.catalogRouteKey()
}

private const val HOME_HERO_ITEM_LIMIT = 8
private const val HOME_COLLECTION_HERO_SOURCE_LIMIT = 6
private const val HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT = 8
/**
 * The loaded rows that one reload (pull to refresh, addon removed) fetches again. Each load has its
 * own, and only that load's job writes [fetched], so a load that was replaced cannot change what
 * the next one fetches.
 */
private class RowReload(val stale: Set<String>) {
    @Volatile
    var fetched: Set<String> = emptySet()
    val left: Set<String> get() = stale - fetched
}

/** Rows fetched at the same time. Not batches: when one lands, the next one starts. */
private const val HOME_CATALOG_FETCH_LIMIT = 6
private const val HOME_CATALOG_PREVIEW_FETCH_LIMIT = 18

private class LoadedRow(
    val section: HomeCatalogSection,
    /** Set for a desktop row that has more pages to add. */
    val continuation: DesktopRowContinuation? = null,
) {
    /**
     * The row to show in place of [earlier]. A reload that brings the same first page keeps the later
     * titles on screen until their pages have loaded again, so the row doesn't shrink and grow back.
     */
    fun shownOver(earlier: HomeCatalogSection?): HomeCatalogSection {
        if (continuation == null || earlier == null || section.items.isEmpty()) return section
        val shown = earlier.items.take(section.items.size).map(MetaPreview::stableKey)
        if (shown != section.items.map(MetaPreview::stableKey)) return section
        return section.copy(items = section.items + earlier.items.drop(section.items.size))
    }
}

private fun <V : Any> Map<String, V>.with(key: String, value: V?): Map<String, V> =
    if (value == null) this - key else this + (key to value)

/**
 * The rows a Home load fetches, in Home's order: the rows that are switched on and the rows that feed
 * a hero (For you, or picked for Movies or Shows). A row that is switched off and feeds no hero is
 * not fetched (NUVIO-BUG-168); it is fetched when it is switched on.
 */
private fun wantedDefinitions(
    definitions: List<HomeCatalogDefinition>,
    snapshot: HomeCatalogSettingsSnapshot,
): List<HomeCatalogDefinition> {
    val tabHeroKeys = snapshot.heroTabSources.values.flatten().toSet()
    return definitions
        .sortedBy { definition -> snapshot.preferences[definition.key]?.order ?: Int.MAX_VALUE }
        .filter { definition ->
            val preference = snapshot.preferences[definition.key] ?: return@filter true
            preference.enabled ||
                (snapshot.heroEnabled && (preference.heroSourceEnabled || definition.key in tabHeroKeys))
        }
}

private fun HomeCatalogDefinition.calendarSection(state: com.nuvio.app.features.trakt.CalendarState) = HomeCatalogSection(
    key = key, title = catalogName, subtitle = "Trakt", addonName = "Trakt",
    target = CatalogTarget.Addon(manifestUrl = "", contentType = "calendar", catalogId = "calendar", supportsPagination = false),
    items = state.cards.map { it.toPreview() }, canExpand = false, calendarState = state,
)
