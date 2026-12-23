package com.nuvio.app.testing

import com.nuvio.app.features.addons.desktopHttpClient
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Answers every request of the app's own HTTP client in memory, so a test can run the real
 * repositories and count what they would send. Nothing reaches the network.
 */
internal class FakeDesktopHttp(
    /** The JSON body for a request, or null for a 404. May block to hold the request open. */
    private val answer: (request: Request, isCanceled: () -> Boolean) -> String?,
) : AutoCloseable {
    val requests = CopyOnWriteArrayList<Request>()

    private val field = OkHttpClient::class.java.getDeclaredField("interceptors").apply { isAccessible = true }
    private val original = field.get(desktopHttpClient)

    init {
        field.set(
            desktopHttpClient,
            listOf(
                Interceptor { chain ->
                    val request = chain.request()
                    requests += request
                    val body = answer(request) { chain.call().isCanceled() }
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (body == null) 404 else 200)
                        .message(if (body == null) "Not Found" else "OK")
                        .header("X-Pagination-Page-Count", "1")
                        .body((body ?: "{}").toResponseBody("application/json".toMediaType()))
                        .build()
                },
            ),
        )
    }

    override fun close() = field.set(desktopHttpClient, original)
}
