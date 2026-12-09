package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import nuvio.composeapp.generated.resources.player_ui_still_watching_text
import nuvio.composeapp.generated.resources.player_ui_still_watching_title
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.streams.epochMs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sleep timer and "Still watching?" (Player design · Moments → Sleep). The controls page sends
 * `setSleepTimer`, `sleepTimerKeep`, `sleepTimerExtend`, `sleepTimerResume`, `stillWatchingKeep`,
 * `stillWatchingStop` and, at most every few seconds, `userInput` for any mouse, key or wheel input.
 */
@Composable
internal fun PlayerScreenRuntime.BindPlayerSleepTimerEffects() {
    LaunchedEffect(sleepTimer) {
        val timer = sleepTimer
        if (!timer.active || timer.fired) {
            sleepTimerPhase = timer.phase(null)
            return@LaunchedEffect
        }
        while (true) {
            val remaining = timer.remainingMs(epochMs(), playbackSnapshot.positionMs, sleepTimerEpisodeEndMs())
            val ended = timer.option == PlayerSleepTimerOption.EndOfEpisode && playbackSnapshot.isEnded
            if (ended || remaining == 0L) {
                fireSleepTimer()
                return@LaunchedEffect
            }
            sleepTimerPhase = timer.phase(remaining)
            delay(250L)
        }
    }
    // A fired timer resumed by Space, the play button or a media key (not its own Resume) used to
    // stay fired: its card stayed up and autoplay stayed held (NUVIO-BUG-110).
    LaunchedEffect(sleepTimer.fired) {
        if (!sleepTimer.fired) return@LaunchedEffect
        val watcher = FiredSleepTimerResumeWatcher()
        launch {
            delay(1_500L)
            watcher.settle()
        }
        snapshotFlow { playbackSnapshot.isPlaying to playbackSnapshot.isLoading }.collect { (playing, loading) ->
            when (watcher.next(isPlaying = playing, isLoading = loading)) {
                FiredSleepTimerResumeWatcher.Step.PauseAgain -> applyNativePlaybackState(play = false)
                FiredSleepTimerResumeWatcher.Step.Resumed -> setSleepTimerOption(PlayerSleepTimerOption.Off)
                FiredSleepTimerResumeWatcher.Step.Wait -> Unit
            }
        }
    }
}

/**
 * Where End of this episode stops: where Up next autoplay would start (after a post-credits
 * scene, not where the card appears at the credits), else the end of the file.
 */
internal fun PlayerScreenRuntime.sleepTimerEpisodeEndMs(): Long? {
    if (playbackSnapshotKey != activePlaybackKey) return null
    return sleepTimerEpisodeEndMs(
        durationMs = playbackSnapshot.durationMs,
        hasNextEpisode = nextEpisodeInfo != null,
    ) { positionMs ->
        PlayerNextEpisodeRules.shouldAutoPlayNextEpisode(
            positionMs = positionMs,
            durationMs = playbackSnapshot.durationMs,
            skipIntervals = skipIntervals,
            thresholdMode = playerSettingsUiState.nextEpisodeThresholdMode,
            thresholdPercent = playerSettingsUiState.nextEpisodeThresholdPercent,
            thresholdMinutesBeforeEnd = playerSettingsUiState.nextEpisodeThresholdMinutesBeforeEnd,
        )
    }
}

/** At 0: pause (the pause saves progress) and keep the card up with Resume. */
private fun PlayerScreenRuntime.fireSleepTimer() {
    if (nextEpisodeAutoPlayAutomatic) cancelNextEpisodeAutoPlay()
    applyNativePlaybackState(play = false)
    sleepTimer = sleepTimer.copy(fired = true)
    sleepTimerPhase = PlayerSleepTimerPhase.Paused
    controlsVisible = false
}

internal fun PlayerScreenRuntime.setSleepTimerOption(option: PlayerSleepTimerOption) {
    startSleepTimer(PlayerSleepTimer.start(option, epochMs()))
}

/** Sets the phase with the timer, so the page never shows a card for the timer it replaced. */
private fun PlayerScreenRuntime.startSleepTimer(timer: PlayerSleepTimer) {
    sleepTimer = timer
    sleepTimerPhase = if (timer.active) PlayerSleepTimerPhase.Running else PlayerSleepTimerPhase.Off
}

/**
 * True when the sleep timer holds autoplay: End of this episode ends before the next one, and a
 * timer that ran out keeps the player paused.
 */
internal val PlayerScreenRuntime.sleepTimerHoldsAutoPlay: Boolean
    get() = sleepTimer.fired || sleepTimer.option == PlayerSleepTimerOption.EndOfEpisode

/**
 * The Up next point was reached and autoplay would start the next episode. Counts the episode as
 * played without input and returns false when "Still watching?" should ask first.
 */
internal fun PlayerScreenRuntime.allowAutomaticNextEpisode(): Boolean {
    if (!PlayerPlatformFeatures.sleepTimer) return true
    // Seeking back over the Up next point and reaching it again is the same episode (NUVIO-BUG-115).
    val episode = activeVideoId ?: "$activeSeasonNumber:$activeEpisodeNumber"
    episodesWithoutInput = countEpisodeWithoutInput(episodesWithoutInput, episodeCountedWithoutInput, episode)
    episodeCountedWithoutInput = episode
    if (!shouldAskStillWatching(episodesWithoutInput, playerSettingsUiState.stillWatchingAfterEpisodes)) return true
    stillWatchingPrompt = true
    return false
}

/** Handles the sleep timer and Still watching events. False for any other event. */
internal fun PlayerScreenRuntime.handleSleepTimerEvent(type: String, value: Double): Boolean {
    when (type) {
        "setSleepTimer" -> {
            val option = PlayerSleepTimerOption.entries.getOrNull(value.toInt()) ?: return true
            setSleepTimerOption(option)
        }
        "userInput" -> {
            episodesWithoutInput = 0
            episodeCountedWithoutInput = null
            // Any mouse movement or key in the last 30 s keeps watching.
            if (sleepTimerPhase == PlayerSleepTimerPhase.Ending) setSleepTimerOption(PlayerSleepTimerOption.Off)
        }
        "sleepTimerKeep" -> setSleepTimerOption(PlayerSleepTimerOption.Off)
        "sleepTimerExtend" -> startSleepTimer(PlayerSleepTimer.extended(epochMs()))
        "sleepTimerResume" -> {
            setSleepTimerOption(PlayerSleepTimerOption.Off)
            applyNativePlaybackState(play = true)
        }
        "stillWatchingKeep" -> {
            stillWatchingPrompt = false
            episodesWithoutInput = 0
            episodeCountedWithoutInput = null
            if (nextEpisodeInfo?.hasAired == true && !partyBlocksControl()) playNextEpisode()
        }
        "stillWatchingStop" -> {
            stillWatchingPrompt = false
            episodesWithoutInput = 0
            episodeCountedWithoutInput = null
            nextEpisodeCardDismissed = true
            applyNativePlaybackState(play = false)
        }
        else -> return false
    }
    return true
}

/** The `sleep` part of the controls state. */
@Composable
internal fun PlayerScreenRuntime.sleepTimerControls(): PlayerControlSleep {
    val next = nextEpisodeInfo
    val stillWatching = stillWatchingPrompt && next != null
    return PlayerControlSleep(
        supported = PlayerPlatformFeatures.sleepTimer,
        option = sleepTimer.option.key,
        phase = sleepTimerPhase.key,
        endsAtEpochMs = sleepTimer.endsAtEpochMs,
        endPositionMs = if (sleepTimer.option == PlayerSleepTimerOption.EndOfEpisode) sleepTimerEpisodeEndMs() ?: 0L else 0L,
        isEpisode = activeSeasonNumber != null && activeEpisodeNumber != null,
        stillWatching = stillWatching,
        stillWatchingTitle = if (stillWatching) stringResource(Res.string.player_ui_still_watching_title, title) else "",
        stillWatchingText = if (stillWatching) {
            val code = stringResource(Res.string.compose_player_episode_code_full, next.season, next.episode)
            val upNext = listOf(code, next.title).filter { it.isNotBlank() }.joinToString(" · ")
            stringResource(Res.string.player_ui_still_watching_text, episodesWithoutInput, upNext)
        } else "",
        stillWatchingImage = if (stillWatching) next.thumbnail.orEmpty() else "",
    )
}
