package com.nuvio.app.features.collection

import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSettingsStorage
import com.nuvio.app.features.home.buildHomeCatalogDefinitions
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.searchAddonCatalogs
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamingAddonFoldersTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val homeUrl = "https://home.example/manifest.json"

    private fun catalogs(vararg ids: String) = ids.flatMap { id ->
        val types = if (id.endsWith(".originals") || id.contains(".brand-")) listOf("series") else listOf("movie", "series")
        types.map { AddonCatalog(type = it, id = id, name = id) }
    }

    private fun manifest(id: String, catalogs: List<AddonCatalog>) = AddonManifest(
        id = id, name = id, description = "", version = "1", resources = emptyList(), types = listOf("movie", "series"),
        catalogs = catalogs, transportUrl = "https://$id.example",
    )

    private fun homeStreaming(catalogs: List<AddonCatalog>, enabled: Boolean = true) =
        ManagedAddon(homeUrl, manifest(StreamingAddonFolders.ADDON_ID, catalogs), enabled = enabled)

    private val other = ManagedAddon("https://other.example/manifest.json", manifest("other", catalogs("other.top")))
    private val fullManifest = catalogs(
        "nst.netflix.top10", "nst.netflix.originals", "nst.netflix.popular", "nst.netflix.toprated", "nst.netflix.new",
        "nst.disney.top10", "nst.disney.originals", "nst.disney.brand-marvel", "nst.disney.brand-pixar",
        "nst.disney.popular", "nst.disney.new", "nst.go3.top10",
    )

    private fun tmdb(title: String, companies: String) = CollectionSource(
        provider = "tmdb", tmdbSourceType = "DISCOVER", title = title, mediaType = "BOTH", sortBy = "popularity.desc",
        filters = TmdbCollectionFilters(withCompanies = companies, withWatchProviders = "337"),
    )
    private val handAdded = CollectionSource(provider = "addon", addonId = "other", type = "movie", catalogId = "other.top")

    private fun keys(sources: List<CollectionSource>) = sources.map { it.title ?: "${it.catalogId}:${it.type}" }

    @Test fun fillsInManifestOrderWithBrandSourcesWhereTheBrandRowsSit() {
        val current = listOf(tmdb("Marvel", "420"), tmdb("Pixar", "3"), tmdb("Lucasfilm", "1"), handAdded)
        val filled = StreamingAddonFolders.folderSources(current, "disney", fullManifest)
        assertEquals(
            listOf(
                "nst.disney.top10:movie", "nst.disney.top10:series", "nst.disney.originals:series",
                "Marvel", "Pixar", "Lucasfilm", "other.top:movie",
                "nst.disney.popular:movie", "nst.disney.popular:series", "nst.disney.new:movie", "nst.disney.new:series",
            ),
            keys(filled),
        )
        // With the brand rows hidden (empty today), the folder's own sources still come after Originals.
        val noBrands = fullManifest.filterNot { it.id.contains(".brand-") }
        assertEquals(keys(filled), keys(StreamingAddonFolders.folderSources(current, "disney", noBrands)))
        // A service with no own sources gets exactly the addon's rows; another service's catalogs never leak in.
        assertEquals(
            listOf("top10", "top10", "originals", "popular", "popular", "toprated", "toprated", "new", "new"),
            StreamingAddonFolders.folderSources(emptyList(), "netflix", fullManifest).map { it.catalogId!!.substringAfterLast('.') },
        )
        // Removing the addon leaves only the folder's own sources, in their order.
        assertEquals(current, StreamingAddonFolders.folderSources(filled, "disney", null))
    }

    @Test fun anUnloadedManifestIsNotTakenAsRemoved() {
        val failed = ManagedAddon(homeUrl, manifest = null, isRefreshing = false, errorMessage = "offline")
        val loading = ManagedAddon(homeUrl, manifest = null, isRefreshing = true)
        assertEquals(StreamingAddonFolders.Presence.Unknown, StreamingAddonFolders.presence(listOf(other, failed), emptySet()))
        assertEquals(StreamingAddonFolders.Presence.Unknown, StreamingAddonFolders.presence(listOf(other, failed), setOf(homeUrl)))
        assertEquals(StreamingAddonFolders.Presence.Unknown, StreamingAddonFolders.presence(listOf(loading), setOf("https://old.example")))
        // A failing addon that is known not to be Home Streaming does not block removal.
        val unrelatedFailure = failed.copy(manifestUrl = "http://127.0.0.1:11470/manifest.json")
        assertEquals(StreamingAddonFolders.Presence.Missing, StreamingAddonFolders.presence(listOf(other, unrelatedFailure), setOf(homeUrl)))
        assertEquals(StreamingAddonFolders.Presence.Missing, StreamingAddonFolders.presence(listOf(other), emptySet()))
        // Disabled counts as removed, whatever else is loading.
        assertEquals(
            StreamingAddonFolders.Presence.Missing,
            StreamingAddonFolders.presence(listOf(homeStreaming(fullManifest, enabled = false), unrelatedFailure), setOf(homeUrl)),
        )
    }

    @Test fun waitsForTheFirstPullOfASignedInAccount() {
        val profile = ProfileRepository.activeProfileId
        val signedIn = AuthState.Authenticated(userId = "u", email = null, isAnonymous = false)
        assertFalse(StreamingAddonFolders.collectionsSettled(AuthState.Loading, profile))
        assertFalse(StreamingAddonFolders.collectionsSettled(signedIn, null))
        assertFalse(StreamingAddonFolders.collectionsSettled(signedIn, profile + 1))
        assertTrue(StreamingAddonFolders.collectionsSettled(signedIn, profile))
        assertTrue(StreamingAddonFolders.collectionsSettled(AuthState.Unauthenticated, null))
    }

    // ---------- Stored collections (isolated profile storage) ----------

    private val streaming = """{"id":"nuvio-streaming","title":"ㅤ","viewMode":"FOLLOW_LAYOUT","showAllTab":false,"folders":[
        {"id":"streaming_netflix","title":"Netflix","heroBackdropUrl":"https://art.example/n.jpg"},
        {"id":"streaming_disney","title":"Disney+","sources":[
          {"provider":"tmdb","tmdbSourceType":"DISCOVER","title":"Marvel","mediaType":"BOTH","sortBy":"popularity.desc","filters":{"withCompanies":"420","withWatchProviders":"337"}},
          {"provider":"tmdb","tmdbSourceType":"DISCOVER","title":"Pixar","mediaType":"BOTH","sortBy":"popularity.desc","filters":{"withCompanies":"3","withWatchProviders":"337"}}]},
        {"id":"mine","title":"My folder"}
    ]}"""
    private val community = """{"id":"abc-community","title":"ㅤ","folders":[{"id":"n","title":"Netflix"}]}"""

    private fun prepare(payload: String = "[$community,$streaming]") {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        CollectionRepository.clearLocalState()
        CollectionStorage.savePayload(payload)
        CollectionStorage.saveSeasonalSeedVersion(SeasonalCollection.VERSION)
        CollectionStorage.saveStreamingSeedVersion(StreamingCollection.VERSION)
        CollectionStorage.saveStreamingAddonUrls("")
        CollectionRepository.initialize()
    }

    private fun folder(id: String) = CollectionRepository.getCollection(StreamingCollection.ID)!!.folders.single { it.id == id }
    private fun storedFolder(id: String) = json.parseToJsonElement(CollectionStorage.loadPayload()!!).jsonArray
        .single { it.jsonObject["id"] == JsonPrimitive(StreamingCollection.ID) }.jsonObject["folders"]!!.jsonArray
        .single { it.jsonObject["id"] == JsonPrimitive(id) }.jsonObject
    private fun storedCatalogIds(id: String, field: String) =
        storedFolder(id)[field]!!.jsonArray.mapNotNull { it.jsonObject["catalogId"]?.jsonPrimitive?.content?.takeIf { c -> c != "null" } }

    @Test fun fillsTheStoredFoldersOnceAndWritesNothingWhenUnchanged() {
        prepare()
        val community = CollectionRepository.exportToJson().let { json.parseToJsonElement(it).jsonArray[0] }
        assertTrue(StreamingAddonFolders.reconcile(listOf(other, homeStreaming(fullManifest))))

        val netflix = storedCatalogIds("streaming_netflix", "sources")
        assertEquals("nst.netflix.top10", netflix.first())
        assertEquals(netflix, storedCatalogIds("streaming_netflix", "catalogSources"), "catalogSources follow sources")
        assertEquals(9, netflix.size)
        assertEquals(listOf("Marvel", "Pixar"), folder("streaming_disney").resolvedSources.filter { it.isTmdb }.map { it.title })
        assertEquals(
            listOf("nst.disney.top10", "nst.disney.top10", "nst.disney.originals", null, null, "nst.disney.popular"),
            folder("streaming_disney").resolvedSources.take(6).map { it.catalogId },
        )
        assertTrue(folder("mine").resolvedSources.isEmpty(), "folders that aren't a service stay as they are")
        assertEquals(community, json.parseToJsonElement(CollectionRepository.exportToJson()).jsonArray[0])
        assertEquals(homeUrl, CollectionStorage.streamingAddonUrls())

        // Same manifest again, and a reload of what was stored: nothing to write.
        val payload = CollectionStorage.loadPayload()
        assertFalse(StreamingAddonFolders.reconcile(listOf(other, homeStreaming(fullManifest))))
        CollectionRepository.clearLocalState()
        CollectionRepository.initialize()
        assertFalse(StreamingAddonFolders.reconcile(listOf(other, homeStreaming(fullManifest))))
        assertEquals(payload, CollectionStorage.loadPayload())
    }

    @Test fun anotherClientsCopyWithBlankGenresIsNotRewritten() {
        prepare()
        StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest)))
        // Nuvio Enhanced stores "no genre" as "" (see the community collection).
        val resaved = CollectionStorage.loadPayload()!!.replace("\"genre\":null", "\"genre\":\"\"")
        CollectionRepository.applyFromRemote(json.parseToJsonElement(resaved), ProfileRepository.activeProfileId)
        assertFalse(StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest))))
    }

    @Test fun followsManifestChangesAndRemovalButLeavesUnknownStateAlone() {
        prepare()
        StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest)))

        // The addon hides an empty catalog, then lists it again.
        val withoutNew = fullManifest.filterNot { it.id == "nst.netflix.new" }
        assertTrue(StreamingAddonFolders.reconcile(listOf(homeStreaming(withoutNew))))
        assertFalse("nst.netflix.new" in storedCatalogIds("streaming_netflix", "sources"))
        assertTrue(StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest))))
        assertEquals("nst.netflix.new", storedCatalogIds("streaming_netflix", "sources").last())

        // Offline: its manifest failed to load. The rows stay.
        val offline = ManagedAddon(homeUrl, manifest = null, errorMessage = "offline")
        assertFalse(StreamingAddonFolders.reconcile(listOf(other, offline)))
        assertEquals(9, storedCatalogIds("streaming_netflix", "sources").size)

        // Disabled, then removed: only the folders' own sources remain.
        assertTrue(StreamingAddonFolders.reconcile(listOf(other, homeStreaming(fullManifest, enabled = false))))
        assertTrue(folder("streaming_netflix").resolvedSources.isEmpty())
        assertEquals(listOf("Marvel", "Pixar"), folder("streaming_disney").resolvedSources.map { it.title })
        assertTrue(storedFolder("streaming_disney")["catalogSources"]!!.jsonArray.isEmpty())
        StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest)))
        assertTrue(StreamingAddonFolders.reconcile(listOf(other)))
        assertTrue(folder("streaming_netflix").resolvedSources.isEmpty())
    }

    @Test fun aRemovedStreamingCollectionIsNotRecreated() {
        prepare()
        CollectionRepository.removeCollection(StreamingCollection.ID)
        assertFalse(StreamingAddonFolders.reconcile(listOf(homeStreaming(fullManifest))))
        assertNull(CollectionRepository.getCollection(StreamingCollection.ID))
    }

    @Test fun theDesktopServicePageSkipsHomeStreamingRows() = runBlocking {
        val addonOnly = CollectionFolder(
            id = "streaming_netflix", title = "Netflix",
            sources = StreamingAddonFolders.folderSources(emptyList(), "netflix", fullManifest),
        )
        assertTrue(StreamingAddonFolders.pageSources(StreamingCollection.ID, addonOnly).isEmpty())
        // Other collections keep every source.
        assertEquals(addonOnly.resolvedSources, StreamingAddonFolders.pageSources("abc-community", addonOnly))
        var updates = 0
        val rows = StreamingCollection.loadRows(addonOnly, "LT", listOf(homeStreaming(fullManifest)), { it }) { updates++ }
        assertTrue(rows.isEmpty())
        assertEquals(0, updates, "no Home Streaming row is ever loaded on the page")
    }

    // ---------- Desktop shows what it showed before Home Streaming ----------

    @Test fun desktopHomeListsNoHomeStreamingRowsWhileTheAddonIsInstalled() = runBlocking {
        val addons = listOf(homeStreaming(fullManifest), other)
        val keys = buildHomeCatalogDefinitions(addons).map { it.key }
        assertTrue("other:movie:other.top" in keys)
        assertTrue(keys.none { it.startsWith(StreamingAddonFolders.ADDON_ID) }, "Home rows: $keys")
        // The Top 10 lookup still reads the addon's charts.
        assertTrue(addons.searchAddonCatalogs().any { it.id == "nst.netflix.top10" })

        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        CollectionRepository.clearLocalState()
        HomeCatalogSettingsRepository.clearLocalState()
        HomeCatalogSettingsStorage.savePayload("{}", profileId = ProfileRepository.activeProfileId)
        HomeCatalogSettingsRepository.syncCatalogs(addons)
        val items = HomeCatalogSettingsRepository.uiState.value.items.map { it.key }
        assertTrue("other:movie:other.top" in items)
        assertTrue(items.none { it.startsWith(StreamingAddonFolders.ADDON_ID) }, "Home row settings: $items")
        HomeCatalogSettingsRepository.clearLocalState()
    }

    @Test fun theDesktopEditorHidesHomeStreamingSourcesAndKeepsThemOnSave() {
        val own = listOf(tmdb("Marvel", "420"), tmdb("Pixar", "3"))
        val filled = StreamingAddonFolders.folderSources(own, "disney", fullManifest)
        val folder = CollectionFolder(id = "streaming_disney", title = "Disney+", sources = filled)
        assertEquals(own, StreamingAddonFolders.editorSources(StreamingCollection.ID, folder))
        assertNull(StreamingAddonFolders.editorSources("abc-community", folder))
        // Unchanged, the save writes back exactly what was stored.
        assertEquals(filled, StreamingAddonFolders.withHiddenSources(filled, own))
        // An edit changes only the folder's own block, Top 10 and Originals stay first.
        val edited = listOf(tmdb("Pixar", "3"), handAdded)
        assertEquals(
            StreamingAddonFolders.folderSources(edited, "disney", fullManifest),
            StreamingAddonFolders.withHiddenSources(filled, edited),
        )
        // A folder with only the addon's rows gets the new own sources after Originals.
        val addonOnly = StreamingAddonFolders.folderSources(emptyList(), "netflix", fullManifest)
        assertEquals(
            StreamingAddonFolders.folderSources(listOf(handAdded), "netflix", fullManifest),
            StreamingAddonFolders.withHiddenSources(addonOnly, listOf(handAdded)),
        )
    }
}
