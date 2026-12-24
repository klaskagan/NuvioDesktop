package com.nuvio.app.features.home

import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-168: Home's own row loading against a local addon server (no real hosts). Each row is
 * fetched once however many addon manifests arrive, a row that is switched off and feeds no hero is
 * not fetched at all, and a slow row holds back only itself.
 */
class HomeRowLoadingTest {
    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex")
        .apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)

    private lateinit var server: HttpServer
    private val serverThreads = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
    private val hits = ConcurrentHashMap<String, AtomicInteger>()
    /** Requests whose path is a key here wait for their latch before they answer. */
    private val gates = ConcurrentHashMap<String, CountDownLatch>()
    /** When set, every request waits for it. */
    @Volatile private var gateForAll: CountDownLatch? = null
    /** Counted down once for each request that reached the server. */
    @Volatile private var arrivals: CountDownLatch? = null
    private val inFlight = AtomicInteger()
    private val mostInFlight = AtomicInteger()
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @BeforeTest
    fun start() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = serverThreads
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val answer = hits.getOrPut(path) { AtomicInteger() }.incrementAndGet()
            mostInFlight.accumulateAndGet(inFlight.incrementAndGet()) { seen, now -> maxOf(seen, now) }
            try {
                arrivals?.countDown()
                gateForAll?.await(GATE_SECONDS, TimeUnit.SECONDS)
                gates[path]?.await(GATE_SECONDS, TimeUnit.SECONDS)
                val metas = (1..10).joinToString(",") { i ->
                    """{"id":"tt${path.hashCode().toUInt()}$i","type":"movie","name":"Title $i, answer $answer","poster":"$base/p$i.jpg"}"""
                }
                val body = """{"metas":[$metas]}""".toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.responseHeaders.add("Cache-Control", "no-store")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            } finally {
                inFlight.decrementAndGet()
            }
        }
        server.start()
        CollectionRepository.clearLocalState()
        HomeCatalogSettingsStorage.savePayload("{}", profileId = PROFILE)
        profileField.setInt(ProfileRepository, PROFILE)
        HomeCatalogSettingsRepository.onProfileChanged()
        HomeRepository.clear()
    }

    @AfterTest
    fun stop() {
        if (!::server.isInitialized) return
        gateForAll?.countDown()
        gates.values.forEach(CountDownLatch::countDown)
        HomeRepository.clear()
        server.stop(0)
        serverThreads.shutdownNow()
        profileField.setInt(ProfileRepository, originalProfile)
        HomeCatalogSettingsRepository.clearLocalState()
        CollectionRepository.clearLocalState()
    }

    @Test
    fun aLateAddonManifestDoesNotFetchLoadedRowsAgain() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a))
        assertEquals(4, requests("/a/"))

        // Addon B's manifest arrives after A's rows are on screen.
        loadHome(listOf(a, b))
        assertEquals(4, requests("/a/"), "addon A's loaded rows were requested again")
        assertEquals(2, requests("/b/"))
        assertEquals((1..4).map { key("a", it) } + (1..2).map { key("b", it) }, shownRows())
    }

    @Test
    fun aManifestArrivingWhileRowsLoadDoesNotRequestThemTwice() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        val gate = CountDownLatch(1).also { gateForAll = it }
        val firstRequests = CountDownLatch(4).also { arrivals = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(a))
        HomeRepository.refresh(listOf(a))
        assertTrue(firstRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "addon A's rows were not requested")

        // Addon B's manifest arrives while A's four rows are still on their way.
        val allRequests = CountDownLatch(2).also { arrivals = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(a, b))
        HomeRepository.refresh(listOf(a, b))
        assertTrue(allRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "addon B's rows were not requested")
        gate.countDown()
        awaitLoaded()

        assertEquals(4, requests("/a/"), "addon A's rows were requested again")
        assertEquals(2, requests("/b/"))
        assertEquals(6, shownRows().size)
    }

    @Test
    fun aForcedRefreshStillFetchesEveryRow() = runBlocking {
        val a = addon("a", catalogs = 4)
        loadHome(listOf(a))
        assertEquals(4, requests("/a/"))

        HomeRepository.refresh(listOf(a), force = true)
        awaitLoaded()
        assertEquals(8, requests("/a/"))
    }

    @Test
    fun removingAnAddonStillFetchesTheRemainingRows() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a, b))
        assertEquals(4, requests("/a/"))

        loadHome(listOf(a))
        assertEquals(8, requests("/a/"))
        assertEquals(2, requests("/b/"))
        assertEquals((1..4).map { key("a", it) }, shownRows())
    }

    @Test
    fun aReloadCutShortByALateManifestIsStillFinished() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a))

        // Pull to refresh, and addon B's manifest arrives before the fresh rows do.
        val gate = CountDownLatch(1).also { gateForAll = it }
        val reloadRequests = CountDownLatch(4).also { arrivals = it }
        HomeRepository.refresh(listOf(a), force = true)
        assertTrue(reloadRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "the reload did not ask for addon A's rows")
        HomeCatalogSettingsRepository.syncCatalogs(listOf(a, b))
        HomeRepository.refresh(listOf(a, b))
        gate.countDown()
        awaitLoaded()

        assertEquals(6, shownRows().size)
        val notReloaded = HomeRepository.uiState.value.sections
            .filter { section -> section.items.any { it.name.endsWith("answer 1") } }
            .map { it.key }
            .filter { it.startsWith("home.a:") }
        assertEquals(emptyList(), notReloaded, "rows still showing what they had before the reload")
    }

    @Test
    fun removingAnAddonWithNoRowsWhileRowsLoadKeepsTheLoadedRows() = runBlocking {
        val a = addon("a", catalogs = 4)
        val noRows = addon("s", catalogs = 0)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a, noRows))

        val gate = CountDownLatch(1).also { gateForAll = it }
        val newRequests = CountDownLatch(2).also { arrivals = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(a, noRows, b))
        HomeRepository.refresh(listOf(a, noRows, b))
        assertTrue(newRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "addon B's rows were not requested")
        // The addon with no rows goes while B's rows are on their way. Home's row list is the same.
        HomeRepository.refresh(listOf(a, b))
        gate.countDown()
        awaitLoaded()

        assertEquals((1..4).map { key("a", it) } + (1..2).map { key("b", it) }, shownRows())
        assertEquals(4, requests("/a/"))
    }

    /** NUVIO-BUG-201: the signed-in start loads the addons from disk and then gets their saved names. */
    @Test
    fun anAddonNameFromTheServerKeepsItsLoadedRows() = runBlocking {
        val a = addon("a", catalogs = 4)
        loadHome(listOf(a))
        assertEquals(4, requests("/a/"))

        loadHome(listOf(a.copy(userSetName = "My addon")))
        assertEquals(4, requests("/a/"), "the rows were requested again for a new name")
        assertEquals((1..4).map { key("a", it) }, shownRows())
        assertEquals(setOf("My addon"), HomeRepository.uiState.value.sections.map { it.subtitle }.toSet())
    }

    /** NUVIO-BUG-201: Refresh on an addon, which is refreshing first and then done. */
    @Test
    fun refreshingAnAddonKeepsItsRowsAndFetchesThemOnce() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a, b))

        loadHome(listOf(a.copy(isRefreshing = true), b))
        assertEquals(6, shownRows().size)
        assertEquals(4, requests("/a/"), "the rows were requested before the refresh was done")

        val gate = CountDownLatch(1).also { gateForAll = it }
        val newRequests = CountDownLatch(4).also { arrivals = it }
        HomeRepository.refresh(listOf(a, b))
        assertTrue(newRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "the refreshed addon's rows were not requested")
        assertEquals(6, shownRows().size, "the old rows left the screen while the new ones load")
        gate.countDown()
        awaitLoaded()

        assertEquals(8, requests("/a/"))
        assertEquals(2, requests("/b/"), "another addon's rows were requested again")
        val old = HomeRepository.uiState.value.sections
            .filter { section -> section.key.startsWith("home.a:") && section.items.any { it.name.endsWith("answer 1") } }
        assertEquals(emptyList(), old.map { it.key }, "rows still showing what they had before the refresh")
    }

    /** NUVIO-BUG-201: the refresh ends while Home still loads, and Home's row list is the same. */
    @Test
    fun anAddonRefreshThatEndsWhileRowsLoadStillFetchesItsRows() = runBlocking {
        val a = addon("a", catalogs = 4)
        val b = addon("b", catalogs = 2)
        loadHome(listOf(a))

        val gate = CountDownLatch(1).also { gateForAll = it }
        val firstRequests = CountDownLatch(2).also { arrivals = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(a, b))
        HomeRepository.refresh(listOf(a.copy(isRefreshing = true), b))
        assertTrue(firstRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "addon B's rows were not requested")
        HomeRepository.refresh(listOf(a, b))
        gate.countDown()
        awaitLoaded()

        assertEquals(6, shownRows().size)
        assertEquals(8, requests("/a/"))
    }

    @Test
    fun aSwitchedOffRowIsNotDownloadedUntilItIsSwitchedOn() = runBlocking {
        val c = addon("c", catalogs = 3)
        HomeCatalogSettingsRepository.syncCatalogs(listOf(c))
        // Row 1 is hidden but still feeds the hero. Row 3 is hidden and feeds nothing.
        HomeCatalogSettingsRepository.setEnabled(key("c", 1), false)
        HomeCatalogSettingsRepository.setEnabled(key("c", 3), false)
        HomeCatalogSettingsRepository.setHeroSourceEnabled(key("c", 3), false)
        val preferences = HomeCatalogSettingsRepository.snapshot().preferences
        assertTrue(preferences.getValue(key("c", 1)).heroSourceEnabled, "row 1 should still feed the hero")

        loadHome(listOf(c))
        assertEquals(listOf(key("c", 2)), shownRows())
        assertEquals(1, requests(path("c", 1)), "a hidden row that feeds the hero is still needed")
        assertEquals(0, requests(path("c", 3)), "a switched-off row was downloaded")

        HomeCatalogSettingsRepository.setEnabled(key("c", 3), true)
        withTimeout(WAIT_SECONDS * 1000) {
            HomeRepository.uiState.first { state -> !state.isLoading && state.sections.any { it.key == key("c", 3) } }
        }
        assertEquals(listOf(key("c", 2), key("c", 3)), shownRows())
        assertEquals(1, requests(path("c", 3)))
        assertEquals(1, requests(path("c", 2)), "switching one row on fetched another row again")
    }

    @Test
    fun aSlowRowHoldsBackOnlyItself() = runBlocking {
        val d = addon("d", catalogs = 8)
        val slow = CountDownLatch(1).also { gates[path("d", 1)] = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(d))
        HomeRepository.refresh(listOf(d))

        // The seven other rows show while the first one is still waiting for its addon.
        val whileWaiting = withTimeout(WAIT_SECONDS * 1000) {
            HomeRepository.uiState.first { state -> state.sections.size == 7 }
        }
        assertTrue(whileWaiting.isLoading)
        assertEquals((2..8).map { key("d", it) }, whileWaiting.sections.map { it.key })

        slow.countDown()
        awaitLoaded()
        // The late row takes its own place: the rows stay in the order of the Home settings.
        assertEquals((1..8).map { key("d", it) }, shownRows())
        assertEquals(8, requests("/d/"))
    }

    @Test
    fun sixRowsLoadAtOnce() = runBlocking {
        val e = addon("e", catalogs = 10)
        val gate = CountDownLatch(1).also { gateForAll = it }
        val sixRequests = CountDownLatch(6).also { arrivals = it }
        HomeCatalogSettingsRepository.syncCatalogs(listOf(e))
        HomeRepository.refresh(listOf(e))

        assertTrue(sixRequests.await(WAIT_SECONDS, TimeUnit.SECONDS), "fewer than six rows were requested at once")
        gate.countDown()
        awaitLoaded()
        assertEquals(6, mostInFlight.get(), "rows requested at the same time")
        assertEquals(10, shownRows().size)
    }

    private suspend fun loadHome(addons: List<ManagedAddon>) {
        HomeCatalogSettingsRepository.syncCatalogs(addons)
        HomeRepository.refresh(addons)
        awaitLoaded()
    }

    private suspend fun awaitLoaded() {
        withTimeout(WAIT_SECONDS * 1000) { HomeRepository.uiState.first { !it.isLoading } }
    }

    private fun shownRows() = HomeRepository.uiState.value.sections.map { it.key }

    private fun requests(prefix: String) = hits.filterKeys { it.startsWith(prefix) }.values.sumOf { it.get() }

    private fun key(addon: String, catalog: Int) = "home.$addon:movie:$addon$catalog"

    private fun path(addon: String, catalog: Int) = "/$addon/catalog/movie/$addon$catalog.json"

    // Built directly: AddonRepository.addAddon would send a real backend call.
    private fun addon(name: String, catalogs: Int) = ManagedAddon(
        manifestUrl = "$base/$name/manifest.json",
        manifest = AddonManifest(
            id = "home.$name",
            name = name,
            description = "",
            version = "1.0.0",
            resources = listOf(AddonResource("catalog", listOf("movie"))),
            types = listOf("movie"),
            catalogs = (1..catalogs).map { AddonCatalog(type = "movie", id = "$name$it", name = "$name $it") },
            transportUrl = "$base/$name/manifest.json",
        ),
    )

    private companion object {
        const val PROFILE = 45
        const val WAIT_SECONDS = 30L
        const val GATE_SECONDS = 60L
    }
}
