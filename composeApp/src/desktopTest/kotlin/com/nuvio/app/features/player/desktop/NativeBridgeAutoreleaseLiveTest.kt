package com.nuvio.app.features.player.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertTrue

/**
 * A JVM thread never drains an Objective-C autorelease pool, so a bridge call that leaves
 * autoreleased objects behind keeps them until the thread ends. The second subtitle's poller read
 * the track list twice a second on such a thread, and a player left open overnight reached 13 GB
 * (NUVIO-BUG-124). Counts what the real bridge leaves in the native heap while the thread is alive.
 */
class NativeBridgeAutoreleaseLiveTest {
    @Test fun trackListReadsOnAJvmThreadLeaveNothingInTheNativeHeap() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(System.getProperty("os.name").contains("mac", ignoreCase = true))
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        val file = File("build/qa/quality/720p.mkv").absoluteFile
        DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }
        lateinit var frame: JFrame
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            val host = NativePlayerHost()
            frame = JFrame("Bridge memory fixture").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
        }
        fun handle() = player.javaClass.getDeclaredField("handle").apply { isAccessible = true }.getLong(player)
        // Kept alive until after the count: a thread that ends drains its pool and hides the leak.
        val reader = Executors.newSingleThreadExecutor()
        try {
            SwingUtilities.invokeAndWait {
                player.attach(file.toURI().toString(), emptyMap(), false, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
            }
            withTimeout(20_000) { while (player.snapshot().isLoading || player.snapshot().videoHeight <= 0) delay(100) }
            val before = liveJsonWriters()
            reader.submit {
                repeat(READS) {
                    NativePlayerBridge.subtitleTracksJson(handle())
                    NativePlayerBridge.audioTracksJson(handle())
                    NativePlayerBridge.stringProperty(handle(), "track-list")
                }
            }.get(60, TimeUnit.SECONDS)
            val left = liveJsonWriters() - before
            // Each read serializes JSON once or twice; unfixed, READS * 5 writers stay alive.
            assertTrue(left < READS / 10, "$left JSON writers left in the native heap after $READS track list reads")
        } finally {
            reader.shutdownNow()
            SwingUtilities.invokeAndWait { player.dispose(); frame.dispose() }
        }
    }

    /** Live `_NSJSONWriter` objects in this process, as counted by macOS's `heap` tool. */
    private fun liveJsonWriters(): Int {
        val report = File.createTempFile("nuvio-heap", ".txt")
        try {
            val exit = ProcessBuilder("/usr/bin/heap", ProcessHandle.current().pid().toString())
                .redirectErrorStream(true).redirectOutput(report).start().waitFor()
            val text = report.readText()
            check(exit == 0 && "All zones:" in text) { "heap could not read this process: ${text.take(400)}" }
            return text.lineSequence().firstOrNull { " _NSJSONWriter " in "$it " && "tempBuffer" !in it }
                ?.trim()?.substringBefore(' ')?.toIntOrNull() ?: 0
        } finally {
            report.delete()
        }
    }

    private companion object {
        const val READS = 400
    }
}
