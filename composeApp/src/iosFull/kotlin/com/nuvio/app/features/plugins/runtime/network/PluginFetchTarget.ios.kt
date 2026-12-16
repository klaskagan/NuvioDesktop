package com.nuvio.app.features.plugins.runtime.network

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import io.ktor.http.Url

/**
 * iOS resolves host names inside URLSession, so only hosts written as addresses are judged here:
 * numeric IPv4 forms by their address, IPv6 literals and localhost names are refused, other host
 * names pass unchecked. iOS `httpRequestRaw` follows redirects itself, so redirect targets are
 * not checked on iOS either.
 */
internal suspend fun pluginFetchTargetIsPublic(url: String): Boolean {
    val host = runCatching { Url(url).host }.getOrNull()?.lowercase()?.removePrefix("[")?.removeSuffix("]")
        ?: return false
    if (host.isEmpty() || host.contains(':')) return false
    if (host == "localhost" || host.endsWith(".localhost")) return false
    val numeric = parseNumericIpv4Host(host) ?: return true
    return isPublicPluginFetchAddress(numeric)
}

/** One request for plugin code, without following redirects. */
internal suspend fun pluginHttpRequestRaw(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    bodyBytes: ByteArray?,
): RawHttpResponse = httpRequestRaw(
    method = method,
    url = url,
    headers = headers,
    body = body,
    followRedirects = false,
    bodyBytes = bodyBytes,
)
