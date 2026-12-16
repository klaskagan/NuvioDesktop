package com.nuvio.app.features.player.desktop

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.downloads.DownloadsFolder
import com.nuvio.app.features.downloads.DownloadsPlatformDownloader
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.player.isHttpUrl
import java.io.File
import java.net.URI

/**
 * The folders whose files the desktop player may open: the downloads folders (the current one,
 * the default one and each one a download was saved to) and the app cache (subtitle copies,
 * retimed subtitles, the torrent engine's files).
 */
internal object DesktopPlaybackLocations {
    /** Folders a test plays its own media fixtures from. Nothing in the app sets this. */
    @Volatile
    internal var testFolders: List<File> = emptyList()

    fun appFolders(): List<File> = buildList {
        add(DesktopStorage.cacheDir.toFile())
        add(DownloadsPlatformDownloader.defaultDownloadsDir)
        add(File(DownloadsFolder.currentPath()))
        DownloadsRepository.uiState.value.items.forEach { item ->
            item.downloadDirectory?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
        }
        addAll(testFolders)
    }
}

/**
 * Whether the player may open [location] as a source or subtitle (NUVIO-BUG-140). mpv and FFmpeg
 * open far more than web streams: local paths, edl:// and av:// sources, network shares. Sources
 * and subtitles come from addons, so only these reach mpv:
 * - an http(s) address: web streams, debrid links, media servers, HLS and DASH, and the app's
 *   own loopback servers (torrent engine, trailer proxy, local hand-off);
 * - a file inside one of [folders], as a file: URL without a host or as an absolute path.
 *
 * The path is compared with the folders as written first, so a path outside them (a network
 * share, for one) is refused without being touched: on Windows even a lookup of a share's path
 * connects to its host. Only then are both resolved on disk, so a link or ".." inside a folder
 * cannot lead out of it.
 */
internal fun isAllowedPlaybackUrl(
    location: String,
    folders: () -> List<File> = DesktopPlaybackLocations::appFolders,
): Boolean {
    if (isHttpUrl(location)) return true
    val file = localFileOf(location) ?: return false
    val path = runCatching { file.toPath().normalize() }.getOrNull() ?: return false
    val roots = runCatching { folders() }.getOrDefault(emptyList()).filter { it.isAbsolute }
    if (roots.none { root -> runCatching { path.startsWith(root.toPath().normalize()) }.getOrDefault(false) }) return false
    val real = runCatching { file.canonicalFile.toPath() }.getOrNull() ?: return false
    return roots.any { root ->
        runCatching { real.startsWith(root.canonicalFile.toPath()) }.getOrDefault(false)
    }
}

/** A local file named by [location], or null for anything else (a host, another scheme, a relative path). */
private fun localFileOf(location: String): File? {
    if (location.startsWith("file:", ignoreCase = true)) {
        val uri = runCatching { URI(location) }.getOrNull() ?: return null
        if (!uri.rawAuthority.isNullOrEmpty()) return null
        return runCatching { File(uri) }.getOrNull()?.takeIf { it.isAbsolute }
    }
    return File(location).takeIf { it.isAbsolute }
}
