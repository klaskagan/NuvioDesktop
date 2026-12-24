package com.nuvio.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.CatalogRepository
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSource
import com.nuvio.app.features.collection.FolderDetailRepository
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * NUVIO-BUG-197: a folder whose every catalog comes from an addon this profile doesn't have (a synced
 * streaming collection's Netflix) finishes without loading anything. Its All tab never heard about it
 * and kept the page on blank loading tiles for good. Real app, folder opened from Home: the page must
 * end on its state card.
 */
@OptIn(ExperimentalTestApi::class)
class FolderWithoutItsAddonTest {
    @Test fun missingAddonShowsTheErrorCardInsteadOfLoadingTiles() = opensOnStateCard(
        listOf(missing("flixpatrol.netflix.movie", "movie"), missing("flixpatrol.netflix.series", "series")),
    ) {
        assertEquals(1, onAllNodesWithText("missing-addon", substring = true).fetchSemanticsNodes().size)
    }

    /** Sources that name no catalog get no tab, so nothing is left to load. */
    @Test fun sourcesThatNameNoCatalogShowTheEmptyCard() = opensOnStateCard(
        listOf(CollectionSource(addonId = "missing-addon", type = "movie"), CollectionSource(addonId = "missing-addon", type = "series")),
    )

    /** A skipped source must not shift the sources after it onto each other's tabs. */
    @Test fun aSkippedSourceKeepsTheOthersOnTheirOwnTabs() {
        assumeIsolated()
        try {
            prepare(listOf(CollectionSource(addonId = "missing-addon", type = "movie"), missing("one", "movie"), missing("two", "movie")))
            FolderDetailRepository.initialize("streaming-community", "netflix")
            val state = FolderDetailRepository.uiState.value
            assertEquals(listOf("one", "two"), state.tabs.filter { !it.isAllTab }.map { it.catalogId })
            assertFalse(state.isLoading, "Still loading: $state")
            assertEquals(emptyList(), state.tabs.filter { it.isLoading || it.error == null }, "Every tab reports its missing addon")
        } finally {
            FolderDetailRepository.clear()
        }
    }

    /** NUVIO-BUG-205: at the app's start a folder can be opened before the addons have answered. */
    @Test fun aFolderOpenedBeforeItsAddonLoadsOnceTheAddonIsThere() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/catalog/") { exchange ->
                val body = """{"metas":[{"id":"tt0205","type":"movie","name":"Fixture film"}]}""".encodeToByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}/manifest.json"
        val addon = ManagedAddon(
            manifestUrl = url,
            manifest = AddonManifest(
                id = "missing-addon",
                name = "Late addon",
                description = "",
                version = "1.0.0",
                resources = listOf(AddonResource("catalog", listOf("movie"))),
                types = listOf("movie"),
                catalogs = listOf(AddonCatalog(type = "movie", id = "one", name = "One")),
                transportUrl = url,
            ),
        )
        try {
            opensOnStateCard(listOf(missing("one", "movie"))) {
                addonState().value = AddonsUiState(listOf(ManagedAddon(manifestUrl = url, isRefreshing = true)))
                waitUntil("the error left while the addon is on its way: ${FolderDetailRepository.uiState.value}", 15_000) {
                    onAllNodesWithTag("page_state_card").fetchSemanticsNodes().isEmpty()
                }
                addonState().value = AddonsUiState(listOf(addon))
                waitUntil("the folder shows the addon's titles: ${FolderDetailRepository.uiState.value}", 15_000) {
                    onAllNodesWithText("Fixture film").fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals("One", FolderDetailRepository.uiState.value.tabs.single().label.substringBefore(" -"))
            }
        } finally {
            server.stop(0)
        }
    }

    private fun opensOnStateCard(sources: List<CollectionSource>, check: ComposeUiTest.() -> Unit = {}) =
        runDesktopComposeUiTest(width = 1440, height = 1000) {
            assumeIsolated()
            try {
                prepare(sources)
                setContent { AppEnvironment { MainAppContent(ownsAppRuntime = false, showLaunchOverlay = false) } }
                waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Netflix").fetchSemanticsNodes().isNotEmpty() }
                onAllNodesWithText("Netflix").onFirst().performScrollTo().performClick()
                waitUntil(timeoutMillis = 20_000) { FolderDetailRepository.uiState.value.folder?.id == "netflix" }
                waitUntil("the folder page left its loading tiles: ${FolderDetailRepository.uiState.value}", 15_000) {
                    onAllNodesWithTag("page_state_card").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("home_folder_page").assertIsDisplayed()
                check()
            } finally {
                FolderDetailRepository.clear()
                CatalogRepository.clear()
            }
        }

    private fun assumeIsolated() = assumeTrue(
        "Run with -I scripts/desktop-ui-tests.init.gradle", System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun missing(catalogId: String, type: String) =
        CollectionSource(addonId = "missing-addon", type = type, catalogId = catalogId)

    private fun prepare(sources: List<CollectionSource>) {
        val collections = listOf(
            Collection("streaming-community", "Streaming Services", folders = listOf(CollectionFolder("netflix", "Netflix", sources = sources))),
        )
        ThemeSettingsRepository.ensureLoaded()
        HomeCatalogSettingsRepository.setHeroEnabled(false)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        PosterCardStyleRepository.setHoverPreviewEnabled(false)
        TmdbSettingsRepository.setEnabled(false)
        FolderDetailRepository.clear()
        CatalogRepository.clear()
        AddonRepository.clearLocalState()
        addonState().value = AddonsUiState(emptyList())
        AddonRepository.javaClass.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(AddonRepository, true)
        CollectionRepository.setCollections(collections)
        runBlocking { HomeCatalogSettingsRepository.syncCollections(collections) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun addonState() =
        AddonRepository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>
}
