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
 * Plays the intro animation once per app run, filling [modifier]. It has no sound. It ends on the full Nuvio
 * logo and holds that frame, so the branding stays on screen until the app is ready and the intro fades out.
 */
@Composable
internal expect fun LaunchIntroVideo(modifier: Modifier)

/**
 * The intro belongs to app start only. It retires the first time the app is ready or shows a screen of its
 * own (sign in, profile picker), so later launch overlays, such as a profile switch, keep the wordmark and spinner.
 */
internal object LaunchIntro {
    /** The clip's own background. Launch surfaces under the intro show it, so nothing else peeks through its fade. */
    val background = Color(0xFF010105)

    var retired by mutableStateOf(false)
        private set

    /** Whether the intro is (still) on screen. Launch surfaces that appear now stay blank under it. */
    val showsNow: Boolean
        get() = launchIntroVideoAvailable && !retired

    /** Set by the player once the clip has played to its end (or could not play). */
    var clipFinished by mutableStateOf(!launchIntroVideoAvailable)
        private set

    /**
     * True while the intro is still playing at app start. The main content is not built until then: building
     * Home takes the UI thread for seconds, and the intro froze and jumped while it did.
     */
    val holdsMainContent: Boolean
        get() = launchIntroVideoAvailable && !retired && !clipFinished

    private var clipFinishedAt: kotlin.time.TimeSource.Monotonic.ValueTimeMark? = null

    fun retire() {
        if (retired) return
        retired = true
        if (launchIntroVideoAvailable) {
            val held = clipFinishedAt?.elapsedNow()?.inWholeMilliseconds
            co.touchlab.kermit.Logger.withTag("LaunchIntro").i { "Launch intro retired, app ready, logo held $held ms" }
        }
    }

    fun finishClip() {
        clipFinished = true
        clipFinishedAt = kotlin.time.TimeSource.Monotonic.markNow()
        co.touchlab.kermit.Logger.withTag("LaunchIntro").i { "Launch intro clip finished, building the app" }
    }
}
