package com.nuvio.app.features.watched

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-166: Home's watched-badge pass runs again after every watch change. It read the details
 * of every watched show from the addon each time. Now a show is looked up once, and again only when
 * its own watched episodes, the day, the addons or the profile change. Runs against a local meta
 * addon: no real hosts, no accounts.
 */
class WatchedBadgeLookupTest {
    private lateinit var server: HttpServer
    private val serverThreads = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
    private val lookups = ConcurrentHashMap<String, AtomicInteger>()
    private val manifestUrl get() = "http://127.0.0.1:${server.address.port}/badges/manifest.json"

    @BeforeTest
    fun start() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        TmdbSettingsRepository.setEnabled(false)
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = serverThreads
        server.createContext("/badges/meta/series/") { exchange ->
            val id = exchange.requestURI.path.substringAfterLast('/').removeSuffix(".json")
            lookups.getOrPut(id) { AtomicInteger() }.incrementAndGet()
            val episodes = (1..2).joinToString(",") { number ->
                """{"id":"$id:1:$number","season":1,"episode":$number,"title":"E$number","released":"2020-01-0${number}T00:00:00.000Z"}"""
            }
            val body = """{"meta":{"id":"$id","type":"series","name":"Show $id","videos":[$episodes]}}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.responseHeaders.add("Cache-Control", "no-store")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        // Put in place directly: AddonRepository.addAddon would send a real backend call.
        AddonRepository.clearLocalState()
        addonState().value = AddonsUiState(
            listOf(
                ManagedAddon(
                    manifestUrl = manifestUrl,
                    manifest = AddonManifest(
                        id = "test.badges",
                        name = "Badge details",
                        description = "",
                        version = "1.0.0",
                        resources = listOf(AddonResource("meta", listOf("series"), idPrefixes = listOf("tt"))),
                        types = listOf("series"),
                        idPrefixes = listOf("tt"),
                        transportUrl = manifestUrl,
                    ),
                ),
            ),
        )
        AddonRepository.javaClass.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(AddonRepository, true)
        MetaDetailsRepository.clear()
    }

    @AfterTest
    fun stop() {
        if (!::server.isInitialized) return
        AddonRepository.clearLocalState()
        MetaDetailsRepository.clear()
        server.stop(0)
        serverThreads.shutdownNow()
    }

    @Test
    fun aSecondPassLooksNoShowUpAgain() = runBlocking {
        val watched = (1..30).map { show -> watchedEpisode(showId(100, show), episode = 1) }

        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
        assertEquals(30, lookupsOf(watched))

        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
        assertEquals(30, lookupsOf(watched), "watched shows were looked up again with nothing changed")
    }

    @Test
    fun onlyTheShowWhoseWatchedEpisodesChangedIsLookedUpAgain() = runBlocking {
        val watched = (1..30).map { show -> watchedEpisode(showId(200, show), episode = 1) }
        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
        assertEquals(30, lookupsOf(watched))

        // One more episode of show 7 is marked watched.
        val changed = showId(200, 7)
        resolveWatchedBadgesBulk(
            watchedItems = watched + watchedEpisode(changed, episode = 2),
            progressEntries = emptyList(),
            todayIsoDate = TODAY,
        )
        assertEquals(2, lookups.getValue(changed).get())
        assertEquals(31, lookupsOf(watched), "shows with no change were looked up again")
    }

    @Test
    fun aRememberedShowStillGetsItsBadge() = runBlocking {
        val show = showId(300, 1)
        val watched = listOf(watchedEpisode(show, episode = 1))
        val finished = (1..2).map { episode -> finishedEpisode(show, episode) }
        val badge = watchedItemKey(type = "series", id = show)

        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = finished, todayIsoDate = TODAY)
        assertTrue(badge in WatchedRepository.fullyWatchedSeriesKeys.value, "both episodes are finished")

        // The badge is worked out again on every pass, from the details kept by the first one.
        WatchedRepository.updateFullyWatchedSeriesStates(mapOf(badge to false))
        assertFalse(badge in WatchedRepository.fullyWatchedSeriesKeys.value)
        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = finished, todayIsoDate = TODAY)
        assertTrue(badge in WatchedRepository.fullyWatchedSeriesKeys.value)
        assertEquals(1, lookups.getValue(show).get(), "the show was looked up again with nothing changed")

        WatchedRepository.updateFullyWatchedSeriesStates(mapOf(badge to false))
    }

    @Test
    fun aShowThatLosesAFinishedEpisodeLosesItsBadge() = runBlocking {
        val show = showId(400, 1)
        val watched = listOf(watchedEpisode(show, episode = 1))
        val badge = watchedItemKey(type = "series", id = show)

        resolveWatchedBadgesBulk(watched, (1..2).map { episode -> finishedEpisode(show, episode) }, TODAY)
        assertTrue(badge in WatchedRepository.fullyWatchedSeriesKeys.value, "both episodes are finished")

        resolveWatchedBadgesBulk(watched, listOf(finishedEpisode(show, episode = 1)), TODAY)
        assertFalse(badge in WatchedRepository.fullyWatchedSeriesKeys.value, "one episode is not finished any more")
    }

    @Test
    fun aNewDayLooksTheShowsUpAgain() = runBlocking {
        val watched = (1..5).map { show -> watchedEpisode(showId(500, show), episode = 1) }
        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
        assertEquals(5, lookupsOf(watched))

        // New episodes come out, so what was read yesterday is read again.
        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = "2026-12-16")
        assertEquals(10, lookupsOf(watched))
    }

    @Test
    fun anotherProfileLooksItsShowsUpItself() = runBlocking {
        val watched = (1..5).map { show -> watchedEpisode(showId(600, show), episode = 1) }
        resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
        assertEquals(5, lookupsOf(watched))

        val profile = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex").apply { isAccessible = true }
        val original = profile.getInt(ProfileRepository)
        profile.setInt(ProfileRepository, original + 1)
        try {
            resolveWatchedBadgesBulk(watchedItems = watched, progressEntries = emptyList(), todayIsoDate = TODAY)
            assertEquals(10, lookupsOf(watched))
        } finally {
            profile.setInt(ProfileRepository, original)
        }
    }

    private fun lookupsOf(watched: List<WatchedItem>) =
        watched.map { it.id }.distinct().sumOf { id -> lookups[id]?.get() ?: 0 }

    /** Each test uses its own shows: the remembered details live as long as the app does. */
    private fun showId(test: Int, show: Int) = "tt9${test}${show.toString().padStart(3, '0')}"

    private fun watchedEpisode(showId: String, episode: Int) = WatchedItem(
        id = showId,
        type = "series",
        name = "Show $showId",
        season = 1,
        episode = episode,
        markedAtEpochMs = 1L,
    )

    private fun finishedEpisode(showId: String, episode: Int) = WatchProgressEntry(
        contentType = "series",
        parentMetaId = showId,
        parentMetaType = "series",
        videoId = "$showId:1:$episode",
        title = "Show $showId",
        seasonNumber = 1,
        episodeNumber = episode,
        lastPositionMs = 0L,
        durationMs = 0L,
        lastUpdatedEpochMs = 1L,
        isCompleted = true,
    )

    @Suppress("UNCHECKED_CAST")
    private fun addonState() =
        AddonRepository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>

    private companion object {
        const val TODAY = "2026-12-15"
    }
}
