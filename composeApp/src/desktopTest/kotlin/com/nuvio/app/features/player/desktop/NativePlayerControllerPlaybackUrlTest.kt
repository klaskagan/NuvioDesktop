package com.nuvio.app.features.player.desktop

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.downloads.DownloadsPlatformDownloader
import com.nuvio.app.features.player.ExternalPlayerOpenResult
import com.nuvio.app.features.player.ExternalPlayerPlatform
import com.nuvio.app.features.player.ExternalPlayerPlaybackRequest
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-140: mpv and FFmpeg open much more than web streams (local files, edl:// and av://
 * sources, network shares). A source or subtitle from an addon reaches mpv only when it is an
 * http(s) address or a file inside the app's own folders (downloads, app cache).
 */
class NativePlayerControllerPlaybackUrlTest {
    private val controllers = mutableListOf<NativePlayerController>()
    private val cleanup = mutableListOf<File>()

    @BeforeTest
    fun isolatedHome() {
        // These tests write into the downloads and cache folders of the isolated test profile.
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
    }

    @AfterTest
    fun tearDown() {
        controllers.forEach { runCatching { it.dispose() } }
        cleanup.forEach { it.deleteRecursively() }
    }

    @Test
    fun sourcesOutsideTheWebAndTheAppFoldersNeverReachThePlayer() {
        val outside = Files.createTempDirectory("nuvio-outside").toFile().also { cleanup += it }
        val outsideFile = File(outside, "a.mkv").apply { writeText("x") }
        REFUSED_SOURCES.plus(outsideFile.toURI().toString()).plus(outsideFile.absolutePath).forEach { source ->
            val attempt = attempt(source)
            assertNotNull(attempt.errors.poll(5, TimeUnit.SECONDS), "no playback error for $source")
            flushSwing()
            assertTrue(attempt.created.isEmpty(), "the player was handed $source")
        }
    }

    @Test
    fun aSeparateAudioTrackOutsideTheWebAndTheAppFoldersNeverReachesThePlayer() {
        val attempt = attempt("https://media.example/video.mp4", audio = "file:///etc/hosts")
        assertNotNull(attempt.errors.poll(5, TimeUnit.SECONDS))
        flushSwing()
        assertTrue(attempt.created.isEmpty(), "the player was handed a local audio track")
    }

    @Test
    fun webStreamsAndTheAppsOwnFilesStillReachThePlayer() {
        val download = File(DownloadsPlatformDownloader.defaultDownloadsDir, "Movie (2024).mkv").apply { writeText("x") }
        cleanup += download
        val cached = DesktopStorage.cacheDir.resolve("nuvio-engine").toFile().apply { mkdirs() }.let { File(it, "part.mkv") }
            .apply { writeText("x") }
        cleanup += cached
        listOf(
            "https://media.example/video.mp4",
            "http://192.168.1.20:32400/library/parts/1/file.mkv?X-Plex-Token=t",
            "https://cdn.example/master.m3u8",
            "https://cdn.example/manifest.mpd",
            "http://127.0.0.1:11470/abcdef/0",
            "http://localhost:8080/trailer/video",
            download.toURI().toString(),
            download.absolutePath,
            cached.toURI().toString(),
        ).forEach { source ->
            val attempt = attempt(source)
            assertEquals(source.toPlayerSource(), attempt.created.poll(5, TimeUnit.SECONDS), "the player was not handed $source")
        }
        val withAudio = attempt("https://media.example/video.mp4", audio = "https://media.example/audio.m4a")
        assertEquals(
            nativePlaybackUrl("https://media.example/video.mp4", "https://media.example/audio.m4a"),
            withAudio.created.poll(5, TimeUnit.SECONDS),
        )
    }

    @Test
    fun aLinkInTheDownloadsFolderThatLeadsOutsideItIsRefused() {
        val outside = Files.createTempDirectory("nuvio-outside").toFile().also { cleanup += it }
        val target = File(outside, "private.mkv").apply { writeText("x") }
        val link = File(DownloadsPlatformDownloader.defaultDownloadsDir, "linked.mkv").also { cleanup += it }
        link.delete()
        val downloads = DownloadsPlatformDownloader.defaultDownloadsDir
        val dotted = File(downloads, downloads.toPath().relativize(target.toPath()).toString())
        // Creating a link needs extra rights on Windows; the ".." case runs either way.
        val linked = runCatching { Files.createSymbolicLink(link.toPath(), target.toPath()) }.isSuccess

        (if (linked) listOf(link.toURI().toString(), link.absolutePath) else emptyList()).plus(dotted.path).forEach { source ->
            val attempt = attempt(source)
            assertNotNull(attempt.errors.poll(5, TimeUnit.SECONDS), "no playback error for $source")
            flushSwing()
            assertTrue(attempt.created.isEmpty(), "the player was handed $source")
        }
    }

    @Test
    fun subtitlesOutsideTheWebAndTheAppFoldersAreNotAdded() {
        val added = CopyOnWriteArrayList<String>()
        val controller = playingController(added)
        REFUSED_SOURCES.forEach { subtitle ->
            controller.setSubtitleUri(subtitle)
        }
        flushSwing()
        assertTrue(added.isEmpty(), "subtitles reached the player: $added")
    }

    @Test
    fun subtitlesInTheAppsOwnFoldersAreStillAdded() {
        val added = CopyOnWriteArrayList<String>()
        val controller = playingController(added)
        val downloaded = File(DownloadsPlatformDownloader.defaultDownloadsDir, "Movie.mkv.subtitles").apply { mkdirs() }
            .let { File(it, "en.srt") }.apply { writeText("1") }
        cleanup += downloaded.parentFile
        val retimed = DesktopStorage.cacheDir.resolve("subtitles").toFile().apply { mkdirs() }.let { File(it, "sync-en.srt") }
            .apply { writeText("1") }
        cleanup += retimed

        controller.setSubtitleUri(downloaded.toURI().toString())
        controller.setSubtitleUri(retimed.absolutePath)
        flushSwing()

        assertEquals(listOf(downloaded.toURI().toString(), retimed.absolutePath), added.toList())
    }

    @Test
    fun aRefusedSourceStopsThePreviousOneLikeAFailingSource() {
        val disposed = LinkedBlockingQueue<Long>()
        val errors = LinkedBlockingQueue<String>()
        val controller = NativePlayerController(
            host = NativePlayerHost(),
            nativeCreate = { _, _, _, _, _, _, _, _, _, _ -> error("native create must not run in this test") },
            nativeDispose = { disposed.add(it) },
            isHostDisplayable = { false },
        )
        controllers += controller
        controller.attach("https://media.example/video.mkv", emptyMap(), true, 0L, 1, false, onError = {})
        controller.javaClass.getDeclaredField("handle").also { field ->
            field.isAccessible = true
            field.setLong(controller, 42L)
        }

        controller.attach("edl://%10%/etc/hosts", emptyMap(), true, 0L, 1, false, onError = { errors.add(it ?: "") })

        assertEquals(42L, disposed.poll(5, TimeUnit.SECONDS), "the previous source kept playing")
        assertTrue(errors.poll(5, TimeUnit.SECONDS)?.isNotBlank() == true, "no playback error")
        controller.retry()
        flushSwing()
        assertTrue(disposed.isEmpty())
    }

    @Test
    fun theLocalFolderRuleReadsFileUrlsAndPathsTheWayThePlayerDoes() {
        val folder = Files.createTempDirectory("nuvio-app-folder").toFile().also { cleanup += it }
        val inside = File(folder, "Movie 1.mkv").apply { writeText("x") }
        val folders = { listOf(folder) }
        assertTrue(isAllowedPlaybackUrl(inside.toURI().toString(), folders))
        assertTrue(isAllowedPlaybackUrl(inside.toURI().toString().replaceFirst("file:", "FILE:"), folders))
        assertTrue(isAllowedPlaybackUrl(inside.absolutePath, folders))
        assertTrue(isAllowedPlaybackUrl(File(folder, "not-there-yet.mkv").absolutePath, folders))
        listOf(
            inside.toURI().toString() + "?x=1",
            "file://localhost" + inside.absolutePath,
            folder.absolutePath + "-other/a.mkv",
            "",
            " " + inside.absolutePath,
        ).forEach { assertFalse(isAllowedPlaybackUrl(it, folders), it) }
        assertFalse(isAllowedPlaybackUrl(inside.absolutePath) { emptyList() })
        assertFalse(isAllowedPlaybackUrl(inside.absolutePath) { listOf(File("relative")) })
    }

    @Test
    fun theExternalPlayerIsNotHandedAnAddressTheBuiltInPlayerRefuses() {
        // Refused before the system opener is reached, so nothing is opened on the test machine.
        REFUSED_SOURCES.forEach { source ->
            val request = ExternalPlayerPlaybackRequest(
                sourceUrl = source, title = "Fixture", sourceHeaders = emptyMap(),
            )
            assertEquals(ExternalPlayerOpenResult.Failed, ExternalPlayerPlatform.open(request, null), source)
        }
    }

    @Test
    fun theExternalPlayerIsNotHandedAFileFromTheDownloadsFolder() {
        // The system opener runs programs, so it takes web links only, not the app's own files.
        // Refused before the opener is reached, so nothing is opened on the test machine.
        val download = File(DownloadsPlatformDownloader.defaultDownloadsDir, "Movie (2024).mkv").apply { writeText("x") }
        cleanup += download
        listOf(download.toURI().toString(), download.absolutePath).forEach { source ->
            val request = ExternalPlayerPlaybackRequest(
                sourceUrl = source, title = "Fixture", sourceHeaders = emptyMap(),
            )
            assertEquals(ExternalPlayerOpenResult.Failed, ExternalPlayerPlatform.open(request, null), source)
        }
    }

    private class Attempt {
        val created = LinkedBlockingQueue<String>()
        val errors = LinkedBlockingQueue<String>()
    }

    private fun attempt(source: String, audio: String? = null): Attempt {
        val attempt = Attempt()
        val controller = NativePlayerController(
            host = NativePlayerHost(),
            nativeCreate = { _, created, _, _, _, _, _, _, _, _ ->
                attempt.created.add(created)
                error("fixture create stopped before native initialization")
            },
            nativeDispose = {},
            isHostDisplayable = { true },
            resolveHostView = { 123L },
        )
        controllers += controller
        controller.attach(
            sourceUrl = source,
            sourceAudioUrl = audio,
            sourceHeaders = emptyMap(),
            playWhenReady = true,
            initialPositionMs = 0L,
            decoderPriority = 1,
            nvidiaRtxSuperResolutionEnabled = false,
            onError = { message -> attempt.errors.add(message ?: "") },
        )
        return attempt
    }

    private fun playingController(added: MutableList<String>): NativePlayerController {
        val controller = NativePlayerController(
            host = NativePlayerHost(),
            nativeCreate = { _, _, _, _, _, _, _, _, _, _ -> error("native create must not run in this test") },
            nativeDispose = {},
            isHostDisplayable = { false },
            nativeAddSubtitle = { _, location -> added += location },
            nativeClearExternalSubtitles = {},
        )
        controllers += controller
        controller.attach(
            sourceUrl = "https://media.example/video.mkv",
            sourceHeaders = emptyMap(),
            playWhenReady = true,
            initialPositionMs = 0L,
            decoderPriority = 1,
            nvidiaRtxSuperResolutionEnabled = false,
            onError = {},
        )
        controller.javaClass.getDeclaredField("handle").also { field ->
            field.isAccessible = true
            field.setLong(controller, 42L)
        }
        return controller
    }

    /** What the controller hands mpv for a source: local files as plain paths. */
    private fun String.toPlayerSource(): String =
        if (startsWith("file:")) File(java.net.URI(this)).absolutePath else this

    private fun flushSwing() {
        repeat(2) { SwingUtilities.invokeAndWait {} }
    }

    private companion object {
        val REFUSED_SOURCES = listOf(
            "file:///etc/hosts",
            "file://203.0.113.7/share/a.mkv",
            "file:////203.0.113.7/share/a.mkv",
            "edl://%10%/etc/hosts",
            "av://lavfi:testsrc",
            "av://v4l2:/dev/video0",
            "\\\\203.0.113.7\\share\\a.mkv",
            "//203.0.113.7/share/a.mkv",
            "smb://203.0.113.7/share/a.mkv",
            "ytdl://fixture-id",
            "memory://fixture",
            "/etc/hosts",
            "--script=/tmp/x.lua",
            "relative/video.mkv",
        )
    }
}
