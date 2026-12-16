package com.nuvio.app.features.plugins.runtime.network

import co.touchlab.kermit.Logger
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.plugins.runtime.host.HostModule
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private const val MAX_FETCH_HEADER_VALUE_CHARS = 8 * 1024
private const val FETCH_TRUNCATION_SUFFIX = "\n...[truncated]"

/** Same limit as OkHttp's own redirect following. */
private const val MAX_FETCH_REDIRECTS = 20
private val FETCH_REDIRECT_STATUSES = setOf(300, 301, 302, 303, 307, 308)
internal const val PLUGIN_FETCH_BLOCKED_STATUS_TEXT = "Blocked: not a public internet address"

/**
 * `fetch` for plugin code. Every request, and every redirect it follows, must go to a public
 * internet address ([pluginFetchTargetIsPublic], NUVIO-BUG-149): redirects are followed here, one
 * checked hop at a time, instead of by the HTTP client. On desktop the connection's own DNS
 * refuses local addresses too ([pluginHttpRequestRaw]).
 */
internal class FetchBridge(
    private val isPublicTarget: suspend (url: String) -> Boolean = ::pluginFetchTargetIsPublic,
    private val request: suspend (
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String,
        bodyBytes: ByteArray?,
    ) -> RawHttpResponse = ::pluginHttpRequestRaw,
) : HostModule {
    private val log = Logger.withTag("PluginRuntime")
    private val json = Json { ignoreUnknownKeys = true }

    override fun register(runtime: QuickJs) {
        runtime.asyncFunction("__native_fetch") { args ->
            val url = args.getOrNull(0)?.toString() ?: ""
            val method = args.getOrNull(1)?.toString() ?: "GET"
            val headersJson = args.getOrNull(2)?.toString() ?: "{}"
            val bodyKind = args.getOrNull(3)?.toString() ?: "none"
            val body = args.getOrNull(4)?.toString() ?: ""
            val followRedirects = args.getOrNull(5) as? Boolean ?: true
            try {
                performNativeFetch(url, method, headersJson, bodyKind, body, followRedirects)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                log.e(t) { "Fetch bridge error for $method $url" }
                JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(false),
                        "status" to JsonPrimitive(0),
                        "statusText" to JsonPrimitive(t.message ?: "Fetch failed"),
                        "url" to JsonPrimitive(url),
                        "body" to JsonPrimitive(""),
                        "bodyBase64" to JsonPrimitive(""),
                        "headers" to JsonObject(emptyMap()),
                    ),
                ).toString()
            }
        }
    }

    internal suspend fun performNativeFetch(
        url: String,
        method: String,
        headersJson: String,
        bodyKind: String,
        body: String,
        followRedirects: Boolean,
    ): String {
        val headers = parseHeaders(headersJson).toMutableMap()
        if (!headers.containsKey("User-Agent")) {
            headers["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        }

        var currentUrl = url
        var currentMethod = method
        var currentHeaders: Map<String, String> = headers
        var textBody = if (bodyKind == "text") body else ""
        var binaryBody = decodeBinaryBody(bodyKind, body)
        var redirects = 0
        while (true) {
            if (!isPublicTarget(currentUrl)) {
                log.w { "Refused plugin fetch to a local or private network address: $currentUrl" }
                return blockedResult(currentUrl)
            }
            val response = request(currentMethod, currentUrl, currentHeaders, textBody, binaryBody)
            val location = response.headers["location"]
                ?.takeIf { followRedirects && response.status in FETCH_REDIRECT_STATUSES && it.isNotBlank() }
            val nextUrl = location?.let { resolveRedirect(response.url.ifBlank { currentUrl }, it) }
                ?: return responseResult(response)
            if (++redirects > MAX_FETCH_REDIRECTS) error("Too many redirects")
            // Browsers and OkHttp turn a redirected POST into a GET without a body, except on 307/308.
            if (response.status in 300..303 && currentMethod != "GET" && currentMethod != "HEAD") {
                currentMethod = "GET"
                textBody = ""
                binaryBody = null
                currentHeaders = currentHeaders.filterKeys { !it.equals("Content-Type", ignoreCase = true) }
            }
            if (hostOf(nextUrl) != hostOf(currentUrl)) {
                currentHeaders = currentHeaders.filterKeys { !it.equals("Authorization", ignoreCase = true) }
            }
            currentUrl = nextUrl
        }
    }

    private fun resolveRedirect(base: String, location: String): String? =
        runCatching { URLBuilder(base).takeFrom(location).buildString() }.getOrNull()

    private fun hostOf(url: String): String? = runCatching { Url(url).host.lowercase() }.getOrNull()

    private fun blockedResult(url: String): String = JsonObject(
        mapOf(
            "ok" to JsonPrimitive(false),
            "status" to JsonPrimitive(0),
            "statusText" to JsonPrimitive(PLUGIN_FETCH_BLOCKED_STATUS_TEXT),
            "url" to JsonPrimitive(url),
            "body" to JsonPrimitive(""),
            "bodyBase64" to JsonPrimitive(""),
            "headers" to JsonObject(emptyMap()),
        ),
    ).toString()

    private fun responseResult(response: RawHttpResponse): String {
        val responseHeaders = response.headers.mapKeys { (key, _) -> key.lowercase() }
            .mapValues { (_, value) -> truncateString(value, MAX_FETCH_HEADER_VALUE_CHARS) }
        val result = JsonObject(
            mapOf(
                "ok" to JsonPrimitive(response.status in 200..299),
                "status" to JsonPrimitive(response.status),
                "url" to JsonPrimitive(response.url),
                "statusText" to JsonPrimitive(response.statusText),
                "body" to JsonPrimitive(response.body),
                "bodyBase64" to JsonPrimitive(encodeBase64(response.bodyBytes)),
                "headers" to JsonObject(responseHeaders.mapValues { JsonPrimitive(it.value) }),
            ),
        )
        return result.toString()
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun decodeBinaryBody(bodyKind: String, body: String): ByteArray? = when (bodyKind) {
        "base64" -> Base64.decode(body)
        "none", "text" -> null
        else -> error("Unsupported fetch body kind: $bodyKind")
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun encodeBase64(bytes: ByteArray): String = Base64.encode(bytes)

    private fun parseHeaders(headersJson: String): Map<String, String> {
        return runCatching {
            val obj = json.parseToJsonElement(headersJson) as? JsonObject ?: JsonObject(emptyMap())
            obj.entries
                .mapNotNull { (key, value) ->
                    value.jsonPrimitive.contentOrNull?.let { key to it }
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    private fun truncateString(value: String, maxChars: Int): String {
        if (value.length <= maxChars) return value
        val end = maxChars - FETCH_TRUNCATION_SUFFIX.length
        if (end <= 0) return FETCH_TRUNCATION_SUFFIX.take(maxChars)
        return value.substring(0, end) + FETCH_TRUNCATION_SUFFIX
    }
}
