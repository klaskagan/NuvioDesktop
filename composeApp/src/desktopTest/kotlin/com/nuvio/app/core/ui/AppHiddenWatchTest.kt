package com.nuvio.app.core.ui

import com.nuvio.app.features.player.desktop.DesktopHostOs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-196: with a full-screen window Java reports "background" and never "hidden". */
@OptIn(ExperimentalCoroutinesApi::class)
class AppHiddenWatchTest {
    private var macHidden = false
    private var asks = 0

    private fun ask(): Boolean {
        asks++
        return macHidden
    }

    @Test
    fun aFullScreenAppHiddenShortlyAfterTheBackgroundEventIsNoticed() = runTest {
        val watch = AppHiddenWatch(backgroundScope, ::ask)
        watch.onBackground()
        runCurrent()
        assertFalse(watch.hidden)
        macHidden = true
        advanceTimeBy(AppHiddenAskEveryMs + 1)
        assertTrue(watch.hidden)
        watch.onForeground()
        assertFalse(watch.hidden)
    }

    @Test
    fun anAppStillInViewBehindAnotherIsNotHiddenAndTheAskingStops() = runTest {
        val watch = AppHiddenWatch(backgroundScope, ::ask)
        watch.onBackground()
        advanceTimeBy(60_000)
        assertFalse(watch.hidden)
        assertEquals(AppHiddenAsks, asks)
    }

    @Test
    fun anAppShownAgainWithoutAnEventIsNoticed() = runTest {
        macHidden = true
        val watch = AppHiddenWatch(backgroundScope, ::ask)
        watch.onBackground()
        runCurrent()
        assertTrue(watch.hidden)
        macHidden = false
        advanceTimeBy(AppShownAskEveryMs + 1)
        assertFalse(watch.hidden)
    }

    @Test
    fun theHiddenEventOfANormalWindowStandsWhateverMacOsAnswers() = runTest {
        val watch = AppHiddenWatch(backgroundScope, ::ask)
        watch.onHidden()
        watch.onBackground()
        advanceTimeBy(60_000)
        assertTrue(watch.hidden)
        watch.onUnhidden()
        assertFalse(watch.hidden)
    }

    @Test
    fun askingMacOsWorks() {
        assumeTrue(DesktopHostOs.current == DesktopHostOs.MACOS)
        assertFalse(macAppHidden(), "The test process is not hidden")
    }
}
