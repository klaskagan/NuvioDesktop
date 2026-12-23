package com.nuvio.app.core.storage

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.random.Random
import kotlin.system.exitProcess
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-135: a store file is never left empty or cut off by a save, and a file that cannot
 * be read is kept aside instead of being replaced by an empty store.
 */
class DesktopStorageCrashSafetyTest {
    private val directories = mutableListOf<Path>()

    @Test
    fun a_process_killed_while_saving_leaves_a_complete_store_file() {
        val directory = tempDirectory("desktop-storage-crash")
        val file = directory.resolve("nuvio_watch_progress.properties")
        DesktopStorage.Store(file).putString(KEY, completeValue(0))
        DesktopStorage.flush()

        repeat(KILL_ROUNDS) { round ->
            val writer = startWriterProcess(file)
            try {
                val firstLine = writer.inputStream.bufferedReader().readLine()
                assertEquals(WRITER_READY, firstLine, "writer process did not start")
                // The kill lands at an arbitrary moment of the write loop: that moment is the point of the test.
                Thread.sleep(Random.nextLong(40, 400))
            } finally {
                writer.destroyForcibly()
                writer.waitFor(30, TimeUnit.SECONDS)
            }

            val loaded = DesktopStorage.Store(file).getString(KEY)
            assertTrue(
                loaded != null && COMPLETE_VALUE.matches(loaded),
                "round ${round + 1}: store value after a kill has ${loaded?.length ?: 0} chars and is not a complete save",
            )
        }
    }

    @Test
    fun a_reader_never_sees_a_short_store_file_while_it_is_saved() {
        val directory = tempDirectory("desktop-storage-reader")
        val file = directory.resolve("nuvio_watch_progress.properties")
        val store = DesktopStorage.Store(file)
        store.putString(KEY, completeValue(0))
        DesktopStorage.flush()
        val fullSize = Files.size(file)
        val running = AtomicBoolean(true)
        val shortRead = AtomicReference<Long?>(null)
        val reader = Thread {
            while (running.get()) {
                val size = runCatching { Files.size(file) }.getOrNull() ?: continue
                if (size < fullSize) shortRead.compareAndSet(null, size)
            }
        }.apply { start() }
        try {
            repeat(60) { n ->
                store.putString(KEY, completeValue(n % 2 + 1))
                DesktopStorage.flush()
            }
        } finally {
            running.set(false)
            reader.join()
        }
        assertNull(shortRead.get(), "a reader saw the store file at ${shortRead.get()} of $fullSize bytes")
    }

    @Test
    fun an_unreadable_store_file_is_kept_aside_and_never_overwritten() {
        val directory = tempDirectory("desktop-storage-corrupt")
        val file = directory.resolve("nuvio_library.properties")
        // A malformed escape makes Properties.load fail.
        val original = "library=[\"tt0111161\"]\nbroken=\\uZZZZ\n".toByteArray(Charsets.ISO_8859_1)
        Files.write(file, original)

        val store = DesktopStorage.Store(file)
        assertNull(store.getString("library"), "an unreadable store starts empty")
        store.putString("other", "value")
        DesktopStorage.flush()

        val keptAside = directory.listDirectoryEntries()
            .filter { it.name.startsWith("nuvio_library.properties.corrupt-") }
        assertEquals(1, keptAside.size, "files: ${directory.listDirectoryEntries().map(Path::name)}")
        assertContentEquals(original, Files.readAllBytes(keptAside.single()))
        assertEquals("value", DesktopStorage.Store(file).getString("other"))
    }

    @Test
    fun a_save_leaves_no_temporary_file_behind() {
        val directory = tempDirectory("desktop-storage-temp")
        val file = directory.resolve("preferences.properties")
        val store = DesktopStorage.Store(file)
        store.putString("a", "1")
        store.putString("a", "2")
        store.remove("a")
        DesktopStorage.flush()
        // The lock file beside the store holds no data (NUVIO-BUG-136).
        assertEquals(
            listOf("preferences.properties", "preferences.properties.lock"),
            directory.listDirectoryEntries().map(Path::name).sorted(),
        )
    }

    @Test
    fun quick_saves_end_with_the_latest_value_on_disk() {
        val directory = tempDirectory("desktop-storage-order")
        val file = directory.resolve("preferences.properties")
        val store = DesktopStorage.Store(file)
        repeat(500) { n -> store.putString("counter", n.toString()) }
        assertEquals("499", store.getString("counter"), "reads come from memory at once")
        DesktopStorage.flush()
        assertEquals("499", DesktopStorage.Store(file).getString("counter"))
    }

    @Test
    fun a_normal_exit_writes_the_saves_still_queued() {
        val directory = tempDirectory("desktop-storage-exit")
        val file = directory.resolve("nuvio_library.properties")
        val writer = startWriterProcess(file, EXIT_AFTER_SAVE)
        assertTrue(writer.waitFor(60, TimeUnit.SECONDS), "writer process did not exit")
        assertEquals(0, writer.exitValue())
        assertEquals(completeValue(7), DesktopStorage.Store(file).getString(KEY))
    }

    @Test
    fun a_cleared_store_drops_its_queued_save() {
        val directory = tempDirectory("desktop-storage-clear")
        val file = directory.resolve("nuvio_trakt_auth.properties")
        val store = DesktopStorage.Store(file)
        store.putString("token", "first")
        DesktopStorage.flush()
        Files.delete(file)

        // The save must still be queued when the store is cleared: a background writer that was faster
        // wrote the file before the wipe, which is correct (NUVIO-BUG-193).
        val release = holdStoreWriter()
        try {
            store.putString("token", "second")
            store.clearInMemory()
        } finally {
            release()
        }
        store.awaitSaveInProgress()
        DesktopStorage.flush()

        assertFalse(file.exists(), "a save queued before the wipe wrote the file again")
    }

    private fun tempDirectory(prefix: String): Path =
        Files.createTempDirectory(prefix).also { directory -> directories.add(directory) }

    @AfterTest
    fun deleteTempDirectories() {
        directories.forEach { directory -> directory.toFile().deleteRecursively() }
    }

    private fun startWriterProcess(file: Path, mode: String = SAVE_UNTIL_KILLED): Process {
        val java = ProcessHandle.current().info().command()
            .orElse(Paths.get(System.getProperty("java.home"), "bin", "java").toString())
        return ProcessBuilder(
            java,
            "-cp",
            System.getProperty("java.class.path"),
            DesktopStorageWriterProcess::class.java.name,
            file.toString(),
            mode,
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    }

    internal companion object {
        const val KEY = "watch_progress_1"
        const val WRITER_READY = "ready"
        const val SAVE_UNTIL_KILLED = "save-until-killed"
        const val EXIT_AFTER_SAVE = "exit-after-save"
        private const val KILL_ROUNDS = 5
        private const val BLOCK = "0123456789abcdef"
        private const val BLOCKS = 128 * 1024 // 2 MB, the size of a long watch history.
        private val COMPLETE_VALUE = Regex("^entry-\\d+:($BLOCK){$BLOCKS}:end$")

        fun completeValue(n: Int): String = "entry-$n:" + BLOCK.repeat(BLOCKS) + ":end"
    }
}

/** Saves the same store over and over until it is killed. Started by [DesktopStorageCrashSafetyTest]. */
object DesktopStorageWriterProcess {
    @JvmStatic
    fun main(args: Array<String>) {
        val store = DesktopStorage.Store(Paths.get(args[0]))
        if (args[1] == DesktopStorageCrashSafetyTest.EXIT_AFTER_SAVE) {
            // Exits the way the app does, with the save still queued on the background writer.
            store.putString(DesktopStorageCrashSafetyTest.KEY, DesktopStorageCrashSafetyTest.completeValue(7))
            exitProcess(0)
        }
        store.getString(DesktopStorageCrashSafetyTest.KEY)
        println(DesktopStorageCrashSafetyTest.WRITER_READY)
        System.out.flush()
        var n = 1
        while (true) {
            store.putString(DesktopStorageCrashSafetyTest.KEY, DesktopStorageCrashSafetyTest.completeValue(n++))
        }
    }
}
