package com.nuvio.app.testing

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ForkWatchdogInterruptTest {
    private fun parkedThread(name: String, started: CountDownLatch, interrupted: AtomicBoolean) =
        thread(isDaemon = true, name = name) {
            started.countDown()
            try {
                Thread.sleep(30_000L)
            } catch (_: InterruptedException) {
                interrupted.set(true)
            }
        }

    @Test
    fun watchdogInterruptsATestWorkerRenamedByCoroutineDebugMode() {
        val started = CountDownLatch(2)
        val coroutineWorkerInterrupted = AtomicBoolean()
        val dispatcherInterrupted = AtomicBoolean()
        val coroutineWorker = parkedThread("Test worker @coroutine#1", started, coroutineWorkerInterrupted)
        val dispatcher = parkedThread("DefaultDispatcher-worker-1 @coroutine#2", started, dispatcherInterrupted)
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS))

            PerForkHomeAgent.interruptTestWorkers()
            // This test runs on the real "Test worker", which the call above interrupted too.
            Thread.interrupted()
            coroutineWorker.join(2_000L)

            assertTrue(coroutineWorkerInterrupted.get())
            assertFalse(dispatcherInterrupted.get())
        } finally {
            Thread.interrupted()
            dispatcher.interrupt()
        }
    }
}
