package com.nuvio.app.features.player

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-204: the player asks for an episode's addon subtitles and right after that looks for the
 * language picked on the episode before. "Nothing loading, nothing found" ends that search for good, so
 * loading has to be on when the call returns, not once a background thread gets to it.
 */
class SubtitleRepositoryLoadingTest {
    private val release = CountDownLatch(1)
    private lateinit var server: HttpServer
    private lateinit var savedAddons: AddonsUiState

    @Suppress("UNCHECKED_CAST")
    private val addons = AddonRepository.javaClass.getDeclaredField("_uiState")
        .apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>

    @BeforeTest
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
            createContext("/") { exchange ->
                release.await(60, TimeUnit.SECONDS)
                val body = """{"subtitles":[{"id":"1","url":"http://127.0.0.1/1.srt","lang":"lit"}]}""".encodeToByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }
        val base = "http://127.0.0.1:${server.address.port}"
        savedAddons = addons.value
        addons.value = AddonsUiState(
            addons = listOf(
                ManagedAddon(
                    manifestUrl = "$base/manifest.json",
                    manifest = AddonManifest(
                        id = "test.subtitles", name = "Subtitles", description = "", version = "1.0.0",
                        resources = listOf(AddonResource("subtitles", listOf("series"))),
                        types = listOf("series"), transportUrl = "$base/manifest.json",
                    ),
                ),
            ),
        )
        SubtitleRepository.clear()
    }

    @AfterTest
    fun tearDown() {
        release.countDown()
        SubtitleRepository.clear()
        addons.value = savedAddons
        server.stop(0)
    }

    @Test
    fun loadingIsOnAsSoonAsSubtitlesAreAskedFor() = runBlocking {
        // Many times: before the fix it depended on how fast the background thread was.
        repeat(200) { attempt ->
            SubtitleRepository.clear()
            SubtitleRepository.fetchAddonSubtitles("series", "tt1:1:$attempt")
            assertTrue(SubtitleRepository.isLoading.value, "request $attempt was not loading yet")
        }
        release.countDown()
        withTimeout(30_000) { SubtitleRepository.isLoading.first { !it } }
        assertEquals(listOf("lt"), SubtitleRepository.addonSubtitles.value.map { it.language })
    }
}
