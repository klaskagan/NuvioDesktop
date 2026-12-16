package com.nuvio.app.core.ui

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopCache
import com.nuvio.app.features.player.desktop.AwtNativeViewResolver
import com.nuvio.app.features.player.desktop.DesktopHostOs
import com.nuvio.app.features.player.desktop.NativePlayerBridge
import java.awt.Window
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal val LocalLaunchWindow = staticCompositionLocalOf<Window?> { null }

// The original 250 frames at 60 fps, remuxed with -map 0:v:0 -c:v copy -an.
// Stop on the same full logo as the WebP. Use the source's fade-out time for the handoff.
internal const val ClipDurationMs = 4000L
internal const val LaunchFadeMs = 400L

internal object MacLaunchIntro {
    external fun attach(view: Long, path: String): Long
    external fun armFadeWhenReady(handle: Long, fadeStartMs: Long, fadeMs: Long): Long
    external fun remove(handle: Long, fadeMs: Long)
}

/** Called once from the intro's LaunchedEffect. All state changes run on the Compose dispatcher. */
internal suspend fun playMacLaunchIntro(window: Window?): Boolean {
    if (window == null || DesktopHostOs.current != DesktopHostOs.MACOS) return false
    val log = Logger.withTag("LaunchIntro")
    var handle = 0L
    try {
        val path = withContext(Dispatchers.IO) {
            NativePlayerBridge.ensureLoaded()
            val name = "nuvio-intro.mp4"
            val resource = checkNotNull(MacLaunchIntro::class.java.getResource("/splash/$name"))
            DesktopCache.installVersionedResources("launch-intro", mapOf(name to resource)).resolve(name)
        }
        if (!LaunchIntro.showsNow) return true
        val view = AwtNativeViewResolver.resolveNativeViewPointer(window)
        // AppKit may be waiting for AWT. Never synchronously wait for it on the EDT.
        val (position, sampledAt) = withContext(Dispatchers.IO) {
            handle = MacLaunchIntro.attach(view, path.toString())
            check(handle != 0L) { "Launch window unavailable" }
            // Charge the first-frame timeout only to decoding, never to AppKit attachment.
            val start = TimeSource.Monotonic.markNow()
            // Only waits for the first frame. The fade starts once Home is ready (in remove()).
            fun armFade() = MacLaunchIntro.armFadeWhenReady(handle, 0L, 0L)
            var ms = armFade()
            while (ms == 0L && start.elapsedNow().inWholeMilliseconds < 3000) {
                delay(10)
                ms = armFade()
            }
            ms to TimeSource.Monotonic.markNow()
        }
        check(position > 0) { "No native intro frame" }
        if (!LaunchIntro.showsNow) return true
        LaunchIntro.beginIndependentPlayback()
        LaunchIntro.awaitNativeEnd(position + sampledAt.elapsedNow().inWholeMilliseconds)
        return true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Throwable) {
        log.w(failure) { "Native launch intro unavailable" }
        if (LaunchIntro.independentPlayback) LaunchIntro.finishClip()
        return LaunchIntro.independentPlayback
    } finally {
        // Fades from the held logo (or wherever an early gate exit caught it) over ready Home.
        if (handle != 0L) MacLaunchIntro.remove(handle, LaunchFadeMs)
    }
}

/**
 * Plays to the fade point of the clip, then holds the full logo until Home has its first real row
 * (or the app's own ready fallback). Sign-in and the profile picker end it early. Returns once the
 * intro is retired, so the caller can fade the native layer away.
 */
internal suspend fun LaunchIntroState.awaitNativeEnd(positionMs: Long) {
    val dismissal = snapshotFlow { retired }
    val dismissed = withTimeoutOrNull(ClipDurationMs - LaunchFadeMs - positionMs) {
        dismissal.first { it }
    }
    if (dismissed == true) return
    finishClip()
    dismissal.first { it }
}
