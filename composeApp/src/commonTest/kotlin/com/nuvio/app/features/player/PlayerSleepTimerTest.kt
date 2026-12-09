package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSleepTimerTest {
    @Test
    fun minutesTimerRunsOnTheWallClockAndEndsWithThirtySecondsOfFade() {
        val timer = PlayerSleepTimer.start(PlayerSleepTimerOption.Minutes30, nowEpochMs = 1_000L)
        assertEquals(1_000L + 30 * 60_000L, timer.endsAtEpochMs)
        val early = timer.remainingMs(nowEpochMs = 1_000L + 7 * 60_000L, positionMs = 0L, endPositionMs = null)
        assertEquals(23 * 60_000L, early)
        assertEquals(PlayerSleepTimerPhase.Running, timer.phase(early))
        val late = timer.remainingMs(nowEpochMs = timer.endsAtEpochMs - 24_000L, positionMs = 0L, endPositionMs = null)
        assertEquals(PlayerSleepTimerPhase.Ending, timer.phase(late))
        assertEquals(0L, timer.remainingMs(nowEpochMs = timer.endsAtEpochMs + 5_000L, positionMs = 0L, endPositionMs = null))
        assertEquals(PlayerSleepTimerPhase.Paused, timer.copy(fired = true).phase(0L))
    }

    @Test
    fun endOfEpisodeCountsOnThePlaybackPosition() {
        val timer = PlayerSleepTimer.start(PlayerSleepTimerOption.EndOfEpisode, nowEpochMs = 1_000L)
        assertEquals(0L, timer.endsAtEpochMs)
        assertNull(timer.remainingMs(nowEpochMs = 5_000L, positionMs = 10_000L, endPositionMs = null))
        assertEquals(PlayerSleepTimerPhase.Running, timer.phase(null))
        assertEquals(20_000L, timer.remainingMs(nowEpochMs = 5_000L, positionMs = 2_580_000L, endPositionMs = 2_600_000L))
    }

    @Test
    fun keyCyclesThroughEveryOptionBackToOff() {
        var option = PlayerSleepTimerOption.Off
        val seen = mutableListOf<String>()
        repeat(PlayerSleepTimerOption.entries.size) {
            option = option.next()
            seen += option.key
        }
        assertEquals(listOf("end", "15", "30", "45", "60", "90", "off"), seen)
    }

    @Test
    fun extendStartsAFreshFifteenMinutes() {
        val timer = PlayerSleepTimer.extended(nowEpochMs = 50_000L)
        assertEquals(PlayerSleepTimerOption.Minutes15, timer.option)
        assertEquals(50_000L + 15 * 60_000L, timer.endsAtEpochMs)
        assertFalse(timer.fired)
    }

    @Test
    fun endOfEpisodeStopsWhereUpNextWouldAppear() {
        val upNextAt = 2_520_000L
        val end = sleepTimerEpisodeEndMs(durationMs = 2_700_000L, hasNextEpisode = true) { it >= upNextAt }
        assertTrue(end != null && end >= upNextAt && end - upNextAt <= 500L, "end=$end")
        assertEquals(2_700_000L, sleepTimerEpisodeEndMs(durationMs = 2_700_000L, hasNextEpisode = false) { true })
        assertEquals(2_700_000L, sleepTimerEpisodeEndMs(durationMs = 2_700_000L, hasNextEpisode = true) { false })
        assertNull(sleepTimerEpisodeEndMs(durationMs = 0L, hasNextEpisode = true) { true })
    }

    @Test
    fun stillWatchingAsksAfterTheChosenCountOrNever() {
        assertFalse(shouldAskStillWatching(episodesWithoutInput = 2, askAfterEpisodes = 3))
        assertTrue(shouldAskStillWatching(episodesWithoutInput = 3, askAfterEpisodes = 3))
        assertFalse(shouldAskStillWatching(episodesWithoutInput = 10, askAfterEpisodes = 0))
    }

    @Test
    fun firedTimerClearsWhenPlaybackResumesAfterItsPause() {
        val watcher = FiredSleepTimerResumeWatcher()
        // The engine still reports playing right after the timer asks it to pause: pause again.
        assertEquals(FiredSleepTimerResumeWatcher.Step.PauseAgain, watcher.next(isPlaying = true, isLoading = false))
        assertEquals(FiredSleepTimerResumeWatcher.Step.Wait, watcher.next(isPlaying = false, isLoading = false))
        assertEquals(FiredSleepTimerResumeWatcher.Step.Resumed, watcher.next(isPlaying = true, isLoading = false))
    }

    // Fired during a seek: the seek's buffering and restart are not the user resuming.
    @Test
    fun aSeekFinishingAfterTheTimerFiredDoesNotClearIt() {
        val watcher = FiredSleepTimerResumeWatcher()
        assertEquals(FiredSleepTimerResumeWatcher.Step.Wait, watcher.next(isPlaying = false, isLoading = true))
        assertEquals(FiredSleepTimerResumeWatcher.Step.PauseAgain, watcher.next(isPlaying = true, isLoading = false))
        assertEquals(FiredSleepTimerResumeWatcher.Step.Wait, watcher.next(isPlaying = false, isLoading = false))
        assertEquals(FiredSleepTimerResumeWatcher.Step.Resumed, watcher.next(isPlaying = true, isLoading = false))
    }

    // NUVIO-BUG-115: seeking back over the Up next point and reaching it again counts the episode once.
    @Test
    fun sameEpisodeIsCountedOnce() {
        assertEquals(1, countEpisodeWithoutInput(0, null, "s1e1"))
        assertEquals(1, countEpisodeWithoutInput(1, "s1e1", "s1e1"))
        assertEquals(2, countEpisodeWithoutInput(1, "s1e1", "s1e2"))
    }
}
