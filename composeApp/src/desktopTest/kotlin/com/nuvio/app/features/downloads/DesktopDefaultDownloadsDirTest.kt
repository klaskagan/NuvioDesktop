package com.nuvio.app.features.downloads

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-88: Linux downloads go to the XDG data folder, not ~/.config. */
class DesktopDefaultDownloadsDirTest {
    private val appData = Files.createTempDirectory("nuvio-app").toFile()

    @Test
    fun linuxUsesTheDataFolder() {
        assertEquals(File("/x/data/nuvio/downloads"), desktopDefaultDownloadsDir("Linux", appData, "/x/data", "/home/u"))
        assertEquals(File("/home/u/.local/share/nuvio/downloads"), desktopDefaultDownloadsDir("Linux", appData, null, "/home/u"))
    }

    @Test
    fun linuxKeepsAnOldFolderThatHoldsDownloads() {
        File(appData, "downloads").mkdirs()
        assertEquals(File("/home/u/.local/share/nuvio/downloads"), desktopDefaultDownloadsDir("Linux", appData, "", "/home/u"))
        File(appData, "downloads/film.mp4").writeText("x")
        assertEquals(File(appData, "downloads"), desktopDefaultDownloadsDir("Linux", appData, "", "/home/u"))
    }

    @Test
    fun macAndWindowsKeepTheAppFolder() {
        assertEquals(File(appData, "downloads"), desktopDefaultDownloadsDir("Mac OS X", appData, null, "/Users/u"))
        assertEquals(File(appData, "downloads"), desktopDefaultDownloadsDir("Windows 11", appData, null, "C:/Users/u"))
    }
}
