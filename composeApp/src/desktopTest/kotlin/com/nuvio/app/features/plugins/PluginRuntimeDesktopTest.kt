package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.seconds

class PluginRuntimeDesktopTest {
    // NUVIO-BUG-45: the plugin search pause is process-wide and has no timeout. Streams and Player
    // code (StreamsRepository.clear/cancelLoading, PlayerStreamsRepository.pauseSearchForPlayback)
    // leave it on until the next search resumes it, so a test that calls PluginRuntime directly
    // after them in the same JVM waits for ever. Reset it, and fail a stuck test instead of
    // hanging the run.
    @BeforeTest
    fun resumeSearch() {
        PluginRuntime.setSearchPaused(false)
    }

    private fun runPluginTest(block: suspend CoroutineScope.() -> Unit) = runBlocking {
        withTimeout(30.seconds) { block() }
    }

    @Test
    fun `desktop runtime executes scraper code`() = runPluginTest {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function(tmdbId, mediaType) {
                    return [{
                        title: "Desktop stream " + tmdbId + " " + mediaType,
                        url: "https://example.test/movie.mp4",
                        quality: "1080p",
                        provider: "Desktop Test"
                    }];
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-test",
        )

        assertEquals(1, results.size)
        assertEquals("Desktop stream 603 movie", results.single().title)
        assertEquals("https://example.test/movie.mp4", results.single().url)
        assertEquals("1080p", results.single().quality)
        assertEquals("Desktop Test", results.single().provider)
    }

    @Test
    fun `desktop runtime handles concurrent scraper executions`() = runPluginTest {
        val results = coroutineScope {
            (0 until 32).map { index ->
                async(Dispatchers.Default) {
                    PluginRuntime.executePlugin(
                        code = """
                            module.exports.getStreams = async function(tmdbId, mediaType) {
                                await Promise.resolve();
                                return [{
                                    title: "Concurrent stream " + tmdbId + " " + mediaType,
                                    url: "https://example.test/" + tmdbId + ".mp4",
                                    provider: "Desktop Stress Test"
                                }];
                            };
                        """.trimIndent(),
                        tmdbId = index.toString(),
                        mediaType = "movie",
                        season = null,
                        episode = null,
                        scraperId = "desktop-runtime-stress-$index",
                    )
                }
            }.awaitAll()
        }

        assertEquals(32, results.size)
        results.forEachIndexed { index, streams ->
            assertEquals(1, streams.size)
            assertEquals("https://example.test/$index.mp4", streams.single().url)
        }
    }

    @Test
    fun `scraper left paused by a streams screen waits and runs once search resumes`() = runPluginTest {
        // What a closed Streams sheet or a started playback leaves behind.
        PluginRepository.setLocalPluginSearchPaused(true)

        val pending = async(Dispatchers.Default) {
            PluginRuntime.executePlugin(
                code = """
                    module.exports.getStreams = async function(tmdbId, mediaType) {
                        return [{ title: "Resumed " + tmdbId, url: "https://example.test/resumed.mp4" }];
                    };
                """.trimIndent(),
                tmdbId = "27205",
                mediaType = "movie",
                season = null,
                episode = null,
                scraperId = "desktop-runtime-pause-test",
            )
        }
        delay(300)
        assertFalse(pending.isCompleted, "a paused search must not run the scraper")

        PluginRepository.setLocalPluginSearchPaused(false)

        assertEquals("Resumed 27205", pending.await().single().title)
    }
}
