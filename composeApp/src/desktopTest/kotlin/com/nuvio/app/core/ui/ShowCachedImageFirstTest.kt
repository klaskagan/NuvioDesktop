package com.nuvio.app.core.ui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.Path.Companion.toOkioPath
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** A poster on disk is drawn without waiting for its server, and an expired one is checked afterwards. */
@OptIn(ExperimentalCoilApi::class)
class ShowCachedImageFirstTest {
    private val directory = Files.createTempDirectory("cached-image-first").toFile()
    private val requests = CopyOnWriteArrayList<NetworkRequest>()

    /** What the server answers: status, Cache-Control and the width of the image it sends. */
    private var status = 200
    private var cacheControl: String? = "max-age=0"
    private var width = 4
    /** When set, the server doesn't answer until it completes. */
    private var gate: CompletableDeferred<Unit>? = null

    private val client = object : NetworkClient {
        override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
            requests += request
            gate?.await()
            val headers = NetworkHeaders.Builder().set("Content-Type", "image/png").set("ETag", "\"$width\"")
            cacheControl?.let { headers["Cache-Control"] = it }
            val unchanged = status == 200 && request.headers["If-None-Match"] == "\"$width\""
            return block(
                NetworkResponse(
                    requestMillis = System.currentTimeMillis(),
                    responseMillis = System.currentTimeMillis(),
                    code = if (unchanged) 304 else status,
                    headers = headers.build(),
                    body = if (unchanged) null else NetworkResponseBody(Buffer().write(png(width))),
                ),
            )
        }
    }

    @AfterTest
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun anExpiredPosterIsShownWhileItsServerIsSilent() = runBlocking {
        withLoader { load() }
        gate = CompletableDeferred()
        withLoader {
            val shown = withTimeout(5_000) { load() }
            assertEquals(DataSource.DISK, shown.dataSource)
            awaitRequests(2)
            assertEquals("\"4\"", requests.last().headers["If-None-Match"], "the check should not download an unchanged poster")
        }
    }

    @Test
    fun aChangedPosterIsShownTheNextTime() = runBlocking {
        withLoader { load() }
        width = 8
        withLoader {
            assertEquals(4, load().image.width)
            awaitRequests(2)
            // Not polled with load(): the file can't be replaced while something reads it, and then the
            // check's result is dropped until the next run.
            delay(500)
            assertEquals(8, load().image.width)
            // Expired again at once (max-age=0), but checked only once in a run of the app.
            delay(200)
            assertEquals(2, requests.size)
        }
    }

    @Test
    fun aPosterItsServerForbidsStoringIsKeptToo() = runBlocking {
        cacheControl = "no-store"
        withLoader { load() }
        withLoader { assertEquals(DataSource.DISK, load().dataSource) }
    }

    @Test
    fun aFreshPosterIsNotChecked() = runBlocking {
        cacheControl = "max-age=86400"
        withLoader { load() }
        withLoader {
            assertEquals(DataSource.DISK, load().dataSource)
            delay(200)
        }
        assertEquals(1, requests.size)
    }

    @Test
    fun aFailedCheckKeepsThePoster() = runBlocking {
        withLoader { load() }
        status = 404
        withLoader {
            assertEquals(4, load().image.width)
            awaitRequests(2)
            delay(200)
            assertEquals(4, load().image.width)
        }
        withLoader { assertEquals(4, load().image.width) }
    }

    @Test
    fun aFailureIsNotKept() = runBlocking {
        status = 404
        withLoader { assertIs<ErrorResult>(execute()) }
        status = 200
        withLoader { assertEquals(DataSource.NETWORK, load().dataSource) }
    }

    private suspend fun ImageLoader.execute() =
        execute(ImageRequest.Builder(PlatformContext.INSTANCE).data("https://posters.example/a.png").build())

    private suspend fun ImageLoader.load(): SuccessResult = assertIs<SuccessResult>(execute())

    private suspend fun awaitRequests(count: Int) = withTimeout(5_000) { while (requests.size < count) delay(10) }

    /** Each call is a new run of the app: a new loader over the same cache folder. */
    private suspend fun withLoader(block: suspend ImageLoader.() -> Unit) {
        val cache = DiskCache.Builder().directory(directory.toOkioPath()).maxSizeBytes(1024 * 1024).build()
        lateinit var loader: ImageLoader
        loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .diskCache(cache)
            .memoryCache(null)
            .components {
                add(
                    NetworkFetcher.Factory(
                        networkClient = { client },
                        cacheStrategy = { ShowCachedImageFirstStrategy(refreshDelayMillis = 20) { loader } },
                    ),
                )
            }
            .build()
        try {
            loader.block()
        } finally {
            loader.shutdown()
            cache.shutdown()
        }
    }

    private fun png(width: Int): ByteArray = ByteArrayOutputStream().also {
        ImageIO.write(BufferedImage(width, 4, BufferedImage.TYPE_INT_RGB), "png", it)
    }.toByteArray()
}
