package com.nuvio.app.testing

import java.io.File
import java.lang.instrument.Instrumentation

/**
 * Java agent for full-app desktop UI tests (`scripts/desktop-ui-tests.init.gradle`).
 *
 * The init script runs every test class in its own JVM, several at once. Before any test
 * code runs, this points `user.home` at a home of that JVM's own, so app data, caches and
 * stored settings never leak between classes or between parallel JVMs.
 *
 * It also guards against hangs: a class still running after `nuvio.test.classTimeoutMin`
 * minutes (default 10) gets its thread stacks printed and its test thread interrupted, so
 * the test fails with a cause. If it still hasn't finished a minute later, the JVM exits.
 * (On 2026-12-03 a paused plugin search left a test parked for 40 minutes at 0% CPU.)
 */
object PerForkHomeAgent {
    @JvmStatic
    fun premain(args: String?, instrumentation: Instrumentation?) {
        val root = System.getProperty("nuvio.test.homeRoot") ?: return
        val home = File(root, "fork-" + ProcessHandle.current().pid())
        home.mkdirs()
        System.setProperty("user.home", home.absolutePath)
        startWatchdog()
    }

    private fun startWatchdog() {
        // Plain JDK calls only: premain may run before the Kotlin stdlib is loadable.
        val minutes = try {
            java.lang.Long.parseLong(System.getProperty("nuvio.test.classTimeoutMin", "10"))
        } catch (_: NumberFormatException) {
            10L
        }
        if (minutes <= 0L) return
        val watchdog = Thread({
            try {
                Thread.sleep(minutes * 60_000L)
                System.err.println("PerForkHomeAgent: test class still running after $minutes min. Thread dump:")
                dumpThreads()
                interruptTestWorkers()
                Thread.sleep(60_000L)
                System.err.println("PerForkHomeAgent: still hung after interrupt, stopping this test JVM.")
                dumpThreads()
                Runtime.getRuntime().halt(3)
            } catch (_: InterruptedException) {
            }
        }, "nuvio-test-watchdog")
        watchdog.isDaemon = true
        watchdog.start()
    }

    /**
     * Interrupts the JUnit test thread. Inside `runBlocking` or `runTest`, coroutine debug mode
     * (on under -ea, Gradle's default) renames it "Test worker @coroutine#N", so match the prefix:
     * an exact match missed every coroutine test and each hang ended in halt(3), losing the class's
     * results (Linux server run, 2026-12-06).
     */
    internal fun interruptTestWorkers(): Int {
        var interrupted = 0
        for (thread in Thread.getAllStackTraces().keys) {
            if (thread.name == TEST_WORKER || thread.name.startsWith("$TEST_WORKER @")) {
                thread.interrupt()
                interrupted++
            }
        }
        return interrupted
    }

    private const val TEST_WORKER = "Test worker"

    private fun dumpThreads() {
        for (entry in Thread.getAllStackTraces().entries) {
            System.err.println("\"" + entry.key.name + "\" " + entry.key.state)
            val frames = entry.value
            for (i in 0 until minOf(frames.size, 40)) System.err.println("    at " + frames[i])
        }
    }
}
