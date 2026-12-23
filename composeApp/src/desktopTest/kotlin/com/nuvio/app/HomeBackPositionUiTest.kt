package com.nuvio.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSource
import com.nuvio.app.features.collection.SeasonalCollection
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaScreenBackgroundMode
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.SeasonalTheme
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-194: a title opened from a Home row and closed with its Back arrow must leave Home where
 * it was. Real Home and Details with Cinemeta's four rows from a local server, and the Seasonal
 * spotlight above them with no titles.
 */
@OptIn(ExperimentalTestApi::class)
class HomeBackPositionUiTest {
    private val rows = listOf("Popular" to "movie", "Popular" to "series", "Featured" to "movie", "Featured" to "series")

    @Test fun backFromATitleKeepsHomeInPlace() = runDesktopComposeUiTest(width = 1280, height = 820) {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val server = server()
        try {
            prepare("http://127.0.0.1:${server.address.port}")
            setContent { AppEnvironment { MainAppContent(ownsAppRuntime = false, showLaunchOverlay = false) } }
            waitUntil(timeoutMillis = 30_000) { HomeRepository.uiState.value.sections.size == 4 && !HomeRepository.uiState.value.isLoading }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText("Explore collection").fetchSemanticsNodes().isNotEmpty() }
            // Wheel down until Popular - Series is around the middle of the window.
            onRoot().performMouseInput { moveTo(center) }
            // One wheel unit is 10 dp on macOS and 32 dp on Linux, so go by where the row is, not by a step count.
            for (step in 0 until 60) {
                if ((topOf("Popular - Series") ?: Float.MAX_VALUE) < 450f) break
                onRoot().performMouseInput { scroll(6f, ScrollWheel.Vertical) }
                mainClock.advanceTimeBy(400)
                waitForIdle()
            }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            val before = checkNotNull(topOf("Popular - Series")) { "Popular - Series is not on screen" }
            assertTrue(before < 450f, "The wheel didn't scroll Home: Popular - Series is still at $before")
            val visibleBefore = rowTitles.filter { topOf(it) != null }

            onAllNodes(hasText(titleOf(1, 2)) and hasClickAction()).onFirst().performClick()
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("detail_board").fetchSemanticsNodes().isNotEmpty() }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            onAllNodesWithContentDescription("Back").onFirst().performClick()
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("detail_board").fetchSemanticsNodes().isEmpty() }
            waitUntil(timeoutMillis = 15_000) { rowTitles.any { topOf(it) != null } }
            // Longer than KeepScrollAnchorOnRebuild's settle time, so nothing can still move the page.
            mainClock.advanceTimeBy(3_500)
            waitForIdle()
            assertEquals(visibleBefore, rowTitles.filter { topOf(it) != null }, "Back shows other rows")
            assertEquals(before, topOf("Popular - Series") ?: Float.NaN, 1f, "Back moved Home")
        } finally {
            HomeRepository.clear()
            MetaDetailsRepository.clear()
            server.stop(0)
        }
    }

    private val rowTitles = listOf("Popular - Movies", "Popular - Series", "Featured - Movies", "Featured - Series")

    private fun titleOf(row: Int, index: Int) = rows[row].let { (name, type) -> "$name $type $index" }

    private fun ComposeUiTest.topOf(title: String): Float? =
        onAllNodesWithText(title).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y

    @Suppress("UNCHECKED_CAST")
    private fun prepare(base: String) {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.Sidebar)
        TmdbSettingsRepository.setEnabled(false)
        PosterCardStyleRepository.setHoverPreviewEnabled(false)
        MetaScreenSettingsRepository.setBackgroundMode(MetaScreenBackgroundMode.Normal)
        MetaScreenSettingsRepository.setHeroTrailerPlayback(false)
        MetaScreenSettingsRepository.setPosterTransitionEnabled(false)
        AddonRepository.clearLocalState()
        val manifest = AddonManifest(
            id = "cinemeta-fixture", name = "Cinemeta", description = "", version = "1.0.0",
            resources = listOf(AddonResource("catalog", listOf("movie", "series")), AddonResource("meta", listOf("movie", "series"))),
            types = listOf("movie", "series"),
            catalogs = rows.map { (name, type) -> AddonCatalog(type, name.lowercase(), name) },
            transportUrl = "$base/manifest.json",
        )
        val addon = ManagedAddon("$base/manifest.json", manifest)
        (AddonRepository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>)
            .value = AddonsUiState(listOf(addon))
        AddonRepository.javaClass.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(AddonRepository, true)
        seedDetails()
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(true)
        val theme = SeasonalTheme.forDate(CurrentDateProvider.todayIsoDate())
        // Its one source answers with an error, so the spotlight stays empty.
        val seasonal = Collection(
            SeasonalCollection.ID, "Seasonal", viewMode = "ROWS",
            folders = listOf(
                CollectionFolder(
                    "seasonal-${theme.id}", "Season", seasonalThemeId = theme.id,
                    sources = listOf(CollectionSource(addonId = "cinemeta-fixture", type = "movie", catalogId = "missing", title = "Missing")),
                ),
            ),
        )
        CollectionRepository.setCollections(listOf(seasonal))
        runBlocking { HomeCatalogSettingsRepository.syncCollections(listOf(seasonal)) }
        HomeCatalogSettingsRepository.setEnabled(SeasonalCollection.HOME_KEY, true)
        // The app runtime does this when the addon list changes; the test hosts only the screens.
        runBlocking { HomeCatalogSettingsRepository.syncCatalogs(listOf(addon)) }
        HomeRepository.refresh(listOf(addon))
    }

    @Suppress("UNCHECKED_CAST")
    private fun seedDetails() {
        MetaDetailsRepository.clear()
        val entries = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
            .get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        rows.forEachIndexed { row, (name, type) ->
            val id = "${name.lowercase()}-$type-2"
            entries["$type:$id"] = constructor.newInstance(
                MetaDetails(id, type, titleOf(row, 2), description = "Fixture details", releaseInfo = "2020"), null, null,
            )
        }
    }

    private fun server(): HttpServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
        createContext("/catalog/") { exchange ->
            val (type, file) = exchange.requestURI.path.removePrefix("/catalog/").split('/')
            val name = file.removeSuffix(".json")
            val known = rows.any { it.first.lowercase() == name }
            val metas = (1..20).joinToString(",") {
                """{"id":"$name-$type-$it","type":"$type","name":"${name.replaceFirstChar(Char::uppercase)} $type $it","releaseInfo":"2020"}"""
            }
            val bytes = """{"metas":[$metas]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(if (known) 200 else 404, if (known) bytes.size.toLong() else -1)
            if (known) exchange.responseBody.use { it.write(bytes) } else exchange.close()
        }
        createContext("/manifest.json") { exchange ->
            val catalogs = rows.joinToString(",") { (name, type) -> """{"type":"$type","id":"${name.lowercase()}","name":"$name"}""" }
            val bytes = """{"id":"cinemeta-fixture","name":"Cinemeta","version":"1.0.0","resources":["catalog","meta"],"types":["movie","series"],"catalogs":[$catalogs]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
}
