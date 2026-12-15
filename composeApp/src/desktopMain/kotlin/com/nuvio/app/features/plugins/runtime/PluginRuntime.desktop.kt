package com.nuvio.app.features.plugins.runtime

import com.dokar.quickjs.QuickJs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/**
 * Plugins run on a small pool of their own (NUVIO-BUG-149). A host call that blocks (PBKDF2,
 * HTML selection) then holds a plugin thread, never one of `Dispatchers.Default`'s, which carry
 * most of the app's background work. A busy plugin waits for a free thread; the search semaphore
 * in [PluginRuntime] still admits [MAX_CONCURRENT_PLUGINS] runs.
 */
private const val PLUGIN_WORKER_THREADS = 4

/** QuickJS heap for one plugin run. */
private const val PLUGIN_MEMORY_LIMIT_BYTES = 128L * 1024 * 1024

/**
 * JavaScript stack for one run, so a deep recursion ends in a JS RangeError. The plugin threads'
 * own stack is several times larger, so QuickJS's check always trips before the thread overflows.
 */
private const val PLUGIN_MAX_STACK_BYTES = 1024L * 1024
private const val PLUGIN_THREAD_STACK_BYTES = 4L * 1024 * 1024

/**
 * The interrupt follows the coroutine timeout by this much, so the timeout cancels the run first
 * (JavaScript stops, the run ends as a timeout) and the interrupt only reaches a host call the
 * timeout could not stop.
 */
private const val PLUGIN_INTERRUPT_GRACE_MS = 250L

private val pluginWorkerCount = AtomicInteger()

private val pluginExecutor = Executors.newFixedThreadPool(PLUGIN_WORKER_THREADS) { runnable ->
    Thread(null, runnable, "plugin-worker-${pluginWorkerCount.incrementAndGet()}", PLUGIN_THREAD_STACK_BYTES)
        .apply { isDaemon = true }
}

private val pluginTimeoutAlarm = Executors.newSingleThreadScheduledExecutor { runnable ->
    Thread(runnable, "plugin-timeout").apply { isDaemon = true }
}

internal val pluginDispatcher: CoroutineDispatcher = pluginExecutor.asCoroutineDispatcher()

internal fun QuickJs.configurePluginRuntime() {
    memoryLimit = PLUGIN_MEMORY_LIMIT_BYTES
    maxStackSize = PLUGIN_MAX_STACK_BYTES
}

/**
 * Throws when the plugin run on this thread has timed out (its thread was interrupted). A
 * cancellation, so the run still ends as the timeout it is.
 */
internal fun ensurePluginRunActive() {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Plugin run timed out")
}

/**
 * [withTimeout] for a plugin run, which also interrupts the plugin's thread when time is up.
 * The coroutine timeout stops JavaScript, but not a host call already running in Kotlin; the
 * interrupt makes long host calls ([ensurePluginRunActive]) stop too, so no plugin thread keeps a
 * core busy after the timeout. Every task of the run is dispatched through [PluginRunDispatcher],
 * including QuickJS's own async jobs, so the run's thread is known whichever task is running.
 */
internal suspend fun <T> withPluginTimeout(block: suspend CoroutineScope.() -> T): T =
    withPluginTimeout(PLUGIN_TIMEOUT_MS, block)

internal suspend fun <T> withPluginTimeout(timeoutMs: Long, block: suspend CoroutineScope.() -> T): T {
    val run = PluginRunDispatcher()
    return withContext(run) {
        // Set once the run has a thread, alongside the timeout: time spent queued for a busy
        // pool must not count towards the interrupt.
        val alarm = pluginTimeoutAlarm.schedule(
            Runnable { run.interruptRunningThreads() },
            timeoutMs + PLUGIN_INTERRUPT_GRACE_MS,
            TimeUnit.MILLISECONDS,
        )
        try {
            withTimeout(timeoutMs, block)
        } finally {
            alarm.cancel(false)
        }
    }
}

private class PluginRunDispatcher : CoroutineDispatcher() {
    private val lock = Any()
    private val running = HashMap<Thread, Int>()
    private val interrupted = HashSet<Thread>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        pluginExecutor.execute {
            enter()
            try {
                block.run()
            } finally {
                exit()
            }
        }
    }

    fun interruptRunningThreads() = synchronized(lock) {
        running.keys.forEach { thread ->
            interrupted += thread
            thread.interrupt()
        }
    }

    private fun enter() = synchronized(lock) {
        val thread = Thread.currentThread()
        running[thread] = (running[thread] ?: 0) + 1
    }

    /** Leaves the pool thread as it found it: an interrupt meant for this run must not reach the next task. */
    private fun exit() = synchronized(lock) {
        val thread = Thread.currentThread()
        val depth = (running[thread] ?: 1) - 1
        if (depth > 0) {
            running[thread] = depth
        } else {
            running.remove(thread)
            if (interrupted.remove(thread)) Thread.interrupted()
        }
    }
}
