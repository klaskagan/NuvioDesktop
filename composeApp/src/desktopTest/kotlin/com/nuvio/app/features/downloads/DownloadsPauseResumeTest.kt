package com.nuvio.app.features.downloads

import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-178: a paused or cancelled transfer stops only some time later. Its late callbacks must
 * not change the transfer that Resume started since, and it must not write the partial file beside
 * it or bring it back after a cancel. The server holds the first answer at a known point, so the
 * old transfer is still busy when the test resumes or cancels.
 */
class DownloadsPauseResumeTest {
    private val repo = DownloadsRepository
    private val directory: File = Files.createTempDirectory("nuvio-downloads-pause").toFile()
    private val payload = Random(178).nextBytes(2 * 1024 * 1024)
    private var server: HeldServer? = null

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        repo.clearLocalState()
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        server?.stop()
        repo.clearLocalState()
        DownloadsStorage.savePayload(ProfileRepository.activeProfileId, "")
        directory.deleteRecursively()
    }

    @Test
    fun a_download_resumed_right_after_pause_completes_although_the_old_transfer_stops_late() {
        val server = HeldServer(payload, heldAfterBytes = HeldBytes).also { server = it }
        seed(item("pause-resume", server))
        repo.resumeDownload("pause-resume")
        waitFor("the first transfer never wrote its first bytes") { partialFile("pause-resume").length() == HeldBytes.toLong() }

        repo.pauseDownload("pause-resume")
        assertEquals(DownloadStatus.Paused, status("pause-resume"))
        repo.resumeDownload("pause-resume")
        assertTrue(server.secondRequest.await(30, TimeUnit.SECONDS), "the resumed transfer never started")

        // The old transfer gets data again and notices that it was cancelled, while the new one runs.
        server.releaseFirst.countDown()
        assertTrue(server.firstEnded.await(30, TimeUnit.SECONDS), "the old transfer never ended")

        waitFor("the download did not complete, last status ${status("pause-resume")}") {
            status("pause-resume") == DownloadStatus.Completed
        }
        assertContentEquals(payload, File(directory, "pause-resume.bin").readBytes(), "the two transfers mixed up the file")
    }

    @Test
    fun a_download_cancelled_before_the_server_answers_leaves_no_partial_file() {
        val server = HeldServer(payload, heldAfterBytes = null).also { server = it }
        seed(item("cancel-early", server))
        repo.resumeDownload("cancel-early")
        assertTrue(server.firstRequest.await(30, TimeUnit.SECONDS), "the transfer never started")

        repo.cancelDownload("cancel-early")
        server.releaseFirst.countDown()
        assertTrue(server.firstEnded.await(30, TimeUnit.SECONDS), "the cancelled transfer never ended")

        // A real timing behaviour: gives the cancelled transfer time to wrongly write its file.
        Thread.sleep(500)
        assertEquals(emptyList(), directory.list().orEmpty().toList(), "the cancelled download left a file behind")
    }

    private fun partialFile(id: String) = File(directory, "$id.bin.part")

    private fun status(id: String): DownloadStatus? = repo.uiState.value.items.firstOrNull { it.id == id }?.status

    private fun waitFor(message: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue(condition(), message)
    }

    private fun seed(item: DownloadItem) {
        val stored = buildJsonObject {
            put("items", Json.encodeToJsonElement(ListSerializer(DownloadItem.serializer()), listOf(item)))
        }
        DownloadsStorage.savePayload(ProfileRepository.activeProfileId, stored.toString())
        repo.onProfileChanged()
        assertEquals(DownloadStatus.Paused, status(item.id))
    }

    private fun item(id: String, server: HeldServer) = DownloadItem(
        id = id,
        contentType = "movie",
        parentMetaId = "tt0178$id",
        parentMetaType = "movie",
        videoId = "tt0178$id",
        title = "Pause and resume test",
        streamTitle = "test",
        providerName = "test",
        sourceUrl = "http://127.0.0.1:${server.port}/file",
        fileName = "$id.bin",
        downloadDirectory = directory.absolutePath,
        status = DownloadStatus.Paused,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
    )

    /**
     * Serves [payload] with range support. The first answer stops after [heldAfterBytes] bytes, or
     * before its headers when that is null, until [releaseFirst]. Later answers send their last part
     * only once the first one has ended, so the old transfer always stops while the new one runs.
     */
    private class HeldServer(private val payload: ByteArray, private val heldAfterBytes: Int?) {
        val firstRequest = CountDownLatch(1)
        val secondRequest = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val firstEnded = CountDownLatch(1)
        private val requests = AtomicInteger()
        private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/file") { exchange ->
                val first = requests.incrementAndGet() == 1
                try {
                    if (first) answerFirst(exchange) else answerLater(exchange)
                } catch (_: Exception) {
                    // The client went away.
                } finally {
                    if (first) firstEnded.countDown()
                    exchange.close()
                }
            }
            start()
        }
        val port: Int get() = http.address.port

        private fun answerFirst(exchange: HttpExchange) {
            firstRequest.countDown()
            if (heldAfterBytes == null) releaseFirst.await()
            exchange.sendResponseHeaders(200, payload.size.toLong())
            val held = heldAfterBytes ?: 0
            exchange.responseBody.write(payload, 0, held)
            exchange.responseBody.flush()
            releaseFirst.await()
            exchange.responseBody.write(payload, held, payload.size - held)
            exchange.responseBody.flush()
        }

        private fun answerLater(exchange: HttpExchange) {
            val start = exchange.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.substringBefore('-')?.toInt() ?: 0
            exchange.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
            exchange.sendResponseHeaders(206, (payload.size - start).toLong())
            val half = (payload.size - start) / 2
            exchange.responseBody.write(payload, start, half)
            exchange.responseBody.flush()
            secondRequest.countDown()
            firstEnded.await()
            // A real timing behaviour: the old transfer reads its last bytes and stops in this time.
            Thread.sleep(300)
            exchange.responseBody.write(payload, start + half, payload.size - start - half)
            exchange.responseBody.flush()
        }

        fun stop() {
            releaseFirst.countDown()
            http.stop(0)
        }
    }

    private companion object {
        const val HeldBytes = 256 * 1024
    }
}
