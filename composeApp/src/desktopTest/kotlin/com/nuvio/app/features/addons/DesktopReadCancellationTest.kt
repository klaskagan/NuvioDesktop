package com.nuvio.app.features.addons

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-123: when a request was cancelled while its body was being read, `readOnIo` closed the
 * response from the cancelling thread while the IO thread was still reading it. okio buffers are
 * not thread-safe, so both threads could recycle the same segment into okio's shared pool. That
 * left a segment pointing at itself, and a later HTTP cache read that got it spun in
 * `Buffer.indexOf` at 100 % CPU until the app was quit.
 *
 * The body here blocks its read until the call is cancelled, then (like a cancelled socket) fails
 * the read a moment later. The body must never be closed while that read is still running.
 */
class DesktopReadCancellationTest {

    @Test
    fun `cancelling a read never closes the body under the reader`(): Unit = runBlocking {
        val body = BlockingBody()
        val call = FakeCall(onCancel = body::failReadSoon)
        val response = Response.Builder()
            .request(call.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body)
            .build()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val request = scope.async {
            readOnIo(call) { response.use { it.body!!.string() } }
        }
        assertTrue(body.readStarted.await(5, TimeUnit.SECONDS), "the reader never started")

        withTimeout(5_000) { request.cancelAndJoin() }

        assertTrue(call.cancelled.get(), "cancelling the read did not cancel the call")
        assertEquals(0, body.closesDuringRead.get(), "the body was closed while the reader was still reading it")
        assertEquals(1, body.closes.get(), "the reader did not close the body once its read ended")
    }

    /** A body whose read blocks until [failReadSoon], then fails like a cancelled socket. */
    private class BlockingBody : ResponseBody() {
        val readStarted = CountDownLatch(1)
        val closes = AtomicInteger()
        val closesDuringRead = AtomicInteger()
        private val reading = AtomicBoolean(false)
        private val release = CountDownLatch(1)

        /** Ends the read after a pause, long enough for a close from the cancelling thread to land first. */
        fun failReadSoon() {
            thread(isDaemon = true) {
                Thread.sleep(300)
                release.countDown()
            }
        }

        private val source = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                reading.set(true)
                try {
                    readStarted.countDown()
                    release.await()
                    throw IOException("Canceled")
                } finally {
                    reading.set(false)
                }
            }

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() {
                closes.incrementAndGet()
                if (reading.get()) closesDuringRead.incrementAndGet()
            }
        }.buffer()

        override fun contentType(): MediaType = "application/json".toMediaType()
        override fun contentLength(): Long = -1
        override fun source(): BufferedSource = source
    }

    private class FakeCall(private val onCancel: () -> Unit) : Call {
        val cancelled = AtomicBoolean(false)
        private val request = Request.Builder().url("https://api.themoviedb.org/3/movie/1").build()

        override fun request(): Request = request
        override fun cancel() {
            if (cancelled.compareAndSet(false, true)) onCancel()
        }
        override fun isCanceled(): Boolean = cancelled.get()
        override fun execute(): Response = throw UnsupportedOperationException()
        override fun enqueue(responseCallback: Callback) = throw UnsupportedOperationException()
        override fun isExecuted(): Boolean = true
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = this
    }
}
