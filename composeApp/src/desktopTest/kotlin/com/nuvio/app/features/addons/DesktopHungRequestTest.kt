package com.nuvio.app.features.addons

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-74: on a network that accepts connections and never answers, every request used to
 * block a `Dispatchers.IO` thread for the client's 60 s timeouts, and cancelling the coroutine did
 * not stop it. A busy Home (or a Search that gave up on its sources) used up the 64 IO threads,
 * so everything else on IO (images, storage, the hero's metadata) waited a minute.
 */
class DesktopHungRequestTest {
    private lateinit var server: ServerSocket
    private val held = CopyOnWriteArrayList<Socket>()

    /** Accepts every connection and never writes a byte. */
    @BeforeTest
    fun startSilentServer() {
        server = ServerSocket(0, 512, InetAddress.getLoopbackAddress())
        thread(isDaemon = true, name = "silent-server") {
            while (!server.isClosed) {
                runCatching { held += server.accept() }
            }
        }
    }

    @AfterTest
    fun stopSilentServer() {
        runCatching { server.close() }
        held.forEach { runCatching { it.close() } }
    }

    private val url get() = "http://127.0.0.1:${server.localPort}/catalog/movie/top.json"

    @Test
    fun `hung requests leave Dispatchers IO free for other work`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        repeat(HUNG_REQUESTS) { scope.launch { runCatching { httpGetText(url) } } }
        delay(1_000)
        try {
            val ran = withTimeoutOrNull(3_000) { withContext(Dispatchers.IO) { true } }
            assertNotNull(ran, "Dispatchers.IO was starved by $HUNG_REQUESTS requests that never answer")
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `cancelling a hung request ends it at once`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val jobs = List(HUNG_REQUESTS) { scope.launch { runCatching { httpGetText(url) } } }
        delay(1_000)
        jobs.forEach { it.cancel() }
        withTimeout(3_000) { jobs.joinAll() }
        // The sockets are closed too, not left open until the read timeout.
        val deadline = System.currentTimeMillis() + 3_000
        while (System.currentTimeMillis() < deadline && !held.all(::peerClosed)) {
            delay(50)
        }
        assertTrue(held.isNotEmpty(), "the silent server saw no connection")
        assertTrue(held.all(::peerClosed), "cancelled requests kept ${held.count { !peerClosed(it) }} of ${held.size} connections open")
    }

    @Test
    fun `the shared client gives up on a silent server in a sensible time`() {
        assertTrue(desktopHttpClient.connectTimeoutMillis in 1..15_000)
        assertTrue(desktopHttpClient.readTimeoutMillis in 1..30_000)
    }

    /** Skips the request bytes the server never read, then looks for the client's close. */
    private fun peerClosed(socket: Socket): Boolean = runCatching {
        socket.soTimeout = 1
        val buffer = ByteArray(4096)
        while (true) {
            if (socket.getInputStream().read(buffer) == -1) return@runCatching true
        }
        @Suppress("UNREACHABLE_CODE") false
    }.getOrElse { it !is java.net.SocketTimeoutException }

    private companion object {
        /** More than Dispatchers.IO's 64 threads. */
        const val HUNG_REQUESTS = 80
    }
}
