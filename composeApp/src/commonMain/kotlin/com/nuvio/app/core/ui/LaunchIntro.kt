package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** True where the platform ships the silent intro animation that plays while the app starts. */
internal expect val launchIntroVideoAvailable: Boolean

/**
 * Plays the intro animation once per app run, filling [modifier]. It has no sound. It stops on the full logo
 * and holds it until Home has its first real row, then fades over Home.
 */
@Composable
internal expect fun LaunchIntroVideo(modifier: Modifier)

/**
 * Only at app start. A native player lets Home build during playback. Sign-in and the profile
 * picker can dismiss the intro immediately. Later profile switches keep the wordmark and spinner.
 */
internal object LaunchIntro : LaunchIntroState(launchIntroVideoAvailable)

internal open class LaunchIntroState(private val available: Boolean) {
    /** The clip's own background. Launch surfaces under the intro show it, so nothing else peeks through its fade. */
    val background = Color(0xFF010105)

    var retired by mutableStateOf(false)
        private set

    /** Whether the intro is (still) on screen. The native layer can fade even while Compose is busy. */
    val showsNow: Boolean
        get() = available && !retired

    /** Set by the player once the clip has played to its end (or could not play). */
    var clipFinished by mutableStateOf(!available)
        private set

    // Only a player independent of Compose can keep animating during Home's first composition.
    var independentPlayback by mutableStateOf(false)
        private set
    private var ready = false

    // Survives the end of playback if the profile or its first catalog is still loading.
    // Once startup finishes, later profile changes use the normal launch overlay.
    var revealLoadingHome by mutableStateOf(false)
        private set

    val holdsMainContent: Boolean
        get() = showsNow && !independentPlayback && !revealLoadingHome && !clipFinished

    fun beginIndependentPlayback() {
        independentPlayback = true
        revealLoadingHome = !ready
    }

    // WebP needs the UI thread. Only mount the catalog collector and Home placeholders during playback.
    fun beginTimedFallback() {
        revealLoadingHome = true
    }

    fun reportReady(value: Boolean = true) {
        ready = value
        if (ready) {
            revealLoadingHome = false
            if (clipFinished) retire()
        }
    }

    private var clipFinishedAt: kotlin.time.TimeSource.Monotonic.ValueTimeMark? = null

    fun retire() {
        revealLoadingHome = false
        if (retired) return
        retired = true
        if (available) {
            val held = clipFinishedAt?.elapsedNow()?.inWholeMilliseconds
            co.touchlab.kermit.Logger.withTag("LaunchIntro").i {
                if (held == null) "Launch intro dismissed by app gate"
                else "Launch intro retired, app ready, logo held $held ms"
            }
        }
    }

    /** The clip reached its logo. The intro stays (holding the logo) until the app reports ready. */
    fun finishClip() {
        clipFinishedAt = kotlin.time.TimeSource.Monotonic.markNow()
        clipFinished = true
        if (ready) retire()
    }
}
