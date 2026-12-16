package com.nuvio.app.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import co.touchlab.kermit.Logger
import com.nuvio.app.features.player.desktop.DesktopHostOs
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.max

internal actual val launchIntroVideoAvailable: Boolean = true

/**
 * Silent animated WebP made from the Nuvio Tide Drift intro clip (1280x720, 60 fps). It is lossless on purpose:
 * a lossy encode left faint stripes and a ghost of the wordmark in the near-black frames. It stops on the full
 * logo (frame 200 of the clip, before the clip fades to black), held until the handoff.
 */
internal const val LaunchIntroResource = "/splash/nuvio-intro.webp"

@Composable
internal actual fun LaunchIntroVideo(modifier: Modifier) {
    val window = LocalLaunchWindow.current
    LaunchedEffect(window) {
        if (!playMacLaunchIntro(window) && LaunchIntro.showsNow) {
            if (DesktopHostOs.current == DesktopHostOs.MACOS) LaunchIntro.beginTimedFallback()
            LaunchIntroPlayer.start()
        }
    }
    // The native view is above Compose. Leave Home visible beneath it for the native fade.
    if (LaunchIntro.independentPlayback) return
    val paint = remember { Paint() }
    Canvas(modifier = modifier.background(LaunchIntro.background)) {
        val image = LaunchIntroPlayer.frame ?: return@Canvas
        LaunchIntroPlayer.onDrawn(image)
        // Cover the window like a video would, cropping the clip's edges so the logo stays centred.
        val scale = max(size.width / image.width, size.height / image.height)
        val srcWidth = size.width / scale
        val srcHeight = size.height / scale
        val left = (image.width - srcWidth) / 2f
        val top = (image.height - srcHeight) / 2f
        drawIntoCanvas { canvas ->
            canvas.skiaCanvas.drawImageRect(
                image,
                Rect.makeXYWH(left, top, srcWidth, srcHeight),
                Rect.makeWH(size.width, size.height),
                SamplingMode.LINEAR,
                paint,
                true,
            )
        }
    }
}

/** Frame timings of the intro, for tests and for the player. */
internal class LaunchIntroClip(val width: Int, val height: Int, val frameDurationsMs: IntArray) {
    val durationMs: Long get() = frameDurationsMs.sumOf { it.toLong() }
}

internal fun readLaunchIntroBytes(): ByteArray? =
    LaunchIntroPlayer::class.java.getResourceAsStream(LaunchIntroResource)?.use { it.readBytes() }

internal fun readLaunchIntroClip(bytes: ByteArray): LaunchIntroClip {
    val data = Data.makeFromBytes(bytes)
    try {
        val codec = Codec.makeFromData(data)
        try {
            val durations = codec.framesInfo.map { it.duration }.toIntArray()
            return LaunchIntroClip(codec.width, codec.height, durations)
        } finally {
            codec.close()
        }
    } finally {
        data.close()
    }
}

/**
 * Plays the intro once for the whole app run. Every launch surface that shows the intro draws [frame], so the
 * loading gate and the launch overlay crossfading into each other continue one playback instead of restarting it.
 */
private object LaunchIntroPlayer {
    private val log = Logger.withTag("LaunchIntro")
    private var started = false

    /** The frame to draw. The last frame stays after playback ends. Read in a draw scope, it redraws per frame. */
    var frame: SkiaImage? by mutableStateOf(null)
        private set

    @Volatile var finished = false
        private set

    fun start() {
        synchronized(this) {
            if (started) return
            started = true
        }
        // A plain high-priority thread that sleeps precisely: the shared pools and the coroutine timer are
        // saturated while the app starts, which made frames late.
        Thread({
            runCatching { play() }.onFailure { log.w(it) { "Launch intro could not play" } }
            finished = true
            java.awt.EventQueue.invokeLater { LaunchIntro.finishClip() }
        }, "NuvioLaunchIntro").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun play() {
        val bytes = readLaunchIntroBytes() ?: run {
            log.w { "Launch intro resource missing" }
            return
        }
        val data = Data.makeFromBytes(bytes)
        val codec = Codec.makeFromData(data)
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(codec.width, codec.height)) }
        // A replaced frame is closed only [RingSize] frames later: Skiko renders a recorded frame a moment
        // after the draw, and closing an image it still uses shows as a corrupted frame.
        val ring = arrayOfNulls<SkiaImage>(RingSize)
        var ringPos = 0
        try {
            val frames = codec.framesInfo
            val count = frames.size
            val startsAt = LongArray(count)
            for (i in 1 until count) startsAt[i] = startsAt[i - 1] + frames[i - 1].duration.coerceAtLeast(1)
            // Show the first frame and start the clock only once the window has drawn it: the very first
            // draw of the window takes tens of ms, and frames timed from before it would be dropped.
            codec.readPixels(bitmap, 0, -1)
            lastDecodedBeforeStart = 0
            val first = SkiaImage.makeFromBitmap(bitmap)
            ring[0] = first
            ringPos = 1
            frame = first
            val waitForDrawUntil = nowMs() + FirstDrawTimeoutMs
            while (!firstDrawn && nowMs() < waitForDrawUntil) Thread.sleep(2)
            val gcAtStart = gcTimeMs()
            val t0 = nowMs()
            startedAtMs = t0
            var lastDecoded = lastDecodedBeforeStart
            var skipped = 0
            var latestLateMs = 0L
            for (index in 1 until count) {
                // Every frame is decoded, in order, even when it is too late to show: each frame is built on
                // the one before it, and skipping a decode makes Skia rebuild the next frame from the last
                // keyframe (about 100 ms), which made every following frame late too.
                val required = frames[index].requiredFrame
                val prior = if (required >= 0 && required == lastDecoded) required else -1
                codec.readPixels(bitmap, index, prior)
                lastDecoded = index
                // Behind schedule: don't show this one, the next frame is already due.
                // The last frame is always shown, since it is the one the splash holds.
                val isLast = index == count - 1
                if (!isLast && nowMs() - t0 >= startsAt[index + 1]) {
                    skipped++
                    continue
                }
                val wait = t0 + startsAt[index] - nowMs()
                if (wait > 0) sleepUntil(t0 + startsAt[index]) else latestLateMs = max(latestLateMs, -wait)
                if (wait < -25) stalls += "late#$index@${nowMs() - t0}ms:${-wait}"
                val image = SkiaImage.makeFromBitmap(bitmap)
                frame = image
                ring[ringPos]?.close()
                ring[ringPos] = image
                ringPos = (ringPos + 1) % RingSize
            }
            if (DesktopHostOs.current == DesktopHostOs.MACOS) {
                // Match the native timeline, including AppGate's 400 ms Compose fade.
                sleepUntil(t0 + ClipDurationMs - LaunchFadeMs)
            }
            log.i {
                "Launch intro played ${count - skipped}/$count frames in ${nowMs() - t0} ms, " +
                    "latest frame ${latestLateMs} ms late, $framesDrawn frames reached the screen, longest pause on screen ${longestDrawGapMs} ms, stalls $stalls, GC ${gcTimeMs() - gcAtStart} ms"
            }
        } finally {
            bitmap.close()
            codec.close()
            data.close()
        }
    }

    @Volatile private var firstDrawn = false
    private var lastDecodedBeforeStart = -1
    @Volatile private var startedAtMs = 0L
    private val stalls = java.util.concurrent.ConcurrentLinkedQueue<String>()

    // UI thread only: which published frames were actually drawn, and the longest pause between them.
    private var lastDrawnFrame: SkiaImage? = null
    private var lastNewFrameDrawAtMs = 0L
    @Volatile private var framesDrawn = 0
    @Volatile private var longestDrawGapMs = 0L

    /** Called on every draw with the frame drawn, to log how many frames reached the screen. */
    fun onDrawn(image: SkiaImage) {
        firstDrawn = true
        if (image === lastDrawnFrame) return
        lastDrawnFrame = image
        val now = nowMs()
        if (startedAtMs != 0L && lastNewFrameDrawAtMs != 0L) {
            val gap = now - lastNewFrameDrawAtMs
            longestDrawGapMs = max(longestDrawGapMs, gap)
            if (gap > 50) stalls += "draw@${now - startedAtMs}ms:$gap"
        }
        lastNewFrameDrawAtMs = now
        if (startedAtMs != 0L) framesDrawn++
    }

    private fun sleepUntil(atMs: Long) {
        while (true) {
            val remaining = atMs - nowMs()
            if (remaining <= 0) return
            java.util.concurrent.locks.LockSupport.parkNanos(remaining * 1_000_000L)
        }
    }

    private fun gcTimeMs(): Long =
        java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().sumOf { it.collectionTime.coerceAtLeast(0) }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    /** Frames stay open this long after being replaced (12 frames, about 200 ms at 60 fps). */
    private const val RingSize = 12

    /** The clip starts anyway if the window has not drawn its first frame by then. */
    private const val FirstDrawTimeoutMs = 1_000L
}
