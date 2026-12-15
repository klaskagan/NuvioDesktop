package com.nuvio.app.features.plugins.runtime.network

import com.nuvio.app.core.network.DesktopIPv4FirstDns
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.desktopHttpClient
import com.nuvio.app.features.addons.desktopHttpRequestRaw
import com.nuvio.app.features.addons.encodeUnsafeHttpUrlCharacters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * DNS for plugin requests that returns only public addresses. The connection itself uses it, so a
 * host that resolves to a public address for [pluginFetchTargetIsPublic] and to a local one a
 * moment later still cannot be reached.
 */
internal class PluginPublicOnlyDns(private val delegate: Dns = DesktopIPv4FirstDns()) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        if (addresses.isEmpty() || !addresses.all { isPublicPluginFetchAddress(it.address) }) {
            throw UnknownHostException("$hostname is not a public internet address")
        }
        return addresses
    }
}

private val pluginFetchDns = PluginPublicOnlyDns()

/** The app's client without redirects ([FetchBridge] follows and checks them) and with [dns]. */
internal fun pluginHttpClient(dns: Dns = pluginFetchDns): OkHttpClient =
    desktopHttpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(dns)
        .build()

private val pluginClient: OkHttpClient by lazy { pluginHttpClient() }

/**
 * True when every address [url]'s host resolves to is public. The host is read by OkHttp's own
 * parser after the same encoding the request applies, so numeric forms (127.1, 2130706433) and
 * IPv6 literals are judged as the connection would see them. A host that does not resolve is
 * refused.
 */
internal suspend fun pluginFetchTargetIsPublic(url: String): Boolean = withContext(Dispatchers.IO) {
    val host = url.encodeUnsafeHttpUrlCharacters().toHttpUrlOrNull()?.host ?: return@withContext false
    runCatching { pluginFetchDns.lookup(host) }.isSuccess
}

/** One request for plugin code, without following redirects. */
internal suspend fun pluginHttpRequestRaw(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    bodyBytes: ByteArray?,
): RawHttpResponse = desktopHttpRequestRaw(
    client = pluginClient,
    method = method,
    url = url,
    headers = headers,
    body = body,
    bodyBytes = bodyBytes,
)
