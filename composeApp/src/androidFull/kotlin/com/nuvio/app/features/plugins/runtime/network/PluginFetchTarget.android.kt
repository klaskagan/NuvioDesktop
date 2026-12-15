package com.nuvio.app.features.plugins.runtime.network

import com.nuvio.app.core.network.IPv4FirstDns
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val pluginFetchDns = IPv4FirstDns()

/** See the desktop version: every resolved address of [url]'s host must be public. */
internal suspend fun pluginFetchTargetIsPublic(url: String): Boolean = withContext(Dispatchers.IO) {
    val host = url.toHttpUrlOrNull()?.host ?: return@withContext false
    val addresses = runCatching { pluginFetchDns.lookup(host) }.getOrNull().orEmpty()
    addresses.isNotEmpty() && addresses.all { isPublicPluginFetchAddress(it.address) }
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
