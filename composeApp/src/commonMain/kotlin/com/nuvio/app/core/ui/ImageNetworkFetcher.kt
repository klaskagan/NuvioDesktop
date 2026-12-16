package com.nuvio.app.core.ui

import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.ConcurrentRequestStrategy
import coil3.network.ConnectivityChecker
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import coil3.network.ktor3.asNetworkClient
import io.ktor.client.HttpClient
import okio.Buffer
import okio.BufferedSink
import okio.FileSystem
import okio.ForwardingSink
import okio.IOException
import okio.Path
import okio.Sink
import okio.buffer
import okio.use

/**
 * Most bytes one image response may have: 32 MB. The largest images the app shows (TMDB originals,
 * 4K fanart, PNG logos) are a few MB; a body that goes on past this is stopped and nothing is cached.
 */
internal const val MaxImageResponseBytes = 32L * 1024 * 1024

/** The network fetcher of the app's image loaders: Ktor, with each response body capped at [maxBytes]. */
@OptIn(ExperimentalCoilApi::class)
internal fun imageNetworkFetcherFactory(
    cacheStrategy: () -> CacheStrategy = { CacheStrategy.DEFAULT },
    maxBytes: Long = MaxImageResponseBytes,
): NetworkFetcher.Factory = NetworkFetcher.Factory(
    networkClient = { BoundedNetworkClient(HttpClient().asNetworkClient(), maxBytes) },
    cacheStrategy = cacheStrategy,
    connectivityChecker = { ConnectivityChecker(it) },
    concurrentRequestStrategy = { ConcurrentRequestStrategy.UNCOORDINATED },
)

private class BoundedNetworkClient(
    private val delegate: NetworkClient,
    private val maxBytes: Long,
) : NetworkClient {
    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T =
        delegate.executeRequest(request) { response ->
            block(response.copy(body = response.body?.let { BoundedResponseBody(it, maxBytes) }))
        }
}

private class BoundedResponseBody(
    private val delegate: NetworkResponseBody,
    private val maxBytes: Long,
) : NetworkResponseBody {
    override suspend fun writeTo(sink: BufferedSink) {
        val bounded = BoundedSink(sink, maxBytes).buffer()
        delegate.writeTo(bounded)
        bounded.emit()
    }

    override suspend fun writeTo(fileSystem: FileSystem, path: Path) {
        BoundedSink(fileSystem.sink(path), maxBytes).buffer().use { delegate.writeTo(it) }
    }

    override fun close() = delegate.close()
}

private class BoundedSink(delegate: Sink, private val maxBytes: Long) : ForwardingSink(delegate) {
    private var written = 0L

    override fun write(source: Buffer, byteCount: Long) {
        written += byteCount
        if (written > maxBytes) throw IOException("Image response is larger than $maxBytes bytes")
        super.write(source, byteCount)
    }
}
