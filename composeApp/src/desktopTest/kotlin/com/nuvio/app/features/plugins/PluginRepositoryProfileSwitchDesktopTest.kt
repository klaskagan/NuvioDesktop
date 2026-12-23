package com.nuvio.app.features.plugins

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * NUVIO-BUG-153: a repository refresh that a profile switch cancels must not save anything. It used
 * to finish after the cancellation and save the emptied state under the new profile's id, wiping
 * that profile's stored plugin list.
 */
class PluginRepositoryProfileSwitchDesktopTest {

    private val repo = PluginRepository
    private val cls = PluginRepository::class.java

    @Suppress("UNCHECKED_CAST")
    private fun setState(state: PluginsUiState) {
        val field = cls.getDeclaredField("_uiState").apply { isAccessible = true }
        (field.get(repo) as MutableStateFlow<PluginsUiState>).value = state
    }

    private fun setInitialized(value: Boolean) {
        cls.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(repo, value)
    }

    private fun persistNow() {
        cls.getDeclaredMethod("persist").apply { isAccessible = true }.invoke(repo)
    }

    @Suppress("UNCHECKED_CAST")
    private fun activeRefreshJob(url: String): Job? {
        val field = cls.getDeclaredField("activeRefreshJobs").apply { isAccessible = true }
        return (field.get(repo) as Map<String, Job>)[url]
    }

    private fun refresh(url: String) {
        cls.getDeclaredMethod(
            "refreshRepositoryInternal",
            String::class.java,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        ).apply { isAccessible = true }.invoke(repo, url, false, false)
    }

    @Test
    fun `a refresh cancelled by a profile switch keeps the new profile's stored plugin list`() {
        val requestSeen = CountDownLatch(1)
        val releaseResponse = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/slow") { exchange ->
                requestSeen.countDown()
                try {
                    releaseResponse.await(10, TimeUnit.SECONDS)
                    exchange.sendResponseHeaders(500, -1)
                } catch (_: Exception) {
                } finally {
                    exchange.close()
                }
            }
            start()
        }
        val keepUrl = "https://example.invalid/profile-two/manifest.json"
        val slowUrl = "http://127.0.0.1:${server.address.port}/slow/manifest.json"
        try {
            // Profile 2 owns one repository, stored on disk.
            repo.onProfileChanged(2)
            setState(PluginsUiState(repositories = listOf(PluginRepositoryItem(manifestUrl = keepUrl, name = "Profile two repo"))))
            setInitialized(true)
            persistNow()
            val before = PluginStorage.loadState(2).orEmpty()
            assertTrue(keepUrl in before, "setup: profile 2 state not stored: $before")

            // Profile 1 refreshes its own repository against a server that holds the request ...
            repo.onProfileChanged(1)
            setState(PluginsUiState(repositories = listOf(PluginRepositoryItem(manifestUrl = slowUrl, name = "Profile one repo"))))
            setInitialized(true)
            refresh(slowUrl)
            val refreshJob = assertNotNull(activeRefreshJob(slowUrl), "refresh job was not started")
            assertTrue(requestSeen.await(10, TimeUnit.SECONDS), "refresh request never reached the server")

            // ... and the user switches to profile 2 while it runs.
            repo.onProfileChanged(2)
            releaseResponse.countDown()
            runBlocking { withTimeout(15.seconds) { refreshJob.join() } }

            val after = PluginStorage.loadState(2).orEmpty()
            assertTrue(keepUrl in after, "profile 2's stored plugin list was overwritten: $after")
        } finally {
            releaseResponse.countDown()
            server.stop(0)
            repo.clearLocalState()
        }
    }

    /** NUVIO-BUG-185: the switch comes after the refresh was started and before its fetch runs. */
    @Test
    fun `a fetch stores plugin code under the profile that started it`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val body = if (exchange.requestURI.path.endsWith("manifest.json")) {
                    """{"name":"Repo","version":"1","scrapers":[{"id":"one","name":"One","version":"1","filename":"one.js","supportedTypes":["movie"]}]}"""
                } else {
                    "fixture code"
                }.toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}/manifest.json"
        val scraperId = "$url:one"
        try {
            repo.onProfileChanged(1)
            repo.onProfileChanged(2)
            val fetch = cls.declaredMethods.single { it.name == "fetchRepositoryData" }.apply { isAccessible = true }
            runBlocking {
                withTimeout(15.seconds) {
                    suspendCoroutineUninterceptedOrReturn<Any?> { continuation ->
                        fetch.invoke(repo, url, emptyMap<String, PluginScraper>(), 1, continuation)
                    }
                }
            }

            assertEquals("fixture code", PluginStorage.loadScraperCode(1, scraperId))
            assertFalse(PluginStorage.hasScraperCode(2, scraperId), "plugin code was stored under the profile active now")
        } finally {
            server.stop(0)
            repo.clearLocalState()
            PluginStorage.removeProfile(1)
        }
    }
}
