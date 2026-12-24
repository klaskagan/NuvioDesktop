package com.nuvio.app.features.trakt

import com.nuvio.app.core.i18n.UserFacingException
import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.profiles.ProfileRepository
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val BASE_URL = "https://api.trakt.tv"
private const val WATCHLIST_KEY = "trakt:watchlist"
private const val PERSONAL_LIST_PREFIX = "trakt:list:"
private const val LIST_FETCH_CONCURRENCY = 3
private const val TRAKT_PAGE_LIMIT = 1_000
/** How often browsing may ask Trakt whether the lists changed. */
private const val CHANGE_CHECK_INTERVAL_MS = 60_000L
private const val LIST_TABS_CACHE_TTL_MS = 60_000L
private const val FORCE_REFRESH_DEDUP_MS = 10_000L
private const val MAX_VISIBLE_ERROR_MESSAGE_LENGTH = 240

data class TraktLibraryUiState(
    val listTabs: List<TraktListTab> = emptyList(),
    val entriesByList: Map<String, List<LibraryItem>> = emptyMap(),
    val allItems: List<LibraryItem> = emptyList(),
    val membershipByContent: Map<String, Set<String>> = emptyMap(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null,
)

object TraktLibraryRepository {
    private val log = Logger.withTag("TraktLibrary")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _uiState = MutableStateFlow(TraktLibraryUiState())
    val uiState: StateFlow<TraktLibraryUiState> = _uiState.asStateFlow()

    private var hasLoaded = false
    private val refreshJobMutex = Mutex()
    private val refreshMutex = Mutex()
    private var refreshJob: Job? = null
    private var lastRefreshAtMs: Long = 0L
    /** When the lists on this device were downloaded, kept with them on disk. Never used for freshness. */
    private var snapshotDownloadedAtMs: Long? = null
    internal val lastRefreshedAtEpochMs: Long?
        get() = snapshotDownloadedAtMs
    private var lastListTabsRefreshAtMs: Long = 0L
    /** When Trakt last said the lists are unchanged, or they were downloaded. */
    private var lastCheckedAtMs: Long = 0L
    /** The Trakt activity times the loaded lists were downloaded for. Null when not known. */
    private var loadedFingerprint: String? = null
    // Bumped on every profile change and reset, so work started for an earlier profile can tell
    // it no longer owns the state or the saved snapshot.
    @Volatile
    private var profileGeneration = 0L
    private var refreshJobGeneration = 0L
    private var refreshJobForced = false

    /** Trakt headers for library refreshes. Tests replace it with fixed fake headers. */
    internal var refreshHeaders: suspend () -> Map<String, String>? = { TraktAuthRepository.authorizedHeaders() }

    /** Performs a Trakt GET request. Tests replace it with an in-memory fake. */
    internal var getRequest: suspend (url: String, headers: Map<String, String>) -> RawHttpResponse = { url, headers ->
        httpRequestRaw(
            method = "GET",
            url = url,
            headers = headers,
            body = "",
            followRedirects = true,
        )
    }

    fun ensureLoaded() {
        if (hasLoaded) return
        hasLoaded = true
        loadSnapshotFromDisk()
    }

    fun preloadListTabsAsync() {
        if (!TraktAuthRepository.isAuthenticated.value) return
        if (_uiState.value.listTabs.isNotEmpty()) return
        scope.launch {
            runCatching { preloadListTabs() }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    log.w { "Failed to preload Trakt list tabs: ${error.message}" }
                }
        }
    }

    fun onProfileChanged() {
        profileGeneration += 1L
        refreshJob?.cancel()
        hasLoaded = false
        resetFreshness()
        _uiState.value = TraktLibraryUiState()
        ensureLoaded()
    }

    fun clearLocalState() {
        profileGeneration += 1L
        refreshJob?.cancel()
        hasLoaded = false
        resetFreshness()
        _uiState.value = TraktLibraryUiState()
        TraktLibraryStorage.savePayload(ProfileRepository.activeProfileId, "")
    }

    fun currentListTabs(): List<TraktListTab> = _uiState.value.listTabs

    /** In the watchlist, the list Library adds to and removes from. */
    fun isInWatchlist(itemId: String, itemType: String): Boolean =
        WATCHLIST_KEY in _uiState.value.membershipByContent[contentKey(itemId, itemType)].orEmpty()

    fun isInAnyList(itemId: String, itemType: String): Boolean {
        val key = contentKey(itemId, itemType)
        return _uiState.value.membershipByContent[key].orEmpty().isNotEmpty()
    }

    suspend fun refreshNow() {
        refresh(force = true)
    }

    suspend fun ensureFresh() {
        refresh(force = false)
    }

    private fun isCurrentProfile(generation: Long, profileId: Int): Boolean =
        generation == profileGeneration && profileId == ProfileRepository.activeProfileId

    private suspend fun preloadListTabs() {
        ensureLoaded()
        val generation = profileGeneration
        val profileId = ProfileRepository.activeProfileId
        refreshMutex.withLock {
            if (!isCurrentProfile(generation, profileId)) return
            if (_uiState.value.listTabs.isNotEmpty()) return

            val headers = refreshHeaders() ?: return
            val tabs = fetchListTabs(headers)
            if (!isCurrentProfile(generation, profileId)) return
            _uiState.value = _uiState.value.copy(
                listTabs = tabs,
                errorMessage = null,
            )
            lastListTabsRefreshAtMs = TraktPlatformClock.nowEpochMs()
        }
    }

    private suspend fun refresh(force: Boolean) {
        ensureLoaded()
        // An automatic refresh may end after only asking for changes, so a forced one runs after it.
        var joinedAutomatic = false
        val job = refreshJobMutex.withLock {
            // A job launched for an earlier profile no longer counts as running for this one.
            val runningRefresh = refreshJob?.takeIf { it.isActive && refreshJobGeneration == profileGeneration }
            if (runningRefresh != null) {
                // Automatic callers must not queue behind an already running request: while the
                // network is unavailable the request can stay suspended and every queued waiter
                // would be retained, eventually exhausting the heap.
                if (!force) return
                joinedAutomatic = !refreshJobForced
                runningRefresh
            } else {
                // A profile change cancels the running job, so the new profile's refresh starts here.
                refreshJob?.cancel()
                val generation = profileGeneration
                val profileId = ProfileRepository.activeProfileId
                refreshJobGeneration = generation
                refreshJobForced = force
                scope.launch { refreshOnce(force, generation, profileId) }.also { refreshJob = it }
            }
        }
        job.join()
        if (joinedAutomatic) refresh(force = true)
    }

    private suspend fun refreshOnce(force: Boolean, generation: Long, profileId: Int) {
        refreshMutex.withLock {
            if (!isCurrentProfile(generation, profileId)) return
            val now = TraktPlatformClock.nowEpochMs()
            val current = _uiState.value
            val isUsable = current.hasLoaded && current.errorMessage == null
            val isRecent = if (force) {
                now - lastRefreshAtMs <= FORCE_REFRESH_DEDUP_MS
            } else {
                now - maxOf(lastRefreshAtMs, lastCheckedAtMs) <= CHANGE_CHECK_INTERVAL_MS
            }
            if (isUsable && isRecent) return

            val headers = refreshHeaders()
            if (!isCurrentProfile(generation, profileId)) return
            if (headers == null) {
                _uiState.value = TraktLibraryUiState(
                    hasLoaded = true,
                    errorMessage = localizedString(
                        if (!TraktAuthRepository.hasRequiredCredentials()) {
                            Res.string.trakt_missing_credentials
                        } else {
                            Res.string.trakt_authorization_expired_reconnect
                        },
                    ),
                )
                resetFreshness()
                return
            }

            // Read before the download and kept only once it worked, so a change made meanwhile
            // still counts as new at the next check.
            val fingerprint = readLibraryFingerprint(headers)
            if (!isCurrentProfile(generation, profileId)) return
            // Every Details open and poster hover lands here (NUVIO-BUG-167). When Trakt can't be
            // asked, the loaded lists stay instead of a full download following the failed check.
            if (
                !force &&
                isUsable &&
                loadedFingerprint != null &&
                (fingerprint == null || fingerprint == loadedFingerprint) &&
                now - lastRefreshAtMs <= TRAKT_UNCHANGED_SNAPSHOT_MAX_AGE_MS
            ) {
                lastCheckedAtMs = now
                return
            }

            // The change may be a new or renamed list, so the cached tabs don't count either.
            if (fingerprint != loadedFingerprint) lastListTabsRefreshAtMs = 0L
            _uiState.value = current.copy(isLoading = true, errorMessage = null)

            val result = runCatching {
                fetchSnapshot(headers, isCurrent = { isCurrentProfile(generation, profileId) }) { partialState ->
                    if (!isCurrentProfile(generation, profileId)) return@fetchSnapshot
                    _uiState.value = partialState.copy(
                        isLoading = true,
                        hasLoaded = true,
                        errorMessage = null,
                    )
                }
            }
            result.exceptionOrNull()?.let { error ->
                if (error is CancellationException) throw error
                log.w(error) { "Failed to refresh Trakt library" }
                if (!isCurrentProfile(generation, profileId)) return
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hasLoaded = true,
                    errorMessage = traktLibraryLoadErrorMessage(error),
                )
                return
            }

            val snapshot = result.getOrThrow()
            if (!isCurrentProfile(generation, profileId)) return
            _uiState.value = snapshot.copy(
                isLoading = false,
                hasLoaded = true,
                errorMessage = null,
            )
            snapshotDownloadedAtMs = now
            persistSnapshot(profileId, _uiState.value)
            lastRefreshAtMs = now
            loadedFingerprint = fingerprint
        }
    }

    private suspend fun readLibraryFingerprint(headers: Map<String, String>): String? =
        try {
            withTimeoutOrNull(TRAKT_ACTIVITY_CHECK_TIMEOUT_MS) {
                traktActivities.read(headers) { url -> getJsonResponse(headers = headers, url = url).body }
            }?.libraryFingerprint
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.w { "Trakt library change check failed: ${error.message}" }
            null
        }

    private fun resetFreshness() {
        lastRefreshAtMs = 0L
        snapshotDownloadedAtMs = null
        lastListTabsRefreshAtMs = 0L
        lastCheckedAtMs = 0L
        loadedFingerprint = null
    }

    suspend fun getMembershipSnapshot(item: LibraryItem): TraktMembershipSnapshot {
        ensureLoaded()
        if (TraktAuthRepository.isAuthenticated.value) {
            ensureFresh()
        }
        return TraktMembershipSnapshot(listMembership = _uiState.value.writableMembership(item))
    }

    private fun TraktLibraryUiState.writableMembership(item: LibraryItem): Map<String, Boolean> {
        val itemMembership = membershipByContent[contentKey(item.id, item.type)].orEmpty()
        return listTabs.filter { it.isWritable }.associate { tab ->
            tab.key to itemMembership.contains(tab.key)
        }
    }

    suspend fun applyMembershipChanges(item: LibraryItem, changes: TraktMembershipChanges) {
        ensureLoaded()
        val headers = TraktAuthRepository.authorizedHeaders() ?: return
        val account = TraktAuthRepository.historyAccount.value
        ensureFresh()
        // Automatic refresh callers can return while a refresh is still publishing snapshots.
        // Wait for that refresh before applying the write so it cannot restore pre-write membership.
        refreshMutex.withLock {
            if (account != TraktAuthRepository.historyAccount.value) return
            applyMembershipChangesLocked(headers, item, changes)
        }
    }

    private suspend fun applyMembershipChangesLocked(
        headers: Map<String, String>,
        item: LibraryItem,
        changes: TraktMembershipChanges,
    ) {
        val previousState = _uiState.value
        val current = previousState.writableMembership(item)
        val desired = changes.desiredMembership.filterKeys(current::containsKey)

        val optimisticState = applyOptimisticMembershipChanges(
            state = previousState,
            item = item,
            desiredMembership = desired,
        )
        _uiState.value = optimisticState

        var wroteToTrakt = false
        try {
            for ((key, before) in current) {
                val after = desired[key] == true
                if (before == after) continue

                wroteToTrakt = true
                if (key == WATCHLIST_KEY) {
                    if (after) {
                        addToWatchlist(headers, item)
                    } else {
                        removeFromWatchlist(headers, item)
                    }
                } else {
                    val listId = key.removePrefix(PERSONAL_LIST_PREFIX)
                    if (listId == key || listId.isBlank()) continue
                    if (after) {
                        addToPersonalList(headers, listId, item)
                    } else {
                        removeFromPersonalList(headers, listId, item)
                    }
                }
            }
        } catch (error: Throwable) {
            // A profile switch can replace the optimistic state while the request is in flight.
            _uiState.compareAndSet(optimisticState, previousState)
            throw error
        } finally {
            // Whatever reached Trakt, the loaded lists no longer match a known activity time.
            if (wroteToTrakt) {
                loadedFingerprint = null
                traktActivities.invalidate()
            }
        }
    }

    private fun applyOptimisticMembershipChanges(
        state: TraktLibraryUiState,
        item: LibraryItem,
        desiredMembership: Map<String, Boolean>,
    ): TraktLibraryUiState {
        if (state.listTabs.isEmpty()) return state

        val contentKey = contentKey(item.id, item.type)
        val currentMembership = state.membershipByContent[contentKey].orEmpty()
        val updatedEntriesByList = state.entriesByList.toMutableMap()
        val keys = (currentMembership + desiredMembership.keys).distinct()

        keys.forEach { listKey ->
            val before = currentMembership.contains(listKey)
            val after = desiredMembership[listKey] == true
            if (before == after) return@forEach

            if (after) {
                val resolvedItem = resolveOptimisticItem(state, item)
                updatedEntriesByList[listKey] = listOf(resolvedItem) +
                    updatedEntriesByList[listKey].orEmpty().filterNot {
                        allContentKeys(it).contains(contentKey)
                    }
            } else {
                updatedEntriesByList[listKey] = updatedEntriesByList[listKey].orEmpty().filterNot {
                    allContentKeys(it).contains(contentKey)
                }
            }
        }

        return rebuildUiState(
            listTabs = state.listTabs,
            entriesByList = updatedEntriesByList,
        )
    }

    private fun resolveOptimisticItem(
        state: TraktLibraryUiState,
        item: LibraryItem,
    ): LibraryItem {
        val itemKey = contentKey(item.id, item.type)
        val existing = state.allItems.firstOrNull {
            allContentKeys(it).contains(itemKey)
        }
        val base = existing ?: item
        val savedAt = base.savedAtEpochMs.takeIf { it > 0L }
            ?: item.savedAtEpochMs.takeIf { it > 0L }
            ?: TraktPlatformClock.nowEpochMs()

        return base.copy(savedAtEpochMs = savedAt)
    }

    private fun rebuildUiState(
        listTabs: List<TraktListTab>,
        entriesByList: Map<String, List<LibraryItem>>,
    ): TraktLibraryUiState {
        val normalizedEntriesByList = linkedMapOf<String, List<LibraryItem>>()
        listTabs.forEach { tab ->
            normalizedEntriesByList[tab.key] = entriesByList[tab.key].orEmpty()
        }

        val membershipByContent = mutableMapOf<String, MutableSet<String>>()
        val writableKeys = listTabs.filter { it.isWritable }.map { it.key }.toSet()
        normalizedEntriesByList.filterKeys { it in writableKeys }.forEach { (listKey, entries) ->
            entries.forEach { entry ->
                allContentKeys(entry).forEach { key ->
                    membershipByContent
                        .getOrPut(key) { mutableSetOf() }
                        .add(listKey)
                }
            }
        }

        val entriesWithMembership = normalizedEntriesByList.mapValues { (_, entries) ->
            entries.map { entry ->
                entry.copy(listKeys = membershipByContent[contentKey(entry.id, entry.type)].orEmpty())
            }
        }

        val allItemsByContent = linkedMapOf<String, LibraryItem>()
        entriesWithMembership.values
            .flatten()
            .sortedByDescending { it.savedAtEpochMs }
            .forEach { entry ->
                val key = contentKey(entry.id, entry.type)
                allItemsByContent[key] = entry.copy(listKeys = membershipByContent[key].orEmpty())
            }

        return TraktLibraryUiState(
            listTabs = listTabs,
            entriesByList = entriesWithMembership,
            allItems = allItemsByContent.values.toList().sortedByDescending { it.savedAtEpochMs },
            membershipByContent = membershipByContent.mapValues { it.value.toSet() },
            isLoading = false,
            hasLoaded = true,
            errorMessage = null,
        )
    }

    private suspend fun fetchSnapshot(
        headers: Map<String, String>,
        isCurrent: () -> Boolean,
        onPartialState: ((TraktLibraryUiState) -> Unit)? = null,
    ): TraktLibraryUiState = withContext(Dispatchers.Default) {
        val now = TraktPlatformClock.nowEpochMs()
        val cachedTabs = _uiState.value.listTabs
        val allTabs = if (
            cachedTabs.isNotEmpty() &&
            now - lastListTabsRefreshAtMs <= LIST_TABS_CACHE_TTL_MS
        ) {
            cachedTabs
        } else {
            fetchListTabs(headers).also {
                if (isCurrent()) lastListTabsRefreshAtMs = now
            }
        }

        val entriesByList = fetchEntriesByList(
            headers = headers,
            allTabs = allTabs,
            onProgress = onPartialState?.let { emitPartial ->
                { partialEntriesByList ->
                    emitPartial(
                        rebuildUiState(
                            listTabs = allTabs,
                            entriesByList = partialEntriesByList,
                        ),
                    )
                }
            },
        )

        rebuildUiState(
            listTabs = allTabs,
            entriesByList = entriesByList,
        )
    }

    private fun loadSnapshotFromDisk() {
        val payload = TraktLibraryStorage.loadPayload().orEmpty().trim()
        if (payload.isBlank()) return

        val cached = runCatching {
            json.decodeFromString<StoredTraktLibraryPayload>(payload)
        }.onFailure {
            log.w { "Failed to parse cached Trakt library payload: ${it.message}" }
        }.getOrNull() ?: return

        snapshotDownloadedAtMs = cached.downloadedAtEpochMs
        val state = rebuildUiState(
            listTabs = cached.listTabs,
            entriesByList = cached.entriesByList,
        )
        _uiState.value = state.copy(isLoading = false, errorMessage = null, hasLoaded = true)
    }

    private fun persistSnapshot(profileId: Int, state: TraktLibraryUiState) {
        val payload = StoredTraktLibraryPayload(
            listTabs = state.listTabs,
            entriesByList = state.entriesByList,
            downloadedAtEpochMs = snapshotDownloadedAtMs,
        )
        TraktLibraryStorage.savePayload(profileId, json.encodeToString(payload))
    }

    private suspend fun traktLibraryLoadErrorMessage(error: Throwable): String {
        val fallback = getString(Res.string.trakt_library_load_failed)
        val detail = error.userVisibleMessage()
        return when {
            detail.isBlank() -> fallback
            detail.equals(fallback, ignoreCase = true) -> fallback
            else -> detail
        }
    }

    private fun Throwable.userVisibleMessage(): String {
        val raw = message?.trim()?.takeIf { it.isNotBlank() }
            ?: toString().trim()
        val firstLine = raw.lines().firstOrNull()?.trim().orEmpty()
        return if (firstLine.length <= MAX_VISIBLE_ERROR_MESSAGE_LENGTH) {
            firstLine
        } else {
            firstLine.take(MAX_VISIBLE_ERROR_MESSAGE_LENGTH).trimEnd() + "..."
        }
    }

    private suspend fun fetchListTabs(headers: Map<String, String>): List<TraktListTab> {
        val watchlistTabs = listOf(
            TraktListTab(
                key = WATCHLIST_KEY,
                title = getString(Res.string.trakt_watchlist),
                type = TraktListType.WATCHLIST,
                sortBy = "rank",
                sortHow = "asc",
            ),
        )
        return watchlistTabs + fetchTraktLibraryListTabs(
            request = { url -> getJsonResponse(headers = headers, url = url) },
        )
    }

    private suspend fun fetchEntriesByList(
        headers: Map<String, String>,
        allTabs: List<TraktListTab>,
        onProgress: ((Map<String, List<LibraryItem>>) -> Unit)? = null,
    ): Map<String, List<LibraryItem>> = coroutineScope {
        val entriesByList = linkedMapOf<String, List<LibraryItem>>()
        allTabs.forEach { tab ->
            entriesByList[tab.key] = emptyList()
        }
        val listSemaphore = Semaphore(LIST_FETCH_CONCURRENCY)
        val contentTabs = allTabs.filter { it.type != TraktListType.WATCHLIST }

        val watchlistDeferred = async {
            listSemaphore.withPermit {
                fetchWatchlistItems(headers)
            }
        }
        val listEntries = contentTabs.associate { tab ->
            tab.key to async {
                val listId = tab.traktListId?.toString() ?: tab.slug.orEmpty()
                if (listId.isBlank()) {
                    emptyList()
                } else {
                    listSemaphore.withPermit {
                        fetchListItems(headers, tab)
                    }
                }
            }
        }

        entriesByList[WATCHLIST_KEY] = watchlistDeferred.await()
        onProgress?.invoke(entriesByList.toMap())

        val pendingEntries = listEntries.toMutableMap()
        while (pendingEntries.isNotEmpty()) {
            val (listKey, listItems) = select<Pair<String, List<LibraryItem>>> {
                pendingEntries.forEach { (key, deferred) ->
                    deferred.onAwait { key to it }
                }
            }
            entriesByList[listKey] = listItems
            pendingEntries.remove(listKey)
            onProgress?.invoke(entriesByList.toMap())
        }

        entriesByList.toMap()
    }

    private suspend fun fetchWatchlistItems(headers: Map<String, String>): List<LibraryItem> {
        val (movieItems, showItems) = coroutineScope {
            val moviesDeferred = async {
                fetchPagedListItems(
                    headers = headers,
                    urlForPage = { page ->
                        "$BASE_URL/users/me/watchlist/movies/rank?extended=full,images&page=$page&limit=$TRAKT_PAGE_LIMIT"
                    },
                )
            }
            val showsDeferred = async {
                fetchPagedListItems(
                    headers = headers,
                    urlForPage = { page ->
                        "$BASE_URL/users/me/watchlist/shows/rank?extended=full,images&page=$page&limit=$TRAKT_PAGE_LIMIT"
                    },
                )
            }
            moviesDeferred.await() to showsDeferred.await()
        }
        return (movieItems + showItems)
            .mapNotNull(::mapToLibraryItem)
            .sortedByDescending { it.savedAtEpochMs }
    }

    private suspend fun fetchListItems(
        headers: Map<String, String>,
        tab: TraktListTab,
    ): List<LibraryItem> {
        val listId = tab.traktListId?.toString() ?: tab.slug.orEmpty()
        if (listId.isBlank()) return emptyList()

        val itemsBase = traktLibraryListItemsUrl(tab)
        if (tab.type == TraktListType.SMART) {
            return fetchPagedListItems(headers) { page ->
                "$itemsBase?extended=full,images&page=$page&limit=$TRAKT_PAGE_LIMIT"
            }.mapNotNull(::mapToLibraryItem)
        }
        val sortQuery = buildSortQuery(tab.sortBy, tab.sortHow)
        val (movieItems, showItems) = coroutineScope {
            val moviesDeferred = async {
                fetchPagedListItems(
                    headers = headers,
                    urlForPage = { page ->
                        "$itemsBase/movie?extended=full,images&page=$page&limit=$TRAKT_PAGE_LIMIT$sortQuery"
                    },
                )
            }
            val showsDeferred = async {
                fetchPagedListItems(
                    headers = headers,
                    urlForPage = { page ->
                        "$itemsBase/show?extended=full,images&page=$page&limit=$TRAKT_PAGE_LIMIT$sortQuery"
                    },
                )
            }
            moviesDeferred.await() to showsDeferred.await()
        }

        return (movieItems + showItems)
            .mapNotNull(::mapToLibraryItem)
            .sortedWith(
                compareBy<LibraryItem> { it.traktRank ?: Int.MAX_VALUE }
                    .thenByDescending { it.savedAtEpochMs },
            )
    }

    private suspend fun fetchPagedListItems(
        headers: Map<String, String>,
        urlForPage: (Int) -> String,
    ): List<TraktListItemDto> {
        return fetchTraktLibraryPages(
            fetchPage = { page -> getJsonResponse(headers = headers, url = urlForPage(page)) },
            decodeItems = { body -> json.decodeFromString<List<TraktListItemDto>>(body) },
        )
    }

    private suspend fun getJsonResponse(
        headers: Map<String, String>,
        url: String,
    ): RawHttpResponse {
        val response = getRequest(url, mapOf("Accept" to "application/json") + headers)
        if (response.status !in 200..299) {
            throw UserFacingException(errorMessageForStatus(response.status, localizedString(Res.string.trakt_error_request_failed)))
        }
        if (response.body.isBlank()) {
            throw UserFacingException(localizedString(Res.string.trakt_error_empty_response))
        }
        return response
    }

    private suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String>,
    ): RawHttpResponse {
        val response = httpRequestRaw(
            method = "POST",
            url = url,
            headers = mapOf(
                "Accept" to "application/json",
                "Content-Type" to "application/json",
            ) + headers,
            body = body,
            followRedirects = true,
        )
        if (response.status !in 200..299) {
            throw UserFacingException(errorMessageForStatus(response.status, localizedString(Res.string.trakt_error_request_failed)))
        }
        return response
    }

    private fun buildSortQuery(sortBy: String?, sortHow: String?): String = buildString {
        sortBy?.takeIf { it.isNotBlank() }?.let { append("&sort_by=").append(it) }
        sortHow?.takeIf { it.isNotBlank() }?.let { append("&sort_how=").append(it) }
    }

    private suspend fun addToWatchlist(headers: Map<String, String>, item: LibraryItem) {
        val body = buildMutationBody(item)
        val response = postJson(
            url = "$BASE_URL/sync/watchlist",
            body = body,
            headers = headers,
        )
        if (!isSuccessfulAddResponse(response.body)) {
            throw UserFacingException(errorMessageForStatus(response.status, localizedString(Res.string.trakt_error_add_watchlist_failed)))
        }
    }

    private suspend fun removeFromWatchlist(headers: Map<String, String>, item: LibraryItem) {
        val body = buildMutationBody(item)
        postJson(
            url = "$BASE_URL/sync/watchlist/remove",
            body = body,
            headers = headers,
        )
    }

    private suspend fun addToPersonalList(headers: Map<String, String>, listId: String, item: LibraryItem) {
        val body = buildMutationBody(item)
        val response = postJson(
            url = "$BASE_URL/users/me/lists/$listId/items",
            body = body,
            headers = headers,
        )
        if (!isSuccessfulAddResponse(response.body)) {
            throw UserFacingException(errorMessageForStatus(response.status, localizedString(Res.string.trakt_error_add_list_failed)))
        }
    }

    private suspend fun removeFromPersonalList(headers: Map<String, String>, listId: String, item: LibraryItem) {
        val body = buildMutationBody(item)
        postJson(
            url = "$BASE_URL/users/me/lists/$listId/items/remove",
            body = body,
            headers = headers,
        )
    }

    private suspend fun buildMutationBody(item: LibraryItem): String {
        val type = normalizeType(item.type)
        val ids = resolveIds(item)
        if (!ids.hasAnyId()) {
            throw UserFacingException(localizedString(Res.string.trakt_error_missing_ids))
        }

        val request = if (type == "movie") {
            TraktListItemsMutationRequestDto(
                movies = listOf(
                    TraktListMovieRequestItemDto(
                        title = item.name,
                        year = extractYear(item.releaseInfo),
                        ids = ids,
                    ),
                ),
            )
        } else {
            TraktListItemsMutationRequestDto(
                shows = listOf(
                    TraktListShowRequestItemDto(
                        title = item.name,
                        year = extractYear(item.releaseInfo),
                        ids = ids,
                    ),
                ),
            )
        }
        return json.encodeToString(request)
    }

    private fun resolveIds(item: LibraryItem): TraktIdsDto {
        val parsed = parseTraktContentIds(item.id)

        return TraktIdsDto(
            imdb = item.imdbId ?: parsed.imdb,
            tmdb = item.tmdbId ?: parsed.tmdb,
            trakt = item.traktId ?: parsed.trakt,
        )
    }

    private fun mapToLibraryItem(item: TraktListItemDto): LibraryItem? {
        val movie = item.movie
        val show = item.show
        val type = when (item.type?.lowercase()) {
            "movie" -> "movie"
            "show" -> "series"
            else -> return null
        }
        val media = when (type) {
            "movie" -> movie
            else -> show
        } ?: return null
        val ids = media.ids

        val fallbackId = when {
            ids?.trakt != null -> "trakt:${ids.trakt}"
            item.id != null -> "trakt-item:${item.id}"
            !media.title.isNullOrBlank() -> "${type}:${media.title.lowercase()}:${media.year ?: 0}"
            else -> null
        } ?: return null

        val id = normalizeTraktContentId(
            ids?.toExternalIds(),
            fallback = fallbackId,
        ).takeIf { it.isNotBlank() }
            ?: return null

        val poster = media.images.traktBestPosterUrl()
        val banner = media.images.traktBestBackdropUrl()
        val logo = media.images.traktBestLogoUrl()

        val savedAt = item.listedAt
            ?.takeIf { it.isNotBlank() }
            ?.let(TraktPlatformClock::parseIsoDateTimeToEpochMs)
            ?: TraktPlatformClock.nowEpochMs()

        return LibraryItem(
            id = id,
            type = type,
            name = media.title?.ifBlank { id } ?: id,
            poster = poster,
            banner = banner,
            logo = logo,
            description = media.overview,
            releaseInfo = media.year?.toString(),
            imdbRating = media.rating?.toString(),
            traktVotes = media.votes,
            genres = media.genres.orEmpty(),
            traktRank = item.rank,
            imdbId = ids?.imdb?.takeIf { it.isNotBlank() },
            tmdbId = ids?.tmdb,
            traktId = ids?.trakt,
            savedAtEpochMs = savedAt,
        )
    }

    private fun contentKey(itemId: String, itemType: String): String {
        val parsed = parseTraktContentIds(itemId)
        val normalizedId = normalizeTraktContentId(parsed, fallback = itemId.trim())
        val stableId = normalizedId.ifBlank { itemId.trim() }
        return "${normalizeType(itemType)}:$stableId"
    }

    private fun allContentKeys(entry: LibraryItem): Set<String> {
        val type = normalizeType(entry.type)
        val keys = mutableSetOf(contentKey(entry.id, entry.type))
        entry.imdbId?.takeIf { it.isNotBlank() }?.let { keys.add("$type:$it") }
        entry.tmdbId?.let { keys.add("$type:tmdb:$it") }
        entry.traktId?.let { keys.add("$type:trakt:$it") }
        return keys
    }

    private fun isSuccessfulAddResponse(body: String): Boolean {
        if (body.isBlank()) return false
        val parsed = runCatching {
            json.decodeFromString<TraktListItemsMutationResponseDto>(body)
        }.getOrNull() ?: return false
        val added = parsed.added
        val existing = parsed.existing
        val addCount = (added?.movies ?: 0) + (added?.shows ?: 0) + (added?.seasons ?: 0) + (added?.episodes ?: 0)
        val existingCount = (existing?.movies ?: 0) + (existing?.shows ?: 0) + (existing?.seasons ?: 0) + (existing?.episodes ?: 0)
        return addCount > 0 || existingCount > 0
    }

    private fun localizedString(resource: StringResource): String = runBlocking { getString(resource) }

    private fun errorMessageForStatus(status: Int, defaultMessage: String): String =
        when (status) {
            401, 403 -> localizedString(Res.string.trakt_error_authorization_expired)
            404 -> localizedString(Res.string.trakt_error_list_not_found)
            420 -> localizedString(Res.string.trakt_error_list_limit_reached)
            429 -> localizedString(Res.string.trakt_error_rate_limit_reached)
            else -> "$defaultMessage ($status)"
        }

    private fun normalizeType(type: String): String {
        val normalized = type.trim().lowercase()
        return when (normalized) {
            "movie", "film" -> "movie"
            "tv", "show", "series", "tvshow" -> "series"
            else -> normalized
        }
    }

    private fun extractYear(releaseInfo: String?): Int? {
        if (releaseInfo.isNullOrBlank()) return null
        val yearText = Regex("(19|20)\\d{2}").find(releaseInfo)?.value ?: return null
        return yearText.toIntOrNull()
    }

    private fun TraktIdsDto.hasAnyId(): Boolean =
        trakt != null || !imdb.isNullOrBlank() || tmdb != null

    private fun TraktIdsDto.toExternalIds(): TraktExternalIds =
        TraktExternalIds(
            trakt = trakt,
            imdb = imdb,
            tmdb = tmdb,
        )
}

@Serializable
private data class StoredTraktLibraryPayload(
    val listTabs: List<TraktListTab> = emptyList(),
    val entriesByList: Map<String, List<LibraryItem>> = emptyMap(),
    val downloadedAtEpochMs: Long? = null,
)

@Serializable
private data class TraktListItemDto(
    val rank: Int? = null,
    val id: Long? = null,
    @SerialName("listed_at") val listedAt: String? = null,
    val type: String? = null,
    val movie: TraktMediaDto? = null,
    val show: TraktMediaDto? = null,
)

@Serializable
private data class TraktMediaDto(
    val title: String? = null,
    val year: Int? = null,
    val ids: TraktIdsDto? = null,
    val overview: String? = null,
    val rating: Double? = null,
    val votes: Int? = null,
    val genres: List<String>? = null,
    val images: TraktImagesDto? = null,
)

@Serializable
private data class TraktIdsDto(
    val trakt: Int? = null,
    val imdb: String? = null,
    val tmdb: Int? = null,
)

@Serializable
private data class TraktListItemsMutationRequestDto(
    val movies: List<TraktListMovieRequestItemDto>? = null,
    val shows: List<TraktListShowRequestItemDto>? = null,
)

@Serializable
private data class TraktListItemsMutationResponseDto(
    val added: TraktListMutationCountDto? = null,
    val existing: TraktListMutationCountDto? = null,
    val deleted: TraktListMutationCountDto? = null,
)

@Serializable
private data class TraktListMutationCountDto(
    val movies: Int? = null,
    val shows: Int? = null,
    val seasons: Int? = null,
    val episodes: Int? = null,
)

@Serializable
private data class TraktListMovieRequestItemDto(
    val title: String? = null,
    val year: Int? = null,
    val ids: TraktIdsDto? = null,
)

@Serializable
private data class TraktListShowRequestItemDto(
    val title: String? = null,
    val year: Int? = null,
    val ids: TraktIdsDto? = null,
)
