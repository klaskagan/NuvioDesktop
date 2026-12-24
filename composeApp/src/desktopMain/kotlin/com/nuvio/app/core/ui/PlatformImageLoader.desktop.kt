package com.nuvio.app.core.ui

import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.disk.DiskCache
import coil3.network.NetworkClient
import coil3.network.okhttp.asNetworkClient
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.addons.desktopHttpClient
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.IOException
import okio.Path.Companion.toOkioPath
import okio.buffer

private const val ImageMemoryCacheBytes = 256L * 1024 * 1024
private val desktopImageDiskCache by lazy {
    DiskCache.Builder().directory(DesktopStorage.cacheDir.resolve("images").toOkioPath())
        .maxSizeBytes(512L * 1024 * 1024).build()
}

/**
 * Images download through OkHttp: over HTTP/2 a screen of posters shares one connection per host.
 * Ktor's CIO engine speaks HTTP/1.1 only, so each poster paid for its own TCP and TLS handshake.
 * It shares [desktopHttpClient]'s connections and limits, with its own queue so that images and
 * addon requests don't wait for each other, and no HTTP cache (Coil keeps the files).
 */
private val desktopImageHttpClient: OkHttpClient by lazy {
    desktopHttpClient.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 32 })
        .cache(null)
        .addInterceptor(::cancelAboveImageLimit)
        .build()
}

/**
 * Drops the connection once an image goes past [MaxImageResponseBytes]. The fetcher stops reading there
 * too, but closing a body early makes OkHttp read on for up to 100 ms to reuse the connection.
 */
private fun cancelAboveImageLimit(chain: Interceptor.Chain): Response {
    val response = chain.proceed(chain.request())
    val body = response.body ?: return response
    val source = object : ForwardingSource(body.source()) {
        private var received = 0L

        override fun read(sink: Buffer, byteCount: Long): Long {
            val count = super.read(sink, byteCount)
            if (count > 0) received += count
            if (received > MaxImageResponseBytes) {
                chain.call().cancel()
                throw IOException("Image response is larger than $MaxImageResponseBytes bytes")
            }
            return count
        }
    }
    return response.newBuilder()
        .body(source.buffer().asResponseBody(body.contentType(), body.contentLength()))
        .build()
}

internal actual fun platformImageNetworkClient(): NetworkClient = desktopImageHttpClient.asNetworkClient()

internal actual val platformProvidesImageLoader: Boolean = false

internal actual fun ImageLoader.Builder.configurePlatformImageLoader(): ImageLoader.Builder {
    return diskCache { desktopImageDiskCache }.memoryCache {
        MemoryCache.Builder()
            .maxSizeBytes(ImageMemoryCacheBytes)
            .build()
    }
}

internal actual fun ComponentRegistry.Builder.addPlatformDecoders() {
    // Before every fetcher and decoder: what an image may open, and how large it may decode.
    add(ImageSourceGuardInterceptor())
    add(ImageSizeBudgetDecoder.Factory())
    add(SkiaGifDecoder.Factory())
    add(SvgEmbeddedImageDecoder.Factory())
}
