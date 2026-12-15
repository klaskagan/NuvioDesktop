package com.nuvio.app.features.downloads

import com.nuvio.app.features.downloads.DownloadProgressThrottle.Step
import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

/**
 * NUVIO-BUG-151: the desktop downloader reports progress after every buffer read. The repository
 * must not save the whole downloads list for each of those reports, and updates of two downloads
 * running at once must not overwrite each other.
 */
class DownloadsRepositoryProgressTest {
    private val repo = DownloadsRepository
    private var originalPayload: String? = null

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        originalPayload = DownloadsStorage.loadPayload(ProfileRepository.activeProfileId)
        repo.clearLocalState()
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        repo.payloadSaver = DownloadsStorage::savePayload
        repo.clearLocalState()
        DownloadsStorage.savePayload(ProfileRepository.activeProfileId, originalPayload.orEmpty())
    }

    @Test
    fun a_download_saves_the_downloads_file_a_few_times_and_still_shows_progress() {
        val sizeBytes = 16 * 1024 * 1024
        val chunkBytes = 64 * 1024
        val body = ByteArray(sizeBytes) { (it % 251).toByte() }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/video.mkv") { exchange ->
                exchange.sendResponseHeaders(200, sizeBytes.toLong())
                exchange.responseBody.use { output ->
                    var offset = 0
                    while (offset < sizeBytes) {
                        output.write(body, offset, chunkBytes)
                        output.flush()
                        offset += chunkBytes
                        // Paces the body like a network (about 1.3 s in all), so progress is reported
                        // over time and not in one burst. This is the timing behaviour under test.
                        Thread.sleep(5)
                    }
                }
            }
            start()
        }
        val directory = Files.createTempDirectory("nuvio-downloads-progress").toFile()
        val saves = AtomicInteger()
        val shownBytes = Collections.synchronizedSet(mutableSetOf<Long>())
        val collector = CoroutineScope(Dispatchers.Default)
        try {
            seed(
                item(
                    id = "progress-a",
                    sourceUrl = "http://127.0.0.1:${server.address.port}/video.mkv",
                    directory = directory,
                ),
            )
            repo.payloadSaver = { profileId, payload ->
                saves.incrementAndGet()
                DownloadsStorage.savePayload(profileId, payload)
            }
            collector.launch {
                repo.uiState.collect { state ->
                    state.items.firstOrNull { it.id == "progress-a" && it.status == DownloadStatus.Downloading }
                        ?.let { shownBytes += it.downloadedBytes }
                }
            }

            repo.resumeDownload("progress-a")
            val completed = waitForItem("progress-a") { it.status == DownloadStatus.Completed || it.status == DownloadStatus.Failed }

            val savesPerMb = saves.get() / (sizeBytes / (1024.0 * 1024.0))
            println("NUVIO-BUG-151: ${saves.get()} saves of the downloads file for 16 MB = $savesPerMb per MB")
            assertEquals(DownloadStatus.Completed, completed.status)
            assertEquals(sizeBytes.toLong(), completed.downloadedBytes)
            assertTrue(saves.get() <= 8, "expected a few saves of the downloads file, got ${saves.get()} ($savesPerMb per MB)")
            val intermediate = shownBytes.filter { it in 1 until sizeBytes }
            assertTrue(intermediate.size >= 2, "expected progress on screen during the download, saw $shownBytes")

            // The completed status is saved: a reload finds it.
            repo.onProfileChanged()
            assertEquals(DownloadStatus.Completed, repo.uiState.value.items.single { it.id == "progress-a" }.status)
        } finally {
            collector.cancel()
            server.stop(0)
            directory.deleteRecursively()
        }
    }

    @Test
    fun parallel_updates_of_two_downloads_keep_every_change() {
        seed(item(id = "parallel-a"), item(id = "parallel-b"))
        repo.payloadSaver = { _, _ -> }

        val perThread = 3_000
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        listOf("parallel-a", "parallel-b").forEach { id ->
            pool.execute {
                start.await()
                repeat(perThread) {
                    repo.mutateItem(id) { it.copy(downloadedBytes = it.downloadedBytes + 1) }
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(120, TimeUnit.SECONDS), "updates did not finish")

        val items = repo.uiState.value.items
        val a = items.single { it.id == "parallel-a" }.downloadedBytes
        val b = items.single { it.id == "parallel-b" }.downloadedBytes
        assertEquals(perThread.toLong() to perThread.toLong(), a to b, "updates were lost")
    }

    @Test
    fun progress_is_shown_at_most_every_250_ms_when_the_percentage_moves_and_saved_every_5_s() {
        val time = TestTimeSource()
        val throttle = DownloadProgressThrottle(time)
        val total = 1_000_000L

        // The first report and a new total size are shown and saved at once.
        assertEquals(Step.PublishAndSave, throttle.next(0L, total))
        // Within 250 ms nothing is shown, whatever moved.
        time += 100.milliseconds
        assertEquals(Step.Skip, throttle.next(500_000L, total))
        // After 250 ms a report is shown only when the whole percentage moved.
        time += 200.milliseconds
        assertEquals(Step.Skip, throttle.next(9_999L, total))
        assertEquals(Step.Publish, throttle.next(10_000L, total))
        time += 300.milliseconds
        assertEquals(Step.Skip, throttle.next(19_000L, total))
        // Saved again only once 5 s passed since the last save.
        time += 4_500.milliseconds
        assertEquals(Step.PublishAndSave, throttle.next(20_000L, total))
        time += 300.milliseconds
        assertEquals(Step.Publish, throttle.next(30_000L, total))
        // A changed total (a resumed request) is shown and saved at once.
        assertEquals(Step.PublishAndSave, throttle.next(30_000L, 2 * total))
        // With no known size, moved bytes count.
        time += 300.milliseconds
        assertEquals(Step.PublishAndSave, throttle.next(30_001L, null))
        time += 300.milliseconds
        assertEquals(Step.Publish, throttle.next(30_002L, null))
        time += 300.milliseconds
        assertEquals(Step.Skip, throttle.next(30_002L, null))
    }

    private fun seed(vararg items: DownloadItem) {
        val payload = buildJsonObject {
            put("items", Json.encodeToJsonElement(ListSerializer(DownloadItem.serializer()), items.toList()))
        }
        DownloadsStorage.savePayload(ProfileRepository.activeProfileId, payload.toString())
        repo.onProfileChanged()
        assertEquals(items.map { it.id }, repo.uiState.value.items.map { it.id })
    }

    private fun waitForItem(id: String, condition: (DownloadItem) -> Boolean): DownloadItem = runBlocking {
        withTimeout(60_000) {
            repo.uiState.first { state -> state.items.any { it.id == id && condition(it) } }
                .items.single { it.id == id }
        }
    }

    private fun item(
        id: String,
        sourceUrl: String = "http://127.0.0.1:9/unused",
        directory: File? = null,
    ) = DownloadItem(
        id = id,
        contentType = "movie",
        parentMetaId = "tt015115${id.length}",
        parentMetaType = "movie",
        videoId = "tt015115${id.length}",
        title = "Progress test",
        streamTitle = "Progress test",
        providerName = "test",
        sourceUrl = sourceUrl,
        fileName = "$id.mkv",
        downloadDirectory = directory?.absolutePath,
        status = DownloadStatus.Paused,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
    )
}
