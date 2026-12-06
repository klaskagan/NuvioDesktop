package com.nuvio.app.features.collection

import co.touchlab.kermit.Logger
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.streamingProviderSpecs
import com.nuvio.app.isDesktop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/**
 * Fills the streaming collection's service folders with the catalogs of the user's own "Home
 * Streaming" addon (manifest id [ADDON_ID], catalogs `nst.<slug>.<row>`), so other Nuvio clients,
 * which only see the synced collections, show real rows inside each service folder.
 *
 * The desktop service page builds Top 10, Originals, Popular, Top rated and New itself, so it skips
 * these sources ([pageSources]). The addon's `brand-*` catalogs are not copied: the folder keeps its
 * TMDB brand sources (the page's Service collections slot) in their place. Writes happen only when a
 * folder's content changes, and only after the collections' first pull, so devices never ping-pong.
 */
internal object StreamingAddonFolders {
    const val ADDON_ID = "lt.nuvio.streaming"
    private const val BRAND_ROW_PREFIX = "brand-"

    /** Rows that come before the folder's own sources (brand rows and anything the user added). */
    private val leadingRows = setOf("top10", "originals")

    private val log = Logger.withTag("StreamingAddonFolders")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observeJob: Job? = null

    /** What the addon list says about Home Streaming. */
    sealed interface Presence {
        data class Installed(val manifestUrl: String, val catalogs: List<AddonCatalog>) : Presence
        /** Not installed, or disabled: its sources come out of the folders. */
        data object Missing : Presence
        /** A manifest that may be Home Streaming's has not loaded (still loading, or offline). */
        data object Unknown : Presence
    }

    fun isHomeStreamingSource(source: CollectionSource): Boolean =
        source.addonCatalogSource()?.addonId == ADDON_ID

    /** The sources a desktop service page shows for a folder: its own rows, never Home Streaming's. */
    fun pageSources(collectionId: String, folder: CollectionFolder): List<CollectionSource> =
        if (collectionId == StreamingCollection.ID) folder.resolvedSources.filterNot(::isHomeStreamingSource)
        else folder.resolvedSources

    /**
     * Desktop shows exactly what it showed before Home Streaming existed: the addon stays in
     * Settings → Addons, but its catalogs stay out of every catalog list (Home rows, Home row
     * settings and hero pickers, Discover, the collection editor). Other clients list them as usual,
     * and the Top 10 lookup and the folder fill still read them.
     */
    fun hidesCatalogsOf(addonId: String?): Boolean = isDesktop && addonId == ADDON_ID

    /** The sources the desktop collection editor shows for a folder, Home Streaming's left out. */
    fun editorSources(collectionId: String, folder: CollectionFolder): List<CollectionSource>? =
        if (isDesktop && collectionId == StreamingCollection.ID && folder.resolvedSources.any(::isHomeStreamingSource)) {
            pageSources(collectionId, folder)
        } else null

    /**
     * Puts the Home Streaming sources of [original] back around the folder's [edited] own sources, in
     * the place [folderSources] gives them (Top 10 and Originals first), so saving an edit on desktop
     * does not take the iPhone's rows away.
     */
    fun withHiddenSources(original: List<CollectionSource>, edited: List<CollectionSource>): List<CollectionSource> {
        val hidden = original.filter(::isHomeStreamingSource)
        if (hidden.isEmpty()) return edited
        val firstOwn = original.indexOfFirst { !isHomeStreamingSource(it) }
        val split = if (firstOwn >= 0) {
            original.take(firstOwn).count(::isHomeStreamingSource)
        } else {
            hidden.indexOfFirst { it.catalogId.orEmpty().substringAfterLast('.') !in leadingRows }.takeIf { it >= 0 } ?: hidden.size
        }
        val own = edited.filterNot(::isHomeStreamingSource)
        return (hidden.take(split) + own + hidden.drop(split)).distinctBy { it.catalogRouteKey() }
    }

    /**
     * [knownUrls] are manifest URLs this device has seen serve Home Streaming. An enabled addon whose
     * manifest is missing can only be ruled out when it is not one of them (or, before Home Streaming
     * was ever seen, never): otherwise a Mac away from the tailnet would strip every folder.
     */
    fun presence(addons: List<ManagedAddon>, knownUrls: Set<String>): Presence {
        val enabled = addons.filter { it.enabled }
        enabled.firstOrNull { it.manifest?.id == ADDON_ID }?.let { addon ->
            return Presence.Installed(addon.manifestUrl, addon.manifest?.catalogs.orEmpty())
        }
        val unloaded = enabled.filter { it.manifest == null }
        val mayBeHomeStreaming = if (knownUrls.isEmpty()) {
            unloaded.isNotEmpty()
        } else {
            unloaded.any { it.isRefreshing || it.manifestUrl in knownUrls }
        }
        return if (mayBeHomeStreaming) Presence.Unknown else Presence.Missing
    }

    /**
     * A service folder's sources: Home Streaming's catalogs for [slug] in manifest order, with the
     * folder's own sources (brand rows, then anything added by hand) where the brand rows sit, after
     * Top 10 and Originals. [catalogs] null removes Home Streaming's sources. Stored sources are reused
     * so a copy another client re-saved (genre "" for none) does not count as a change.
     */
    fun folderSources(current: List<CollectionSource>, slug: String, catalogs: List<AddonCatalog>?): List<CollectionSource> {
        val own = current.filterNot(::isHomeStreamingSource)
        if (catalogs == null) return own
        val stored = current.filter(::isHomeStreamingSource).associateBy { it.catalogRouteKey() }
        val prefix = "nst.$slug."
        val result = mutableListOf<CollectionSource>()
        var ownPlaced = false
        catalogs.forEach { catalog ->
            if (!catalog.id.startsWith(prefix)) return@forEach
            val row = catalog.id.removePrefix(prefix)
            if (row.isBlank() || '.' in row) return@forEach
            if (!ownPlaced && row !in leadingRows) {
                result += own
                ownPlaced = true
            }
            if (row.startsWith(BRAND_ROW_PREFIX)) return@forEach
            val source = CollectionSource(provider = "addon", addonId = ADDON_ID, type = catalog.type, catalogId = catalog.id)
            result += stored[source.catalogRouteKey()] ?: source
        }
        if (!ownPlaced) result += own
        return result.distinctBy { it.catalogRouteKey() }
    }

    /** The streaming collection with filled service folders, or null when nothing would change. */
    fun fill(collection: Collection, presence: Presence): Collection? {
        val catalogs = when (presence) {
            is Presence.Installed -> presence.catalogs
            Presence.Missing -> null
            Presence.Unknown -> return null
        }
        var changed = false
        val folders = collection.folders.map { folder ->
            val spec = streamingProviderSpecs.firstOrNull { StreamingCollection.folderId(it) == folder.id } ?: return@map folder
            val current = folder.resolvedSources
            val next = folderSources(current, spec.slug, catalogs)
            if (next.map { it.catalogRouteKey() } == current.map { it.catalogRouteKey() }) return@map folder
            changed = true
            folder.copy(sources = next, catalogSources = next.mapNotNull { it.addonCatalogSource() })
        }
        return if (changed) collection.copy(folders = folders) else null
    }

    /** Applies the current addon state to the stored streaming collection. True when it wrote. */
    internal fun reconcile(addons: List<ManagedAddon>): Boolean {
        val known = knownUrls()
        val presence = presence(addons, known)
        if (presence is Presence.Installed && presence.manifestUrl !in known) {
            CollectionStorage.saveStreamingAddonUrls((known + presence.manifestUrl).joinToString("\n"))
        }
        return CollectionRepository.updateStreamingCollection { fill(it, presence) }.also { wrote ->
            if (wrote) log.i { "Updated streaming folders from Home Streaming (${presence::class.simpleName})" }
        }
    }

    private fun knownUrls(): Set<String> =
        CollectionStorage.streamingAddonUrls().orEmpty().lines().filter { it.isNotBlank() }.toSet()

    /**
     * Collections are settled once loaded and, for a signed-in account, pulled for the active
     * profile: writing earlier would push over the account's newer copy.
     */
    internal fun collectionsSettled(auth: AuthState, pulledProfileId: Int?): Boolean = when (auth) {
        AuthState.Loading -> false
        AuthState.Unauthenticated -> true
        is AuthState.Authenticated -> auth.isAnonymous || pulledProfileId == ProfileRepository.activeProfileId
    }

    @OptIn(FlowPreview::class)
    fun startObserving() {
        if (observeJob?.isActive == true) return
        observeJob = scope.launch {
            combine(
                CollectionRepository.collections,
                AddonRepository.uiState,
                CollectionSyncService.pulledProfileId,
                AuthRepository.state,
            ) { _, addons, pulled, auth -> Triple(addons.addons, pulled, auth) }
                // Manifests load one by one at launch: act on the settled list.
                .debounce(RECONCILE_DEBOUNCE_MS)
                .collect { (addons, pulled, auth) ->
                    if (CollectionSyncService.isSyncingFromRemote) return@collect
                    if (!collectionsSettled(auth, pulled)) return@collect
                    runCatching { reconcile(addons) }.onFailure { e -> log.e(e) { "Streaming folder update failed" } }
                }
        }
    }

    private const val RECONCILE_DEBOUNCE_MS = 750L
}
