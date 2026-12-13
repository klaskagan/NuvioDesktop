package com.nuvio.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.features.addons.*
import com.nuvio.app.features.catalog.CatalogRepository
import com.nuvio.app.features.collection.*
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.SeasonalTheme
import com.nuvio.app.features.home.components.LocalLandscapeArtworkLoader
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tmdb.TmdbLandscapeArtwork
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import org.junit.Assume.assumeTrue
import kotlin.test.*

/**
 * NUVIO-BUG-127: a folder that carries a seasonal theme in a collection that is not the Seasonal one
 * (an imported copy, for example) matched neither the ordinary folder page nor the Seasonal theme
 * page. It fell through to the old folder layout, whose Back button and title sit under the merged
 * top bar. Real app, Top bar layout: such a folder opens on the ordinary folder page, below the bar.
 * PNGs land in build/reports/themed-folder-outside-seasonal.
 */
@OptIn(ExperimentalTestApi::class)
class ThemedFolderOutsideSeasonalTest {
    private val reports = File("build/reports/themed-folder-outside-seasonal").apply { mkdirs() }

    @Test fun themedFolderOutsideSeasonalOpensTheOrdinaryFolderPageBelowTheTopBar() = runDesktopComposeUiTest(width = 1440, height = 1000) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        val server = fixtureServer()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            ThemeSettingsRepository.ensureLoaded()
            ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
            HomeCatalogSettingsRepository.setHeroEnabled(false)
            HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
            PosterCardStyleRepository.setHoverPreviewEnabled(false)
            TmdbSettingsRepository.setEnabled(false)
            FolderDetailRepository.clear(); CatalogRepository.clear()
            AddonRepository.clearLocalState()
            val manifest = AddonManifest("folder-fixture", "Folder fixture", "Isolated fixture", "1.0.0",
                resources = listOf(AddonResource("catalog", listOf("movie")), AddonResource("meta", listOf("movie"))),
                types = listOf("movie"), catalogs = listOf(AddonCatalog("movie", "popular", "Popular movies", listOf(AddonExtraProperty("skip")))),
                transportUrl = "$base/manifest.json")
            addonState().value = AddonsUiState(listOf(ManagedAddon("$base/manifest.json", manifest)))
            AddonRepository.javaClass.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(AddonRepository, true)
            val source = CollectionSource(addonId = "folder-fixture", type = "movie", catalogId = "popular", title = "Popular movies")
            val folder = CollectionFolder("weekend", "Weekend Picks", coverImageUrl = "$base/art/poster.jpg",
                seasonalThemeId = SeasonalTheme.HALLOWEEN.id, sources = listOf(source))
            val collection = Collection("my-imported-lists", "My Imported Lists", folders = listOf(folder))
            CollectionRepository.setCollections(listOf(collection))
            runBlocking { HomeCatalogSettingsRepository.syncCollections(listOf(collection)) }
            setContent { CompositionLocalProvider(LocalLandscapeArtworkLoader provides { _, _, _ ->
                TmdbLandscapeArtwork("$base/art/backdrop.jpg", null, "$base/art/backdrop.jpg")
            }) { AppEnvironment { MainAppContent(ownsAppRuntime = false, showLaunchOverlay = false) } } }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Weekend Picks").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Weekend Picks").onFirst().performScrollTo().performClick()
            waitUntil(timeoutMillis = 20_000) { FolderDetailRepository.uiState.value.folder?.id == "weekend" }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Dune 1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            mainClock.advanceTimeBy(1_500)
            waitForIdle()
            save("folder")

            // The ordinary folder page, with its filter row and the folder's movies.
            onNodeWithTag("home_folder_page").assertIsDisplayed()
            onNodeWithTag("home_page_filter_row").assertIsDisplayed()
            assertNull(FolderDetailRepository.uiState.value.seasonalGrid, "Only the Seasonal collection's folders use the seasonal grid")
            assertTrue(FolderDetailRepository.uiState.value.selectedTab?.items?.isNotEmpty() == true, "The folder's own catalog is loaded")

            // Nothing of the page starts under the merged top bar.
            val barBottom = onNodeWithTag("desktop_merged_top_bar").fetchSemanticsNode().boundsInRoot.bottom
            val backs = (onAllNodesWithContentDescription("Back", useUnmergedTree = true).fetchSemanticsNodes() +
                onAllNodesWithTag("page_back", useUnmergedTree = true).fetchSemanticsNodes())
                .map { "Back" to it.boundsInRoot }
            val titles = onAllNodesWithText("Weekend Picks", useUnmergedTree = true).fetchSemanticsNodes().map { "title" to it.boundsInRoot }
            assertTrue(titles.isNotEmpty(), "The folder's name is on the page")
            val under = (backs + titles).filter { it.second.width > 0f && it.second.height > 0f && it.second.top < barBottom }
            assertTrue(under.isEmpty(), "Under the top bar (bottom y=$barBottom): $under; see ${reports.absolutePath}")
        } finally { FolderDetailRepository.clear(); CatalogRepository.clear(); server.stop(0) }
    }

    private fun fixtureServer(): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val base = "http://127.0.0.1:${server.address.port}"
            val bytes = if (path.startsWith("/art/")) placeholderArt else {
                val json = when {
                    path == "/manifest.json" -> """{"id":"folder-fixture","name":"Folder fixture","version":"1.0.0","description":"Isolated UI test","resources":["catalog","meta"],"types":["movie"],"catalogs":[{"id":"popular","name":"Popular movies","type":"movie","extra":[{"name":"skip"}]}]}"""
                    path.startsWith("/meta/") -> """{"meta":{"id":"${path.substringAfterLast('/').removeSuffix(".json")}","type":"movie","name":"Dune","description":"Folder fixture details","poster":"$base/art/poster.jpg"}}"""
                    else -> {
                        val skip = Regex("skip=(\\d+)").find(path)?.groupValues?.get(1)?.toInt() ?: 0
                        val movies = if (skip >= 120) "" else (skip + 1..skip + 60).joinToString(",") {
                            """{"id":"folder-fixture-$it","type":"movie","name":"Dune $it","poster":"$base/art/poster.jpg","background":"$base/art/backdrop.jpg"}"""
                        }
                        """{"metas":[$movies]}"""
                    }
                }
                exchange.responseHeaders.set("Content-Type", "application/json")
                json.toByteArray()
            }
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return server
    }

    private val placeholderArt: ByteArray by lazy {
        val image = java.awt.image.BufferedImage(320, 180, java.awt.image.BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { color = java.awt.Color(60, 90, 120); fillRect(0, 0, 320, 180); dispose() }
        java.io.ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    @Suppress("UNCHECKED_CAST")
    private fun addonState() = AddonRepository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>

    private fun ComposeUiTest.save(name: String) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "$name.png"))
    }
}
