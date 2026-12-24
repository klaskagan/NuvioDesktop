package com.nuvio.app.features.home.components

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * NUVIO-BUG-182: animated collection covers have their own loader outside Coil. It keeps the image
 * loader's limits: 32 MB per download and 40 MP per frame.
 */
class CollectionCoverLimitsTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    private val base = "http://127.0.0.1:${server.address.port}"

    @AfterTest
    fun tearDown() = server.stop(0)

    /** Two 2x2 frames on a canvas of the declared size: a few bytes that ask for a bitmap of width x height. */
    private fun gif(width: Int, height: Int): ByteArray = ByteArrayOutputStream().apply {
        fun short(value: Int) { write(value and 0xFF); write(value ushr 8) }
        write("GIF89a".encodeToByteArray())
        short(width)
        short(height)
        write(byteArrayOf(0x80.toByte(), 0, 0, 0xFF.toByte(), 0, 0, 0, 0xFF.toByte(), 0))
        repeat(2) {
            write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0, 20, 0, 0, 0))
            write(0x2C)
            short(0); short(0); short(2); short(2)
            write(byteArrayOf(0, 2, 3, 0x04, 0x00, 0x05, 0))
        }
        write(0x3B)
    }.toByteArray()

    private fun serve(path: String, body: ByteArray) {
        server.createContext(path) { ex ->
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
    }

    private fun load(path: String) = runBlocking { withTimeout(30_000) { loadDesktopGifCodec("$base$path") } }

    @Test
    fun coverAbovePixelBudgetIsNotAnimated() {
        serve("/huge.gif", gif(8_000, 6_000))
        assertNull(load("/huge.gif"), "a 48 MP cover would allocate 192 MB for each frame")
    }

    @Test
    fun ordinaryCoversStillAnimate() {
        serve("/cover.gif", gif(1_920, 1_080))
        val holder = assertNotNull(load("/cover.gif"))
        assertEquals(2, holder.frameDelaysMs.size)
        assertEquals(512, holder.targetWidth)
    }

    @Test
    fun coverCutOffDuringDownloadIsLoadedAgain() {
        val whole = gif(320, 180) + ByteArray(100_000)
        var requests = 0
        server.createContext("/cut.gif") { ex ->
            ex.sendResponseHeaders(200, whole.size.toLong())
            if (requests++ == 0) {
                ex.responseBody.write(whole, 0, 60_000)
                ex.responseBody.flush()
                ex.close()
            } else {
                ex.responseBody.use { it.write(whole) }
            }
        }
        assertNull(load("/cut.gif"))
        synchronized(gifCodecCache) { gifCodecCache.clear() }
        assertEquals(whole.size, assertNotNull(load("/cut.gif"), "the partial file was kept on disk").encodedBytes)
    }

    /** NUVIO-BUG-203: a server's error page was kept on disk as the cover, which then never moved again. */
    @Test
    fun coverThatFailedForAMomentIsLoadedAgain() {
        val cover = gif(320, 180)
        val busy = "Too many requests".encodeToByteArray()
        var requests = 0
        server.createContext("/busy.gif") { ex ->
            val (status, body) = if (requests++ == 0) 429 to busy else 200 to cover
            ex.sendResponseHeaders(status, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        assertNull(load("/busy.gif"))
        assertNotNull(load("/busy.gif"), "the error page was kept as the cover")
    }

    @Test
    fun coversKeptInMemoryStayWithinByteBudget() {
        // Bytes after the GIF's end marker are kept with the file but never decoded.
        val large = gif(320, 180) + ByteArray(20 * 1024 * 1024)
        for (index in 1..5) {
            serve("/large$index.gif", large)
            assertNotNull(load("/large$index.gif"))
        }
        val cached = synchronized(gifCodecCache) { gifCodecCache.filterKeys { it.startsWith(base) } }
        assertEquals(setOf("$base/large3.gif", "$base/large4.gif", "$base/large5.gif"), cached.keys)
    }

    @Test
    fun endlessCoverStopsAtByteBudget() {
        val sent = AtomicLong()
        server.createContext("/endless.gif") { ex ->
            ex.sendResponseHeaders(200, 0)
            val chunk = ByteArray(1 shl 20)
            runCatching {
                ex.responseBody.use { out ->
                    while (sent.get() < 256L * 1024 * 1024) {
                        out.write(chunk)
                        sent.addAndGet(chunk.size.toLong())
                    }
                }
            }
        }
        assertNull(load("/endless.gif"))
        // What the sockets and the HTTP client had in flight when the loader stopped at 32 MB comes on top.
        assertTrue(sent.get() <= 96L * 1024 * 1024, "the loader read ${sent.get()} bytes")
    }
}
