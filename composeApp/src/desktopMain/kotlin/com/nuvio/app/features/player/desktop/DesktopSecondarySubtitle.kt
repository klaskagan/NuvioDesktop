package com.nuvio.app.features.player.desktop

import co.touchlab.kermit.Logger
import com.nuvio.app.features.player.SecondarySubtitleSource
import com.nuvio.app.features.player.isHttpUrl
import com.nuvio.app.features.player.readQualityTracks
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Two subtitles: mpv decodes the second track (secondary-sid) with its own drawing hidden, and the
 * controls draw its text above the main subtitle, smaller and in a quieter colour.
 *
 * The text is read [ACTIVE_PASS_MS] apart only while the video plays and is on screen; otherwise a
 * pass runs [IDLE_PASS_MS] apart, which is enough to follow a seek or a track change while paused.
 * A file that can't be downloaded or loaded is given up after [MAX_TRIES] tries (NUVIO-BUG-157).
 */
internal class DesktopSecondarySubtitle(
    private val player: Player,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val schedule: (delayMs: Long, pass: () -> Unit) -> Future<*> = { delayMs, pass ->
        passes.schedule(pass, delayMs, TimeUnit.MILLISECONDS)
    },
) {
    /** What the second subtitle needs from the player that shows it. */
    interface Player {
        /** The live mpv handle, or 0 while there is none or it is being released. */
        val handle: Long

        /** False while the picture can't be seen (the window is minimized). */
        val isOnScreen: Boolean

        fun get(property: String): String
        fun set(property: String, value: String): Boolean
        fun command(vararg args: String): Boolean

        /** Whether mpv may load [location], which is not a web address. */
        fun isAllowedLocalFile(location: String): Boolean

        /** The local copy of a web subtitle once it is downloaded, or null. */
        fun readyCopy(url: String): String?

        /** Downloads the local copy of a web subtitle in the background. */
        fun requestCopy(url: String): Future<*>

        /** Draws [text] above a main subtitle of [mainLines] lines. Empty text clears it. */
        fun show(handle: Long, text: String, mainLines: Int)
    }

    private val lock = Any()

    @Volatile
    var source: SecondarySubtitleSource? = null
        private set

    /** mpv id of the track shown as the second subtitle, or -1. */
    @Volatile
    var trackId = -1
        private set

    /** mpv id of the addon file loaded only for the second subtitle, or -1. */
    @Volatile
    var externalTrackId = -1
        private set

    @Volatile
    private var playing = false

    /** The file finished loading, so a subtitle mpv does not list was really refused. */
    @Volatile
    private var mediaReady = false

    // All below are guarded by lock.
    private var onUnavailable: () -> Unit = {}
    private var nextPass: Future<*>? = null

    /** Names the live chain of passes; a pass of an older one neither shows nor schedules anything. */
    private var chain = 0
    private var reconciledAt = 0L
    private var addRequestedAt = 0L
    private var copyRequestedAt = 0L
    private var copyRequest: Future<*>? = null
    private var failedAdds = 0
    private var failedCopies = 0
    private var triesHandle = 0L
    private var hiddenOnHandle = 0L

    /** Shows [source], or nothing for null. [onUnavailable] runs once, off the UI thread, if it can't be loaded. */
    fun select(source: SecondarySubtitleSource?, onUnavailable: () -> Unit = {}) {
        synchronized(lock) {
            this.source = source
            this.onUnavailable = onUnavailable
            reconciledAt = 0L
            addRequestedAt = 0L
            copyRequestedAt = 0L
            copyRequest = null
            failedAdds = 0
            failedCopies = 0
            restartPassesLocked()
        }
        if (source == null) hide()
    }

    /** Ends the passes without touching mpv, for a player that is being released. */
    fun stop() {
        synchronized(lock) {
            source = null
            restartPassesLocked()
        }
    }

    /** The player's state, from the snapshot the player screen takes four times a second. */
    fun onPlayback(isPlaying: Boolean, isLoading: Boolean) {
        mediaReady = !isLoading
        if (playing == isPlaying) return
        playing = isPlaying
        // Playing again: the text must not wait for the end of a slow pause. Never on this thread: the
        // caller may hold the player's own lock, which a pass takes while it holds this one.
        if (isPlaying && source != null) schedule(0L) { synchronized(lock) { restartPassesLocked() } }
    }

    private fun restartPassesLocked() {
        nextPass?.cancel(false)
        val current = ++chain
        nextPass = if (source == null) null else schedule(0L) { pass(current) }
    }

    private fun pass(current: Int) {
        try {
            poll(current)
        } catch (error: Exception) {
            log.w { "second subtitle pass failed: ${error.message}" }
        } finally {
            val delayMs = if (playing && player.isOnScreen) ACTIVE_PASS_MS else IDLE_PASS_MS
            synchronized(lock) {
                if (current == chain && source != null) nextPass = schedule(delayMs) { pass(current) }
            }
        }
    }

    private fun poll(current: Int) {
        val handle = player.handle
        if (handle == 0L) return
        val gaveUp = synchronized(lock) {
            if (current != chain) return
            val source = source ?: return
            val now = nowMs()
            if (now - reconciledAt < RECONCILE_MS) {
                null
            } else {
                reconciledAt = now
                if (reconcile(handle, source, now)) null else {
                    this.source = null
                    onUnavailable
                }
            }
        }
        if (gaveUp != null) {
            log.w { "second subtitle given up after $MAX_TRIES tries" }
            hide()
            gaveUp()
            return
        }
        val text = if (trackId >= 0) player.get("secondary-sub-text") else ""
        val mainText = player.get("sub-text")
        val mainLines = if (mainText.isBlank()) 0 else mainText.trim().lines().size
        synchronized(lock) {
            if (current == chain && source != null) player.show(handle, text, mainLines)
        }
    }

    private fun hide() {
        if (trackId >= 0) player.set("secondary-sid", "no")
        removeExternalTrack()
        trackId = -1
        player.show(player.handle, "", 0)
    }

    private fun removeExternalTrack() {
        val id = externalTrackId.takeIf { it >= 0 } ?: return
        externalTrackId = -1
        player.command("sub-remove", id.toString())
    }

    /**
     * Keeps mpv's secondary-sid on the wanted track. Runs every half second because a main
     * subtitle change (sub-remove of every addon file), a quality switch or a new file can drop it.
     * False when the subtitle's file can't be loaded.
     */
    private fun reconcile(handle: Long, source: SecondarySubtitleSource, now: Long): Boolean {
        if (triesHandle != handle) {
            triesHandle = handle
            failedAdds = 0
        }
        if (hiddenOnHandle != handle && player.set("secondary-sub-visibility", "no")) {
            hiddenOnHandle = handle
        }
        // mpv's own track list, in the order getSubtitleTracks numbers it. This pass runs twice a
        // second for as long as the player is open, so it must not go through the bridge's
        // Objective-C track listing (NUVIO-BUG-124).
        fun subtitleTracks() = readQualityTracks(player::get).filter { it.type == "sub" }
        val wantedId = when (source) {
            is SecondarySubtitleSource.BuiltIn -> {
                removeExternalTrack()
                subtitleTracks().getOrNull(source.trackIndex)?.id
            }
            is SecondarySubtitleSource.External -> {
                val location = when {
                    !isHttpUrl(source.url) -> source.url.takeIf(player::isAllowedLocalFile) ?: return false
                    else -> player.readyCopy(source.url) ?: run {
                        if (!requestCopy(source.url, now)) return false
                        null
                    }
                }
                val loaded = location?.let { path -> subtitleTracks().lastOrNull { it.externalUrl == path } }
                externalTrackId = loaded?.id ?: -1
                if (loaded != null) {
                    failedAdds = 0
                } else if (location != null && now - addRequestedAt >= RETRY_MS) {
                    if (failedAdds >= MAX_TRIES) return false
                    addRequestedAt = now
                    // Before the video is ready mpv may refuse any file, so that is no failed try.
                    if (mediaReady) failedAdds++
                    // A local file, so this can't wait on the network. Without "select" it leaves the
                    // main subtitle alone; the next pass finds it.
                    player.command("sub-add", location, "auto")
                }
                loaded?.id
            }
        }
        // mpv refuses the main track as the second one; show nothing until they differ.
        val mainId = player.get("sid").toIntOrNull()
        val target = wantedId?.takeIf { it != mainId }
        if (target == null) {
            if (trackId >= 0 || player.get("secondary-sid").toIntOrNull() != null) player.set("secondary-sid", "no")
            trackId = -1
            return true
        }
        if (player.get("secondary-sid").toIntOrNull() != target) player.set("secondary-sid", target.toString())
        trackId = target
        return true
    }

    /** Starts or repeats the download of [url]. False once it failed [MAX_TRIES] times. */
    private fun requestCopy(url: String, now: Long): Boolean {
        copyRequest?.let { running ->
            if (!running.isDone) return true
            copyRequest = null
            if (runCatching { running.get() }.isFailure) failedCopies++
        }
        if (failedCopies >= MAX_TRIES) return false
        if (now - copyRequestedAt >= RETRY_MS) {
            copyRequestedAt = now
            copyRequest = player.requestCopy(url)
        }
        return true
    }

    internal companion object {
        const val ACTIVE_PASS_MS = 40L
        const val IDLE_PASS_MS = 500L
        const val RECONCILE_MS = 500L
        const val RETRY_MS = 5_000L
        const val MAX_TRIES = 3

        private val log = Logger.withTag("SecondarySubtitle")

        /** One thread runs the passes of every player while a second subtitle is on. */
        private val passes: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "nuvio-second-subtitle").apply { isDaemon = true }
        }
    }
}
