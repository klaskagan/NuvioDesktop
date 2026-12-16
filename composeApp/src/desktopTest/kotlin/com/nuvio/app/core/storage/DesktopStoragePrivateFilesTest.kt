package com.nuvio.app.core.storage

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-146: the desktop data folder and every store file in it, which hold account tokens
 * and keys, are readable only by the current user (folder 0700, files 0600), including the
 * temporary file a save writes first. Folders and files made by an older version are tightened
 * when the data folder is first used.
 */
class DesktopStoragePrivateFilesTest {
    private val directories = mutableListOf<Path>()

    @Test
    fun the_data_folder_and_a_saved_store_file_are_readable_only_by_the_owner() {
        val store = DesktopStorage.store("private_files_check")
        store.putString("token", "FAKE-VALUE")
        DesktopStorage.flush()
        val file = DesktopStorage.rootDir.resolve("private_files_check.properties")
        try {
            assertEquals("rwx------", mode(DesktopStorage.rootDir), "data folder mode")
            assertEquals("rw-------", mode(file), "store file mode")
        } finally {
            store.remove("token")
            DesktopStorage.flush()
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun a_store_save_writes_into_a_temporary_file_that_is_already_owner_only() {
        val directory = tempDirectory("desktop-storage-private-temp")
        val file = directory.resolve("nuvio_trakt_auth.properties")
        val temporaryModes = mutableListOf<String>()
        privateWrite(file) { output ->
            directory.listDirectoryEntries()
                .filter { it.name.endsWith(".tmp") }
                .forEach { temporaryModes += mode(it) }
            output.write("token=FAKE-VALUE\n".toByteArray())
        }
        assertEquals(listOf("rw-------"), temporaryModes, "temporary file mode while the content is written")
        assertEquals("rw-------", mode(file), "saved file mode")
    }

    @Test
    fun an_existing_open_data_folder_and_its_files_are_tightened() {
        val directory = tempDirectory("desktop-storage-private-existing")
        Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwxr-xr-x"))
        val storeFile = directory.resolve("server_credentials.properties")
        Files.writeString(storeFile, "token=FAKE-VALUE\n")
        Files.setPosixFilePermissions(storeFile, PosixFilePermissions.fromString("rw-r--r--"))
        val subFolder = Files.createDirectory(directory.resolve("downloads"))
        Files.setPosixFilePermissions(subFolder, PosixFilePermissions.fromString("rwxr-xr-x"))

        DesktopStorage.prepareDataFolder(directory)

        assertEquals("rwx------", mode(directory), "data folder mode")
        assertEquals("rw-------", mode(storeFile), "existing store file mode")
        assertEquals("rwxr-xr-x", mode(subFolder), "sub-folders are left as they are")
        assertTrue(Files.readString(storeFile).contains("FAKE-VALUE"), "content is kept")
    }

    private fun mode(path: Path): String = PosixFilePermissions.toString(Files.getPosixFilePermissions(path))

    private fun tempDirectory(prefix: String): Path =
        Files.createTempDirectory(prefix).also { directories.add(it) }

    @AfterTest
    fun deleteTempDirectories() {
        directories.forEach { it.toFile().deleteRecursively() }
    }
}
