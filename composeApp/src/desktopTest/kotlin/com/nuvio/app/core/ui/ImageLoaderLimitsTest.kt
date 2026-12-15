package com.nuvio.app.core.ui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.svg.SvgDecoder
import coil3.toBitmap
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.junit.Assume.assumeTrue

private const val GREEN = 0xFF00FF00.toInt()
private const val RED = 0xFFFF0000.toInt()

/**
 * NUVIO-BUG-141: an image string from an addon or an image host goes through the app's image
 * loader. It may only reach the network, inline data or the app's own folders, an SVG may not
 * reference itself or fan out without end, and no image may make the loader allocate or download
 * without a budget.
 */
class ImageLoaderLimitsTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val tempDir: File = Files.createTempDirectory("image-limits").toFile()

    @AfterTest
    fun tearDown() {
        server.stop(0)
        tempDir.deleteRecursively()
    }

    /** The components the app's image loader registers on desktop (App.kt), without caches. */
    private fun appLoader(diskCacheDir: File? = null): ImageLoader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components {
            addPlatformDecoders()
            add(SvgDecoder.Factory())
            add(imageNetworkFetcherFactory())
        }
        .memoryCache(null)
        .diskCache(
            diskCacheDir?.let {
                DiskCache.Builder().directory(it.toOkioPath()).maxSizeBytes(512L * 1024 * 1024).build()
            },
        )
        .build()

    /**
     * Runs [block] with the roots of a real app run, without the folders isolated test runs add.
     * Clearing the flag makes the app's folders the real ones, so this runs only inside the isolated
     * test home (scripts/desktop-ui-tests.init.gradle) and is skipped elsewhere (an IDE run).
     */
    private fun <T> withAppRootsOnly(block: () -> T): T {
        assumeTrue(
            "Uses the app's cache folder: use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true",
        )
        val flag = System.getProperty("nuvio.test.isolatedHome")
        System.clearProperty("nuvio.test.isolatedHome")
        try {
            return block()
        } finally {
            if (flag != null) System.setProperty("nuvio.test.isolatedHome", flag)
        }
    }

    private suspend fun ImageLoader.load(data: Any, size: Size = Size.ORIGINAL): ImageResult = withTimeout(60_000) {
        execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(data).size(size).build())
    }

    private fun serve(path: String, contentType: String, hits: AtomicInteger? = null, body: () -> ByteArray) {
        server.createContext(path) { ex ->
            hits?.incrementAndGet()
            respond(ex, contentType, body())
        }
    }

    private fun respond(ex: HttpExchange, contentType: String, body: ByteArray) {
        ex.responseHeaders.add("Content-Type", contentType)
        ex.sendResponseHeaders(200, body.size.toLong())
        ex.responseBody.use { it.write(body) }
    }

    private fun solidPng(color: Int, w: Int = 20, h: Int = 20): ByteArray {
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(w, h)) }
        Canvas(bitmap).use { it.clear(color) }
        return Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    /** A small PNG whose header declares width x height (black rows, deflated). */
    private fun largeDeclaredPng(width: Int, height: Int): ByteArray {
        fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
            val len = data.size
            out.write(byteArrayOf((len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte()))
            val td = type.encodeToByteArray() + data
            out.write(td)
            val crc = CRC32().apply { update(td) }.value
            out.write(byteArrayOf((crc ushr 24).toByte(), (crc ushr 16).toByte(), (crc ushr 8).toByte(), crc.toByte()))
        }
        val ihdr = ByteArrayOutputStream().apply {
            for (v in listOf(width, height)) {
                write(byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()))
            }
            write(byteArrayOf(8, 2, 0, 0, 0))
        }.toByteArray()
        val idat = ByteArrayOutputStream()
        DeflaterOutputStream(idat).use { z -> val row = ByteArray(1 + width * 3); repeat(height) { z.write(row) } }
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        chunk(out, "IHDR", ihdr)
        chunk(out, "IDAT", idat.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    @Test
    fun localPathsFromImageStringsAreNotRead() = withAppRootsOnly { runBlocking {
        val png = File(tempDir, "local.png")
        ImageIO.write(BufferedImage(7, 5, BufferedImage.TYPE_INT_RGB), "png", png)
        val loader = appLoader()
        val candidates = listOf(
            "file://${png.absolutePath}",
            "file://203.0.113.7${png.absolutePath}",
            png.toURI().toString(),
            png.absolutePath,
            "/" + png.absolutePath,
            "\\\\203.0.113.7\\share\\p.png",
        )
        for (data in candidates) {
            val result = loader.load(data)
            assertTrue(result is ErrorResult, "$data was read: $result")
        }
        assertTrue(loader.load(png) is ErrorResult, "a File outside the app's folders was read")
    } }

    @Test
    fun onlyNetworkInlineAndAppFoldersAreAllowed() {
        val root = File(tempDir, "App Data").apply { mkdirs() }
        val roots = listOf(root.toPath().toAbsolutePath().normalize())
        val avatar = File(root, "member_profile_avatars/abc").apply { parentFile.mkdirs(); writeBytes(solidPng(RED)) }
        assertTrue(isAllowedImageLocation(avatar.toURI().toString(), roots), avatar.toURI().toString())
        assertTrue(isAllowedImageLocation(avatar.absolutePath, roots))
        assertTrue(isAllowedImageLocation("https://image.tmdb.org/t/p/original/a.jpg", roots))
        assertTrue(isAllowedImageLocation("HTTP://127.0.0.1:8080/a.png", roots))
        assertTrue(isAllowedImageLocation("data:image/png;base64,AA==", roots))
        val refused = listOf(
            "/dev/zero",
            "file:///dev/zero",
            "${root.absolutePath}/../outside.png",
            "file://203.0.113.7${avatar.absolutePath}",
            "//203.0.113.7/share/p.png",
            "\\\\203.0.113.7\\share\\p.png",
            "file:////203.0.113.7/share/p.png",
            "relative/poster.png",
            "ftp://203.0.113.7/p.png",
            "jar:file:/tmp/other.jar!/p.png",
            "http:/no-host.png",
        )
        for (location in refused) assertFalse(isAllowedImageLocation(location, roots), location)
    }

    @Test
    fun guardLetsTheAppsOwnFilesThrough() = runBlocking {
        val root = File(tempDir, "cache").apply { mkdirs() }
        val avatar = File(root, "avatar.png").apply { writeBytes(solidPng(RED)) }
        val outside = File(tempDir, "outside.png").apply { writeBytes(solidPng(RED)) }
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .components { add(ImageSourceGuardInterceptor { listOf(root.toPath().toAbsolutePath().normalize()) }) }
            .memoryCache(null)
            .diskCache(null)
            .build()
        val own = loader.load(avatar.toURI().toString())
        assertTrue(own is SuccessResult, own.toString())
        assertTrue(loader.load(outside.toURI().toString()) is ErrorResult)
    }

    @Test
    fun imagesAboveBudgetAreReducedWhenTheFormatAllowsIt() = runBlocking {
        fun encoded(format: EncodedImageFormat): ByteArray {
            val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(200, 150)) }
            Canvas(bitmap).use { it.clear(RED) }
            return Image.makeFromBitmap(bitmap).encodeToData(format, 90)!!.bytes
        }
        serve("/a.jpg", "image/jpeg") { encoded(EncodedImageFormat.JPEG) }
        serve("/a.webp", "image/webp") { encoded(EncodedImageFormat.WEBP) }
        serve("/a.png", "image/png") { encoded(EncodedImageFormat.PNG) }
        serve("/small.png", "image/png") { solidPng(RED, 50, 50) }
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .components {
                add(ImageSizeBudgetDecoder.Factory(maxPixels = 10_000))
                add(imageNetworkFetcherFactory())
            }
            .memoryCache(null)
            .diskCache(null)
            .build()
        for (path in listOf("/a.jpg", "/a.webp")) {
            val result = loader.load("$base$path")
            assertTrue(result is SuccessResult, "$path: $result")
            val pixels = result.image.width * result.image.height
            assertTrue(pixels in 1..10_000, "$path decoded ${result.image.width}x${result.image.height}")
            val out = result.image.toBitmap()
            val center = out.getColor(out.width / 2, out.height / 2)
            assertTrue((center shr 16 and 0xFF) > 200 && (center and 0xFF) < 60, "$path colour ${center.toUInt().toString(16)}")
        }
        assertTrue(loader.load("$base/a.png") is ErrorResult, "a PNG above budget was decoded")
        val small = loader.load("$base/small.png")
        assertTrue(small is SuccessResult, small.toString())
        assertEquals(50, small.image.width)
    }

    @Test
    fun networkAndInlineImagesStillLoad() = runBlocking {
        val png = solidPng(RED)
        serve("/poster.png", "image/png") { png }
        val loader = appLoader()
        val remote = loader.load("$base/poster.png")
        assertTrue(remote is SuccessResult, remote.toString())
        assertEquals(20, remote.image.width)
        val inline = loader.load("data:image/png;base64," + Base64.getEncoder().encodeToString(png))
        assertTrue(inline is SuccessResult, inline.toString())
    }

    @Test
    fun pngAbovePixelBudgetIsNotDecoded() = runBlocking {
        val png = largeDeclaredPng(12_000, 12_000)
        serve("/large.png", "image/png") { png }
        val result = appLoader().load("$base/large.png", Size(300, 450))
        assertTrue(result is ErrorResult, "a 144 MP PNG was decoded: $result")
    }

    @Test
    fun pngLabelledAsSvgIsStillChecked() = runBlocking {
        val png = largeDeclaredPng(12_000, 12_000)
        serve("/label.svg", "image/svg") { png }
        val result = appLoader().load("$base/label.svg", Size(300, 450))
        assertTrue(result is ErrorResult, "a 144 MP PNG labelled as SVG was decoded: $result")
    }

    @Test
    fun imagesTheAppShowsTodayStillLoad() = runBlocking {
        val random = java.util.Random(141)
        fun noise(w: Int, h: Int): BufferedImage =
            BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply { for (y in 0 until h) for (x in 0 until w) setRGB(x, y, random.nextInt()) }
        val poster = ByteArrayOutputStream().also { ImageIO.write(noise(2000, 3000), "jpg", it) }.toByteArray()
        val webp = Bitmap().let { bitmap ->
            bitmap.allocPixels(ImageInfo.makeN32Premul(1280, 720))
            val pixels = ByteArray(1280 * 720 * 4).also(random::nextBytes)
            for (i in 3 until pixels.size step 4) pixels[i] = -1
            bitmap.installPixels(pixels)
            Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.WEBP, 95)!!.bytes
        }
        val gif = ByteArrayOutputStream().also { ImageIO.write(noise(64, 64), "gif", it) }.toByteArray()
        val logo = """<svg xmlns="http://www.w3.org/2000/svg" width="400" height="100"><rect width="400" height="100" fill="#FF0000"/></svg>""".encodeToByteArray()
        assertTrue(poster.size > 256 * 1024 && webp.size > 256 * 1024, "fixtures too small: ${poster.size} ${webp.size}")
        serve("/poster.jpg", "image/jpeg") { poster }
        serve("/backdrop.webp", "image/webp") { webp }
        serve("/cover.gif", "image/gif") { gif }
        serve("/logo.svg", "image/svg+xml") { logo }
        val loader = appLoader()
        for ((path, width) in listOf("/poster.jpg" to 2000, "/backdrop.webp" to 1280, "/cover.gif" to 64, "/logo.svg" to 400)) {
            val result = loader.load("$base$path")
            assertTrue(result is SuccessResult, "$path: $result")
            assertEquals(width, result.image.width, path)
        }
        withAppRootsOnly {
            val cacheDir = com.nuvio.app.core.storage.DesktopStorage.cacheDir.toFile()
            // Only inside the test's isolated home, never a real cache folder.
            check(cacheDir.toPath().startsWith(File(System.getProperty("user.home")).toPath())) { "cache folder is not isolated" }
            val avatar = File(cacheDir, "member_profile_avatars/image-limits-test").apply { parentFile.mkdirs(); writeBytes(solidPng(RED)) }
            try {
                val result = runBlocking { loader.load(avatar.toURI().toString()) }
                assertTrue(result is SuccessResult, "avatar: $result")
            } finally {
                avatar.delete()
            }
        }
    }

    @Test
    fun jpegAbovePixelBudgetIsDownsampled() = runBlocking {
        val image = BufferedImage(8_000, 6_000, BufferedImage.TYPE_BYTE_GRAY)
        val jpeg = ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
        serve("/wide.jpg", "image/jpeg") { jpeg }
        val result = appLoader().load("$base/wide.jpg")
        assertTrue(result is SuccessResult, result.toString())
        val pixels = result.image.width.toLong() * result.image.height
        assertTrue(pixels <= 40_000_000L, "decoded ${result.image.width}x${result.image.height}")
        assertEquals(8_000 * result.image.height, 6_000 * result.image.width, "aspect ratio changed")
    }

    @Test
    fun selfReferencingSvgIsNotFetchedAgain() = runBlocking {
        val hits = AtomicInteger()
        server.createContext("/self.svg") { ex ->
            // Stops after 20 rounds so the unfixed loader ends instead of exhausting the test JVM.
            if (hits.incrementAndGet() > 20) {
                ex.sendResponseHeaders(404, -1)
                ex.close()
                return@createContext
            }
            val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><rect width="10" height="10" fill="#00FF00"/><image href="$base/self.svg" width="10" height="10"/></svg>"""
            respond(ex, "image/svg+xml", svg.encodeToByteArray())
        }
        val result = appLoader().load("$base/self.svg")
        assertTrue(result is SuccessResult, result.toString())
        assertEquals(1, hits.get(), "the SVG was fetched ${hits.get()} times")
    }

    @Test
    fun nestedSvgImagesStopAfterOneLevel() = runBlocking {
        val deepHits = AtomicInteger()
        serve("/outer.svg", "image/svg+xml") {
            """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><image href="$base/inner.svg" width="10" height="10"/></svg>""".encodeToByteArray()
        }
        serve("/inner.svg", "image/svg+xml") {
            """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><image href="$base/deep.png" width="10" height="10"/></svg>""".encodeToByteArray()
        }
        serve("/deep.png", "image/png", deepHits) { solidPng(RED) }
        val result = appLoader().load("$base/outer.svg")
        assertTrue(result is SuccessResult, result.toString())
        assertEquals(0, deepHits.get(), "an image two levels deep was fetched")
    }

    @Test
    fun svgEmbeddedImageCountIsCapped() = runBlocking {
        val images = (1..40).joinToString("") { """<image href="https://example.test/$it.png" width="1" height="1"/>""" }
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100">$images</svg>"""
        val calls = AtomicInteger()
        renderSvgWithImages(svg) { calls.incrementAndGet(); null }?.close()
        assertTrue(calls.get() <= 16, "${calls.get()} embedded images were fetched")
    }

    @Test
    fun svgBitmapStaysWithinPixelBudget() = runBlocking {
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="12000" height="12000"><image href="data:image/png;base64,AA==" width="1" height="1"/></svg>"""
        val bitmap = assertNotNull(renderSvgWithImages(svg) { null })
        val size = "${bitmap.width}x${bitmap.height}"
        val pixels = bitmap.width.toLong() * bitmap.height
        bitmap.close()
        assertTrue(pixels <= 4096L * 4096, "allocated $size")
        // A side that rounds up to one pixel must not let the other side through.
        val thin = """<svg xmlns="http://www.w3.org/2000/svg" width="0.01" height="75000000"><image href="data:image/png;base64,AA==" width="1" height="1"/></svg>"""
        val narrow = renderSvgWithImages(thin) { null }
        if (narrow != null) {
            val narrowPixels = narrow.width.toLong() * narrow.height
            narrow.close()
            assertTrue(narrowPixels <= 4096L * 4096, "allocated $narrowPixels pixels for a thin SVG")
        }
    }

    @Test
    fun svgDoesNotDrawLocalFiles() = withAppRootsOnly { runBlocking {
        val red = File(tempDir, "red.png").apply { writeBytes(solidPng(RED)) }
        serve("/local-ref.svg", "image/svg+xml") {
            """<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"><rect width="100" height="100" fill="#00FF00"/><image href="${red.toURI()}" x="0" y="0" width="100" height="100"/></svg>""".encodeToByteArray()
        }
        val result = appLoader().load("$base/local-ref.svg")
        assertTrue(result is SuccessResult, result.toString())
        val out = result.image.toBitmap()
        assertEquals(GREEN, out.getColor(out.width / 2, out.height / 2), "the local file was drawn")
    } }

    @Test
    fun svgDoesNotDecodeInlineImageAbovePixelBudget() = runBlocking {
        val inline = Base64.getEncoder().encodeToString(largeDeclaredPng(7_000, 7_000))
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"><rect width="100" height="100" fill="#00FF00"/><image href="data:image/png;base64,$inline" x="0" y="0" width="100" height="100"/></svg>"""
        val bitmap = assertNotNull(renderSvgWithImages(svg) { null })
        assertEquals(GREEN, bitmap.getColor(bitmap.width / 2, bitmap.height / 2), "the 49 MP inline image was decoded")
        bitmap.close()
    }

    @Test
    fun endlessImageBodyStopsAtByteBudget() = runBlocking {
        val sent = AtomicLong()
        server.createContext("/endless.png") { ex ->
            ex.responseHeaders.add("Content-Type", "image/png")
            ex.sendResponseHeaders(200, 0)
            val chunk = ByteArray(1 shl 20)
            runCatching {
                ex.responseBody.use { out ->
                    while (sent.get() < 96L * 1024 * 1024) {
                        out.write(chunk)
                        sent.addAndGet(chunk.size.toLong())
                    }
                }
            }
        }
        for (cacheDir in listOf(File(tempDir, "cache"), null)) {
            sent.set(0)
            val result = appLoader(cacheDir).load("$base/endless.png", Size(300, 450))
            assertTrue(result is ErrorResult, result.toString())
            assertTrue(sent.get() <= 48L * 1024 * 1024, "the loader read ${sent.get()} bytes (disk cache: ${cacheDir != null})")
            cacheDir?.walkTopDown()?.filter { it.isFile }?.forEach {
                assertTrue(it.length() <= 32L * 1024 * 1024, "cache file ${it.name} is ${it.length()} bytes")
            }
        }
    }
}
