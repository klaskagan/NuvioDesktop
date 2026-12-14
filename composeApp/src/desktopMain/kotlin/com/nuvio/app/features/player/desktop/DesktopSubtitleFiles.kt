package com.nuvio.app.features.player.desktop

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.addons.desktopHttpClient
import com.nuvio.app.features.player.isHttpUrl
import com.nuvio.app.features.player.streamHeadersForSubtitle
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.OkHttpClient
import okhttp3.Request

/** Subtitle files are small. A larger answer is not a subtitle and is not kept. */
internal const val MAX_SUBTITLE_FILE_BYTES: Long = 20L * 1024L * 1024L

private const val MAX_SUBTITLE_REDIRECTS = 5

/** Copies older than this belong to a player that ended without cleaning up (a crash). */
private const val STALE_SUBTITLE_FOLDER_MS = 12L * 60L * 60L * 1000L

/**
 * Local copies of one player's http(s) subtitles. mpv sends the stream's headers
 * (http-header-fields) with every request it makes, whatever the host, so it is never handed a
 * subtitle URL: the file is downloaded here, with the stream's headers only for the stream's own
 * origin ([streamHeadersForSubtitle]), and mpv loads the local copy (NUVIO-BUG-139).
 * [clear] deletes the copies when playback ends.
 */
internal class DesktopSubtitleFiles(
    private val directory: () -> File = { defaultSubtitleFolder() },
    private val maxBytes: Long = MAX_SUBTITLE_FILE_BYTES,
    private val client: () -> OkHttpClient = { subtitleHttpClient },
) {
    private val copies = ConcurrentHashMap<String, CompletableFuture<File>>()

    /** Local path of each copy, to its subtitle URL, so a deleted copy can be fetched again. */
    private val originals = ConcurrentHashMap<String, String>()
    private val counter = AtomicInteger()

    @Volatile
    private var generation = 0

    /** The copy of [url], downloading it once; a failed download is tried again on the next call. */
    fun copy(url: String, streamUrl: String?, streamHeaders: Map<String, String>): CompletableFuture<File> {
        val startedIn = generation
        val result = copies.computeIfAbsent(url) {
            CompletableFuture.supplyAsync({ download(url, streamUrl, streamHeaders, startedIn) }, downloads)
        }
        result.whenComplete { _, error -> if (error != null) copies.remove(url, result) }
        return result
    }

    /** Downloads not finished yet. */
    fun downloadsRunning(): Int = copies.values.count { !it.isDone }

    /** The local path of [url] once its copy is ready, or null. */
    fun readyPath(url: String): String? =
        copies[url]?.takeIf { it.isDone && !it.isCompletedExceptionally }?.join()?.absolutePath

    /** Whether [path] is one of these copies. */
    fun isCopy(path: String): Boolean = originals.containsKey(path)

    /** The subtitle URL a copy at [path] came from, when that copy is gone. */
    fun originalOfMissingCopy(path: String): String? =
        originals[path]?.takeIf { !File(path).exists() }

    /** Deletes every copy; downloads still running are dropped when they finish. */
    fun clear() {
        generation++
        copies.clear()
        val folder = createdFolder ?: return
        folder.deleteRecursively()
    }

    @Volatile
    private var createdFolder: File? = null

    private fun folder(): File = synchronized(this) {
        createdFolder ?: directory().also { folder ->
            folder.mkdirs()
            createdFolder = folder
        }
    }

    private fun download(url: String, streamUrl: String?, streamHeaders: Map<String, String>, startedIn: Int): File {
        val target = File(folder(), "${counter.incrementAndGet()}").resolve(fileNameOf(url))
        target.parentFile.mkdirs()
        try {
            fetch(url, streamUrl, streamHeaders, target)
        } catch (error: Throwable) {
            target.parentFile.deleteRecursively()
            throw error
        }
        if (startedIn != generation) {
            target.parentFile.deleteRecursively()
            throw IOException("Playback ended before the subtitle arrived")
        }
        originals[target.absolutePath] = url
        return target
    }

    private fun fetch(url: String, streamUrl: String?, streamHeaders: Map<String, String>, target: File) {
        var current = url
        repeat(MAX_SUBTITLE_REDIRECTS + 1) {
            if (!isHttpUrl(current)) throw IOException("Subtitle address is not http(s)")
            val request = Request.Builder().url(current).get().apply {
                // Decided again for each redirect, so a redirect never takes the headers elsewhere.
                streamHeadersForSubtitle(current, streamUrl, streamHeaders).forEach { (name, value) -> header(name, value) }
            }.build()
            client().newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    current = response.header("Location")?.let { response.request.url.resolve(it)?.toString() }
                        ?: throw IOException("Subtitle redirect without a location")
                    return@repeat
                }
                if (!response.isSuccessful) throw IOException("Subtitle download failed: HTTP ${response.code}")
                val body = response.body ?: throw IOException("Subtitle download returned no body")
                if (body.contentLength() > maxBytes) throw IOException("Subtitle file is too large")
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) throw IOException("Subtitle file is too large")
                            output.write(buffer, 0, read)
                        }
                    }
                }
                return
            }
        }
        throw IOException("Too many subtitle redirects")
    }

    private companion object {
        val downloads = Executors.newCachedThreadPool { task ->
            Thread(task, "nuvio-subtitle-download").apply { isDaemon = true }
        }

        /** No redirects (each hop is checked above) and no HTTP cache (copies stay in their folder). */
        val subtitleHttpClient: OkHttpClient by lazy {
            desktopHttpClient.newBuilder()
                .cache(null)
                .followRedirects(false)
                .followSslRedirects(false)
                .callTimeout(60, TimeUnit.SECONDS)
                .build()
        }

        val WINDOWS_DEVICE_NAMES = setOf("CON", "PRN", "AUX", "NUL")

        private val staleFoldersCleared = java.util.concurrent.atomic.AtomicBoolean(false)

        fun defaultSubtitleFolder(): File {
            val root = DesktopStorage.cacheDir.resolve("player-subtitles").toFile()
            if (staleFoldersCleared.compareAndSet(false, true)) {
                val cutoff = System.currentTimeMillis() - STALE_SUBTITLE_FOLDER_MS
                root.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
            }
            return File(root, UUID.randomUUID().toString())
        }

        /**
         * mpv names an external track after its file, so the copy keeps the URL's file name, which
         * is also the format hint (.srt, .ass, .vtt) the URL gave mpv before.
         */
        fun fileNameOf(url: String): String {
            val path = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
            val decoded = runCatching { java.net.URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
            val safe = decoded.filter { it.isLetterOrDigit() || it in "._- " }.trim('.', ' ').take(80)
            // Windows refuses these device names as file names, with any extension.
            val reserved = safe.substringBefore('.').uppercase().let { it in WINDOWS_DEVICE_NAMES || Regex("(COM|LPT)[0-9]").matches(it) }
            return when {
                safe.isEmpty() -> "subtitle"
                reserved -> "_$safe"
                else -> safe
            }
        }
    }
}
