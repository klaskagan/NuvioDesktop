package com.nuvio.app.features.player

import androidx.compose.ui.awt.ComposeWindow
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.player.desktop.DesktopPlayerPictureInPicture
import com.nuvio.app.features.player.desktop.NativePlayerBridge
import com.nuvio.app.features.player.desktop.NativePlayerController
import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.io.PrintStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import javax.swing.SwingUtilities
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Opens the real movie screen on a video whose sound starts at 0:00 and checks that mpv stays on
 * its first frame until the page's opening is gone (NUVIO-BUG-50). The page reports the moment its
 * opening has faded out (a probe script), and the test compares it with the moment the position
 * starts to move. mpv is unpaused a little earlier: its audio output needs about 0.3 s before the
 * first sample is audible, and the picture waits for it on the first frame.
 * Opt-in: it opens a real window and plays sound. What is audible can only be measured with a
 * microphone: `scripts/tests/held-start-sound.sh` runs this test on a stepped tone and records it
 * (NUVIO_HELD_START_MEDIA, NUVIO_HELD_START_WATCH_SECONDS).
 * `NUVIO_PLAYER_LIVE_TEST=1 scripts/gradle-locked.sh :composeApp:desktopTest --tests '*HeldStartLiveTest'`
 */
class HeldStartLiveTest {
    private data class Sample(val atMs: Long, val mpvPaused: String, val avSync: String, val timePos: Double, val loading: Boolean, val reportedPaused: Boolean, val reportedMs: Long)

    private val file = File(System.getenv("NUVIO_HELD_START_MEDIA") ?: "../testFixtures/subtitles/video.mp4").absoluteFile

    @Test fun localFileFromTheStart() = run("file", file.toURI().toString(), 0L)

    @Test fun httpStreamFromTheStart() = served { url -> run("http", url, 0L) }

    @Test fun httpStreamResumed() = served { url -> run("http-resume", url, 8_000L) }

    /** Continue watching resumes by a share of the length: the file opens at 0:00 and the player seeks, still held. */
    @Test fun httpStreamResumedByProgress() = served { url -> run("http-resume-seek", url, 0L, progress = 0.4f) }

    /**
     * Seeks mid-playback (NUVIO-BUG-52): plays from 0:00, and once the position passes 3 s seeks to
     * NUVIO_SEEK_TO_MS (default 10 000). `scripts/tests/seek-sound.sh` records what is heard after it.
     */
    @Test fun localFileSeekMidPlayback() = run("file-seek", file.toURI().toString(), 0L, seekToMs = System.getenv("NUVIO_SEEK_TO_MS")?.toLongOrNull() ?: 10_000L)

    /** Serves the file with range support in small throttled chunks, like a remote stream. */
    private fun served(block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/video.mp4") { request ->
                runCatching {
                    val length = file.length()
                    val range = request.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.split("-")
                    val from = range?.getOrNull(0)?.toLongOrNull() ?: 0L
                    val to = range?.getOrNull(1)?.toLongOrNull() ?: (length - 1)
                    request.responseHeaders.add("Accept-Ranges", "bytes")
                    request.responseHeaders.add("Content-Type", "video/mp4")
                    if (range != null) request.responseHeaders.add("Content-Range", "bytes $from-$to/$length")
                    request.sendResponseHeaders(if (range != null) 206 else 200, to - from + 1)
                    RandomAccessFile(file, "r").use { input ->
                        input.seek(from)
                        val buffer = ByteArray(32 * 1024)
                        var left = to - from + 1
                        request.responseBody.use { output ->
                            while (left > 0) {
                                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                left -= read
                                Thread.sleep(8)
                            }
                        }
                    }
                }
                request.close()
            }
            start()
        }
        try { block("http://127.0.0.1:${server.address.port}/video.mp4") } finally { server.stop(0) }
    }

    private fun run(label: String, sourceUrl: String, initialPositionMs: Long, progress: Float? = null, seekToMs: Long? = null) {
        assumeTrue(System.getenv("NUVIO_PLAYER_LIVE_TEST") == "1")
        com.nuvio.app.features.player.desktop.DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        check(java.lang.Boolean.getBoolean("nuvio.test.isolatedHome"))
        check(file.isFile)
        MoviePlayerControlsFixture.seedMetadata()
        // The probe events come back through the controller's debug log, which only prints some event types ("speed" is one).
        val captured = ByteArrayOutputStream()
        val originalOut = System.out
        System.setOut(PrintStream(object : OutputStream() {
            override fun write(b: Int) { synchronized(captured) { captured.write(b) }; originalOut.write(b) }
            override fun write(b: ByteArray, off: Int, len: Int) { synchronized(captured) { captured.write(b, off, len) }; originalOut.write(b, off, len) }
        }, true))
        lateinit var window: ComposeWindow
        SwingUtilities.invokeAndWait {
            window = ComposeWindow().apply {
                setSize(1100, 750)
                setContent {
                    AppEnvironment {
                        PlayerScreen(
                            profileId = ProfileRepository.activeProfileId,
                            title = "Movie controls regression", sourceUrl = sourceUrl,
                            providerName = "Local fixture", streamTitle = "Ordinary MP4", streamSubtitle = null,
                            parentMetaId = "movie-controls-fixture", parentMetaType = "movie", contentType = "movie",
                            initialPositionMs = initialPositionMs,
                            initialProgressFraction = progress,
                            onBack = { release -> release({}, {}) },
                        )
                    }
                }
                isVisible = true
            }
        }
        try {
            val field = DesktopPlayerPictureInPicture.javaClass.getDeclaredField("controller").apply { isAccessible = true }
            val samples = mutableListOf<Sample>()
            val deadline = System.nanoTime() + 20_000_000_000L
            var lastProbeInjectAt = 0L
            var seekIssuedAt: Long? = null
            val startSeconds = if (progress != null) 20.0 * progress else initialPositionMs / 1000.0
            while (System.nanoTime() < deadline) {
                val controller = field.get(DesktopPlayerPictureInPicture) as? NativePlayerController
                val handle = controller?.let { it.javaClass.getDeclaredField("handle").apply { isAccessible = true }.getLong(it) } ?: 0L
                if (handle != 0L) {
                    val now = System.currentTimeMillis()
                    if (now - lastProbeInjectAt > 150) {
                        lastProbeInjectAt = now
                        val target = handle
                        SwingUtilities.invokeLater { runCatching { NativePlayerBridge.evaluateControlsScript(target, PROBE) } }
                    }
                    samples += Sample(
                        atMs = now % CLOCK,
                        mpvPaused = NativePlayerBridge.qualityProperty(handle, false, "pause"),
                        avSync = NativePlayerBridge.qualityProperty(handle, false, "avsync"),
                        timePos = NativePlayerBridge.qualityProperty(handle, false, "time-pos").toDoubleOrNull() ?: -1.0,
                        loading = NativePlayerBridge.isLoading(handle),
                        reportedPaused = NativePlayerBridge.isPaused(handle),
                        reportedMs = NativePlayerBridge.positionMs(handle),
                    )
                    if (seekToMs != null) {
                        if (seekIssuedAt == null && samples.last().timePos > 3.0) {
                            seekIssuedAt = System.currentTimeMillis() % CLOCK
                            NativePlayerBridge.seekTo(handle, seekToMs)
                        }
                        if (seekIssuedAt != null && samples.last().timePos > seekToMs / 1000.0 + 3.0) break
                    } else if (samples.last().timePos > startSeconds + (System.getenv("NUVIO_HELD_START_WATCH_SECONDS")?.toDoubleOrNull() ?: 2.5)) break
                }
                Thread.sleep(10)
            }
            Thread.sleep(300)
            val log = synchronized(captured) { captured.toString() }
            fun probe(type: String) = Regex("""type=$type value=([0-9.E]+)""").find(log)?.groupValues?.get(1)?.toDouble()?.toLong()
            val openingSeenAt = probe("probeSpeedOpeningSeen")
            val fadeStartedAt = probe("probeSpeedOpeningFading")
            val openingGoneAt = probe("probeSpeedOpeningGone")
            check(samples.any { it.timePos > startSeconds + 1.0 }) { "$label: playback never started" }
            val held = samples.filter { it.mpvPaused == "yes" }
            check(held.size > 5) { "$label: the start was never held" }
            check(held.none { it.reportedPaused }) { "$label: a held start must report as playing" }
            val heldMs = held.maxOf { (it.timePos * 1000).toLong() }
            val reportedHeldMax = held.maxOf { it.reportedMs }
            val readyAt = held.firstOrNull { !it.loading }?.atMs
            val lastHeldAt = held.last().atMs
            val playingAt = samples.first { it.mpvPaused != "yes" }.atMs
            val movingAt = samples.first { it.mpvPaused != "yes" && it.timePos * 1000 > heldMs + 100 }.atMs // past the two frames mpv shows before it knows the audio delay
            println(
                "[HeldStartLive] $label: opening seen=${openingSeenAt != null}, first frame ready at ${readyAt?.minus(playingAt)} ms, " +
                    "fade started at ${fadeStartedAt?.minus(playingAt)} ms, opening gone at ${openingGoneAt?.minus(playingAt)} ms, " +
                    "position moving at ${movingAt - playingAt} ms, " +
                    "relative to mpv being unpaused (last seen paused at ${lastHeldAt - playingAt} ms). " +
                    "Held on $heldMs ms, reported at most $reportedHeldMax ms while held.",
            )
            samples.firstOrNull { it.timePos >= 5.0 }?.let { println("[HeldStartLive] $label position 5.0 s reached ${it.atMs - playingAt} ms after unpause (position ${(it.timePos * 1000).toLong()})") }
            println("[HeldStartLive] $label timeline (ms after unpause=position ms, av): " + samples.filter { it.atMs >= playingAt && it.atMs - playingAt < 1500 }
                .filterIndexed { index, _ -> index % 4 == 0 }.joinToString(" ") { "${it.atMs - playingAt}=${(it.timePos * 1000).toLong()}/${it.avSync}" })
            seekIssuedAt?.let { at ->
                val target = seekToMs!! / 1000.0
                val after = samples.filter { it.atMs >= at }
                val landed = after.firstOrNull { it.timePos >= target - 0.05 && it.timePos < target + 1.0 }
                val moving = after.firstOrNull { it.timePos > target + 0.1 && it.timePos < target + 1.0 }
                println("[HeldStartLive] $label seek to ${seekToMs} ms issued, landed at ${landed?.atMs?.minus(at)} ms, position moving at ${moving?.atMs?.minus(at)} ms after it")
                println("[HeldStartLive] $label seek timeline (ms after seek=position ms, av, paused): " + after.filter { it.atMs - at < 1500 }
                    .filterIndexed { index, _ -> index % 3 == 0 }.joinToString(" ") { "${it.atMs - at}=${(it.timePos * 1000).toLong()}/${it.avSync}/${it.mpvPaused}" })
                samples.firstOrNull { it.atMs >= at && it.timePos >= target + 1.0 }?.let { println("[HeldStartLive] $label position ${target + 1.0} s reached ${it.atMs - at} ms after the seek") }
            }
            check(reportedHeldMax <= maxOf(heldMs, (startSeconds * 1000).toLong()) + 20) { "$label: a held start reported progress: $reportedHeldMax ms with mpv on $heldMs ms" }
            checkNotNull(openingGoneAt) { "$label: the page never reported its opening gone" }
            // The picture was still on its first frame when the opening was gone. 80 ms: the sampling steps on
            // both sides, and "gone" is read at under 3 % opacity, a few frames after it stops being visible.
            check(movingAt >= openingGoneAt - 80) {
                "$label: the picture moved ${openingGoneAt - movingAt} ms before the opening was gone"
            }
            check(movingAt - openingGoneAt <= 600) { "$label: the picture moved ${movingAt - openingGoneAt} ms after the opening was gone" }
        } finally {
            System.setOut(originalOut)
            SwingUtilities.invokeAndWait { window.dispose() }
            Thread.sleep(1_500)
        }
    }

    private companion object {
        const val CLOCK = 10_000_000L

        // Reports, once each, when the opening is first seen opaque, starts to fade, and is gone.
        val PROBE = """
            (() => {
              if (window.__heldStartProbe) return;
              window.__heldStartProbe = true;
              const post = (type) => window.webkit.messageHandlers.player.postMessage({ type, value: Date.now() % $CLOCK });
              const overlay = document.getElementById("openingOverlay");
              let seen = false, fading = false, gone = false;
              const opacity = () => overlay.hidden ? 0 : Number(getComputedStyle(overlay).opacity);
              const tick = () => {
                const value = opacity();
                if (!seen && value > 0.95) { seen = true; post("probeSpeedOpeningSeen"); }
                if (seen && !fading && value < 0.95) { fading = true; post("probeSpeedOpeningFading"); }
                if (!gone && value < 0.03 && (seen || !overlay.classList.contains("visible"))) { gone = true; post("probeSpeedOpeningGone"); }
                if (!gone) setTimeout(tick, 5);
              };
              tick();
            })();
        """.trimIndent()
    }
}
