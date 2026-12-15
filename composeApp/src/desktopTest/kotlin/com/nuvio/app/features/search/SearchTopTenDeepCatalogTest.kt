package com.nuvio.app.features.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.WindowExceptionHandler
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.catalog.jsonNestingExceeds
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.awt.Dimension
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * NUVIO-BUG-148: a Top 10 catalog whose body is deeply nested arrays must not close the window.
 * The chart is dropped like any other failed chart, and the catalog fetch refuses such a body
 * with an ordinary error instead of overflowing the parser's stack.
 */
class SearchTopTenDeepCatalogTest {
    private val depth = 5000
    private val deepBody = "{\"metas\":" + "[".repeat(depth) + "]".repeat(depth) + "}"
    private val goodBody = """{"metas":[{"id":"tt1","type":"movie","name":"Chart fixture one"}]}"""
    private val bodies = mutableMapOf<String, String>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val bytes = (bodies[exchange.requestURI.path] ?: "{}").toByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"

    @AfterTest
    fun stopServer() = server.stop(0)

    private fun addon(catalogId: String) = ManagedAddon(
        manifestUrl = "$base/manifest.json",
        manifest = AddonManifest(
            id = "top10-fixture", name = "Top 10 fixture", description = "Isolated", version = "1.0.0",
            resources = listOf(AddonResource("catalog", listOf("movie"))), types = listOf("movie"),
            catalogs = listOf(AddonCatalog("movie", catalogId, "Top 10 fixture chart")),
            transportUrl = "$base/manifest.json",
        ),
    )

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun deeplyNestedTopTenChartIsDroppedAndTheWindowStaysOpen() {
        val catalogId = "flixpatrol.netflix.us.movie"
        bodies["/catalog/movie/$catalogId.json"] = deepBody
        val netflix = searchDiscoverySuggestions("Netflix").first { it.name == "Netflix" }
        val addons = listOf(addon(catalogId))
        val session = SearchDiscoverySession()
        val reachedHandler = AtomicReference<Throwable?>(null)
        var window: ComposeWindow? = null
        SwingUtilities.invokeAndWait {
            val w = ComposeWindow()
            w.exceptionHandler = WindowExceptionHandler { reachedHandler.set(it) }
            w.setContent {
                CompositionLocalProvider(LocalSearchDiscoverySession provides session) {
                    rememberSearchTopTen(selection = netflix, addons = addons, active = true)
                }
            }
            w.size = Dimension(200, 200)
            w.isVisible = true
            window = w
        }
        try {
            // The loader writes the cache key and state together on the UI thread, so read them there.
            fun finished(): SearchTopTenUi? {
                var state: SearchTopTenUi? = null
                SwingUtilities.invokeAndWait { if (session.topTen.key != null) state = session.topTen.state }
                return state
            }
            val deadline = System.currentTimeMillis() + 30_000
            var state = finished()
            while (reachedHandler.get() == null && state == null) {
                if (System.currentTimeMillis() > deadline) fail("Top 10 never finished loading")
                Thread.sleep(20)
                state = finished()
            }
            assertNull(reachedHandler.get(), "the chart's failure reached the window exception handler")
            assertTrue(state!!.sections.isEmpty())
            assertEquals(false, state.loading)
        } finally {
            SwingUtilities.invokeAndWait { window?.dispose() }
        }
    }

    @Test
    fun nestingCheckCountsBracketsOutsideStringsOnly() {
        assertTrue(jsonNestingExceeds("[".repeat(513) + "]".repeat(513), 512))
        assertEquals(false, jsonNestingExceeds("[".repeat(512) + "]".repeat(512), 512))
        assertEquals(false, jsonNestingExceeds("{\"name\":\"" + "[".repeat(1000) + "\\\"{{{\"}", 512))
    }

    @Test
    fun catalogFetchRefusesADeeplyNestedBodyWithAnOrdinaryError() {
        bodies["/catalog/movie/deep.json"] = deepBody
        bodies["/catalog/movie/good.json"] = goodBody
        runBlocking {
            assertFailsWith<Exception> { fetchCatalogPage("$base/manifest.json", "movie", "deep") }
            val page = fetchCatalogPage("$base/manifest.json", "movie", "good")
            assertEquals(listOf("tt1"), page.items.map { it.id })
        }
    }
}
