package com.nuvio.app.features.downloads

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.LocalAccountDataCleaner
import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-142: a download belongs to the profile it was started in. It keeps running while
 * another profile is active, its progress and completion land in its own profile's list, and
 * Resume never starts a second transfer of a file that is still being written. Sign-out stops
 * every download and leaves no downloads list behind for the next account.
 */
class DownloadsProfileLifetimeTest {
    private val repo = DownloadsRepository
    private val profileIndex = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex")
        .apply { isAccessible = true }
    private var originalProfile = 1
    private val directory: File = Files.createTempDirectory("nuvio-downloads-profiles").toFile()
    private var server: SlowServer? = null

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        originalProfile = profileIndex.getInt(ProfileRepository)
        repo.clearLocalState()
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        repo.clearLocalState()
        DownloadsStorage.savePayload(ProfileA, "")
        DownloadsStorage.savePayload(ProfileB, "")
        profileIndex.setInt(ProfileRepository, originalProfile)
        server?.stop()
        directory.deleteRecursively()
    }

    @Test
    fun a_download_completes_in_its_own_profile_while_another_profile_is_active() {
        val server = SlowServer(chunks = 40).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-a", server))
        repo.resumeDownload("lifetime-a")
        waitForItem("lifetime-a") { it.downloadedBytes > 0L }

        switchTo(ProfileB)
        assertNull(repo.uiState.value.items.firstOrNull { it.id == "lifetime-a" }, "another profile's download is listed")
        // Its completion is saved to profile A's own list while B is active.
        assertTrue(
            waitFor(30_000) { storedItem(ProfileA, "lifetime-a")?.status == DownloadStatus.Completed },
            "profile A's list never got the completion, last stored: ${storedItem(ProfileA, "lifetime-a")?.status}",
        )
        assertTrue(repo.uiState.value.items.none { it.id == "lifetime-a" }, "profile B shows profile A's download")
        assertNull(storedItem(ProfileB, "lifetime-a"), "profile A's download was saved into profile B's list")

        switchTo(ProfileA)
        val done = waitForItem("lifetime-a") { it.status == DownloadStatus.Completed }
        assertNotNull(done.localFileUri, "the completed download has no playable file")
        assertEquals(1, server.requests.get(), "the file was downloaded more than once")
    }

    @Test
    fun switching_back_during_a_download_shows_it_running_and_resume_starts_no_second_transfer() {
        val server = SlowServer(chunks = 60).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-b", server))
        repo.resumeDownload("lifetime-b")
        waitForItem("lifetime-b") { it.downloadedBytes > 0L }

        switchTo(ProfileB)
        switchTo(ProfileA)
        assertEquals(DownloadStatus.Downloading, repo.uiState.value.items.single { it.id == "lifetime-b" }.status)

        repo.resumeDownload("lifetime-b")
        val done = waitForItem("lifetime-b") { it.status == DownloadStatus.Completed }
        assertNotNull(done.localFileUri)
        assertEquals(1, server.requests.get(), "Resume started a second transfer of the same file")
        assertEquals(1, server.maxOpenTransfers.get(), "two transfers wrote the same file at once")
    }

    @Test
    fun sign_out_stops_running_downloads_and_the_next_account_gets_no_downloads_list() {
        // Only ever wipe the isolated test home.
        val homeRoot = System.getProperty("nuvio.test.homeRoot")
        assumeTrue(
            homeRoot != null &&
                DesktopStorage.rootDir.toAbsolutePath().startsWith(File(homeRoot).toPath().toAbsolutePath()),
        )
        // About 40 s at the server's pace: it ends early only when the download is stopped.
        val server = SlowServer(chunks = 1_000).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-c", server))
        repo.resumeDownload("lifetime-c")
        waitForItem("lifetime-c") { it.downloadedBytes > 0L }

        LocalAccountDataCleaner.wipe()

        assertTrue(waitFor(20_000) { server.openTransfers.get() == 0 }, "the download kept running after sign-out")
        assertFalse(DownloadsStorage.loadPayload(ProfileA).orEmpty().contains("lifetime-c"), "the signed-out account's list was saved again")
        // The next account selects its first profile.
        repo.onProfileChanged()
        assertTrue(repo.uiState.value.items.isEmpty(), "the next account sees the previous account's downloads")
    }

    /** NUVIO-BUG-184: a Details page can ask for a playable download while the account is being signed out. */
    @Test
    fun a_list_loaded_between_the_sign_out_clear_and_the_wipe_does_not_stay() {
        val server = SlowServer(chunks = 1).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-f", server))
        repo.clearLocalState()
        repo.ensureLoaded()
        assertEquals(listOf("lifetime-f"), repo.uiState.value.items.map { it.id }, "setup: the list was not loaded again")
        val asked = CountDownLatch(1)
        var reader: Thread? = null

        repo.runAccountStorageWipe {
            assertTrue(repo.uiState.value.items.isEmpty(), "the list loaded again is still shown during the wipe")
            reader = thread(name = "details-page") {
                asked.countDown()
                repo.findPlayableDownloadByVideoId("tt0142lifetime-f")
            }
            asked.await()
            assertTrue(waitFor(10_000) { reader?.state == Thread.State.BLOCKED || reader?.state == Thread.State.WAITING }, "a load did not wait for the wipe")
            DownloadsStorage.savePayload(ProfileA, "")
        }
        reader?.join()

        assertTrue(repo.uiState.value.items.isEmpty(), "the signed-out account's downloads are shown again")
    }

    /** NUVIO-BUG-155: deleting a profile stops its downloads and leaves no list for the next profile at its index. */
    @Test
    fun deleting_a_profile_stops_its_downloads_and_removes_its_list() {
        // About 40 s at the server's pace: it ends early only when the download is stopped.
        val server = SlowServer(chunks = 1_000).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-d", server))
        repo.resumeDownload("lifetime-d")
        waitForItem("lifetime-d") { it.downloadedBytes > 0L }
        switchTo(ProfileB)

        repo.removeProfile(ProfileA)

        assertTrue(waitFor(20_000) { server.openTransfers.get() == 0 }, "the deleted profile's download kept running")
        assertNull(DownloadsStorage.loadPayload(ProfileA), "the deleted profile's list was kept or saved again")
        switchTo(ProfileA)
        assertTrue(repo.uiState.value.items.isEmpty(), "a new profile at the deleted index sees its downloads")
    }

    @Test
    fun deleting_the_shown_profile_empties_the_shown_list() {
        val server = SlowServer(chunks = 1_000).also { server = it }
        switchTo(ProfileA)
        seed(item("lifetime-e", server))
        repo.resumeDownload("lifetime-e")
        waitForItem("lifetime-e") { it.downloadedBytes > 0L }

        repo.removeProfile(ProfileA)

        assertTrue(repo.uiState.value.items.isEmpty(), "the deleted profile's downloads are still shown")
        assertFalse(repo.hasUnseenCompleted.value)
        assertTrue(waitFor(20_000) { server.openTransfers.get() == 0 }, "the deleted profile's download kept running")
        assertNull(DownloadsStorage.loadPayload(ProfileA), "the deleted profile's list was kept or saved again")
    }

    private fun switchTo(profile: Int) {
        profileIndex.setInt(ProfileRepository, profile)
        repo.onProfileChanged()
    }

    private fun seed(vararg items: DownloadItem) {
        val payload = buildJsonObject {
            put("items", Json.encodeToJsonElement(ListSerializer(DownloadItem.serializer()), items.toList()))
        }
        DownloadsStorage.savePayload(ProfileRepository.activeProfileId, payload.toString())
        repo.onProfileChanged()
        assertEquals(items.map { it.id }, repo.uiState.value.items.map { it.id })
    }

    private fun storedItem(profile: Int, id: String): DownloadItem? =
        DownloadsStorage.loadPayload(profile)?.let { payload ->
            runCatching {
                storedJson.parseToJsonElement(payload).jsonObject["items"]
                    ?.let { storedJson.decodeFromJsonElement(ListSerializer(DownloadItem.serializer()), it) }
            }.getOrNull()
        }?.firstOrNull { it.id == id }

    private fun waitFor(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    private fun waitForItem(id: String, condition: (DownloadItem) -> Boolean): DownloadItem {
        var last: DownloadItem? = null
        waitFor(30_000) {
            last = repo.uiState.value.items.firstOrNull { it.id == id }
            last?.let(condition) == true
        }
        val item = assertNotNull(last, "download $id is not listed")
        assertTrue(condition(item), "download $id never reached the expected state, last seen: ${item.status} at ${item.downloadedBytes} bytes")
        return item
    }

    private fun item(id: String, server: SlowServer) = DownloadItem(
        id = id,
        contentType = "movie",
        parentMetaId = "tt0142$id",
        parentMetaType = "movie",
        videoId = "tt0142$id",
        title = "Profile lifetime test",
        streamTitle = "test",
        providerName = "test",
        sourceUrl = "http://127.0.0.1:${server.port}/file",
        fileName = "$id.bin",
        downloadDirectory = directory.absolutePath,
        status = DownloadStatus.Paused,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
    )

    /** Serves one file slowly, like a network, and counts transfers that are open at the same time. */
    private class SlowServer(private val chunks: Int) {
        private val chunkBytes = 128 * 1024
        val sizeBytes = chunkBytes.toLong() * chunks
        val requests = AtomicInteger()
        val openTransfers = AtomicInteger()
        val maxOpenTransfers = AtomicInteger()
        private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/file") { exchange ->
                requests.incrementAndGet()
                maxOpenTransfers.accumulateAndGet(openTransfers.incrementAndGet(), ::maxOf)
                try {
                    exchange.sendResponseHeaders(200, sizeBytes)
                    val body = ByteArray(chunkBytes)
                    exchange.responseBody.use { output ->
                        repeat(chunks) {
                            output.write(body)
                            output.flush()
                            // Paces the body like a network, so the download is still running when
                            // the test switches profile or signs out. This is the behaviour under test.
                            Thread.sleep(40)
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    openTransfers.decrementAndGet()
                    exchange.close()
                }
            }
            start()
        }
        val port: Int get() = http.address.port

        fun stop() = http.stop(0)
    }

    private companion object {
        const val ProfileA = 1
        const val ProfileB = 2
        val storedJson = Json { ignoreUnknownKeys = true }
    }
}
