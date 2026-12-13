package com.nuvio.app.features.home

import com.nuvio.app.features.addons.AddonRepository
import androidx.compose.ui.text.intl.Locale
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerCatalog
import com.nuvio.app.features.servers.ServerRepository
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

data class HomeCatalogSettingsItem(
    val key: String,
    val defaultTitle: String,
    val addonName: String,
    val customTitle: String = "",
    val enabled: Boolean = true,
    val heroSourceEnabled: Boolean = true,
    val order: Int = 0,
    val isCollection: Boolean = false,
    val collectionId: String? = null,
    val isPinnedToTop: Boolean = false,
    val supportsHero: Boolean = true,
    val rowStyle: HomeRowStyle = HomeRowStyle.Automatic,
    /** The catalog's content type (movie, series, …); blank for collections. */
    val mediaType: String = "",
) {
    val displayTitle: String
        get() = customTitle.ifBlank { defaultTitle }
}

data class HomeCatalogSettingsUiState(
    val heroEnabled: Boolean = true,
    val seasonalCollectionsEnabled: Boolean = true,
    val showCatalogType: Boolean = true,
    val hideUnreleasedContent: Boolean = false,
    val hideDroppedTitles: Boolean = false,
    val items: List<HomeCatalogSettingsItem> = emptyList(),
    val rowStyles: Map<String, HomeRowStyle> = emptyMap(),
    /** A row's own line under its name (Editorial band), by row key. */
    val rowDescriptions: Map<String, String> = emptyMap(),
    /** The title whose artwork a Collage banner shows behind its collage ([MetaPreview.stableKey]), by row key. */
    val rowBackdrops: Map<String, String> = emptyMap(),
    /** Hero catalogs picked for a Home tab, by [HomeTab.heroSourceId]. Empty means automatic. */
    val heroTabSources: Map<String, Set<String>> = emptyMap(),
) {
    val signature: String
        get() = buildString {
            append(heroEnabled)
            append('|')
            append(showCatalogType)
            append('|')
            append(hideUnreleasedContent)
            append('|')
            append(
                items.joinToString(separator = "|") { item ->
                    "${item.key}:${item.order}:${item.enabled}:${item.heroSourceEnabled}:${item.customTitle}"
                }
            )
            append('|')
            append(heroTabSources.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value.sorted()}" })
        }
}

internal data class HomeCatalogPreference(
    val customTitle: String,
    val enabled: Boolean,
    val heroSourceEnabled: Boolean,
    val order: Int,
)

internal data class HomeCatalogSettingsSnapshot(
    val heroEnabled: Boolean,
    val showCatalogType: Boolean,
    val hideUnreleasedContent: Boolean,
    val preferences: Map<String, HomeCatalogPreference>,
    val heroTabSources: Map<String, Set<String>> = emptyMap(),
)

@Serializable
private data class StoredHomeCatalogPreference(
    val key: String,
    val customTitle: String = "",
    val enabled: Boolean = true,
    val heroSourceEnabled: Boolean = true,
    val order: Int = 0,
)

@Serializable
private data class StoredHomeCatalogSettingsPayload(
    val heroEnabled: Boolean = true,
    val seasonalCollectionsEnabled: Boolean = true,
    val showCatalogType: Boolean = true,
    val hideUnreleasedContent: Boolean = false,
    val hideDroppedTitles: Boolean = false,
    val items: List<StoredHomeCatalogPreference> = emptyList(),
    val appliedCollectionOrder: List<String>? = null,
    val rowStyles: Map<String, String> = emptyMap(),
    val rowDescriptions: Map<String, String> = emptyMap(),
    val rowBackdrops: Map<String, String> = emptyMap(),
    val heroTabSources: Map<String, List<String>> = emptyMap(),
)

object HomeCatalogSettingsRepository {
    const val HERO_SOURCE_SELECTION_LIMIT = 2

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _uiState = MutableStateFlow(HomeCatalogSettingsUiState())
    val uiState: StateFlow<HomeCatalogSettingsUiState> = _uiState.asStateFlow()

    private val emptySnapshot = HomeCatalogSettingsSnapshot(
        heroEnabled = true,
        showCatalogType = true,
        hideUnreleasedContent = false,
        preferences = emptyMap(),
    )
    private val snapshotRef = atomic(emptySnapshot)
    private val syncMutex = Mutex()
    private var hasLoaded = false
    /**
     * The profile whose settings are in memory. Profile switches change the active profile before
     * [onProfileChanged] runs, while addon and collection collectors may already be syncing; this
     * keeps one profile's hero catalogs and order from being saved under another profile.
     */
    private var loadedProfileId: Int? = null
    private var lastPersistedPayload: String? = null
    private var definitions: List<HomeCatalogDefinition> = emptyList()
    private var collectionDefinitions: List<CollectionCatalogDefinition> = emptyList()
    private var lastCatalogSync: CatalogSyncInput? = null
    private var lastCollectionSync: Pair<List<Collection>, String>? = null
    private val preferencesRef = atomic<Map<String, StoredHomeCatalogPreference>>(emptyMap())
    private var preferences: Map<String, StoredHomeCatalogPreference>
        get() = preferencesRef.value
        set(value) {
            preferencesRef.value = value
        }
    private var rowStyles: Map<String, String> = emptyMap()
    private var rowDescriptions: Map<String, String> = emptyMap()
    private var rowBackdrops: Map<String, String> = emptyMap()
    private var heroTabSources: Map<String, List<String>> = emptyMap()
    private var appliedCollectionOrder: List<String>? = null
    private var seasonalCollectionsEnabled = true
    private var heroEnabled = true
    private var showCatalogType = true
    private var hideUnreleasedContent = false
    private var hideDroppedTitles = false

    fun onProfileChanged() {
        resetState()
    }

    fun clearLocalState() {
        resetState()
    }

    private fun resetState() {
        rowStyles = emptyMap()
        rowDescriptions = emptyMap()
        rowBackdrops = emptyMap()
        heroTabSources = emptyMap()
        hasLoaded = false
        loadedProfileId = null
        preferences = emptyMap()
        appliedCollectionOrder = null
        seasonalCollectionsEnabled = true
        heroEnabled = true
        showCatalogType = true
        hideUnreleasedContent = false
        hideDroppedTitles = false
        definitions = emptyList()
        collectionDefinitions = emptyList()
        snapshotRef.value = emptySnapshot
        lastPersistedPayload = null
        lastCatalogSync = null
        lastCollectionSync = null
        _uiState.value = HomeCatalogSettingsUiState()
    }

    suspend fun syncCatalogs(addons: List<ManagedAddon>) = withContext(Dispatchers.Default) {
        syncMutex.withLock {
            syncCatalogsInternal(addons)
        }
    }

    private fun syncCatalogsInternal(addons: List<ManagedAddon>) {
        ensureLoaded()
        val collections = CollectionRepository.collections.value
        val syncInput = CatalogSyncInput(addons, collections, Locale.current.toLanguageTag(), ServerRepository.uiState.value.revision, traktCalendarDefinitions().isNotEmpty())
        if (lastCatalogSync == syncInput) return
        definitions = buildHomeCatalogDefinitions(addons)
        collectionDefinitions = buildCollectionDefinitions(collections)
        lastCatalogSync = syncInput
        lastCollectionSync = lastCollectionSync?.takeIf {
            it.first == collections && it.second == syncInput.locale
        }
        if (definitions.isEmpty() && collectionDefinitions.isEmpty()) {
            publish()
            return
        }
        normalizePreferences()
        reconcileCollectionOrder(collections)
        enforcePinnedCollectionsAtTop()
        publish()
        persist()
    }

    suspend fun syncCollections(
        collections: List<Collection>,
        addons: List<ManagedAddon> = AddonRepository.uiState.value.addons.enabledAddons(),
    ) = withContext(Dispatchers.Default) {
        syncMutex.withLock {
            syncCollectionsInternal(collections = collections, addons = addons)
        }
    }

    private fun syncCollectionsInternal(
        collections: List<Collection>,
        addons: List<ManagedAddon>,
    ) {
        ensureLoaded()
        val syncInput = collections to Locale.current.toLanguageTag()
        if (lastCollectionSync == syncInput) return
        if (definitions.isEmpty()) definitions = buildHomeCatalogDefinitions(addons)
        collectionDefinitions = buildCollectionDefinitions(collections)
        lastCatalogSync = lastCatalogSync?.takeIf {
            it.collections == collections && it.locale == syncInput.second
        }
        lastCollectionSync = syncInput
        normalizePreferences()
        reconcileCollectionOrder(collections)
        enforcePinnedCollectionsAtTop()
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
    }

    internal fun hasPreference(key: String): Boolean {
        ensureLoaded()
        return key in preferences
    }

    internal fun snapshot(): HomeCatalogSettingsSnapshot {
        ensureLoaded()
        return snapshotRef.value
    }

    fun setSeasonalCollectionsEnabled(enabled: Boolean) {
        ensureLoaded()
        if (seasonalCollectionsEnabled == enabled) return
        seasonalCollectionsEnabled = enabled
        publish()
        persist()
    }

    fun setHeroEnabled(enabled: Boolean) {
        ensureLoaded()
        if (heroEnabled == enabled) return
        heroEnabled = enabled
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
    }

    fun setShowCatalogType(enabled: Boolean) {
        ensureLoaded()
        if (showCatalogType == enabled) return
        showCatalogType = enabled
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    fun setHideDroppedTitles(enabled: Boolean) {
        ensureLoaded()
        if (hideDroppedTitles == enabled) return
        hideDroppedTitles = enabled
        publish()
        persist()
    }

    fun setHideUnreleasedContent(enabled: Boolean) {
        ensureLoaded()
        if (hideUnreleasedContent == enabled) return
        hideUnreleasedContent = enabled
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    fun setHeroSourceEnabled(key: String, enabled: Boolean) {
        if (definitions.firstOrNull { it.key == key }?.supportsHero == false) return
        updatePreference(key, pushRemote = false) { preference ->
            if (!enabled) {
                preference.copy(heroSourceEnabled = false)
            } else if (selectedHeroSourceCount(excludingKey = key) >= HERO_SOURCE_SELECTION_LIMIT) {
                preference
            } else {
                preference.copy(heroSourceEnabled = true)
            }
        }
    }

    /**
     * Picks or drops a hero catalog for the Movies or Shows tab. Like the For you hero catalogs
     * this stays on this device's copy of the settings and is capped at [HERO_SOURCE_SELECTION_LIMIT].
     */
    internal fun setHeroTabSourceEnabled(tab: HomeTab, key: String, enabled: Boolean) {
        val id = tab.heroSourceId ?: return
        ensureLoaded()
        val definition = definitions.firstOrNull { it.key == key } ?: return
        if (!definition.supportsHero || definition.type.homeMediaTab() != tab) return
        val known = definitions.mapTo(mutableSetOf()) { it.key }
        val current = heroTabSources[id].orEmpty().filter { it in known }
        val updated = when {
            !enabled -> current - key
            key in current -> current
            current.size >= HERO_SOURCE_SELECTION_LIMIT -> current
            else -> current + key
        }
        if (updated == heroTabSources[id].orEmpty()) return
        heroTabSources = if (updated.isEmpty()) heroTabSources - id else heroTabSources + (id to updated)
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
    }

    fun setEnabled(key: String, enabled: Boolean) {
        updatePreference(key) { preference ->
            preference.copy(enabled = enabled)
        }
    }

    fun setCustomTitle(key: String, title: String) {
        updatePreference(key) { preference ->
            preference.copy(customTitle = title)
        }
    }

    fun setRowStyle(key: String, style: HomeRowStyle) {
        ensureLoaded()
        if (!supportsHomeRowStyle(key) || HomeRowStyle.fromId(rowStyles[key]) == style) return
        rowStyles = if (style == HomeRowStyle.Automatic) rowStyles - key else rowStyles + (key to style.id)
        persist()
        publish()
    }

    /**
     * A row outside Home's list whose own default isn't Automatic (Favorites' Your top 10 is Numbered
     * ranking): only a style other than [default] is kept, so Automatic stays a choice of its own.
     */
    fun setRowStyle(key: String, style: HomeRowStyle, default: HomeRowStyle) {
        ensureLoaded()
        val next = style.id.takeIf { style != default }
        if (rowStyles[key] == next) return
        rowStyles = if (next == null) rowStyles - key else rowStyles + (key to next)
        persist()
        publish()
    }

    /** The row's own line (Editorial band). Blank clears it. */
    fun setRowDescription(key: String, description: String) {
        ensureLoaded()
        val text = description.trim()
        if ((rowDescriptions[key] ?: "") == text) return
        rowDescriptions = if (text.isEmpty()) rowDescriptions - key else rowDescriptions + (key to text)
        persist()
        publish()
    }

    /** The Collage banner's background title; null goes back to the row's first title. */
    fun setRowBackdrop(key: String, itemKey: String?) {
        ensureLoaded()
        if (rowBackdrops[key] == itemKey) return
        rowBackdrops = if (itemKey == null) rowBackdrops - key else rowBackdrops + (key to itemKey)
        persist()
        publish()
    }

    fun resetToDefaults() {
        ensureLoaded()
        rowStyles = emptyMap()
        rowDescriptions = emptyMap()
        rowBackdrops = emptyMap()
        heroTabSources = emptyMap()
        appliedCollectionOrder = null
        seasonalCollectionsEnabled = true
        heroEnabled = true
        showCatalogType = true
        hideUnreleasedContent = false
        hideDroppedTitles = false
        preferences = emptyMap()
        normalizePreferences()
        reconcileCollectionOrder(CollectionRepository.collections.value)
        enforcePinnedCollectionsAtTop()
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    fun moveUp(key: String) {
        move(key = key, direction = -1)
    }

    fun moveDown(key: String) {
        move(key = key, direction = 1)
    }

    fun moveByIndex(fromIndex: Int, toIndex: Int) {
        ensureLoaded()
        val allKeys = allOrderedKeys()
        if (allKeys.isEmpty()) return
        if (fromIndex !in allKeys.indices || toIndex !in allKeys.indices) return
        if (fromIndex == toIndex) return
        val orderedKeys = allKeys.toMutableList()
        orderedKeys.add(toIndex, orderedKeys.removeAt(fromIndex))
        val updatedPreferences = preferences.toMutableMap()
        orderedKeys.forEachIndexed { index, itemKey ->
            val current = updatedPreferences[itemKey] ?: return@forEachIndexed
            updatedPreferences[itemKey] = current.copy(order = index)
        }
        preferences = updatedPreferences
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    /**
     * Saves an order picked on Home (Home design "Row · reorder"). [visibleKeys] are the rows a Home tab
     * showed, in their new order; they take over the slots they held among all rows, so hidden rows and
     * rows of other tabs keep their places. One save and one sync push however far the row moved.
     */
    fun applyVisibleOrder(visibleKeys: List<String>) {
        ensureLoaded()
        val allKeys = allOrderedKeys()
        val visible = visibleKeys.filter { it in allKeys }.distinct()
        if (visible.size < 2) return
        val visibleSet = visible.toSet()
        val queue = ArrayDeque(visible)
        val reordered = allKeys.map { key -> if (key in visibleSet) queue.removeFirst() else key }
        if (reordered == allKeys) return
        val updatedPreferences = preferences.toMutableMap()
        reordered.forEachIndexed { index, itemKey ->
            val current = updatedPreferences[itemKey] ?: return@forEachIndexed
            updatedPreferences[itemKey] = current.copy(order = index)
        }
        preferences = updatedPreferences
        enforcePinnedCollectionsAtTop()
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    /** Reorder collection slots while retaining the user's regular-catalog interleaving. */
    fun reorderCollections(collections: List<Collection>) {
        ensureLoaded()
        collectionDefinitions = buildCollectionDefinitions(collections)
        normalizePreferences()
        val collectionKeys = collectionDefinitions.map { it.key }
        applyCollectionOrder(collectionKeys)
        enforcePinnedCollectionsAtTop()
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    /**
     * Brings the collection rows in line with [collections] (NUVIO-BUG-132). Only the same collections
     * in a new order (a reorder in Settings › Your collections, also synced from another device) re-sort
     * the collection slots. When the set changes (import, new, deleted), the rows still there keep the
     * order picked on Home, a new one is added at the end by [normalizePreferences], and the entries of
     * deleted collections are dropped. The first sync, and the one after a reset, take the Settings order.
     */
    private fun reconcileCollectionOrder(collections: List<Collection>) {
        dropDeletedCollectionEntries(collections)
        val keys = collectionDefinitions.map { it.key }
        val applied = appliedCollectionOrder
        when {
            keys.isEmpty() || keys == applied -> Unit
            applied == null || keys.toSet() == applied.toSet() -> applyCollectionOrder(keys)
            else -> appliedCollectionOrder = keys
        }
    }

    /**
     * Drops the Home entries of collections that are no longer in [collections]. Collections with no
     * folders are hidden from Home but still exist, so they keep their entry. An empty list means the
     * collections have not loaded yet, so nothing is dropped.
     */
    private fun dropDeletedCollectionEntries(collections: List<Collection>) {
        if (collections.isEmpty()) return
        val existing = collections.mapTo(hashSetOf()) { "collection_${it.id}" }
        val deleted = preferences.keys.filter { it.startsWith("collection_") && it !in existing }
        if (deleted.isNotEmpty()) preferences = preferences - deleted.toSet()
    }

    private fun applyCollectionOrder(collectionKeys: List<String>) {
        val replacements = collectionKeys.iterator()
        val ordered = allOrderedKeys().map { if (it in collectionKeys) replacements.next() else it }
        preferences = preferences.toMutableMap().also { updated ->
            ordered.forEachIndexed { index, key -> updated[key]?.let { updated[key] = it.copy(order = index) } }
        }
        appliedCollectionOrder = collectionKeys
    }

    private fun ensureLoaded() {
        val profileId = ProfileRepository.activeProfileId
        if (hasLoaded && loadedProfileId == profileId) return
        if (hasLoaded) resetState()
        hasLoaded = true
        loadedProfileId = profileId

        val payload = HomeCatalogSettingsStorage.loadPayload(profileId).orEmpty().trim()
        if (payload.isEmpty()) return

        val parsedPayload = runCatching {
            json.decodeFromString<StoredHomeCatalogSettingsPayload>(payload)
        }.getOrNull()

        if (parsedPayload != null) {
            lastPersistedPayload = payload
            rowStyles = parsedPayload.rowStyles
            rowDescriptions = parsedPayload.rowDescriptions
            rowBackdrops = parsedPayload.rowBackdrops
            heroTabSources = parsedPayload.heroTabSources
            appliedCollectionOrder = parsedPayload.appliedCollectionOrder
            seasonalCollectionsEnabled = parsedPayload.seasonalCollectionsEnabled
            heroEnabled = parsedPayload.heroEnabled
            showCatalogType = parsedPayload.showCatalogType
            hideUnreleasedContent = parsedPayload.hideUnreleasedContent
            hideDroppedTitles = parsedPayload.hideDroppedTitles
            preferences = parsedPayload.items.associateBy { it.key }
            publish()
            return
        }

        val legacyItems = runCatching {
            json.decodeFromString<List<StoredHomeCatalogPreference>>(payload)
        }.getOrDefault(emptyList())

        preferences = legacyItems.associateBy { it.key }
        publish()
    }

    private fun normalizePreferences() {
        val current = preferences
        data class UnifiedEntry(val key: String, val isCollection: Boolean)
        val catalogEntries = definitions.map { UnifiedEntry(it.key, false) }
        val collectionEntries = collectionDefinitions.map { UnifiedEntry(it.key, true) }
        val allEntries = catalogEntries + collectionEntries
        val knownKeys = allEntries.mapTo(linkedSetOf(), UnifiedEntry::key)
        var nextOrder = (current.values.maxOfOrNull(StoredHomeCatalogPreference::order) ?: -1) + 1

        val orderedEntries = allEntries.mapIndexed { defaultIndex, entry ->
            Triple(
                entry,
                current[entry.key]?.order ?: (nextOrder + defaultIndex),
                defaultIndex,
            )
        }.sortedWith(
            compareBy<Triple<UnifiedEntry, Int, Int>>(
                { it.second },
                { it.third },
            ),
        ).map { it.first }

        val normalized = current
            .filterKeys { it !in knownKeys }
            .toMutableMap()
        var enabledHeroSourceCount = 0
        orderedEntries.forEach { entry ->
            val stored = current[entry.key]
            val heroSourceEnabled = if (entry.isCollection || definitions.firstOrNull { it.key == entry.key }?.supportsHero == false) {
                false
            } else {
                (stored?.heroSourceEnabled ?: true) &&
                    enabledHeroSourceCount < HERO_SOURCE_SELECTION_LIMIT
            }
            if (heroSourceEnabled) {
                enabledHeroSourceCount += 1
            }
            normalized[entry.key] = StoredHomeCatalogPreference(
                key = entry.key,
                customTitle = stored?.customTitle.orEmpty(),
                enabled = stored?.enabled ?: if (entry.key == com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY) seasonalCollectionsEnabled else true,
                heroSourceEnabled = heroSourceEnabled,
                order = stored?.order ?: if (entry.key == com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY) -1 else nextOrder++,
            )
        }
        preferences = normalized.toMap()
    }

    private fun publish() {
        snapshotRef.value = HomeCatalogSettingsSnapshot(
            heroEnabled = heroEnabled,
            showCatalogType = showCatalogType,
            hideUnreleasedContent = hideUnreleasedContent,
            preferences = preferences.mapValues { (_, value) ->
                HomeCatalogPreference(
                    customTitle = value.customTitle,
                    enabled = value.enabled,
                    heroSourceEnabled = value.heroSourceEnabled,
                    order = value.order,
                )
            },
            heroTabSources = heroTabSources.mapValues { it.value.toSet() },
        )
        val catalogItems = definitions
            .map { definition ->
                val preference = preferences[definition.key]
                HomeCatalogSettingsItem(
                    key = definition.key,
                    supportsHero = definition.supportsHero,
                    mediaType = definition.type,
                    rowStyle = HomeRowStyle.fromId(rowStyles[definition.key]),
                    defaultTitle = definition.defaultTitle,
                    addonName = definition.addonName,
                    customTitle = preference?.customTitle.orEmpty(),
                    enabled = preference?.enabled ?: true,
                    heroSourceEnabled = preference?.heroSourceEnabled ?: true,
                    order = preference?.order ?: 0,
                )
            }

        val collectionItems = collectionDefinitions.map { colDef ->
            val preference = preferences[colDef.key]
            HomeCatalogSettingsItem(
                key = colDef.key,
                defaultTitle = colDef.title,
                addonName = colDef.subtitle,
                customTitle = preference?.customTitle.orEmpty(),
                enabled = preference?.enabled ?: true,
                heroSourceEnabled = false,
                order = preference?.order ?: 0,
                isCollection = true,
                rowStyle = HomeRowStyle.fromId(rowStyles[colDef.key]),
                collectionId = colDef.collectionId,
                isPinnedToTop = colDef.isPinnedToTop,
            )
        }

        val items = (catalogItems + collectionItems)
            .sortedBy { it.order }

        val nextState = HomeCatalogSettingsUiState(
            seasonalCollectionsEnabled = seasonalCollectionsEnabled,
            heroEnabled = heroEnabled,
            showCatalogType = showCatalogType,
            hideUnreleasedContent = hideUnreleasedContent,
            hideDroppedTitles = hideDroppedTitles,
            items = items,
            rowStyles = rowStyles.mapValues { HomeRowStyle.fromId(it.value) },
            rowDescriptions = rowDescriptions,
            rowBackdrops = rowBackdrops,
            heroTabSources = heroTabSources.mapValues { it.value.toSet() },
        )
        if (_uiState.value != nextState) _uiState.value = nextState
    }

    private fun persist() {
        val payload = json.encodeToString(
            StoredHomeCatalogSettingsPayload(
                seasonalCollectionsEnabled = seasonalCollectionsEnabled,
                heroEnabled = heroEnabled,
                showCatalogType = showCatalogType,
                hideUnreleasedContent = hideUnreleasedContent,
                hideDroppedTitles = hideDroppedTitles,
                items = preferences.values.sortedBy { it.order },
                appliedCollectionOrder = appliedCollectionOrder,
                rowStyles = rowStyles,
                rowDescriptions = rowDescriptions,
                rowBackdrops = rowBackdrops,
                heroTabSources = heroTabSources,
            ),
        )
        if (payload == lastPersistedPayload) return
        val profileId = loadedProfileId ?: return
        if (profileId != ProfileRepository.activeProfileId) return
        HomeCatalogSettingsStorage.savePayload(payload, profileId)
        lastPersistedPayload = payload
    }

    private fun updatePreference(
        key: String,
        pushRemote: Boolean = true,
        transform: (StoredHomeCatalogPreference) -> StoredHomeCatalogPreference,
    ) {
        ensureLoaded()
        val current = preferences[key] ?: defaultPreferenceForMissingKey(key) ?: return
        val updated = transform(current)
        if (updated == current) return
        preferences = preferences + (key to updated)
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        if (pushRemote) {
            HomeCatalogSettingsSyncService.triggerPush()
        }
    }

    private fun selectedHeroSourceCount(excludingKey: String? = null): Int {
        val catalogKeys = definitions.mapTo(mutableSetOf()) { it.key }
        return preferences.count { (itemKey, preference) ->
            itemKey != excludingKey && itemKey in catalogKeys && preference.heroSourceEnabled
        }
    }

    private fun move(
        key: String,
        direction: Int,
    ) {
        ensureLoaded()
        val orderedKeys = allOrderedKeys().toMutableList()
        if (orderedKeys.isEmpty()) return

        val currentIndex = orderedKeys.indexOf(key)
        if (currentIndex == -1) return

        val targetIndex = currentIndex + direction
        if (targetIndex !in orderedKeys.indices) return

        val movingKey = orderedKeys.removeAt(currentIndex)
        orderedKeys.add(targetIndex, movingKey)

        val updatedPreferences = preferences.toMutableMap()
        orderedKeys.forEachIndexed { index, itemKey ->
            val current = updatedPreferences[itemKey] ?: return@forEachIndexed
            updatedPreferences[itemKey] = current.copy(order = index)
        }
        preferences = updatedPreferences

        publish()
        persist()
        HomeRepository.applyCurrentSettings()
        HomeCatalogSettingsSyncService.triggerPush()
    }

    fun exportToSyncPayload(): SyncHomeCatalogPayload {
        ensureLoaded()
        val catalogDefinitionsByKey = definitions.associateBy { it.key }
        val collectionDefinitionsByKey = collectionDefinitions.associateBy { it.key }
        val items = preferences.values.filterNot { ServerCatalog.isServerKey(it.key) }.sortedBy { it.order }.map { pref ->
            val catalogDefinition = catalogDefinitionsByKey[pref.key]
            val collectionDefinition = collectionDefinitionsByKey[pref.key]
            val isCollection = collectionDefinition != null || pref.key.startsWith("collection_")
            if (isCollection) {
                SyncCatalogItem(
                    addonId = "",
                    type = "",
                    catalogId = "",
                    enabled = pref.enabled,
                    order = pref.order,
                    customTitle = pref.customTitle,
                    isCollection = true,
                    collectionId = collectionDefinition?.collectionId ?: pref.key.removePrefix("collection_"),
                    key = pref.key,
                )
            } else {
                val legacyParts = pref.key.split(':', limit = 3)
                SyncCatalogItem(
                    addonId = catalogDefinition?.addonIdForSync() ?: legacyParts.getOrElse(0) { "" },
                    type = catalogDefinition?.type ?: legacyParts.getOrElse(1) { "" },
                    catalogId = catalogDefinition?.catalogId ?: legacyParts.getOrElse(2) { "" },
                    enabled = pref.enabled,
                    order = pref.order,
                    customTitle = pref.customTitle,
                    isCollection = false,
                    key = pref.key,
                )
            }
        }
        return SyncHomeCatalogPayload(
            showCatalogType = showCatalogType,
            hideUnreleasedContent = hideUnreleasedContent,
            items = items,
        )
    }

    /**
     * Applies [profileId]'s synced catalog settings. A pull that finishes after the user switched
     * profiles is dropped, so it cannot overwrite the now-active profile. Hero catalogs are
     * device-local: a synced catalog this device has not seen only becomes a hero candidate on a
     * device with no settings yet, so it cannot displace the user's picks once its addon loads.
     */
    fun applyFromRemote(
        payload: SyncHomeCatalogPayload,
        profileId: Int = ProfileRepository.activeProfileId,
    ) {
        if (profileId != ProfileRepository.activeProfileId) return
        ensureLoaded()
        showCatalogType = payload.showCatalogType
        hideUnreleasedContent = payload.hideUnreleasedContent
        if (payload.items.isNotEmpty()) {
            val existingHeroState = preferences.mapValues { it.value.heroSourceEnabled }
            val newKeysAreHeroCandidates = existingHeroState.isEmpty()
            val remotePreferences = payload.items.associate { item ->
                val key = item.preferenceKey()
                key to StoredHomeCatalogPreference(
                    key = key,
                    customTitle = item.customTitle,
                    enabled = item.enabled,
                    heroSourceEnabled = existingHeroState[key] ?: newKeysAreHeroCandidates,
                    order = item.order,
                )
            }
            val remoteKeys = remotePreferences.keys
            val knownKeys = knownPreferenceKeys()
            val preservedPreferences = preferences.filterKeys { key ->
                key !in remoteKeys && (key in knownKeys || key.requiresExplicitSyncKey())
            }
            preferences = preservedPreferences + remotePreferences
            normalizePreferences()
        }
        hasLoaded = true
        publish()
        persist()
        HomeRepository.applyCurrentSettings()
    }

    private fun allOrderedKeys(): List<String> {
        val catalogKeys = definitions.map { it.key }
        val collectionKeys = collectionDefinitions.map { it.key }
        return (catalogKeys + collectionKeys)
            .sortedBy { key -> preferences[key]?.order ?: Int.MAX_VALUE }
    }

    private fun enforcePinnedCollectionsAtTop() {
        val orderedKeys = allOrderedKeys()
        if (orderedKeys.isEmpty()) return

        val pinnedCollectionKeys = collectionDefinitions
            .asSequence()
            .filter { it.isPinnedToTop }
            .map { it.key }
            .toSet()
        if (pinnedCollectionKeys.isEmpty()) return

        val pinnedKeys = orderedKeys.filter { it in pinnedCollectionKeys }
        if (pinnedKeys.isEmpty()) return

        val nonPinnedKeys = orderedKeys.filterNot { it in pinnedCollectionKeys }
        val reorderedKeys = pinnedKeys + nonPinnedKeys
        if (reorderedKeys == orderedKeys) return

        val updatedPreferences = preferences.toMutableMap()
        reorderedKeys.forEachIndexed { index, itemKey ->
            val current = updatedPreferences[itemKey] ?: return@forEachIndexed
            updatedPreferences[itemKey] = current.copy(order = index)
        }
        preferences = updatedPreferences
    }

    private fun defaultPreferenceForMissingKey(key: String): StoredHomeCatalogPreference? {
        val isCollection = collectionDefinitions.any { it.key == key }
        val isCatalog = definitions.any { it.key == key }
        if (!isCollection && !isCatalog) return null

        return StoredHomeCatalogPreference(
            key = key,
            enabled = true,
            heroSourceEnabled = isCatalog &&
                selectedHeroSourceCount(excludingKey = key) < HERO_SOURCE_SELECTION_LIMIT,
            order = _uiState.value.items.firstOrNull { it.key == key }?.order
                ?: ((preferences.values.maxOfOrNull { it.order } ?: -1) + 1),
        )
    }

    private fun knownPreferenceKeys(): Set<String> =
        definitions.mapTo(mutableSetOf()) { it.key }.also { keys ->
            keys.addAll(collectionDefinitions.map { it.key })
        }

    private fun HomeCatalogDefinition.addonIdForSync(): String {
        val suffix = ":$type:$catalogId"
        return key.removeSuffix(suffix)
    }

    private fun SyncCatalogItem.preferenceKey(): String =
        key.ifBlank {
            if (isCollection) {
                "collection_$collectionId"
            } else {
                "$addonId:$type:$catalogId"
            }
        }

    private fun String.requiresExplicitSyncKey(): Boolean =
        !startsWith("collection_") && count { it == ':' } > 2
}

internal data class CollectionCatalogDefinition(
    val key: String,
    val collectionId: String,
    val title: String,
    val subtitle: String,
    val isPinnedToTop: Boolean,
)

internal fun visibleCollectionsWithUniqueIds(collections: List<Collection>): List<Collection> =
    collections
        .filter { collection -> collection.folders.isNotEmpty() }
        .distinctBy(Collection::id)

internal fun buildCollectionDefinitions(collections: List<Collection>): List<CollectionCatalogDefinition> =
    visibleCollectionsWithUniqueIds(collections).map { collection ->
        CollectionCatalogDefinition(
            key = "collection_${collection.id}",
            collectionId = collection.id,
            title = collection.title,
            subtitle = runBlocking { getString(Res.string.collections_folder_count, collection.folders.size) },
            isPinnedToTop = collection.pinToTop,
        )
    }

private data class CatalogSyncInput(
    val addons: List<ManagedAddon>,
    val collections: List<Collection>,
    val locale: String,
    val serverRevision: Int,
    val calendarRegistered: Boolean,
)
