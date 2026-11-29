package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.PlayerSettingsStorage
import kotlin.math.roundToInt

/**
 * Video-only brightness for the desktop player, as a fraction of the picture's own level
 * (0.2 to 1.5, 1.0 unchanged). The display is never touched, so nothing has to be restored
 * when the app quits.
 *
 * Below 1.0 the controls page dims the video and its subtitles with a black layer under the
 * controls. Above 1.0 mpv lifts the picture with [desktopBrightnessMpvGamma].
 */
internal const val DESKTOP_BRIGHTNESS_MIN = 0.2f
internal const val DESKTOP_BRIGHTNESS_MAX = 1.5f
internal const val DESKTOP_BRIGHTNESS_DEFAULT = 1f

/** Clamps to the slider range and snaps to whole percent, so saved values stay tidy. */
internal fun Float.coerceDesktopBrightness(): Float =
    if (!isFinite()) DESKTOP_BRIGHTNESS_DEFAULT
    else (coerceIn(DESKTOP_BRIGHTNESS_MIN, DESKTOP_BRIGHTNESS_MAX) * 100f).roundToInt() / 100f

/**
 * mpv `gamma` (-100..100, 0 neutral) for a brightness level. Positive gamma brightens the mid
 * tones without lifting black, unlike mpv's `brightness`, which washes out the letterbox bars.
 * 150 % maps to 30.
 */
internal fun desktopBrightnessMpvGamma(level: Float): Int {
    val clamped = level.coerceDesktopBrightness()
    if (clamped <= 1f) return 0
    return ((clamped - 1f) * 60f).roundToInt().coerceIn(0, 100)
}

/** The saved level for the active profile (`playback_brightness`, local only, not synced). */
internal fun loadDesktopBrightness(): Float =
    PlayerSettingsStorage.loadPlaybackBrightness()?.coerceDesktopBrightness() ?: DESKTOP_BRIGHTNESS_DEFAULT

internal fun saveDesktopBrightness(level: Float) {
    PlayerSettingsStorage.savePlaybackBrightness(level.coerceDesktopBrightness())
}
