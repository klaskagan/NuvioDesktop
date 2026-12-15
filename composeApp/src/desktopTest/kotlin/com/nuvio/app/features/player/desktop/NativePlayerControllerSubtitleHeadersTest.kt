package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.fetchSubtitleText
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * NUVIO-BUG-139: the stream's headers (a media server's token) are for the stream's own server.
 * mpv sends its http-header-fields with every request it makes, so a subtitle URL handed to mpv
 * would carry them to whatever host the subtitle addon named. The fake mpv below does what the
 * real one does with a URL: it fetches it with the stream's headers.
 */
class NativePlayerControllerSubtitleHeadersTest {
    private val servers = mutableListOf<HttpServer>()
    private val controllers = mutableListOf<NativePlayerController>()
    private val gates = mutableListOf<CountDownLatch>()
    private val folder = Files.createTempDirectory("nuvio-subtitles").toFile()

    @AfterTest
    fun stopServers() {
        gates.forEach(CountDownLatch::countDown)
        controllers.forEach { runCatching { it.dispose() } }
        servers.forEach { it.stop(0) }
        folder.deleteRecursively()
    }

    @Test
    fun addonSubtitleOnAnotherHostIsFetchedWithoutTheStreamHeaders() {
        val stream = FakeOrigin()
        val addon = FakeOrigin()
        val mpv = FakeMpv(STREAM_HEADERS)
        val controller = playingController(mpv, stream.url("/video.mkv"))

        controller.setSubtitleUri(addon.url("/sub.srt"))

        val (location, content) = mpv.awaitLoaded()
        assertEquals(SUBTITLE_TEXT, content)
        val request = addon.requests.single()
        assertNull(request["X-Plex-Token"], "the addon's host received the stream's token")
        assertNull(request["X-Session"], "the addon's host received the stream's headers")
        assertFalse(location.startsWith("http"), "mpv was handed the remote subtitle URL: $location")
        assertTrue(stream.requests.isEmpty())
    }

    @Test
    fun subtitleFromTheStreamsOwnOriginKeepsTheStreamHeaders() {
        val stream = FakeOrigin()
        val mpv = FakeMpv(STREAM_HEADERS)
        val controller = playingController(mpv, stream.url("/video.mkv"))

        controller.setSubtitleUri(stream.url("/sidecar.srt"))

        val (_, content) = mpv.awaitLoaded()
        assertEquals(SUBTITLE_TEXT, content)
        assertEquals("secret-token", stream.requests.single()["X-Plex-Token"])
    }

    @Test
    fun aRedirectFromTheStreamOriginToAnotherHostDropsTheStreamHeaders() {
        val addon = FakeOrigin()
        val stream = FakeOrigin(redirectTo = addon.url("/moved.srt"))
        val mpv = FakeMpv(STREAM_HEADERS)
        val controller = playingController(mpv, stream.url("/video.mkv"))

        controller.setSubtitleUri(stream.url("/redirect.srt"))

        assertEquals(SUBTITLE_TEXT, mpv.awaitLoaded().second)
        assertEquals("secret-token", stream.requests.single()["X-Plex-Token"])
        assertNull(addon.requests.single()["X-Plex-Token"], "the redirect target received the stream's token")
    }

    @Test
    fun anOversizedSubtitleIsNotLoadedAndLeavesNoFile() {
        val addon = FakeOrigin(body = ByteArray(4_096) { 'a'.code.toByte() })
        val mpv = FakeMpv(STREAM_HEADERS)
        val files = DesktopSubtitleFiles(directory = { folder }, maxBytes = 1_024)
        val controller = playingController(mpv, "https://media.example/video.mkv", files)
        val url = addon.url("/huge.srt")

        controller.setSubtitleUri(url)

        awaitCondition("the oversized download to end") { addon.requests.isNotEmpty() && files.downloadsRunning() == 0 }
        flushSwing()
        assertTrue(mpv.loaded.isEmpty(), "an oversized subtitle reached the player")
        assertTrue(folder.walk().none { it.isFile }, "the oversized download left a file")
    }

    @Test
    fun endingPlaybackDeletesTheDownloadedCopies() {
        val addon = FakeOrigin()
        val mpv = FakeMpv(STREAM_HEADERS)
        val controller = playingController(mpv, "https://media.example/video.mkv", DesktopSubtitleFiles(directory = { folder }))

        controller.setSubtitleUri(addon.url("/sub.srt"))
        val (location, _) = mpv.awaitLoaded()
        assertTrue(File(location).isFile)
        assertTrue(File(location).absolutePath.startsWith(folder.absolutePath))

        controller.dispose()

        assertFalse(File(location).exists(), "the subtitle copy outlived playback")
    }

    @Test
    fun aDownloadThatFinishesAfterANewerChoiceIsNotAdded() {
        val gate = CountDownLatch(1).also { gates += it }
        val addon = FakeOrigin(gate = gate)
        val mpv = FakeMpv(STREAM_HEADERS)
        val files = DesktopSubtitleFiles(directory = { folder })
        val controller = playingController(mpv, "https://media.example/video.mkv", files)
        val url = addon.url("/slow.srt")

        controller.setSubtitleUri(url)
        awaitCondition("the download to start") { addon.requests.isNotEmpty() }
        controller.clearExternalSubtitle()
        gate.countDown()
        awaitCondition("the download to finish") { files.readyPath(url) != null }
        // A later choice loads after the stale download's callback has had its turn on the EDT.
        val next = FakeOrigin()
        controller.setSubtitleUri(next.url("/next.srt"))
        mpv.awaitLoaded()
        flushSwing()

        assertEquals(listOf("next.srt"), mpv.loaded.map { File(it.first).name }, "a subtitle the user replaced was added after its download")
    }

    @Test
    fun autoSyncLinesFromAnotherHostAreFetchedWithoutTheStreamHeaders() = runBlocking<Unit> {
        val stream = FakeOrigin()
        val addon = FakeOrigin()

        val text = fetchSubtitleText(addon.url("/sub.srt"), stream.url("/video.mkv"), STREAM_HEADERS)

        assertEquals(SUBTITLE_TEXT, text)
        assertNull(addon.requests.single()["X-Plex-Token"], "the addon's host received the stream's token")
    }

    @Test
    fun autoSyncLinesFollowARedirectFromTheStreamOriginWithoutTheStreamHeaders() = runBlocking<Unit> {
        val addon = FakeOrigin()
        val stream = FakeOrigin(redirectTo = addon.url("/moved.srt"))

        val text = fetchSubtitleText(stream.url("/redirect.srt"), stream.url("/video.mkv"), STREAM_HEADERS)

        assertEquals(SUBTITLE_TEXT, text)
        assertEquals("secret-token", stream.requests.single()["X-Plex-Token"])
        assertNull(addon.requests.single()["X-Plex-Token"], "the redirect target received the stream's token")
    }

    private fun playingController(
        mpv: FakeMpv,
        streamUrl: String,
        files: DesktopSubtitleFiles = DesktopSubtitleFiles(directory = { folder }),
    ): NativePlayerController {
        val controller = NativePlayerController(
            host = NativePlayerHost(),
            nativeCreate = { _, _, _, _, _, _, _, _, _, _ -> error("native create must not run in this test") },
            nativeDispose = {},
            isHostDisplayable = { false },
            nativeAddSubtitle = mpv.add,
            nativeClearExternalSubtitles = {},
            subtitleFiles = files,
        )
        controllers += controller
        controller.attach(
            sourceUrl = streamUrl,
            sourceHeaders = STREAM_HEADERS,
            playWhenReady = true,
            initialPositionMs = 0L,
            decoderPriority = 1,
            nvidiaRtxSuperResolutionEnabled = false,
            onError = {},
        )
        controller.javaClass.getDeclaredField("handle").also { field ->
            field.isAccessible = true
            field.setLong(controller, 42L)
        }
        return controller
    }

    /** One local HTTP origin (its own port) that records the headers of each request. */
    private inner class FakeOrigin(
        private val body: ByteArray = SUBTITLE_TEXT.toByteArray(),
        private val redirectTo: String? = null,
        private val gate: CountDownLatch? = null,
    ) {
        val requests = CopyOnWriteArrayList<Map<String, String>>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = java.util.concurrent.Executors.newCachedThreadPool()
            createContext("/") { exchange ->
                requests += exchange.requestHeaders.entries.associate { (key, values) -> key to values.first() }
                    .let { headers -> CaseInsensitiveHeaders(headers) }
                gate?.await(10, TimeUnit.SECONDS)
                if (redirectTo != null) {
                    exchange.responseHeaders.add("Location", redirectTo)
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                    return@createContext
                }
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }.also { servers += it }

        fun url(path: String) = "http://127.0.0.1:${server.address.port}$path"
    }

    private class CaseInsensitiveHeaders(private val headers: Map<String, String>) : Map<String, String> by headers {
        override fun get(key: String): String? = headers.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
    }

    private class FakeMpv(private val streamHeaders: Map<String, String>) {
        val loaded = CopyOnWriteArrayList<Pair<String, String>>()
        val add: (Long, String) -> Unit = { _, location ->
            val content = if (location.startsWith("http://") || location.startsWith("https://")) {
                // mpv's http-header-fields option: the stream's headers go with every request.
                val connection = URI(location).toURL().openConnection() as HttpURLConnection
                streamHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                connection.inputStream.use { it.readBytes().decodeToString() }
            } else {
                File(location).readText()
            }
            loaded += location to content
        }

        fun awaitLoaded(): Pair<String, String> {
            val deadline = System.nanoTime() + 10_000_000_000L
            while (loaded.isEmpty()) {
                if (System.nanoTime() > deadline) fail("the subtitle never reached the player")
                Thread.sleep(10)
            }
            return loaded.single()
        }
    }

    private fun awaitCondition(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("timed out waiting for $what")
            Thread.sleep(10)
        }
    }

    /** Runs what the controller queued on the EDT (its add of a finished download). */
    private fun flushSwing() {
        repeat(2) { SwingUtilities.invokeAndWait {} }
    }

    private companion object {
        const val SUBTITLE_TEXT = "1\n00:00:01,000 --> 00:00:02,000\nHello\n"
        val STREAM_HEADERS = mapOf("X-Plex-Token" to "secret-token", "X-Session" to "session-1")
    }
}
