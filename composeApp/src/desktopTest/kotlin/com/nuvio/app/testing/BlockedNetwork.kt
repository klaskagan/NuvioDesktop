package com.nuvio.app.testing

import com.nuvio.app.features.addons.desktopHttpClient
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import kotlin.test.assertSame

/**
 * Test helper: the app's shared desktop HTTP client can reach only this computer. A build with real
 * tracker keys sends a fixture sign-in to the real service, and its late rejection clears the sign-in
 * another test just stored (it failed only on a Mac with Trakt keys). Ktor CIO clients are not covered.
 */
internal object BlockedNetwork : ProxySelector() {
    private val nowhere = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1))

    /** Call from `@BeforeTest`, before anything uses the client: it keeps the selector it was built with. */
    fun install() {
        setDefault(this)
        assertSame<ProxySelector>(this, desktopHttpClient.proxySelector, "the HTTP client was built before the network was blocked")
    }

    override fun select(uri: URI): List<Proxy> =
        listOf(if (uri.host in LocalHosts) Proxy.NO_PROXY else nowhere)

    override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit

    private val LocalHosts = setOf("127.0.0.1", "localhost", "[::1]")
}
