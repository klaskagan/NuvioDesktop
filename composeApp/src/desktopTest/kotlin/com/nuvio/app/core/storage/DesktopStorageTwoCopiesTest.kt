package com.nuvio.app.core.storage

import com.nuvio.app.core.instance.DesktopSingleInstance
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-136: two running copies of the app share one store file. A save writes only the keys
 * this copy changed into the file as it is on disk now, so neither copy drops the other's changes.
 * Two Store objects on one file stand in for two processes; one test uses a real second JVM.
 */
class DesktopStorageTwoCopiesTest {
    private val directories = mutableListOf<Path>()

    @Test
    fun a_save_in_one_copy_keeps_the_other_copys_saved_change() {
        val file = tempDirectory("two-copies-keep").resolve("nuvio_library.properties")
        DesktopStorage.Store(file).putString("library_1", "[\"existing\"]")
        DesktopStorage.flush()

        val first = DesktopStorage.Store(file)
        val second = DesktopStorage.Store(file)
        // Both copies have read the file once (app start).
        first.getString("library_1")
        second.getString("library_2")

        first.putString("library_1", "[\"existing\",\"added in the first copy\"]")
        DesktopStorage.flush()
        second.putString("library_2", "[\"added in the second copy\"]")
        DesktopStorage.flush()

        val onDisk = DesktopStorage.Store(file)
        assertEquals("[\"existing\",\"added in the first copy\"]", onDisk.getString("library_1"))
        assertEquals("[\"added in the second copy\"]", onDisk.getString("library_2"))
    }

    @Test
    fun a_removal_is_saved_without_bringing_back_or_dropping_other_keys() {
        val file = tempDirectory("two-copies-remove").resolve("nuvio_trakt_auth.properties")
        DesktopStorage.Store(file).apply {
            putString("token_1", "a")
            putString("token_2", "b")
        }
        DesktopStorage.flush()

        val first = DesktopStorage.Store(file)
        val second = DesktopStorage.Store(file)
        first.getString("token_1")
        second.getString("token_1")

        first.remove("token_1")
        DesktopStorage.flush()
        second.putString("token_2", "b2")
        DesktopStorage.flush()

        val onDisk = DesktopStorage.Store(file)
        assertNull(onDisk.getString("token_1"), "the second copy wrote back a key the first copy removed")
        assertEquals("b2", onDisk.getString("token_2"))
    }

    @Test
    fun after_its_own_save_a_copy_reads_the_other_copys_values() {
        val file = tempDirectory("two-copies-view").resolve("preferences.properties")
        val first = DesktopStorage.Store(file)
        val second = DesktopStorage.Store(file)
        first.getString("a")
        second.getString("b")

        second.putString("b", "from the second copy")
        DesktopStorage.flush()
        first.putString("a", "from the first copy")
        DesktopStorage.flush()

        assertEquals("from the second copy", first.getString("b"))
        assertEquals("from the first copy", first.getString("a"))
    }

    @Test
    fun a_second_process_saving_at_the_same_time_loses_no_key() {
        val file = tempDirectory("two-copies-process").resolve("nuvio_watch_progress.properties")
        val store = DesktopStorage.Store(file)
        store.getString("parent_0")

        val other = startSecondCopy(file)
        try {
            assertEquals(SECOND_COPY_READY, other.inputStream.bufferedReader().readLine(), "second process did not start")
            repeat(KEYS_PER_COPY) { n ->
                store.putString("parent_$n", "value $n")
                DesktopStorage.flush()
            }
            assertTrue(other.waitFor(120, TimeUnit.SECONDS), "second process did not finish")
            assertEquals(0, other.exitValue())
        } finally {
            other.destroyForcibly()
        }

        val onDisk = DesktopStorage.Store(file)
        val missing = (0 until KEYS_PER_COPY).flatMap { n ->
            listOf("parent_$n", "child_$n").filter { key -> onDisk.getString(key) != "value $n" }
        }
        assertTrue(missing.isEmpty(), "${missing.size} keys lost, first: ${missing.take(5)}")
    }

    @Test
    fun a_development_run_can_use_its_own_data_folder() {
        val dataDir = tempDirectory("two-copies-data-dir").resolve("review-data")
        val run = startDataDirProcess(dataDir, DesktopStorageDataDirProcess.PRINT)
        val printed = run.inputStream.bufferedReader().readLine()
        assertTrue(run.waitFor(60, TimeUnit.SECONDS), "process did not finish")
        assertEquals(dataDir.toString(), printed)
        assertEquals("on", DesktopStorage.Store(dataDir.resolve("preferences.properties")).getString("review"))
    }

    @Test
    fun a_wipe_in_one_copy_is_not_undone_by_the_other_copys_next_save() {
        val dataDir = tempDirectory("two-copies-wipe").resolve("data")
        val file = dataDir.resolve("preferences.properties")
        val store = DesktopStorage.Store(file)
        store.putString("a", "1")
        store.putString("b", "2")
        DesktopStorage.flush()

        val wiping = startDataDirProcess(dataDir, DesktopStorageDataDirProcess.WIPE)
        val left = wiping.inputStream.bufferedReader().readText().trim()
        assertTrue(wiping.waitFor(60, TimeUnit.SECONDS), "process did not finish")
        assertEquals(0, wiping.exitValue())
        assertEquals("preferences.properties.lock", left, "files left after the wipe")

        store.putString("d", "4")
        DesktopStorage.flush()
        val onDisk = DesktopStorage.Store(file)
        assertEquals("4", onDisk.getString("d"))
        assertEquals(listOf(null, null, null), listOf("a", "b", "c").map(onDisk::getString), "wiped keys came back")
    }

    @Test
    fun a_development_data_folder_can_be_used_again_after_a_sign_out() {
        val dataDir = tempDirectory("two-copies-reuse").resolve("review-data")
        val wiping = startDataDirProcess(dataDir, DesktopStorageDataDirProcess.WIPE)
        wiping.inputStream.readAllBytes()
        assertTrue(wiping.waitFor(60, TimeUnit.SECONDS), "wipe process did not finish")
        assertEquals(0, wiping.exitValue())
        // A wipe keeps lock files, and the folder may also hold the single-instance entries.
        Files.createDirectories(dataDir.resolve(DesktopSingleInstance.INBOX))
        Files.writeString(dataDir.resolve(DesktopSingleInstance.LOCK_FILE), "")

        val run = startDataDirProcess(dataDir, DesktopStorageDataDirProcess.PRINT)
        val printed = run.inputStream.bufferedReader().readLine()
        assertTrue(run.waitFor(60, TimeUnit.SECONDS), "process did not finish")
        assertEquals(0, run.exitValue(), "the data folder was refused after a sign-out")
        assertEquals(dataDir.toString(), printed)
    }

    @Test
    fun a_development_data_folder_must_not_be_an_unrelated_folder() {
        val unrelated = tempDirectory("two-copies-unrelated")
        val notes = Files.writeString(unrelated.resolve("notes.txt"), "keep")
        val run = startDataDirProcess(unrelated, DesktopStorageDataDirProcess.PRINT)
        run.inputStream.readAllBytes()
        assertTrue(run.waitFor(60, TimeUnit.SECONDS), "process did not finish")
        assertTrue(run.exitValue() != 0, "an unrelated folder was used as the data folder")
        assertEquals("keep", Files.readString(notes))
    }

    private fun startDataDirProcess(dataDir: Path, mode: String): Process {
        val java = ProcessHandle.current().info().command()
            .orElse(Paths.get(System.getProperty("java.home"), "bin", "java").toString())
        return ProcessBuilder(
            java,
            "-D${DesktopStorage.DATA_DIR_PROPERTY}=$dataDir",
            "-cp",
            System.getProperty("java.class.path"),
            DesktopStorageDataDirProcess::class.java.name,
            mode,
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    }

    private fun startSecondCopy(file: Path): Process {
        val java = ProcessHandle.current().info().command()
            .orElse(Paths.get(System.getProperty("java.home"), "bin", "java").toString())
        return ProcessBuilder(
            java,
            "-cp",
            System.getProperty("java.class.path"),
            DesktopStorageSecondCopyProcess::class.java.name,
            file.toString(),
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    }

    private fun tempDirectory(prefix: String): Path =
        Files.createTempDirectory(prefix).also { directory -> directories.add(directory) }

    @AfterTest
    fun deleteTempDirectories() {
        directories.forEach { directory -> directory.toFile().deleteRecursively() }
    }

    internal companion object {
        const val SECOND_COPY_READY = "ready"
        const val KEYS_PER_COPY = 150
    }
}

/**
 * A copy of the app on its own data folder. PRINT prints the folder and saves one store there; WIPE
 * changes the store, wipes the folder like a sign-out and prints the files left.
 */
object DesktopStorageDataDirProcess {
    const val PRINT = "print"
    const val WIPE = "wipe"

    @JvmStatic
    fun main(args: Array<String>) {
        if (args[0] == WIPE) {
            DesktopStorage.store("preferences").putString("c", "3")
            DesktopStorage.flush()
            DesktopStorage.wipe()
            Files.list(DesktopStorage.rootDir).use { entries ->
                println(entries.map { it.fileName.toString() }.sorted().toList().joinToString(","))
            }
            return
        }
        println(DesktopStorage.rootDir)
        System.out.flush()
        DesktopStorage.store("preferences").putString("review", "on")
        DesktopStorage.flush()
    }
}

/** A second app process saving the same store. Started by [DesktopStorageTwoCopiesTest]. */
object DesktopStorageSecondCopyProcess {
    @JvmStatic
    fun main(args: Array<String>) {
        val store = DesktopStorage.Store(Paths.get(args[0]))
        store.getString("child_0")
        println(DesktopStorageTwoCopiesTest.SECOND_COPY_READY)
        System.out.flush()
        repeat(DesktopStorageTwoCopiesTest.KEYS_PER_COPY) { n ->
            store.putString("child_$n", "value $n")
            DesktopStorage.flush()
        }
    }
}
