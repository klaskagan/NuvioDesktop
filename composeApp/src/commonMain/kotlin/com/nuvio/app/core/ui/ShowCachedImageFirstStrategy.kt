package com.nuvio.app.core.ui

import coil3.Extras
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.getExtra
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.Options
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Wait before an expired image is checked, so the check stays out of the way of the images on screen.
 * The file being shown has to be closed by then too: one that is still read can't be replaced.
 */
private const val RefreshDelayMillis = 3_000L

/** Images remembered as checked in this run of the app. */
private const val MaxCheckedImages = 4_000

/** Marks the background check's own request, which goes by the HTTP headers. */
private val RefreshRequestKey = Extras.Key(default = false)

/**
 * Shows an image that is on disk at once, whatever its HTTP headers say, and checks an expired one in
 * the background, once per run of the app. A changed image is shown the next time it is loaded.
 *
 * Going by the headers first ([CacheControlCacheStrategy]) made every expired poster wait for its
 * server before it was drawn, on each launch, and downloaded a `no-store` poster again every time.
 * Never checking would freeze posters that change behind one address, such as "#2 Today" badges.
 */
@OptIn(ExperimentalCoilApi::class)
internal class ShowCachedImageFirstStrategy(
    private val refreshDelayMillis: Long = RefreshDelayMillis,
    private val imageLoader: (Options) -> ImageLoader,
) : CacheStrategy {
    private val httpCache = CacheControlCacheStrategy()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = SynchronizedObject()
    private val checked = LinkedHashSet<String>()
    private val refreshing = Mutex()

    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult {
        val byHeaders = httpCache.read(cacheResponse, networkRequest, options)
        // A failure an older version stored is not an image to show.
        if (cacheResponse.code !in 200..299 || options.getExtra(RefreshRequestKey)) return byHeaders
        // Trakt's artwork is kept as it is: its rules ask for one download per image.
        if (byHeaders.response == null && !isTraktArtworkUrl(networkRequest.url)) {
            refreshLater(networkRequest.url, options)
        }
        return CacheStrategy.ReadResult(cacheResponse)
    }

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (networkResponse.code in 200..299 || networkResponse.code == 304) {
            CacheStrategy.DEFAULT.write(cacheResponse, networkRequest, networkResponse, options)
        } else {
            CacheStrategy.WriteResult.DISABLED
        }

    private fun refreshLater(url: String, options: Options) {
        val key = options.diskCacheKey ?: url
        synchronized(lock) {
            if (!checked.add(key)) return
            if (checked.size > MaxCheckedImages) checked.remove(checked.first())
        }
        scope.launch {
            delay(refreshDelayMillis)
            val request = ImageRequest.Builder(options.context)
                .data(url)
                .diskCacheKey(options.diskCacheKey)
                .httpHeaders(options.httpHeaders)
                .memoryCachePolicy(CachePolicy.DISABLED)
                // Only the file on disk is wanted, so nothing is decoded.
                .decoderFactory(BlackholeDecoder.Factory())
                .apply { extras[RefreshRequestKey] = true }
                .build()
            // One at a time: these never compete with the images on screen.
            refreshing.withLock { imageLoader(options).execute(request) }
        }
    }
}
