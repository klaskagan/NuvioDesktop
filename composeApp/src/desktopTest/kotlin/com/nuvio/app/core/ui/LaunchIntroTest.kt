package com.nuvio.app.core.ui

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchIntroTest {
    @Test
    fun bundledIntroDecodesUpToTheFullLogo() {
        val bytes = assertNotNull(readLaunchIntroBytes(), "intro resource is bundled")
        val clip = readLaunchIntroClip(bytes)
        assertEquals(1280, clip.width)
        assertEquals(720, clip.height)
        assertTrue(clip.frameDurationsMs.size >= 150, "plays at full frame rate (identical frames are merged), got ${clip.frameDurationsMs.size} frames")
        // Frames 0 to 200 of the 60 fps clip: it stops on the full logo, before the clip fades to black.
        assertTrue(clip.durationMs in 3_300L..3_500L, "ends on the full logo at about 3.4 s, got ${clip.durationMs} ms")
    }

    @Test
    fun independentPlaybackBuildsHomeEarlyButNeverCutsOffTheClip() {
        val state = LaunchIntroState(available = true)
        assertTrue(state.holdsMainContent)
        state.beginIndependentPlayback()
        assertTrue(!state.holdsMainContent)
        state.reportReady()
        assertTrue(state.showsNow)
        state.finishClip()
        assertTrue(state.retired)
    }

    @Test
    fun slowCatalogKeepsTheLogoUntilHomeIsReady() = runTest {
        val state = LaunchIntroState(available = true)
        state.beginIndependentPlayback()
        // Data is still pending when playback reaches the logo: the logo stays, Home never shows placeholders.
        launch {
            delay(8000)
            state.reportReady()
            Snapshot.sendApplyNotifications()
        }
        state.awaitNativeEnd(0)
        assertEquals(8000L, currentTime)
        assertTrue(state.retired)
        assertTrue(!state.revealLoadingHome)
    }

    @Test
    fun macFallbackHoldsTheLogoWithoutAReadyCatalog() {
        val state = LaunchIntroState(available = true)
        state.beginTimedFallback()
        assertTrue(!state.independentPlayback)
        assertTrue(state.revealLoadingHome)
        state.finishClip()
        assertTrue(state.showsNow)
        state.reportReady()
        assertTrue(state.retired)
        assertTrue(!state.revealLoadingHome)
    }

    @Test
    fun fallbackProtectsComposePlaybackAndUnavailablePlatformsNeverWait() {
        val state = LaunchIntroState(available = true)
        assertTrue(state.holdsMainContent)
        state.finishClip()
        assertTrue(state.showsNow)
        assertTrue(!state.revealLoadingHome)
        assertTrue(!state.holdsMainContent)
        state.reportReady()
        assertTrue(state.retired)
        assertTrue(!LaunchIntroState(available = false).holdsMainContent)
    }

    @Test
    fun fadeCompletesAtSourceDurationEvenWhenHomeIsFast() = runTest {
        val state = LaunchIntroState(available = true)
        state.beginIndependentPlayback()
        state.reportReady()
        // The first displayed frame was observed 50 ms into playback. The native fade then takes LaunchFadeMs.
        state.awaitNativeEnd(50)
        assertEquals(ClipDurationMs, 50L + currentTime + LaunchFadeMs)
        assertTrue(state.retired)
    }

    @Test
    fun lateFirstFrameEndsAtOnceWhenHomeIsReady() = runTest {
        val state = LaunchIntroState(available = true)
        state.beginIndependentPlayback()
        state.reportReady()
        state.awaitNativeEnd(7650)
        assertEquals(0L, currentTime)
        assertTrue(state.retired)
        assertTrue(!state.revealLoadingHome)
    }

    @Test
    fun profilePickerStartsFadeAsSoonAsItReplacesHome() = runTest {
        val state = LaunchIntroState(available = true)
        state.beginIndependentPlayback()
        launch {
            delay(100)
            state.retire()
            Snapshot.sendApplyNotifications()
        }
        state.awaitNativeEnd(20)
        assertEquals(100L, currentTime)
        assertTrue(!state.clipFinished)
        assertTrue(!state.revealLoadingHome)
    }

    @Test
    fun revokedReadinessKeepsTheLogoUntilReadyAgain() {
        val state = LaunchIntroState(available = true)
        state.beginIndependentPlayback()
        state.reportReady()
        state.reportReady(false)
        state.finishClip()
        assertTrue(state.showsNow)
        state.reportReady()
        assertTrue(state.retired)
    }
}
