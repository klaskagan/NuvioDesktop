package com.nuvio.app.features.go3

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Go3's public, credential-free metadata API, read the way the Android TV app does.
 * No account header or cookie is ever sent from here.
 */
internal class Go3Api(
    private val client: OkHttpClient = defaultClient,
    private val base: HttpUrl = "https://go3.lt/api/".toHttpUrl(),
) {
    suspend fun get(
        path: String,
        failure: String,
        maxBytes: Long = 2_000_000L,
        language: String = "LT",
        parameters: HttpUrl.Builder.() -> Unit = {},
    ): JsonElement {
        val url = requireNotNull(base.resolve(path)).newBuilder()
            .addQueryParameter("platform", "ANDROID_TV")
            .addQueryParameter("lang", language)
            .addQueryParameter("tenant", "OM_LT")
            .apply(parameters)
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(IOException(failure))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (!it.isSuccessful) throw IOException(failure)
                            val source = it.body?.source() ?: throw IOException(failure)
                            if (source.request(maxBytes + 1)) throw IOException(failure)
                            Json.parseToJsonElement(source.readUtf8())
                        }
                    }
                    result.fold(continuation::resume) { continuation.resumeWithException(IOException(failure)) }
                }
            })
        }
    }

    private companion object {
        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
