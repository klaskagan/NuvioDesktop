package com.nuvio.app.features.watched

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.ProfilePayloadWriter
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.tracking.ensureTrackingProvidersRegistered
import com.nuvio.app.features.addons.ADDON_LIBRARY_RESOURCE
import com.nuvio.app.features.addons.AddonEventDispatcher
import com.nuvio.app.features.addons.AddonLibraryAction
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerWatched
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.TrackingWatchedProvider
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.tracking.effectiveWatchProgressSource
import com.nuvio.app.features.tracking.providerId
import com.nuvio.app.features.watching.domain.isSeriesLikeWatchingContentType
import com.nuvio.app.features.watching.sync.SupabaseWatchedSyncAdapter
import com.nuvio.app.features.watching.sync.WatchedDeltaEvent
import com.nuvio.app.features.watching.sync.WatchedSyncAdapter
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal enum class WatchedTrackerHistorySync {
    Mirror,
    Skip,
}

internal data class WatchedPushOutcome(
    val nuvioSyncSucceeded: Boolean = false,
    val succeededTrackerProviderIds: Set<TrackingProviderId> = emptySet(),
)

internal fun shouldMirrorWatchedMarkToTrackers(
    sync: WatchedTrackerHistorySync,
    hasConnectedTracker: Boolean,
): Boolean = sync == WatchedTrackerHistorySync.Mirror && hasConnectedTracker

internal data class WatchedSourceOperation(
    val source: WatchProgressSource,
    val generation: Long,
)

internal fun isWatchedSourceOperationCurrent(
    operation: WatchedSourceOperation,
    activeSource: WatchProgressSource,
    activeGeneration: Long,
): Boolean = operation.source == activeSource && operation.generation == activeGeneration

internal fun watchedItemsForSource(
    source: WatchProgressSource,
    nuvioItems: Collection<WatchedItem>,
    providerItems: Map<TrackingProviderId, Collection<WatchedItem>>,
): Collection<WatchedItem> = source.providerId
    ?.let { providerId -> providerItems[providerId].orEmpty() }
    ?: nuvioItems

internal fun shouldAcknowledgeNuvioWatchedPush(
    source: WatchProgressSource,
    outcome: WatchedPushOutcome,
): Boolean = source.providerId == null && outcome.nuvioSyncSucceeded

internal fun replaceWatchedItemsForSource(
    source: WatchProgressSource,
    nuvioItems: MutableMap<String, WatchedItem>,
    providerItems: MutableMap<TrackingProviderId, MutableMap<String, WatchedItem>>,
    replacement: Map<String, WatchedItem>,
) {
    val target = source.providerId
        ?.let { providerId -> providerItems.getOrPut(providerId, ::mutableMapOf) }
        ?: nuvioItems
    target.clear()
    target.putAll(replacement)
}

internal suspend fun <T> watchedProviderRefreshOrNull(
    refresh: suspend () -> T,
    onFailure: (Throwable) -> Unit,
): T? = try {
    refresh()
} catch (error: CancellationException) {
    throw error
} catch (error: Throwable) {
    onFailure(error)
    null
}

/**
 * [published] (newest first) with the items of [changedKeys] replaced by [current], what is stored for
 * those keys now. One pass that builds a key only for the titles in [changedIds] (trimmed, as in a
 * key), without sorting the list again.
 */
internal fun replacePublishedWatchedItems(
    published: List<WatchedItem>,
    changedIds: Set<String>,
    changedKeys: Set<String>,
    current: Collection<WatchedItem>,
): List<WatchedItem> {
    val added = current.map(WatchedItem::normalizedMarkedAt).sortedByDescending { it.markedAtEpochMs }
    val result = ArrayList<WatchedItem>(published.size + added.size)
    var nextAdded = 0
    published.forEach { item ->
        val replaced = item.id.trim() in changedIds &&
            watchedItemKey(item.type, item.id, item.season, item.episode) in changedKeys
        if (replaced) return@forEach
        while (nextAdded < added.size && added[nextAdded].markedAtEpochMs > item.markedAtEpochMs) {
            result += added[nextAdded++]
        }
        result += item
    }
    while (nextAdded < added.size) result += added[nextAdded++]
    return result
}

internal fun extraWatchedKeysChanged(
    previous: Set<String>?,
    current: Set<String>,
): Boolean = previous.orEmpty() != current

// Older builds drop a stored watched value longer than this when they load it. While the history
// fits, it is saved in the shape they read; above it, items are grouped per title like provider items.
private const val legacyWatchedPayloadMaxChars = 4 * 1024 * 1024

internal fun encodeStoredWatchedPayload(json: Json, payload: StoredWatchedPayload): String {
    val legacy = json.encodeToString(StoredWatchedPayload.serializer(), payload)
    if (legacy.length <= legacyWatchedPayloadMaxChars || payload.items.isEmpty()) return legacy
    return json.encodeToString(
        StoredWatchedPayload.serializer(),
        payload.copy(
            items = emptyList(),
            itemGroups = compactProviderWatchedItems(payload.items),
            deltaCursorEventId = 0L,
            deltaInitialized = false,
            itemGroupsDeltaCursorEventId = payload.deltaCursorEventId,
            itemGroupsDeltaInitialized = payload.deltaInitialized,
        ),
    )
}

internal class DecodedWatchedPayload(
    val payload: StoredWatchedPayload,
    /** Type of the error that stopped a full decode; null when everything decoded. */
    val failure: String? = null,
) {
    val complete: Boolean get() = failure == null
}

/**
 * Decodes a stored watched value of any size. A value that does not fully decode keeps every field,
 * item and provider snapshot that does, and asks for a full pull from sync, because items may be missing.
 */
internal fun decodeStoredWatchedPayload(json: Json, payload: String): DecodedWatchedPayload =
    try {
        val decoded = json.decodeFromString(StoredWatchedPayload.serializer(), payload)
        DecodedWatchedPayload(
            payload = if (decoded.itemGroups.isEmpty()) {
                decoded
            } else {
                decoded.copy(
                    deltaCursorEventId = decoded.itemGroupsDeltaCursorEventId,
                    deltaInitialized = decoded.itemGroupsDeltaInitialized,
                )
            },
        )
    } catch (error: Exception) {
        DecodedWatchedPayload(
            payload = decodeReadableWatchedPayload(json, payload),
            failure = error::class.simpleName ?: "Exception",
        )
    }

private fun decodeReadableWatchedPayload(json: Json, payload: String): StoredWatchedPayload {
    val root = try {
        json.parseToJsonElement(payload) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return StoredWatchedPayload()

    fun <T> decodeOrNull(deserializer: DeserializationStrategy<T>, element: JsonElement): T? =
        try {
            json.decodeFromJsonElement(deserializer, element)
        } catch (_: Exception) {
            null
        }

    fun <T> readableList(name: String, deserializer: DeserializationStrategy<T>): List<T> =
        (root[name] as? JsonArray).orEmpty().mapNotNull { element -> decodeOrNull(deserializer, element) }

    fun readableKeys(name: String): Set<String> =
        root[name]?.let { element -> decodeOrNull(SetSerializer(String.serializer()), element) }.orEmpty()

    return StoredWatchedPayload(
        items = readableList("items", WatchedItem.serializer()),
        itemGroups = readableList("itemGroups", StoredWatchedItemGroup.serializer()),
        fullyWatchedSeriesKeys = readableKeys("fullyWatchedSeriesKeys"),
        expandedSiblingKeys = readableKeys("expandedSiblingKeys"),
        lastSuccessfulPushEpochMs = root["lastSuccessfulPushEpochMs"]
            ?.let { element -> decodeOrNull(Long.serializer(), element) }
            ?: 0L,
        deltaCursorEventId = 0L,
        deltaInitialized = false,
        dirtyWatchedKeys = readableKeys("dirtyWatchedKeys"),
        providerPayloads = (root["providerPayloads"] as? JsonObject).orEmpty()
            .mapNotNull { (storageId, element) ->
                decodeOrNull(StoredProviderWatchedPayload.serializer(), element)?.let { storageId to it }
            }
            .toMap(),
    )
}

object WatchedRepository {
    /** What a save writes, copied under the items lock; sorting, grouping and encoding happen later. */
    private class WatchedSaveSnapshot(
        val nuvioItems: List<WatchedItem>,
        val providerItems: Map<TrackingProviderId, List<WatchedItem>>,
        val dirtyNuvioKeys: Set<String>,
        val dirtyProviderKeys: Map<TrackingProviderId, Set<String>>,
        val providerIds: Set<TrackingProviderId>,
        val nuvioFullyWatchedSeriesKeys: Set<String>,
        val providerFullyWatchedSeriesKeys: Map<TrackingProviderId, Set<String>>,
        val providerExtraWatchedKeys: Map<TrackingProviderId, Set<String>>,
        val expandedSiblingKeys: Set<String>,
        val lastSuccessfulPushEpochMs: Long,
        val deltaCursorEventId: Long,
        val deltaInitialized: Boolean,
    )

    private data class WatchedRefreshOperation(
        val profileId: Int,
        val profileGeneration: Long,
        val sourceOperation: WatchedSourceOperation,
    )

    private data class PulledRevision(val revision: String, val pulledAtEpochMs: Long)

    /** Not every remote change moves a provider's revision, so an older pull is repeated anyway. */
    private const val unchangedPullMaxAgeMs = 30L * 60L * 1_000L
    private const val watchedItemsPageSize = 900
    private const val watchedItemsDeltaPageSize = 900
    private const val watchedDeltaOperationUpsert = "upsert"
    private const val watchedDeltaOperationDelete = "delete"
    private const val watchedDiagnosticSampleLimit = 10

    private val accountScopeLock = SynchronizedObject()
    private var accountScopeJob: Job = SupervisorJob()
    private var accountScope = CoroutineScope(accountScopeJob + Dispatchers.Default)
    private val log = Logger.withTag("WatchedRepository")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    // A mark from a poster, menu or Details runs on the UI thread: the history is encoded and
    // written in the background, the way watch progress is saved.
    private val saveWriter = ProfilePayloadWriter<WatchedSaveSnapshot>(
        name = "watched history",
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        encode = { snapshot -> encodeStoredWatchedPayload(json, snapshot.toStoredPayload()) },
        write = WatchedStorage::savePayload,
    )

    private val _uiState = MutableStateFlow(WatchedUiState())
    val uiState: StateFlow<WatchedUiState> = _uiState.asStateFlow()
    private val _fullyWatchedSeriesKeys = MutableStateFlow<Set<String>>(emptySet())
    val fullyWatchedSeriesKeys: StateFlow<Set<String>> = _fullyWatchedSeriesKeys.asStateFlow()

    private var hasLoaded = false
    private var currentProfileId: Int = 1
    private var profileGeneration: Long = 0L
    private var activeSource: WatchProgressSource = WatchProgressSource.NUVIO_SYNC
    private var sourceGeneration: Long = 0L
    private val itemsStore = WatchedItemsStore()

    // Guards what is published and the source generation it was built for: a change is applied to the
    // published list only while that list still belongs to the same source and profile.
    private val publishLock = SynchronizedObject()
    private var publishedSourceGeneration: Long? = null
    private var nuvioFullyWatchedSeriesKeys: Set<String> = emptySet()
    private var providerFullyWatchedSeriesKeys: MutableMap<TrackingProviderId, Set<String>> = mutableMapOf()
    private var expandedSiblingKeys: Set<String> = emptySet()
    private var providerExtraWatchedKeys: MutableMap<TrackingProviderId, Set<String>> = mutableMapOf()
    private var nuvioHasLoaded: Boolean = false
    private var loadedProviders: MutableSet<TrackingProviderId> = mutableSetOf()
    private var nuvioHasLoadedRemote: Boolean = false
    private var providersLoadedFromRemote: MutableSet<TrackingProviderId> = mutableSetOf()
    /** What each provider's loaded history was pulled for. Dropped on a local change, which may not reach the provider. */
    private val pulledRevisions = MutableStateFlow<Map<TrackingProviderId, PulledRevision>>(emptyMap())
    /** Counts local changes, so a pull they overlap isn't kept as up to date. */
    private val localProviderEdits = MutableStateFlow(0L)
    private var lastSuccessfulPushEpochMs: Long = 0L
    private var deltaCursorEventId: Long = 0L
    private var deltaInitialized: Boolean = false
    internal var syncAdapter: WatchedSyncAdapter = SupabaseWatchedSyncAdapter
    private var extraKeysObserverJob: Job? = null

    fun ensureLoaded() {
        ensureTrackingProvidersRegistered()
        TrackingProviderRegistry.ensureLoaded()
        TrackingSettingsRepository.ensureLoaded()
        if (!hasLoaded) {
            loadFromDisk(ProfileRepository.activeProfileId)
            activateEffectiveSource(
                effectiveWatchedSource(
                    requestedSource = TrackingSettingsRepository.uiState.value.watchProgressSource,
                    connectedProviderIds = connectedWatchedProviderIds(),
                ),
            )
        }
        startExtraKeysObserverIfNeeded()
    }

    fun onProfileChanged(profileId: Int) {
        if (profileId == currentProfileId && hasLoaded) return
        loadFromDisk(profileId)
    }

    fun clearLocalState() {
        // Saves still on their way are written first; the sign-out wipe that follows holds any later
        // write until it is done (LocalAccountDataCleaner).
        saveWriter.flush()
        val previousAccountJob = synchronized(accountScopeLock) {
            accountScopeJob.also {
                accountScopeJob = SupervisorJob()
                accountScope = CoroutineScope(accountScopeJob + Dispatchers.Default)
            }
        }
        previousAccountJob.cancel()
        extraKeysObserverJob = null
        hasLoaded = false
        currentProfileId = 1
        profileGeneration += 1L
        activeSource = WatchProgressSource.NUVIO_SYNC
        sourceGeneration += 1L
        itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            nuvioItems.clear()
            providerItems.clear()
            dirtyNuvioKeys.clear()
            dirtyProviderKeys.clear()
        }
        nuvioFullyWatchedSeriesKeys = emptySet()
        providerFullyWatchedSeriesKeys.clear()
        expandedSiblingKeys = emptySet()
        providerExtraWatchedKeys.clear()
        nuvioHasLoaded = false
        loadedProviders.clear()
        nuvioHasLoadedRemote = false
        providersLoadedFromRemote.clear()
        pulledRevisions.value = emptyMap()
        lastSuccessfulPushEpochMs = 0L
        deltaCursorEventId = 0L
        deltaInitialized = false
        synchronized(publishLock) {
            publishedSourceGeneration = null
            _fullyWatchedSeriesKeys.value = emptySet()
            _uiState.value = WatchedUiState()
        }
    }

    private fun loadFromDisk(profileId: Int) {
        // The last save of the profile we leave (or load again) is on disk before it is read.
        saveWriter.flush()
        currentProfileId = profileId
        profileGeneration += 1L
        activeSource = WatchProgressSource.NUVIO_SYNC
        sourceGeneration += 1L
        hasLoaded = true
        itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            nuvioItems.clear()
            providerItems.clear()
            dirtyNuvioKeys.clear()
            dirtyProviderKeys.clear()
        }
        nuvioFullyWatchedSeriesKeys = emptySet()
        providerFullyWatchedSeriesKeys.clear()
        expandedSiblingKeys = emptySet()
        providerExtraWatchedKeys.clear()
        nuvioHasLoaded = true
        loadedProviders.clear()
        nuvioHasLoadedRemote = false
        providersLoadedFromRemote.clear()
        pulledRevisions.value = emptyMap()

        val payload = WatchedStorage.loadPayload(profileId).orEmpty().trim()
        if (payload.isNotEmpty()) {
            val decoded = decodeStoredWatchedPayload(json, payload)
            if (!decoded.complete) {
                WatchedStorage.keepUnreadablePayload(profileId, payload)
                log.w {
                    "Stored watched history did not fully decode profile=$profileId chars=${payload.length} " +
                        "error=${decoded.failure}; loaded the readable part, kept a copy of the stored value, " +
                        "next refresh pulls in full"
                }
            }
            val storedPayload = decoded.payload
            lastSuccessfulPushEpochMs = storedPayload.lastSuccessfulPushEpochMs
            deltaCursorEventId = storedPayload.deltaCursorEventId
            deltaInitialized = storedPayload.deltaInitialized
            val restoredItems = (storedPayload.items + expandProviderWatchedItems(storedPayload.itemGroups))
                .map(WatchedItem::normalizedMarkedAt)
                .associateBy { watchedItemKey(it.type, it.id, it.season, it.episode) }
            val restoredProviderPayloads = storedPayload.providerPayloads.mapNotNull { (storageId, providerPayload) ->
                TrackingProviderId.fromStorage(storageId)?.let { providerId -> providerId to providerPayload }
            }.toMap()
            itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
                nuvioItems.putAll(restoredItems)
                dirtyNuvioKeys += storedPayload.dirtyWatchedKeys.filter { key -> key in restoredItems }
                restoredProviderPayloads.forEach { (providerId, providerPayload) ->
                    val providerItemsByKey = (providerPayload.items + expandProviderWatchedItems(providerPayload.itemGroups))
                        .map(WatchedItem::normalizedMarkedAt)
                        .associateBy { watchedItemKey(it.type, it.id, it.season, it.episode) }
                    providerItems[providerId] = providerItemsByKey.toMutableMap()
                    dirtyProviderKeys[providerId] = providerPayload.dirtyWatchedKeys
                        .filterTo(mutableSetOf()) { key -> key in providerItemsByKey }
                }
            }
            nuvioFullyWatchedSeriesKeys = storedPayload.fullyWatchedSeriesKeys
            expandedSiblingKeys = storedPayload.expandedSiblingKeys
            restoredProviderPayloads.forEach { (providerId, providerPayload) ->
                providerFullyWatchedSeriesKeys[providerId] = providerPayload.fullyWatchedSeriesKeys
                providerExtraWatchedKeys[providerId] =
                    providerPayload.extraWatchedKeys + expandExtraWatchedKeys(providerPayload.extraWatchedKeyGroups)
            }
            loadedProviders += restoredProviderPayloads.keys
        } else {
            lastSuccessfulPushEpochMs = 0L
            deltaCursorEventId = 0L
            deltaInitialized = false
            nuvioFullyWatchedSeriesKeys = emptySet()
        }

        publish()
    }

    internal fun activateSource(source: WatchProgressSource): WatchProgressSource {
        if (!hasLoaded) {
            loadFromDisk(ProfileRepository.activeProfileId)
        }
        return activateEffectiveSource(source)
    }

    private fun activateEffectiveSource(source: WatchProgressSource): WatchProgressSource {
        if (activeSource == source) {
            log.i {
                "Watched source activation unchanged source=$source generation=$sourceGeneration " +
                    "items=${itemCountForSource(source)} loaded=${hasLoadedSource(source)}"
            }
            return source
        }
        val previousSource = activeSource
        activeSource = source
        sourceGeneration += 1L
        stopExtraKeysObserver()
        log.i {
            "Watched source activated previous=$previousSource current=$source generation=$sourceGeneration " +
                "provider=${source.providerId?.storageId}"
        }
        publish()
        startExtraKeysObserverIfNeeded()
        return source
    }

    private fun newRefreshOperation(profileId: Int): WatchedRefreshOperation? {
        if (ProfileRepository.activeProfileId != profileId) return null
        if (!hasLoaded || currentProfileId != profileId) return null
        return WatchedRefreshOperation(
            profileId = profileId,
            profileGeneration = profileGeneration,
            sourceOperation = WatchedSourceOperation(
                source = activeSource,
                generation = sourceGeneration,
            ),
        )
    }

    private fun isActiveOperation(operation: WatchedRefreshOperation): Boolean =
        currentProfileId == operation.profileId &&
            profileGeneration == operation.profileGeneration &&
            ProfileRepository.activeProfileId == operation.profileId &&
            isWatchedSourceOperationCurrent(
                operation = operation.sourceOperation,
                activeSource = activeSource,
                activeGeneration = sourceGeneration,
            )

    suspend fun pullFromServer(profileId: Int) {
        TrackingProviderRegistry.ensureLoaded()
        TrackingSettingsRepository.ensureLoaded()
        refreshForSource(
            profileId = profileId,
            source = effectiveWatchedSource(
                requestedSource = TrackingSettingsRepository.uiState.value.watchProgressSource,
                connectedProviderIds = connectedWatchedProviderIds(),
            ),
            forceSnapshot = false,
        )
    }

    suspend fun forceSnapshotRefreshFromServer(profileId: Int) {
        TrackingProviderRegistry.ensureLoaded()
        TrackingSettingsRepository.ensureLoaded()
        refreshForSource(
            profileId = profileId,
            source = effectiveWatchedSource(
                requestedSource = TrackingSettingsRepository.uiState.value.watchProgressSource,
                connectedProviderIds = connectedWatchedProviderIds(),
            ),
            forceSnapshot = true,
        )
    }

    internal suspend fun refreshForSource(
        profileId: Int,
        source: WatchProgressSource,
        forceSnapshot: Boolean = true,
    ): Boolean {
        TrackingProviderRegistry.ensureLoaded()
        TrackingSettingsRepository.ensureLoaded()
        if (ProfileRepository.activeProfileId != profileId) {
            log.d { "Skipping watched refresh for inactive profile $profileId" }
            return false
        }
        if (!hasLoaded || currentProfileId != profileId) {
            loadFromDisk(profileId)
        }

        val effectiveSource = activateEffectiveSource(source)
        val operation = newRefreshOperation(profileId) ?: return false
        log.i {
            "Watched refresh request profile=$profileId requestedSource=$source effectiveSource=$effectiveSource " +
                "forceSnapshot=$forceSnapshot profileGeneration=$profileGeneration " +
                "sourceGeneration=$sourceGeneration"
        }
        if (effectiveSource.providerId == null) {
            val authState = AuthRepository.state.value
            if (authState !is AuthState.Authenticated || authState.isAnonymous) {
                // Local watched state is authoritative when this account has no Nuvio upstream.
                nuvioHasLoaded = true
                nuvioHasLoadedRemote = true
                publish()
                return true
            }
        }
        return try {
            effectiveSource.providerId?.let { providerId ->
                val provider = TrackingProviderRegistry.watchedProvider(providerId)
                    ?: run {
                        log.w { "Watched provider missing provider=${providerId.storageId} source=$effectiveSource" }
                        return false
                    }
                pullProviderSnapshotIfChanged(
                    provider = provider,
                    operation = operation,
                    profileId = profileId,
                    force = forceSnapshot,
                )
            } ?: if (forceSnapshot) {
                refreshNuvioSnapshot(
                    operation = operation,
                    profileId = profileId,
                )
            } else {
                pullSupabaseDeltaFromServer(
                    operation = operation,
                    profileId = profileId,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.e(error) { "Failed to refresh watched items from $effectiveSource" }
            false
        }
    }

    /**
     * Pulls a tracker's whole watched history, unless this is an ordinary refresh (each return to
     * the window) and the provider says nothing changed since the last pull (NUVIO-BUG-167).
     */
    private suspend fun pullProviderSnapshotIfChanged(
        provider: TrackingWatchedProvider,
        operation: WatchedRefreshOperation,
        profileId: Int,
        force: Boolean,
    ): Boolean {
        val providerId = provider.providerId
        val known = pulledRevisions.value[providerId]?.takeIf {
            !force &&
                providerId in providersLoadedFromRemote &&
                WatchedClock.nowEpochMs() - it.pulledAtEpochMs in 0..unchangedPullMaxAgeMs
        }
        // Read before the pull and kept only once it is applied, so a change made meanwhile still
        // counts as new next time.
        val revision = try {
            provider.remoteRevision(profileId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            // With history loaded, a failed check is a failed refresh, not a reason to pull it all.
            if (known != null) throw error
            log.w { "Watched change check failed provider=${providerId.storageId}: ${error.message}" }
            null
        }
        if (!isActiveOperation(operation)) return false
        if (known != null && revision == known.revision) {
            log.i { "Watched refresh skipped, nothing changed provider=${providerId.storageId} profile=$profileId" }
            return true
        }

        pulledRevisions.update { it - providerId }
        val editsBeforePull = localProviderEdits.value
        val pulledAt = WatchedClock.nowEpochMs()
        val applied = pullSnapshotFromAdapter(
            adapter = provider,
            operation = operation,
            profileId = profileId,
            resetDeltaState = true,
        )
        if (applied && revision != null && localProviderEdits.value == editsBeforePull) {
            pulledRevisions.update { it + (providerId to PulledRevision(revision, pulledAt)) }
        }
        return applied
    }

    private fun dropPulledRevision(providerId: TrackingProviderId) {
        localProviderEdits.update { it + 1L }
        pulledRevisions.update { it - providerId }
    }

    private suspend fun refreshNuvioSnapshot(
        operation: WatchedRefreshOperation,
        profileId: Int,
    ): Boolean {
        val cursorBeforeSnapshot = try {
            syncAdapter.getDeltaCursor(profileId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
        if (!isActiveOperation(operation)) return false

        val applied = pullSnapshotFromAdapter(
            adapter = syncAdapter,
            operation = operation,
            profileId = profileId,
            resetDeltaState = cursorBeforeSnapshot == null,
        )
        if (!applied || !isActiveOperation(operation)) return false
        if (cursorBeforeSnapshot != null) {
            deltaCursorEventId = cursorBeforeSnapshot
            deltaInitialized = true
            persist()
        }
        return true
    }

    private suspend fun pullSnapshotFromAdapter(
        adapter: WatchedSyncAdapter,
        operation: WatchedRefreshOperation,
        profileId: Int,
        resetDeltaState: Boolean,
    ): Boolean {
        val serverItems = adapter.pull(
            profileId = profileId,
            pageSize = watchedItemsPageSize,
        )
        val fullyWatchedSeriesKeys = adapter.pullFullyWatchedSeriesKeys(profileId)
        val extraWatchedKeys = adapter.pullExtraWatchedKeys(profileId)
        val source = operation.sourceOperation.source
        log.i {
            "Watched adapter result source=$source provider=${source.providerId?.storageId ?: "nuvio"} " +
                "profile=$profileId serverItems=${serverItems.size} " +
                "movies=${serverItems.count { it.type == "movie" }} " +
                "episodes=${serverItems.count { it.season != null && it.episode != null }} " +
                "seriesSummaries=${serverItems.count { it.type != "movie" && it.season == null }} " +
                "fullyWatchedSeries=${fullyWatchedSeriesKeys?.size} " +
                "itemKeys=[${diagnosticItemKeySample(serverItems)}] " +
                "fullyWatchedKeys=[${fullyWatchedSeriesKeys.orEmpty().take(watchedDiagnosticSampleLimit).joinToString(",")}]"
        }
        if (!isActiveOperation(operation)) {
            log.w {
                "Watched adapter result discarded source=$source profile=$profileId " +
                    "operationProfileGeneration=${operation.profileGeneration} currentProfileGeneration=$profileGeneration " +
                    "operationSourceGeneration=${operation.sourceOperation.generation} currentSourceGeneration=$sourceGeneration " +
                    "activeSource=$activeSource"
            }
            return false
        }
        itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            val items = source.providerId
                ?.let { providerId -> providerItems[providerId]?.values.orEmpty() }
                ?: nuvioItems.values
            val dirtyKeys = source.providerId
                ?.let { providerId -> dirtyProviderKeys.getOrPut(providerId, ::mutableSetOf) }
                ?: dirtyNuvioKeys
            val merged = mergeWatchedSnapshot(
                serverItems = serverItems,
                localItems = items.toList(),
                dirtyKeys = dirtyKeys,
                acknowledgeDirtyByPresence = source.providerId != null,
            )
            replaceWatchedItemsForSource(
                source = source,
                nuvioItems = nuvioItems,
                providerItems = providerItems,
                replacement = merged.items,
            )
            dirtyKeys.clear()
            dirtyKeys += merged.dirtyKeys
        }
        fullyWatchedSeriesKeys?.let { keys ->
            setFullyWatchedSeriesKeysForSource(source, keys)
        }
        source.providerId?.let { providerId ->
            providerExtraWatchedKeys[providerId] = extraWatchedKeys
            loadedProviders += providerId
            providersLoadedFromRemote += providerId
        } ?: run {
            nuvioHasLoaded = true
            nuvioHasLoadedRemote = true
            if (resetDeltaState) {
                deltaCursorEventId = 0L
                deltaInitialized = false
            }
        }
        publish()
        persist()
        return true
    }

    private suspend fun pullSupabaseDeltaFromServer(
        operation: WatchedRefreshOperation,
        profileId: Int,
    ): Boolean {
        if (!isActiveOperation(operation)) return false
        if (!deltaInitialized) {
            val cursorBeforeSnapshot = try {
                syncAdapter.getDeltaCursor(profileId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
            if (!isActiveOperation(operation)) return false
            if (cursorBeforeSnapshot == null) {
                return pullSnapshotFromAdapter(
                    adapter = syncAdapter,
                    operation = operation,
                    profileId = profileId,
                    resetDeltaState = true,
                )
            }
            val applied = pullSnapshotFromAdapter(
                adapter = syncAdapter,
                operation = operation,
                profileId = profileId,
                resetDeltaState = false,
            )
            if (!applied || !isActiveOperation(operation)) return false
            deltaCursorEventId = cursorBeforeSnapshot
            deltaInitialized = true
            persist()
            return true
        }

        var cursor = deltaCursorEventId
        var changed = false

        while (true) {
            val events = syncAdapter.pullDelta(
                profileId = profileId,
                sinceEventId = cursor,
                limit = watchedItemsDeltaPageSize,
            )
            if (!isActiveOperation(operation)) return false
            if (events.isEmpty()) break

            itemsStore.update { nuvioItems, _, dirtyNuvioKeys, _ ->
                applyWatchedDeltaEvents(
                    targetItems = nuvioItems,
                    dirtyKeys = dirtyNuvioKeys,
                    events = events,
                )
            }
            // Published only after the last page: until then, or when a later page fails, the published
            // list lacks these items, so a mark has to publish everything.
            synchronized(publishLock) { publishedSourceGeneration = null }
            cursor = maxOf(cursor, events.maxOf { it.eventId })
            deltaCursorEventId = cursor
            deltaInitialized = true
            changed = true

            if (events.size < watchedItemsDeltaPageSize) break
        }

        if (!isActiveOperation(operation)) return false
        nuvioHasLoaded = true
        val remoteReadinessChanged = !nuvioHasLoadedRemote
        nuvioHasLoadedRemote = true
        if (changed || remoteReadinessChanged) {
            publish()
        }
        if (changed) {
            persist()
        }
        return true
    }

    private fun applyWatchedDeltaEvents(
        targetItems: MutableMap<String, WatchedItem>,
        dirtyKeys: MutableSet<String>,
        events: Collection<WatchedDeltaEvent>,
    ) {
        var upsertCount = 0
        var deleteCount = 0
        var removedCount = 0
        var removedByFallbackKeyCount = 0
        var preservedDirtyCount = 0
        var acknowledgedDirtyCount = 0
        var ignoredCount = 0

        events.forEach { event ->
            val key = watchedItemKey(event.contentType, event.contentId, event.season, event.episode)
            when (event.operation.lowercase()) {
                watchedDeltaOperationUpsert -> {
                    upsertCount += 1
                    val remoteItem = WatchedItem(
                        id = event.contentId,
                        type = event.contentType,
                        name = event.title,
                        season = event.season,
                        episode = event.episode,
                        markedAtEpochMs = normalizeWatchedMarkedAtEpochMs(event.watchedAt),
                    )
                    val localItem = targetItems[key]?.normalizedMarkedAt()
                    if (
                        key in dirtyKeys &&
                        localItem != null &&
                        remoteItem.markedAtEpochMs < localItem.markedAtEpochMs
                    ) {
                        preservedDirtyCount += 1
                    } else {
                        targetItems[key] = remoteItem
                        if (dirtyKeys.remove(key)) {
                            acknowledgedDirtyCount += 1
                        }
                    }
                }
                watchedDeltaOperationDelete -> {
                    deleteCount += 1
                    val matchingKey = if (key in targetItems) {
                        key
                    } else {
                        findWatchedItemStableDeleteKey(
                            targetItems = targetItems,
                            contentId = event.contentId,
                            contentType = event.contentType,
                            season = event.season,
                            episode = event.episode,
                        )
                    }
                    if (matchingKey == null) {
                        return@forEach
                    }
                    if (matchingKey in dirtyKeys) {
                        preservedDirtyCount += 1
                        return@forEach
                    }
                    val removedItem = targetItems.remove(matchingKey)
                    if (removedItem != null) {
                        removedCount += 1
                        if (matchingKey != key) {
                            removedByFallbackKeyCount += 1
                        }
                    }
                }
                else -> {
                    ignoredCount += 1
                }
            }
        }

        log.i {
            "Applied watched delta events total=${events.size} upserts=$upsertCount deletes=$deleteCount " +
                "removed=$removedCount removedByFallbackKey=$removedByFallbackKeyCount " +
                "preservedDirty=$preservedDirtyCount acknowledgedDirty=$acknowledgedDirtyCount " +
                "ignored=$ignoredCount"
        }
    }

    private fun findWatchedItemStableDeleteKey(
        targetItems: Map<String, WatchedItem>,
        contentId: String,
        contentType: String,
        season: Int?,
        episode: Int?,
    ): String? = targetItems.entries.firstOrNull { (_, item) ->
        item.id == contentId &&
            watchedDeleteTypesCompatible(remoteType = contentType, localType = item.type) &&
            item.season == season &&
            item.episode == episode
    }?.key

    private fun watchedDeleteTypesCompatible(remoteType: String, localType: String): Boolean {
        if (remoteType.equals(localType, ignoreCase = true)) return true
        return remoteType.isSeriesLikeWatchingContentType() && localType.isSeriesLikeWatchingContentType()
    }

    private fun itemsForSourceSnapshot(source: WatchProgressSource): List<WatchedItem> =
        itemsStore.read { nuvioItems, providerItems, _, _ ->
            watchedItemsForSource(
                source = source,
                nuvioItems = nuvioItems.values,
                providerItems = providerItems.mapValues { (_, itemsByKey) -> itemsByKey.values },
            ).toList()
        }

    private fun fullyWatchedSeriesKeysForSource(source: WatchProgressSource): Set<String> =
        source.providerId
            ?.let { providerId -> providerFullyWatchedSeriesKeys[providerId].orEmpty() }
            ?: nuvioFullyWatchedSeriesKeys

    private fun setFullyWatchedSeriesKeysForSource(
        source: WatchProgressSource,
        keys: Set<String>,
    ) {
        source.providerId?.let { providerId ->
            providerFullyWatchedSeriesKeys[providerId] = keys
        } ?: run {
            nuvioFullyWatchedSeriesKeys = keys
        }
    }

    private fun hasLoadedSource(source: WatchProgressSource): Boolean =
        source.providerId?.let(loadedProviders::contains) ?: nuvioHasLoaded

    private fun itemCountForSource(source: WatchProgressSource): Int =
        itemsStore.read { nuvioItems, providerItems, _, _ ->
            source.providerId
                ?.let { providerId -> providerItems[providerId]?.size ?: 0 }
                ?: nuvioItems.size
        }

    fun toggleWatched(item: WatchedItem) {
        ensureLoaded()
        val isMarked = isWatched(
            id = item.id,
            type = item.type,
            season = item.season,
            episode = item.episode,
        )
        if (isMarked) {
            unmarkWatched(item)
        } else {
            markWatched(item)
        }
    }

    fun markWatched(item: WatchedItem) {
        markWatched(listOf(item))
    }

    fun markWatched(items: Collection<WatchedItem>) {
        items.filter { it.isEpisode }.map { it.id }.distinct().forEach {
            ContinueWatchingPreferencesRepository.removeDismissedNextUpKeysForContent(it)
        }
        val changedItems = if (AddonEventDispatcher.hasEnabledAddonFor(ADDON_LIBRARY_RESOURCE)) {
            items.filterNot { isWatched(it.id, it.type, it.season, it.episode) }
        } else {
            emptyList()
        }
        markWatched(items = items, trackerHistorySync = WatchedTrackerHistorySync.Mirror)
        emitAddonWatchedEvents(changedItems, AddonLibraryAction.WATCHED)
    }

    internal fun markWatchedFromPlaybackCompletion(item: WatchedItem, syncRemote: Boolean = true) {
        markWatched(
            items = listOf(item),
            trackerHistorySync = WatchedTrackerHistorySync.Skip,
            syncRemote = syncRemote,
        )
    }

    internal fun markWatchedLocally(items: Collection<WatchedItem>) {
        markWatched(items = items, trackerHistorySync = WatchedTrackerHistorySync.Skip, syncRemote = false)
    }

    internal fun unmarkWatchedLocally(items: Collection<WatchedItem>) {
        unmarkWatched(items = items, syncRemote = false)
    }

    private fun markWatched(
        items: Collection<WatchedItem>,
        trackerHistorySync: WatchedTrackerHistorySync,
        syncRemote: Boolean = true,
    ) {
        ensureLoaded()
        if (items.isEmpty()) return
        val source = activeSource
        source.providerId?.let(::dropPulledRevision)
        val markedAt = WatchedClock.nowEpochMs()
        val timestampedItems = items.map { watchedItem ->
            watchedItem.copy(markedAtEpochMs = markedAt)
        }
        itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            val targetItems = source.providerId
                ?.let { providerId -> providerItems.getOrPut(providerId, ::mutableMapOf) }
                ?: nuvioItems
            val dirtyKeys = source.providerId
                ?.let { providerId -> dirtyProviderKeys.getOrPut(providerId, ::mutableSetOf) }
                ?: dirtyNuvioKeys
            timestampedItems.forEach { watchedItem ->
                val key = watchedItemKey(watchedItem.type, watchedItem.id, watchedItem.season, watchedItem.episode)
                targetItems[key] = watchedItem
                dirtyKeys += key
            }
        }
        publishChanges(timestampedItems)
        persist()
        if (syncRemote) {
            pushMarksToServer(
                items = timestampedItems,
                trackerHistorySync = trackerHistorySync,
                source = source,
            )
        }
    }

    fun unmarkWatched(item: WatchedItem) {
        unmarkWatched(listOf(item))
    }

    fun unmarkWatched(
        id: String,
        type: String,
        season: Int? = null,
        episode: Int? = null,
    ) {
        unmarkWatched(
            listOf(
                WatchedItem(
                    id = id,
                    type = type,
                    name = "",
                    season = season,
                    episode = episode,
                    markedAtEpochMs = 0L,
                ),
            ),
        )
    }

    fun unmarkWatched(items: Collection<WatchedItem>) {
        val changedItems = if (AddonEventDispatcher.hasEnabledAddonFor(ADDON_LIBRARY_RESOURCE)) {
            items.filter { isWatched(it.id, it.type, it.season, it.episode) }
        } else {
            emptyList()
        }
        unmarkWatched(items = items, syncRemote = true)
        emitAddonWatchedEvents(changedItems, AddonLibraryAction.UNWATCHED)
    }

    private fun emitAddonWatchedEvents(items: Collection<WatchedItem>, action: AddonLibraryAction) {
        items.groupBy { it.type to it.id }.forEach { (key, groupItems) ->
            val (type, id) = key
            if (groupItems.any { !it.isEpisode }) {
                AddonEventDispatcher.library(type = type, id = id, action = action)
            } else {
                AddonEventDispatcher.libraryVideos(
                    type = type,
                    id = id,
                    action = action,
                    videoIds = groupItems.map { item ->
                        item.videoId?.takeIf(String::isNotBlank) ?: buildPlaybackVideoId(
                            parentMetaId = item.id,
                            seasonNumber = item.season,
                            episodeNumber = item.episode,
                        )
                    },
                )
            }
        }
    }

    private fun unmarkWatched(items: Collection<WatchedItem>, syncRemote: Boolean) {
        ensureLoaded()
        if (items.isEmpty()) return
        val source = activeSource
        source.providerId?.let(::dropPulledRevision)
        val (removedItems, removedExtraKeys) = itemsStore.update { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            val targetItems = source.providerId
                ?.let { providerId -> providerItems.getOrPut(providerId, ::mutableMapOf) }
                ?: nuvioItems
            val dirtyKeys = source.providerId
                ?.let { providerId -> dirtyProviderKeys.getOrPut(providerId, ::mutableSetOf) }
                ?: dirtyNuvioKeys
            var extraKeysChanged = false
            val removed = items.mapNotNull { watchedItem ->
                val keys = watchedItemKeys(
                    type = watchedItem.type,
                    id = watchedItem.id,
                    season = watchedItem.season,
                    episode = watchedItem.episode,
                )
                val matchingKey = keys.firstOrNull(targetItems::containsKey)
                source.providerId?.let { providerId ->
                    providerExtraWatchedKeys[providerId]?.let { extraKeys ->
                        val updated = extraKeys - keys
                        if (updated != extraKeys) {
                            providerExtraWatchedKeys[providerId] = updated
                            extraKeysChanged = true
                        }
                    }
                }
                matchingKey?.let(targetItems::remove)?.let { storeItem ->
                    if (watchedItem.videoId != null && storeItem.videoId == null) {
                        storeItem.copy(videoId = watchedItem.videoId)
                    } else {
                        storeItem
                    }
                }?.also { dirtyKeys.remove(matchingKey) }
            }
            removed to extraKeysChanged
        }
        if (removedItems.isNotEmpty()) {
            publishChanges(items)
            persist()
            if (syncRemote) pushDeleteToServer(items = removedItems, source = source)
        } else if (source.providerId != null) {
            if (removedExtraKeys) {
                publishChanges(items)
                persist()
            }
            if (syncRemote) pushDeleteToServer(items = items.toList(), source = source)
        }
    }

    fun isWatched(
        id: String,
        type: String,
        season: Int? = null,
        episode: Int? = null,
    ): Boolean {
        ensureLoaded()
        val source = activeSource
        val keys = watchedItemKeys(type = type, id = id, season = season, episode = episode)
        val stored = itemsStore.read { nuvioItems, providerItems, _, _ ->
            source.providerId?.let { providerId ->
                providerItems[providerId]?.let { itemsByKey -> keys.any(itemsByKey::containsKey) } == true
            } ?: keys.any(nuvioItems::containsKey)
        }
        if (stored) return true
        val providerId = source.providerId ?: return false
        return providerExtraWatchedKeys[providerId]?.let { extraKeys -> keys.any(extraKeys::contains) } == true
    }

    fun isFullyWatchedSeries(id: String, type: String): Boolean {
        val keys = watchedItemKeys(type = type, id = id)
        return keys.any(_fullyWatchedSeriesKeys.value::contains)
    }

    fun reconcileSeriesWatchedState(
        meta: MetaDetails,
        todayIsoDate: String,
        isEpisodeCompleted: (com.nuvio.app.features.details.MetaVideo) -> Boolean = { false },
    ) {
        if (!meta.type.isSeriesLikeWatchingContentType()) return

        ensureLoaded()
        val shouldMarkSeriesWatched = reconcileFullyWatchedSeriesState(
            meta = meta,
            todayIsoDate = todayIsoDate,
            isEpisodeCompleted = isEpisodeCompleted,
        )
        val seriesWatchedItem = meta.toSeriesWatchedItem()
        val hasSeriesWatchedMarker = isWatched(id = meta.id, type = meta.type)
        log.i {
            "Watched series reconciliation source=$activeSource content=${meta.type}:${meta.id} " +
                "episodes=${meta.videos.size} shouldMarkSeries=$shouldMarkSeriesWatched " +
                "hasSeriesMarker=$hasSeriesWatchedMarker " +
                "matchingItems=${itemsForSourceSnapshot(activeSource).count { it.id == meta.id }}"
        }
        if (shouldMarkSeriesWatched) {
            if (!hasSeriesWatchedMarker) {
                markWatched(items = listOf(seriesWatchedItem), trackerHistorySync = WatchedTrackerHistorySync.Mirror)
            }
        } else if (hasSeriesWatchedMarker) {
            unmarkWatched(items = listOf(seriesWatchedItem), syncRemote = true)
        }
    }

    fun reconcileFullyWatchedSeriesState(
        meta: MetaDetails,
        todayIsoDate: String,
        isEpisodeWatched: (MetaVideo) -> Boolean = { episode ->
            val keys = watchedItemKeys(meta.type, meta.id, episode.season, episode.episode)
            if (keys.any(_uiState.value.watchedKeys::contains)) {
                true
            } else {
                val episodeNumber = episode.episode
                if (episodeNumber != null) {
                    com.nuvio.app.features.simkl.SimklAnimeWatchedFallback.isWatched(episode.id, episodeNumber)
                } else {
                    false
                }
            }
        },
        isEpisodeCompleted: (MetaVideo) -> Boolean = { false },
    ): Boolean {
        if (!meta.type.isSeriesLikeWatchingContentType()) return false

        val shouldMarkSeriesWatched = calculateFullyWatchedSeriesState(
            meta = meta,
            todayIsoDate = todayIsoDate,
            isEpisodeWatched = isEpisodeWatched,
            isEpisodeCompleted = isEpisodeCompleted,
        )
        updateFullyWatchedSeriesStates(
            mapOf(watchedItemKey(meta.type, meta.id) to shouldMarkSeriesWatched),
        )
        return shouldMarkSeriesWatched
    }

    internal fun calculateFullyWatchedSeriesState(
        meta: MetaDetails,
        todayIsoDate: String,
        isEpisodeWatched: (MetaVideo) -> Boolean,
        isEpisodeCompleted: (MetaVideo) -> Boolean,
    ): Boolean {
        if (!meta.type.isSeriesLikeWatchingContentType()) return false

        ensureLoaded()
        return meta.hasWatchedAllMainSeasonEpisodes(todayIsoDate) { episode ->
            isEpisodeWatched(episode) || isEpisodeCompleted(episode)
        }
    }

    fun updateFullyWatchedSeries(
        id: String,
        type: String,
        isFullyWatched: Boolean,
    ) {
        if (!type.isSeriesLikeWatchingContentType()) return
        ensureLoaded()
        updateFullyWatchedSeriesKey(
            key = watchedItemKey(type, id),
            isFullyWatched = isFullyWatched,
        )
    }

    private fun updateFullyWatchedSeriesKey(
        key: String,
        isFullyWatched: Boolean,
    ) {
        updateFullyWatchedSeriesStates(mapOf(key to isFullyWatched))
    }

    internal fun updateFullyWatchedSeriesStates(states: Map<String, Boolean>) {
        if (states.isEmpty()) return
        ensureLoaded()
        val source = activeSource
        val current = fullyWatchedSeriesKeysForSource(source)
        val updated = current.toMutableSet().apply {
            states.forEach { (key, isFullyWatched) ->
                if (isFullyWatched) add(key) else remove(key)
            }
        }
        if (updated == current) return
        setFullyWatchedSeriesKeysForSource(source = source, keys = updated)
        publishChanges(emptyList())
        persist()
    }

    fun setExpandedFullyWatchedSeriesKeys(keys: Set<String>) {
        if (expandedSiblingKeys == keys) return
        expandedSiblingKeys = keys
        publishChanges(emptyList())
        persist()
    }

    fun currentExpandedSiblingKeys(): Set<String> = expandedSiblingKeys

    /**
     * Returns the base fully-watched series keys from the active source,
     * without sibling expansion. Used by sibling expansion to avoid feedback loops.
     */
    fun baseFullyWatchedSeriesKeys(): Set<String> = fullyWatchedSeriesKeysForSource(activeSource)

    private fun pushMarksToServer(
        items: Collection<WatchedItem>,
        trackerHistorySync: WatchedTrackerHistorySync,
        source: WatchProgressSource,
    ) {
        val profileId = currentProfileId
        val operationGeneration = profileGeneration
        if (trackerHistorySync == WatchedTrackerHistorySync.Mirror) ServerWatched.mirror(items, played = true)
        accountScopeSnapshot().launch {
            runCatching {
                if (items.isEmpty()) return@runCatching
                val outcome = pushToTargetsForSource(
                    profileId = profileId,
                    items = items,
                    trackerHistorySync = trackerHistorySync,
                    source = source,
                )
                if (shouldAcknowledgeNuvioWatchedPush(source = source, outcome = outcome)) {
                    recordSuccessfulPush(
                        profileId = profileId,
                        operationGeneration = operationGeneration,
                        items = items,
                    )
                }
            }.onFailure { e ->
                log.e(e) { "Failed to push watched items" }
            }
        }
    }

    private fun pushDeleteToServer(
        items: Collection<WatchedItem>,
        source: WatchProgressSource,
    ) {
        val profileId = currentProfileId
        ServerWatched.mirror(items, played = false)
        accountScopeSnapshot().launch {
            runCatching {
                if (items.isEmpty()) return@runCatching
                deleteFromTargetsForSource(
                    profileId = profileId,
                    items = items,
                    source = source,
                )
            }.onFailure { e ->
                log.e(e) { "Failed to push watched item delete" }
            }
        }
    }

    /** Publishes everything from the store: sorts all items and builds every key. For loads and pulls. */
    private fun publish() = synchronized(publishLock) { publishAll() }

    private fun publishAll() {
        val source = activeSource
        val generation = sourceGeneration
        val storedItems = itemsForSourceSnapshot(source)
        val items = storedItems
            .map(WatchedItem::normalizedMarkedAt)
            .sortedByDescending { it.markedAtEpochMs }
        val watchedKeys = items.mapTo(linkedSetOf()) {
            watchedItemKey(it.type, it.id, it.season, it.episode)
        }
        // Merge extra watched keys from providers (e.g. Simkl anime alternate IDs)
        watchedKeys += extraWatchedKeysForSource(source)
        publishState(source, generation, items, watchedKeys)
    }

    /**
     * Publishes after a mark or unmark of [changed] only (NUVIO-BUG-186): a click runs this on the UI
     * thread, so it does not sort the history or build its keys again. It reads the changed items as
     * they are stored now, so running it twice or after a full [publish] gives the same result.
     */
    private fun publishChanges(changed: Collection<WatchedItem>) = synchronized(publishLock) {
        val source = activeSource
        val generation = sourceGeneration
        if (publishedSourceGeneration != generation) {
            publishAll()
            return@synchronized
        }
        val previous = _uiState.value
        if (changed.isEmpty()) {
            publishState(source, generation, previous.items, previous.watchedKeys)
            return@synchronized
        }
        val changedKeys = changed.flatMapTo(mutableSetOf()) { watchedItemKeys(it.type, it.id, it.season, it.episode) }
        val storedItems = itemsStore.read { nuvioItems, providerItems, _, _ ->
            val itemsByKey = source.providerId?.let { providerId -> providerItems[providerId].orEmpty() } ?: nuvioItems
            changedKeys.mapNotNull { key -> itemsByKey[key]?.let { key to it } }.toMap()
        }
        val extraKeys = extraWatchedKeysForSource(source)
        publishState(
            source = source,
            generation = generation,
            items = replacePublishedWatchedItems(
                published = previous.items,
                changedIds = changed.mapTo(mutableSetOf()) { it.id.trim() },
                changedKeys = changedKeys,
                current = storedItems.values,
            ),
            watchedKeys = previous.watchedKeys.toMutableSet().apply {
                changedKeys.forEach { key -> if (key in storedItems || key in extraKeys) add(key) else remove(key) }
            },
        )
    }

    private fun extraWatchedKeysForSource(source: WatchProgressSource): Set<String> =
        source.providerId?.let { providerId -> providerExtraWatchedKeys[providerId] }.orEmpty()

    private fun publishState(
        source: WatchProgressSource,
        generation: Long,
        items: List<WatchedItem>,
        watchedKeys: Set<String>,
    ) {
        val fullyWatchedSeriesKeys = fullyWatchedSeriesKeysForSource(source)
        val isLoaded = hasLoadedSource(source)
        val hasLoadedRemoteItems = source.providerId
            ?.let(providersLoadedFromRemote::contains)
            ?: nuvioHasLoadedRemote
        publishedSourceGeneration = generation
        _fullyWatchedSeriesKeys.value = fullyWatchedSeriesKeys + expandedSiblingKeys
        _uiState.value = WatchedUiState(
            items = items,
            watchedKeys = watchedKeys,
            isLoaded = isLoaded,
            hasLoadedRemoteItems = hasLoadedRemoteItems,
        )
        log.i {
            "Watched publish source=$source provider=${source.providerId?.storageId ?: "nuvio"} " +
                "items=${items.size} keys=${watchedKeys.size} fullyWatchedSeries=${fullyWatchedSeriesKeys.size} " +
                "isLoaded=$isLoaded hasLoadedRemote=$hasLoadedRemoteItems " +
                "itemKeys=[${diagnosticItemKeySample(items)}] " +
                "fullyWatchedKeys=[${fullyWatchedSeriesKeys.take(watchedDiagnosticSampleLimit).joinToString(",")}]"
        }
    }

    private fun diagnosticItemKeySample(items: Collection<WatchedItem>): String = items
        .asSequence()
        .take(watchedDiagnosticSampleLimit)
        .joinToString(separator = ",") { item ->
            watchedItemKey(item.type, item.id, item.season, item.episode)
        }

    /**
     * Observes provider extra watched keys (e.g. Simkl anime alternate IDs).
     * When the provider's snapshot changes (after mutations, syncs), recomputes
     * extra keys, re-pulls watched items, and re-publishes so watchedKeys and
     * items stay reactive and current.
     */
    private fun startExtraKeysObserverIfNeeded() {
        if (extraKeysObserverJob != null) return
        val providerId = activeSource.providerId ?: return
        val adapter = TrackingProviderRegistry.connectedWatchedProviders()
            .firstOrNull { it.providerId == providerId } ?: return
        extraKeysObserverJob = accountScopeSnapshot().launch {
            adapter.observeExtraWatchedKeys(currentProfileId)
                .distinctUntilChanged()
                .collectLatest { extraKeys ->
                    val keysChanged = extraWatchedKeysChanged(
                        previous = providerExtraWatchedKeys[providerId],
                        current = extraKeys,
                    )
                    if (keysChanged) {
                        val freshItems = watchedProviderRefreshOrNull(
                            refresh = {
                                adapter.pull(
                                    profileId = currentProfileId,
                                    pageSize = watchedItemsPageSize,
                                )
                            },
                            onFailure = { error ->
                                log.w(error) { "Failed to refresh watched items from ${providerId.storageId}" }
                            },
                        ) ?: return@collectLatest
                        providerExtraWatchedKeys[providerId] = extraKeys
                        itemsStore.update { _, providerItems, _, dirtyProviderKeys ->
                            val dirtyKeys = dirtyProviderKeys.getOrPut(providerId, ::mutableSetOf)
                            val merged = mergeWatchedSnapshot(
                                serverItems = freshItems,
                                localItems = providerItems[providerId]?.values.orEmpty().toList(),
                                dirtyKeys = dirtyKeys,
                                acknowledgeDirtyByPresence = true,
                            )
                            providerItems[providerId] = merged.items.toMutableMap()
                            dirtyKeys.clear()
                            dirtyKeys += merged.dirtyKeys
                        }
                        loadedProviders += providerId
                        providersLoadedFromRemote += providerId
                        publish()
                        persist()
                    }
                }
        }
    }

    private fun stopExtraKeysObserver() {
        extraKeysObserverJob?.cancel()
        extraKeysObserverJob = null
    }

    private fun persist() {
        val snapshot = itemsStore.read { nuvioItems, providerItems, dirtyNuvioKeys, dirtyProviderKeys ->
            WatchedSaveSnapshot(
                nuvioItems = nuvioItems.values.toList(),
                providerItems = providerItems.mapValues { (_, itemsByKey) -> itemsByKey.values.toList() },
                dirtyNuvioKeys = dirtyNuvioKeys.toSet(),
                dirtyProviderKeys = dirtyProviderKeys.mapValues { (_, keys) -> keys.toSet() },
                providerIds = buildSet {
                    addAll(providerItems.keys)
                    addAll(dirtyProviderKeys.keys)
                    addAll(providerFullyWatchedSeriesKeys.keys)
                    addAll(providerExtraWatchedKeys.keys)
                    addAll(loadedProviders)
                },
                nuvioFullyWatchedSeriesKeys = nuvioFullyWatchedSeriesKeys,
                providerFullyWatchedSeriesKeys = providerFullyWatchedSeriesKeys.toMap(),
                providerExtraWatchedKeys = providerExtraWatchedKeys.toMap(),
                expandedSiblingKeys = expandedSiblingKeys,
                lastSuccessfulPushEpochMs = lastSuccessfulPushEpochMs,
                deltaCursorEventId = deltaCursorEventId,
                deltaInitialized = deltaInitialized,
            )
        }
        saveWriter.submit(currentProfileId, snapshot)
    }

    private fun WatchedSaveSnapshot.toStoredPayload(): StoredWatchedPayload =
        StoredWatchedPayload(
            items = nuvioItems
                .map(WatchedItem::normalizedMarkedAt)
                .sortedByDescending { it.markedAtEpochMs },
            fullyWatchedSeriesKeys = nuvioFullyWatchedSeriesKeys,
            expandedSiblingKeys = expandedSiblingKeys,
            lastSuccessfulPushEpochMs = lastSuccessfulPushEpochMs,
            deltaCursorEventId = deltaCursorEventId,
            deltaInitialized = deltaInitialized,
            dirtyWatchedKeys = dirtyNuvioKeys,
            providerPayloads = providerIds.associate { providerId ->
                val items = providerItems[providerId]
                    .orEmpty()
                    .map(WatchedItem::normalizedMarkedAt)
                providerId.storageId to StoredProviderWatchedPayload(
                    itemGroups = compactProviderWatchedItems(items),
                    fullyWatchedSeriesKeys = providerFullyWatchedSeriesKeys[providerId].orEmpty(),
                    extraWatchedKeyGroups = compactExtraWatchedKeys(
                        providerExtraWatchedKeys[providerId].orEmpty(),
                    ),
                    dirtyWatchedKeys = dirtyProviderKeys[providerId].orEmpty(),
                )
            },
        )

    private fun recordSuccessfulPush(
        profileId: Int,
        operationGeneration: Long,
        items: Collection<WatchedItem>,
    ) {
        if (profileId != currentProfileId || operationGeneration != profileGeneration) return
        val latestPushed = items
            .asSequence()
            .map { item -> normalizeWatchedMarkedAtEpochMs(item.markedAtEpochMs) }
            .maxOrNull()
            ?: return
        val changed = itemsStore.update { nuvioItems, _, dirtyNuvioKeys, _ ->
            val acknowledgedDirtyKeys = acknowledgeSuccessfulWatchedPush(
                currentItems = nuvioItems,
                dirtyKeys = dirtyNuvioKeys,
                pushedItems = items,
            )
            val updatedLastSuccessfulPushEpochMs = maxOf(lastSuccessfulPushEpochMs, latestPushed)
            if (
                acknowledgedDirtyKeys == dirtyNuvioKeys &&
                updatedLastSuccessfulPushEpochMs == lastSuccessfulPushEpochMs
            ) {
                false
            } else {
                dirtyNuvioKeys.clear()
                dirtyNuvioKeys += acknowledgedDirtyKeys
                lastSuccessfulPushEpochMs = updatedLastSuccessfulPushEpochMs
                true
            }
        }
        if (changed) persist()
    }

    /**
     * Nuvio Sync needs a signed-in account. A guest (Continue without account, or an anonymous
     * session) keeps watched state locally, as refresh already does, instead of sending a request
     * per change that fails with "valid session required" (NUVIO-BUG-100). Unsent marks stay
     * unacknowledged.
     */
    private fun hasNuvioSyncSession(): Boolean =
        AuthRepository.state.value.let { it is AuthState.Authenticated && !it.isAnonymous }

    private suspend fun pushToTargetsForSource(
        profileId: Int,
        items: Collection<WatchedItem>,
        trackerHistorySync: WatchedTrackerHistorySync,
        source: WatchProgressSource,
    ): WatchedPushOutcome {
        val (serverItems, items) = items.partition(ServerWatched::isServerItem)
        if (trackerHistorySync == WatchedTrackerHistorySync.Mirror) ServerWatched.apply(serverItems, played = true)
        if (items.isEmpty()) return WatchedPushOutcome(nuvioSyncSucceeded = true)
        var nuvioSyncSucceeded = false
        val succeededTrackerProviderIds = linkedSetOf<TrackingProviderId>()
        if (source.providerId == null && hasNuvioSyncSession()) {
            try {
                syncAdapter.push(profileId = profileId, items = items)
                nuvioSyncSucceeded = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.e(error) { "Failed to push watched items to Nuvio Sync" }
            }
        }

        if (trackerHistorySync == WatchedTrackerHistorySync.Mirror) {
            TrackingProviderRegistry.connectedWatchedProviders().forEach { provider ->
                try {
                    provider.push(profileId = profileId, items = items)
                    succeededTrackerProviderIds += provider.providerId
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    log.e(error) { "Failed to push watched items to ${provider.providerId.storageId}" }
                }
            }
        }
        return WatchedPushOutcome(
            nuvioSyncSucceeded = nuvioSyncSucceeded,
            succeededTrackerProviderIds = succeededTrackerProviderIds,
        )
    }

    private suspend fun deleteFromTargetsForSource(
        profileId: Int,
        items: Collection<WatchedItem>,
        source: WatchProgressSource,
    ) {
        val (serverItems, items) = items.partition(ServerWatched::isServerItem)
        ServerWatched.apply(serverItems, played = false)
        if (items.isEmpty()) return
        if (source.providerId == null && hasNuvioSyncSession()) {
            try {
                syncAdapter.delete(profileId = profileId, items = items)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.e(error) { "Failed to delete watched items from Nuvio Sync" }
            }
        }

        TrackingProviderRegistry.connectedWatchedProviders().forEach { provider ->
            try {
                provider.delete(profileId = profileId, items = items)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.e(error) { "Failed to delete watched items from ${provider.providerId.storageId}" }
            }
        }
    }

    private fun accountScopeSnapshot(): CoroutineScope =
        synchronized(accountScopeLock) {
            accountScope
        }

    private fun connectedWatchedProviderIds(): Set<TrackingProviderId> =
        TrackingProviderRegistry.connectedWatchedProviders()
            .mapTo(linkedSetOf()) { provider -> provider.providerId }
}

internal data class WatchedSnapshotMerge(
    val items: Map<String, WatchedItem>,
    val dirtyKeys: Set<String>,
)

internal fun mergeWatchedSnapshot(
    serverItems: Collection<WatchedItem>,
    localItems: Collection<WatchedItem>,
    dirtyKeys: Set<String>,
    acknowledgeDirtyByPresence: Boolean = false,
): WatchedSnapshotMerge {
    val remoteByKey = serverItems
        .map(WatchedItem::normalizedMarkedAt)
        .associateBy { watchedItemKey(it.type, it.id, it.season, it.episode) }
        .toMutableMap()
    val localByKey = localItems
        .map(WatchedItem::normalizedMarkedAt)
        .associateBy { watchedItemKey(it.type, it.id, it.season, it.episode) }
    val remainingDirtyKeys = dirtyKeys
        .filterTo(mutableSetOf()) { key -> key in localByKey }

    remainingDirtyKeys.toList().forEach { key ->
        val localItem = localByKey.getValue(key)
        val remoteItem = remoteByKey[key]
        if (remoteItem == null) {
            remoteByKey[key] = localItem
        } else if (acknowledgeDirtyByPresence || remoteItem.markedAtEpochMs >= localItem.markedAtEpochMs) {
            remainingDirtyKeys -= key
        } else {
            remoteByKey[key] = localItem
        }
    }

    return WatchedSnapshotMerge(
        items = remoteByKey,
        dirtyKeys = remainingDirtyKeys,
    )
}

internal fun acknowledgeSuccessfulWatchedPush(
    currentItems: Map<String, WatchedItem>,
    dirtyKeys: Set<String>,
    pushedItems: Collection<WatchedItem>,
): Set<String> {
    val remainingDirtyKeys = dirtyKeys.toMutableSet()
    pushedItems
        .map(WatchedItem::normalizedMarkedAt)
        .forEach { pushedItem ->
            val key = watchedItemKey(
                type = pushedItem.type,
                id = pushedItem.id,
                season = pushedItem.season,
                episode = pushedItem.episode,
            )
            val currentItem = currentItems[key]?.normalizedMarkedAt()
            if (currentItem == null || currentItem.markedAtEpochMs <= pushedItem.markedAtEpochMs) {
                remainingDirtyKeys -= key
            }
        }
    return remainingDirtyKeys
}

internal fun effectiveWatchedSource(
    requestedSource: WatchProgressSource,
    connectedProviderIds: Set<TrackingProviderId>,
): WatchProgressSource = effectiveWatchProgressSource(
    requestedSource = requestedSource,
    isProviderAuthenticated = { providerId -> providerId in connectedProviderIds },
)
