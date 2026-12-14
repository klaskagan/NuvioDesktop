package com.nuvio.app.core.storage

import java.nio.file.Files
import java.nio.file.attribute.FileTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class DesktopStorageTest {
    @Test
    fun unchanged_operations_do_not_rewrite_the_store() {
        val directory = Files.createTempDirectory("desktop-storage-test")
        val file = directory.resolve("preferences.properties")
        try {
            val store = DesktopStorage.Store(file)
            store.putString("key", "value")
            DesktopStorage.flush()
            val sentinel = FileTime.fromMillis(1_000L)
            Files.setLastModifiedTime(file, sentinel)

            store.putString("key", "value")
            store.remove("missing")
            store.removeAll(listOf("also-missing"))
            DesktopStorage.flush()

            assertEquals(sentinel, Files.getLastModifiedTime(file))

            store.putString("key", "updated")
            DesktopStorage.flush()

            assertNotEquals(sentinel, Files.getLastModifiedTime(file))
        } finally {
            // Also removes the store's lock file (NUVIO-BUG-136).
            directory.toFile().deleteRecursively()
        }
    }
}
