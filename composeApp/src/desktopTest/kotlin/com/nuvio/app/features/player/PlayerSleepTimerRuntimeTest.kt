package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Player design · Moments → Sleep: the events the controls page sends and Still watching's count. */
class PlayerSleepTimerRuntimeTest {
    /** Playback reached the Up next point of episode [n]: the next episode would autoplay. */
    private fun PlayerScreenRuntime.reachUpNext(n: Int): Boolean {
        activeVideoId = "show:1:$n"
        return allowAutomaticNextEpisode()
    }

    @Test
    fun stillWatchingAsksOnTheThirdEpisodeWithoutInputAndInputResetsTheCount() {
        val runtime = PlayerScreenRuntime(args())
        assertEquals(3, runtime.playerSettingsUiState.stillWatchingAfterEpisodes)
        assertTrue(runtime.reachUpNext(1))
        assertTrue(runtime.reachUpNext(2))
        assertFalse(runtime.reachUpNext(3))
        assertTrue(runtime.stillWatchingPrompt)

        assertTrue(runtime.handlePlayerControlsEvent("stillWatchingKeep", 0.0))
        assertFalse(runtime.stillWatchingPrompt)
        assertEquals(0, runtime.episodesWithoutInput)

        assertTrue(runtime.reachUpNext(4))
        runtime.handlePlayerControlsEvent("userInput", 0.0)
        assertTrue(runtime.reachUpNext(5))
        assertTrue(runtime.reachUpNext(6))
        assertFalse(runtime.stillWatchingPrompt)
    }

    // NUVIO-BUG-115: seeking back over the Up next point and reaching it again is the same episode.
    @Test
    fun reachingTheSameEpisodesUpNextAgainCountsItOnce() {
        val runtime = PlayerScreenRuntime(args())
        assertTrue(runtime.reachUpNext(1))
        assertTrue(runtime.reachUpNext(1))
        assertTrue(runtime.reachUpNext(1))
        assertEquals(1, runtime.episodesWithoutInput)
        assertFalse(runtime.stillWatchingPrompt)
    }

    @Test
    fun neverKeepsAutoplayGoing() {
        val runtime = PlayerScreenRuntime(args())
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(stillWatchingAfterEpisodes = 0)
        repeat(6) { assertTrue(runtime.allowAutomaticNextEpisode()) }
        assertFalse(runtime.stillWatchingPrompt)
    }

    @Test
    fun timerEventsSetKeepAndExtend() {
        val runtime = PlayerScreenRuntime(args())
        runtime.handlePlayerControlsEvent("setSleepTimer", PlayerSleepTimerOption.Minutes30.ordinal.toDouble())
        assertEquals(PlayerSleepTimerOption.Minutes30, runtime.sleepTimer.option)
        assertFalse(runtime.sleepTimerHoldsAutoPlay)

        // Input while it runs (not yet ending) keeps the timer.
        runtime.sleepTimerPhase = PlayerSleepTimerPhase.Running
        runtime.handlePlayerControlsEvent("userInput", 0.0)
        assertEquals(PlayerSleepTimerOption.Minutes30, runtime.sleepTimer.option)

        // Any input in the last 30 s keeps watching.
        runtime.sleepTimerPhase = PlayerSleepTimerPhase.Ending
        runtime.handlePlayerControlsEvent("userInput", 0.0)
        assertEquals(PlayerSleepTimerOption.Off, runtime.sleepTimer.option)

        runtime.handlePlayerControlsEvent("sleepTimerExtend", 0.0)
        assertEquals(PlayerSleepTimerOption.Minutes15, runtime.sleepTimer.option)
        runtime.handlePlayerControlsEvent("sleepTimerKeep", 0.0)
        assertEquals(PlayerSleepTimerOption.Off, runtime.sleepTimer.option)

        runtime.handlePlayerControlsEvent("setSleepTimer", PlayerSleepTimerOption.EndOfEpisode.ordinal.toDouble())
        assertTrue(runtime.sleepTimerHoldsAutoPlay, "End of this episode must stop autoplay")
    }

    private fun args() = PlayerScreenArgs(
        profileId = 1,
        title = "Severance",
        sourceUrl = "https://example.com/video.mp4",
        sourceAudioUrl = null,
        sourceHeaders = emptyMap(),
        sourceResponseHeaders = emptyMap(),
        streamType = null,
        providerName = "Provider",
        streamTitle = "Source",
        streamSubtitle = null,
        initialBingeGroup = null,
        pauseDescription = null,
        onBack = {},
        onOpenInExternalPlayer = null,
        onOpenExternalUrl = null,
        modifier = Modifier,
        logo = null,
        poster = null,
        background = null,
        seasonNumber = 2,
        episodeNumber = 1,
        episodeTitle = null,
        episodeThumbnail = null,
        contentType = "series",
        videoId = "tt11280740:2:1",
        parentMetaId = "tt11280740",
        parentMetaType = "series",
        providerAddonId = null,
        torrentInfoHash = null,
        torrentFileIdx = null,
        torrentFilename = null,
        torrentTrackers = emptyList(),
        initialPositionMs = 0L,
        initialProgressFraction = null,
        subtitleExtras = null,
    )
}
