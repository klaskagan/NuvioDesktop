package com.nuvio.app.features.player.desktop

internal const val DESKTOP_PLAYER_MAX_VOLUME_LEVEL = 2f

internal fun Float.coerceDesktopPlayerVolumeLevel(): Float =
    coerceIn(0f, DESKTOP_PLAYER_MAX_VOLUME_LEVEL)

internal fun resolveDesktopPlayerVolumeLevel(
    requestedLevel: Float?,
    currentLevel: Float?,
    rememberedLevel: Float,
): Float =
    (requestedLevel ?: currentLevel ?: rememberedLevel).coerceDesktopPlayerVolumeLevel()

/**
 * The user's volume level behind mpv's played volume (percent), which the sleep timer's fade
 * scales by [sleepFade]. A quality or source switch during the fade read the faded volume back
 * as the user's level, so the sound stayed low after Keep watching (NUVIO-BUG-111). At a near
 * silent fade the played volume says nothing, so [fallbackLevel] stays.
 */
internal fun desktopPlayerVolumeLevelFromPlayed(playedVolume: Float, sleepFade: Float, fallbackLevel: Float): Float =
    if (sleepFade < 0.05f) fallbackLevel.coerceDesktopPlayerVolumeLevel()
    else (playedVolume / 100f / sleepFade).coerceDesktopPlayerVolumeLevel()
