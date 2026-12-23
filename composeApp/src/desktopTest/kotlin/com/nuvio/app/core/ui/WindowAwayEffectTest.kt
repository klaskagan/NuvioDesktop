package com.nuvio.app.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-196: a reel in full screen played on after ⌘H. A stopped test clock stands in for the hidden
 * window: nothing recomposes, and the hold has to arrive anyway.
 */
@OptIn(ExperimentalTestApi::class)
class WindowAwayEffectTest {
    private var hidden by mutableStateOf(false)
    private var ready by mutableStateOf(true)
    private val calls = mutableListOf<String>()

    @Test
    fun holdsAndResumesWithoutASingleFrame() = runDesktopComposeUiTest {
        val recomposed = mutableListOf<Boolean>()
        setContent {
            CompositionLocalProvider(LocalAppHidden provides { hidden }) {
                val shown = isWindowShown()
                LaunchedEffect(shown) { recomposed += shown }
                WindowAwayEffect(Unit, ready = { ready }, onAway = { calls += "away" }, onBack = { calls += "back" })
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false

        runOnUiThread { hidden = true }
        waitForIdle()
        assertEquals(listOf("away"), calls)
        runOnUiThread { hidden = false }
        waitForIdle()
        assertEquals(listOf("away", "back"), calls)
        assertEquals(listOf(true), recomposed, "The stopped clock must keep the parameter path from running")
    }

    @Test
    fun aPlayerThatGetsReadyWhileAwayIsHeldThen() = runDesktopComposeUiTest {
        ready = false
        setContent {
            CompositionLocalProvider(LocalAppHidden provides { hidden }) {
                WindowAwayEffect(Unit, ready = { ready }, onAway = { calls += "away" }, onBack = { calls += "back" })
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        runOnUiThread { hidden = true }
        waitForIdle()
        assertEquals(emptyList(), calls)
        runOnUiThread { ready = true }
        waitForIdle()
        assertEquals(listOf("away"), calls)
    }
}
