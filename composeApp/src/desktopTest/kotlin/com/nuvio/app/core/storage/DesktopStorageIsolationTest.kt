package com.nuvio.app.core.storage

import com.nuvio.app.features.downloads.desktopDefaultDownloadsDir
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-183: on Linux the app data, cache and downloads folders follow XDG_CONFIG_HOME,
 * XDG_CACHE_HOME and XDG_DATA_HOME before user.home, so a machine with those set made desktop
 * tests write into the real Nuvio folders. The UI-test init script gives every test JVM its own
 * home; the folders the app resolves must lie inside it, whatever the environment says.
 * (Run it with the three variables exported to an empty folder to see the leak.)
 */
class DesktopStorageIsolationTest {
    private val isolated = System.getProperty("nuvio.test.isolatedHome") == "true"
    private val home = Paths.get(System.getProperty("user.home")).toAbsolutePath().normalize()

    @Test
    fun appDataFolderLiesInsideTheIsolatedHome() {
        if (!isolated) return
        val root = DesktopStorage.rootDir.toAbsolutePath().normalize()
        assertTrue(root.startsWith(home), "app data folder $root is outside the isolated home $home")
    }

    @Test
    fun cacheFolderLiesInsideTheIsolatedHome() {
        if (!isolated) return
        val cache = DesktopStorage.cacheDir.toAbsolutePath().normalize()
        assertTrue(cache.startsWith(home), "cache folder $cache is outside the isolated home $home")
    }

    @Test
    fun defaultDownloadsFolderLiesInsideTheIsolatedHome() {
        if (!isolated) return
        val downloads = desktopDefaultDownloadsDir(
            osName = System.getProperty("os.name").orEmpty(),
            appDataDir = DesktopStorage.rootDir.toFile(),
            xdgDataHome = System.getenv("XDG_DATA_HOME"),
            userHome = System.getProperty("user.home").orEmpty(),
        ).toPath().toAbsolutePath().normalize()
        assertTrue(downloads.startsWith(home), "downloads folder $downloads is outside the isolated home $home")
    }
}
