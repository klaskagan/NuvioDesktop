package com.nuvio.app.features.addons

import com.nuvio.app.core.i18n.userError
import com.nuvio.app.core.i18n.UserFacingException
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.network.DesktopIPv4FirstDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.network_empty_response_body
import nuvio.composeapp.generated.resources.network_request_failed_http
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.Response
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

internal actual object AddonStorage {
    private val store = DesktopStorage.store("nuvio_addons")
    private val json = Json { ignoreUnknownKeys = true }

    actual fun loadInstalledAddonUrls(profileId: Int): List<String> =
        store.getString("installed_addon_urls_$profileId")
            ?.let { payload -> runCatching { json.decodeFromString<List<String>>(payload) }.getOrNull() }
            ?: emptyList()

    actual fun saveInstalledAddonUrls(profileId: Int, urls: List<String>) {
        store.putString("installed_addon_urls_$profileId", json.encodeToString(urls))
    }

    actual fun loadAddonEnabledStates(profileId: Int): Map<String, Boolean> =
        store.getString("addon_enabled_states_$profileId")
            ?.let { payload -> runCatching { json.decodeFromString<Map<String, Boolean>>(payload) }.getOrNull() }
            ?: emptyMap()

    actual fun saveAddonEnabledStates(profileId: Int, states: Map<String, Boolean>) {
        store.putString("addon_enabled_states_$profileId", json.encodeToString(states))
    }

    /** Profile delete: removes every key this store keeps for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.removeAll(listOf("installed_addon_urls_$profileId", "addon_enabled_states_$profileId"))
    }
}

/** Same size as Android's addon HTTP cache (`AddonHttpClientProvider`). */
private const val DesktopHttpCacheBytes = 50L * 1024L * 1024L

/**
 * Idle connections kept for reuse. OkHttp's default of 5 is fewer than the hosts one Home load
 * talks to (addons, TMDB, Trakt, Supabase), so the next page paid a fresh TLS handshake.
 */
private const val DesktopHttpIdleConnections = 32

/**
 * A network that accepts connections and never answers (a stalled proxy or captive Wi-Fi) used to
 * hold each request for 60 s (NUVIO-BUG-74). Same limits as the Ktor API client
 * (`ApiHttpClient.desktop.kt`): a server silent this long is down for the user.
 */
private const val DesktopHttpConnectTimeoutSeconds = 15L
private const val DesktopHttpReadTimeoutSeconds = 30L

internal val desktopHttpClient = OkHttpClient.Builder()
    .dns(DesktopIPv4FirstDns())
    .connectionPool(ConnectionPool(DesktopHttpIdleConnections, 5, TimeUnit.MINUTES))
    // Calls run on OkHttp's own threads (see awaitResponse), so these bound them instead of the
    // number of Dispatchers.IO threads. OkHttp's default of 5 per host would queue a Home load.
    .dispatcher(Dispatcher().apply { maxRequests = 128; maxRequestsPerHost = 32 })
    // Addons ask clients to keep catalogs and metas (Cache-Control max-age), as Android already
    // does. A forced refresh sends Cache-Control: no-cache (fetchAddonResponseText).
    .cache(Cache(DesktopStorage.cacheDir.resolve("addon_http").toFile(), DesktopHttpCacheBytes))
    .connectTimeout(DesktopHttpConnectTimeoutSeconds, TimeUnit.SECONDS)
    .readTimeout(DesktopHttpReadTimeoutSeconds, TimeUnit.SECONDS)
    .writeTimeout(DesktopHttpReadTimeoutSeconds, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

/** Shares [desktopHttpClient]'s pool and cache, built once instead of per request. */
private val desktopNoRedirectHttpClient: OkHttpClient by lazy {
    desktopHttpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

/**
 * Runs the call on OkHttp's dispatcher and suspends until the response headers arrive. A blocking
 * `execute()` inside `withContext(Dispatchers.IO)` held an IO thread for as long as the server
 * stayed silent and ignored cancellation: on a network that never answers, Home's requests used
 * up all 64 IO threads and everything else on IO (images, storage) stalled (NUVIO-BUG-74).
 * Cancelling the coroutine cancels the call and closes its connection.
 * `DesktopHungRequestTest` covers both.
 */
internal suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { this@awaitResponse.cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }

        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }
    })
}

private const val truncationSuffix = "\n...[truncated]"

actual suspend fun httpGetText(url: String): String =
    executeTextRequest(
        method = "GET",
        url = url,
        headers = mapOf("Accept" to "application/json"),
    )

actual suspend fun httpPostJson(url: String, body: String): String =
    executeTextRequest(
        method = "POST",
        url = url,
        headers = mapOf(
            "Accept" to "application/json",
            "Content-Type" to "application/json",
        ),
        body = body,
    )

actual suspend fun httpGetTextWithHeaders(
    url: String,
    headers: Map<String, String>,
): String =
    executeTextRequest(
        method = "GET",
        url = url,
        headers = mapOf("Accept" to "application/json") + headers,
    )

actual suspend fun httpPostJsonWithHeaders(
    url: String,
    body: String,
    headers: Map<String, String>,
): String =
    executeTextRequest(
        method = "POST",
        url = url,
        headers = mapOf(
            "Accept" to "application/json",
            "Content-Type" to "application/json",
        ) + headers,
        body = body,
    )

actual suspend fun httpRequestRaw(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    followRedirects: Boolean,
    maxResponseBodyBytes: Int,
    bodyBytes: ByteArray?,
): RawHttpResponse = desktopHttpRequestRaw(
    client = if (followRedirects) desktopHttpClient else desktopNoRedirectHttpClient,
    method = method,
    url = url,
    headers = headers,
    body = body,
    maxResponseBodyBytes = maxResponseBodyBytes,
    bodyBytes = bodyBytes,
)

/** [httpRequestRaw] on a given client (plugin fetches use one with their own DNS rules). */
internal suspend fun desktopHttpRequestRaw(
    client: OkHttpClient,
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    maxResponseBodyBytes: Int = DefaultRawHttpResponseMaxBytes,
    bodyBytes: ByteArray? = null,
): RawHttpResponse {
    val request = buildDesktopRequest(method, url, headers, body, bodyBytes)
    val call = client.newCall(request)
    val response = call.awaitResponse()
    return readOnIo(call) { response.use {
        RawHttpResponse(
            status = response.code,
            statusText = response.message,
            url = response.request.url.toString(),
            body = readResponseBodyLimited(response.body, maxResponseBodyBytes),
            headers = response.headers.toMultimap().mapValues { (_, values) ->
                values.joinToString(",")
            }.mapKeys { (name, _) ->
                name.lowercase()
            },
        )
    } }
}

private suspend fun executeTextRequest(
    method: String,
    url: String,
    headers: Map<String, String> = emptyMap(),
    body: String = "",
): String {
    val call = desktopHttpClient.newCall(buildDesktopRequest(method, url, headers, body))
    val response = call.awaitResponse()
    val (code, payload) = readOnIo(call) { response.use { it.code to readResponseBody(it.body) } }
    if (code !in 200..299) userError(getString(Res.string.network_request_failed_http, code))
    if (payload.isBlank()) throw UserFacingException(getString(Res.string.network_empty_response_body))
    return payload
}

/**
 * Reads a response body on IO. The read blocks and does not see cancellation, so the caller
 * waits for it here and, when cancelled, cancels the call: that fails the read at once instead
 * of after the read timeout.
 *
 * Only the reader closes the response (its `use`), never this cancelling thread. okio buffers are
 * not thread-safe: closing the body while the reader is still in it let both threads recycle the
 * same okio segment, and a segment that points at itself in okio's shared pool later made an
 * unrelated HTTP cache read spin at 100 % CPU for good (NUVIO-BUG-123). `call.cancel()` is
 * thread-safe and already ends a network read, after which the reader's `use` closes the body.
 * `DesktopReadCancellationTest` covers this.
 */
internal suspend fun <T> readOnIo(call: Call, read: () -> T): T = coroutineScope {
    val reader = async(Dispatchers.IO) { read() }
    try {
        reader.await()
    } catch (cancelled: CancellationException) {
        call.cancel()
        throw cancelled
    }
}

/**
 * Signed-in calls (an Authorization or Cookie header) skip the shared HTTP cache: entries are keyed
 * by URL alone, so a cached answer for one account could be served after switching accounts or
 * profiles (NUVIO-BUG-114). Addon catalogs and metas, which carry no credentials, stay cached.
 */
internal fun desktopRequestCarriesCredentials(headers: Map<String, String>): Boolean =
    headers.any { (key, value) ->
        value.isNotBlank() && (key.equals("Authorization", ignoreCase = true) || key.equals("Cookie", ignoreCase = true))
    }

internal fun buildDesktopRequest(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    bodyBytes: ByteArray? = null,
): Request {
    val normalizedMethod = method.trim().uppercase().ifBlank { "GET" }
    val sanitizedHeaders = headers.withoutAcceptEncoding()
    val builder = Request.Builder().url(url.encodeUnsafeHttpUrlCharacters())
    sanitizedHeaders.forEach { (key, value) ->
        if (key.isNotBlank() && value.isNotBlank()) {
            builder.header(key, value)
        }
    }
    if (desktopRequestCarriesCredentials(sanitizedHeaders)) builder.cacheControl(CacheControl.Builder().noStore().build())

    return if (requestAllowsBody(normalizedMethod)) {
        val contentType = sanitizedHeaders.getHeaderIgnoreCase("Content-Type")
            ?: if (normalizedMethod == "POST") "application/x-www-form-urlencoded" else "application/json"
        builder.method(
            normalizedMethod,
            (bodyBytes ?: body.toByteArray(Charsets.UTF_8)).toRequestBody(contentType.toMediaType()),
        )
    } else {
        builder.method(normalizedMethod, null)
    }.build()
}

private fun requestAllowsBody(method: String): Boolean =
    when (method.uppercase()) {
        "POST", "PUT", "PATCH", "DELETE" -> true
        else -> false
    }

private fun Map<String, String>.withoutAcceptEncoding(): Map<String, String> =
    entries
        .filterNot { (key, _) -> key.equals("Accept-Encoding", ignoreCase = true) }
        .associate { (key, value) -> key to value }

private fun Map<String, String>.getHeaderIgnoreCase(name: String): String? =
    entries.firstOrNull { (key, _) -> key.equals(name, ignoreCase = true) }?.value

private data class LimitedReadResult(
    val bytes: ByteArray,
    val truncated: Boolean,
)

private fun readAtMostBytes(stream: InputStream, maxBytes: Int): LimitedReadResult {
    val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
    val buffer = ByteArray(8 * 1024)
    var remaining = maxBytes
    var truncated = false

    while (remaining > 0) {
        val read = stream.read(buffer, 0, minOf(buffer.size, remaining))
        if (read <= 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }

    if (remaining == 0) {
        truncated = stream.read() != -1
    }

    return LimitedReadResult(out.toByteArray(), truncated)
}

private fun readResponseBodyLimited(body: ResponseBody?, maxBytes: Int): String {
    if (body == null) return ""
    val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
    val readResult = body.byteStream().use { stream ->
        readAtMostBytes(stream, maxBytes.coerceAtLeast(0))
    }
    val decoded = runCatching {
        String(readResult.bytes, charset)
    }.getOrElse {
        String(readResult.bytes, Charsets.UTF_8)
    }
    return if (readResult.truncated) decoded + truncationSuffix else decoded
}

private fun readResponseBody(body: ResponseBody?): String {
    if (body == null) return ""
    val bytes = body.bytes()
    return runCatching {
        val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        String(bytes, charset)
    }.getOrElse {
        String(bytes, Charsets.UTF_8)
    }
}
