package com.nuvio.app.features.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.ui.MaxDecodedImagePixels
import com.nuvio.app.core.ui.MaxImageResponseBytes
import com.nuvio.app.core.ui.NuvioAsyncImage as AsyncImage
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.io.readByteArray
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

private const val MAX_FRAME_DIMENSION = 512

// How many decoded gif bytes we're willing to keep on disk between app runs.
private const val MAX_DISK_CACHE_FILES = 200

// How many covers, and how many bytes of their encoded files, stay ready in memory.
private const val MAX_CACHED_CODECS = 15
private const val MAX_CACHED_CODEC_BYTES = 64L * 1024 * 1024

private val desktopGifHttpClient by lazy {
    HttpClient(CIO) {
        followRedirects = true
        engine {
            requestTimeout = 15_000
        }
    }
}

private val downloadSemaphore = Semaphore(4)

// Disk-persisted cache of raw gif bytes, so a gif that was ever hovered doesn't need to hit
// the network again on the next app launch - only the very first hover ever pays network cost.
private val gifDiskCacheDir: Path by lazy {
    DesktopStorage.cacheDir.resolve("gif-cache").also {
        runCatching { Files.createDirectories(it) }
    }
}

private fun gifDiskCacheFile(url: String): Path {
    val hash = MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return gifDiskCacheDir.resolve("$hash.gif")
}

private fun readGifDiskCache(url: String): ByteArray? {
    val file = gifDiskCacheFile(url)
    return runCatching {
        if (Files.exists(file) && Files.size(file) <= MaxImageResponseBytes) Files.readAllBytes(file) else null
    }.getOrNull()
}

private fun writeGifDiskCache(url: String, bytes: ByteArray) {
    runCatching {
        val target = gifDiskCacheFile(url)
        Files.createDirectories(target.parent)
        val pending = Files.createTempFile(target.parent, target.fileName.toString(), ".part")
        try {
            Files.write(pending, bytes)
            runCatching {
                Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }.getOrElse {
                Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(pending)
        }
        trimGifDiskCache()
    }
}

// Best-effort LRU trim so the cache folder doesn't grow unbounded over many app sessions.
private fun trimGifDiskCache() {
    runCatching {
        val files = Files.list(gifDiskCacheDir).use { it.toList() }
        if (files.size <= MAX_DISK_CACHE_FILES) return
        files
            .sortedBy { runCatching { Files.getLastModifiedTime(it) }.getOrNull() }
            .take(files.size - MAX_DISK_CACHE_FILES)
            .forEach { runCatching { Files.deleteIfExists(it) } }
    }
}

internal class GifCodecHolder(
    val codec: Codec,
    val frameDelaysMs: List<Long>,
    val width: Int,
    val height: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val needsScale: Boolean,
    val encodedBytes: Int,
)

// LRU cache of raw GIF codecs, limited by count and by encoded bytes (trimGifCodecCache).
internal val gifCodecCache = object : LinkedHashMap<String, GifCodecHolder?>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GifCodecHolder?>?): Boolean {
        // A visible/hovered card can retain this holder after cache eviction.
        // Codec is a Skia Managed object: let its cleaner release native memory
        // after the last user drops it. Explicit close here invalidates a live
        // card's codec and makes its next readPixels call crash in native code.
        return size > MAX_CACHED_CODECS
    }
}

/** Drops the least recently used covers while the rest exceed the byte budget. Called with the cache locked. */
private fun trimGifCodecCache() {
    var bytes = gifCodecCache.values.sumOf { it?.encodedBytes?.toLong() ?: 0L }
    val eldest = gifCodecCache.entries.iterator()
    while (bytes > MAX_CACHED_CODEC_BYTES && gifCodecCache.size > 1 && eldest.hasNext()) {
        bytes -= eldest.next().value?.encodedBytes?.toLong() ?: continue
        eldest.remove()
    }
}

// Long-lived scope for background prefetch/decode work that should survive a single card's
// composition (e.g. the card scrolls off-screen right after a prefetch was kicked off).
private val gifLoaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// Tracks in-flight loads so two composables hovering/prefetching the same url concurrently
// share one download+decode instead of racing two network requests.
private val inFlightGifLoads = mutableMapOf<String, Deferred<Result<GifCodecHolder?>>>()

internal suspend fun loadDesktopGifCodec(url: String): GifCodecHolder? {
    synchronized(gifCodecCache) {
        if (gifCodecCache.containsKey(url)) {
            return gifCodecCache[url]
        }
    }

    val deferred = synchronized(inFlightGifLoads) {
        inFlightGifLoads.getOrPut(url) {
            gifLoaderScope.async { downloadSemaphore.withPermit { decodeGifCodec(url) } }
        }
    }

    val load = try {
        deferred.await()
    } finally {
        synchronized(inFlightGifLoads) {
            if (inFlightGifLoads[url] === deferred) inFlightGifLoads.remove(url)
        }
    }

    // A cover that doesn't animate is remembered. One that couldn't be loaded is asked for again.
    return load.onSuccess { holder ->
        synchronized(gifCodecCache) {
            gifCodecCache[url] = holder
            trimGifCodecCache()
        }
    }.getOrNull()
}

/** Downloads a cover, or fails once the body goes past the image loader's limit ([MaxImageResponseBytes]). */
private suspend fun downloadGif(url: String): ByteArray =
    // prepareGet streams the body; a plain get would hold all of it in memory first.
    desktopGifHttpClient.prepareGet(url) {
        header(
            "User-Agent",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
        )
    }.execute { response ->
        // An error page would be kept on disk as this cover for good (NUVIO-BUG-203).
        if (!response.status.isSuccess()) throw IOException("Cover download answered ${response.status.value}")
        val bytes = response.bodyAsChannel().readRemaining(MaxImageResponseBytes + 1).readByteArray()
        if (bytes.size > MaxImageResponseBytes) {
            // Drops the connection now; otherwise the client reads on until the request times out.
            response.cancel()
            throw IOException("Cover is larger than $MaxImageResponseBytes bytes")
        }
        // The file is kept on disk, so a connection that broke off early must not pass for a whole cover.
        response.contentLength()?.let { if (bytes.size.toLong() != it) throw IOException("Cover download broke off") }
        bytes
    }

/** The cover's codec, null when the cover doesn't animate, or a failure when it couldn't be loaded. */
private suspend fun decodeGifCodec(url: String): Result<GifCodecHolder?> {
    return try {
        // Disk cache first - avoids a network round-trip on every fresh app launch.
        val bytes = readGifDiskCache(url) ?: run {
            val downloaded = downloadGif(url)
            writeGifDiskCache(url, downloaded)
            downloaded
        }

        val codec = try {
            Codec.makeFromData(Data.makeFromBytes(bytes))
        } catch (error: Exception) {
            // Not an image, such as an error page an older version kept (NUVIO-BUG-203).
            runCatching { Files.deleteIfExists(gifDiskCacheFile(url)) }
            throw error
        }
        val w = codec.width
        val h = codec.height
        // Every frame is decoded at the size the header declares, so a cover above the budget stays still.
        if (w <= 0 || h <= 0 || w.toLong() * h > MaxDecodedImagePixels) return Result.success(null)
        val count = codec.frameCount
        if (count <= 1) return Result.success(null)

        val scale = if (w > MAX_FRAME_DIMENSION || h > MAX_FRAME_DIMENSION) {
            minOf(MAX_FRAME_DIMENSION.toFloat() / w, MAX_FRAME_DIMENSION.toFloat() / h)
        } else 1f

        val tw = (w * scale).toInt().coerceAtLeast(1)
        val th = (h * scale).toInt().coerceAtLeast(1)
        val needsScale = tw != w || th != h

        val delays = List(count) { i ->
            val duration = codec.getFrameInfo(i).duration
            if (duration > 0) duration.toLong() else 100L
        }
        Result.success(GifCodecHolder(codec, delays, w, h, tw, th, needsScale, bytes.size))
    } catch (error: Exception) {
        Result.failure(error)
    }
}

@Composable
internal actual fun CollectionCardRemoteImage(
    imageUrl: String,
    staticImageUrl: String?,
    contentDescription: String,
    modifier: Modifier,
    contentScale: ContentScale,
    animateIfPossible: Boolean,
) {
    val hoverInteractionSource = remember { MutableInteractionSource() }
    val isHovered by hoverInteractionSource.collectIsHoveredAsState()

    // On hover only, also without a still cover: the base layer below shows the GIF's first frame then.
    // Playing it all the time kept Home decoding and redrawing on the UI thread (NUVIO-BUG-173).
    val shouldAnimate = animateIfPossible && isHovered

    var composeBitmap by remember(imageUrl) { mutableStateOf<ImageBitmap?>(null) }

    // Prefetch as soon as the card becomes visible (not on hover) so the codec is already
    // downloaded/decoded and cached by the time the user actually hovers - hover then reads
    // straight from gifCodecCache with zero network/decode delay.
    if (animateIfPossible) {
        LaunchedEffect(imageUrl) {
            if (synchronized(gifCodecCache) { !gifCodecCache.containsKey(imageUrl) }) {
                loadDesktopGifCodec(imageUrl)
            }
        }
    }

    if (shouldAnimate) {
        var codecHolder by remember(imageUrl) {
            mutableStateOf(synchronized(gifCodecCache) { gifCodecCache[imageUrl] })
        }

        LaunchedEffect(imageUrl) {
            if (codecHolder == null && synchronized(gifCodecCache) { !gifCodecCache.containsKey(imageUrl) }) {
                codecHolder = loadDesktopGifCodec(imageUrl)
            }
        }

        val currentHolder = codecHolder
        if (currentHolder != null && currentHolder.frameDelaysMs.isNotEmpty()) {
            var frameIndex by remember(imageUrl) { mutableStateOf(0) }

            // Allocate ONLY ONE single reusable Skia Bitmap for this card while hovered
            val singleBitmap = remember(imageUrl, currentHolder) {
                try {
                    Bitmap().apply {
                        allocPixels(ImageInfo.makeN32Premul(currentHolder.targetWidth, currentHolder.targetHeight))
                    }
                } catch (_: Exception) {
                    null
                }
            }

            // Full-res buffer if downscaling is required
            val fullBitmap = remember(imageUrl, currentHolder) {
                if (currentHolder.needsScale) {
                    try {
                        Bitmap().apply {
                            allocPixels(ImageInfo.makeN32Premul(currentHolder.width, currentHolder.height))
                        }
                    } catch (_: Exception) {
                        null
                    }
                } else null
            }

            DisposableEffect(singleBitmap, fullBitmap) {
                onDispose {
                    try {
                        singleBitmap?.close()
                    } catch (_: Exception) {}
                    try {
                        fullBitmap?.close()
                    } catch (_: Exception) {}
                }
            }

            if (singleBitmap != null) {
                LaunchedEffect(imageUrl, currentHolder, singleBitmap, fullBitmap) {
                    while (true) {
                        try {
                            if (currentHolder.needsScale && fullBitmap != null) {
                                currentHolder.codec.readPixels(fullBitmap, frameIndex)
                                val skiaImg = Image.makeFromBitmap(fullBitmap)
                                try {
                                    Canvas(singleBitmap).drawImageRect(
                                        skiaImg,
                                        Rect.makeWH(currentHolder.width.toFloat(), currentHolder.height.toFloat()),
                                        Rect.makeWH(currentHolder.targetWidth.toFloat(), currentHolder.targetHeight.toFloat()),
                                        SamplingMode.LINEAR,
                                        null,
                                        true,
                                    )
                                } finally {
                                    skiaImg.close()
                                }
                            } else {
                                currentHolder.codec.readPixels(singleBitmap, frameIndex)
                            }
                            composeBitmap = singleBitmap.asComposeImageBitmap()
                        } catch (_: Exception) {}

                        val delayMs = currentHolder.frameDelaysMs.getOrElse(frameIndex) { 100L }
                        delay(delayMs)
                        frameIndex = (frameIndex + 1) % currentHolder.frameDelaysMs.size
                    }
                }
            }
        }
    } else {
        composeBitmap = null
    }

    val context = LocalPlatformContext.current
    val displayImageUrl = if (animateIfPossible) {
        staticImageUrl?.takeIf { it.isNotBlank() } ?: imageUrl
    } else {
        imageUrl
    }
    val request = remember(context, displayImageUrl) {
        ImageRequest.Builder(context)
            .data(displayImageUrl)
            .memoryCacheKey("home-collection:$displayImageUrl")
            .diskCacheKey(displayImageUrl)
            .build()
    }

    Box(modifier = modifier.hoverable(hoverInteractionSource)) {
        // Stacked Base Layer: uses NuvioAsyncImage with desktop high-quality anti-aliased scaling
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            contentScale = contentScale,
            filterQuality = FilterQuality.High,
        )

        val animatedFrame = composeBitmap
        if (animatedFrame != null) {
            Image(
                bitmap = animatedFrame,
                contentDescription = contentDescription,
                modifier = Modifier.matchParentSize(),
                contentScale = contentScale,
                filterQuality = FilterQuality.High,
            )
        }
    }
}
