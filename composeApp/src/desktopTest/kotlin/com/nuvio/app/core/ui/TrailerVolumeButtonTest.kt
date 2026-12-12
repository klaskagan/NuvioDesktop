package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The shared trailer volume control: the slider opens under the sound button on hover (the button
 * never moves), sets the one trailer level, and mutes or unmutes the trailer at the ends.
 */
@OptIn(ExperimentalTestApi::class)
class TrailerVolumeButtonTest {
    private var saved = 1f

    @Before
    fun setUp() {
        assumeTrue("Needs isolated storage: run through scripts/gradle-locked.sh", System.getProperty("nuvio.test.isolatedHome") == "true")
        saved = TrailerVolume.level
        TrailerVolume.level = 1f
    }

    @After
    fun tearDown() {
        TrailerVolume.level = saved
    }

    @Test
    fun hoverOpensTheSliderUnderTheButtonAndItSetsTheSharedLevel() = runDesktopComposeUiTest {
        var muted by mutableStateOf(false)
        setContent {
            Box(Modifier.fillMaxSize().padding(40.dp)) {
                TrailerVolumeButton(muted = muted, onToggleMute = { muted = !muted }, contentDescription = "Mute", tag = "vol")
            }
        }
        val button = onNodeWithTag("vol").getBoundsInRoot()
        onNodeWithTag("vol").performMouseInput { moveTo(center) }
        waitUntil(timeoutMillis = 3_000) { runCatching { onNodeWithTag("vol_slider").assertExists() }.isSuccess }
        waitForIdle()
        assertEquals(button, onNodeWithTag("vol").getBoundsInRoot(), "The button stays where it was")

        // A click low on the track turns the trailer down.
        onNodeWithTag("vol_slider").performMouseInput { click(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.75f)) }
        waitForIdle()
        assertTrue(TrailerVolume.level in 0.1f..0.45f, "level ${TrailerVolume.level}")
        assertFalse(muted)

        // Down to the bottom mutes it; picking a level again unmutes it.
        onNodeWithTag("vol_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        waitForIdle()
        assertTrue(muted)
        onNodeWithTag("vol_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0.8f) }
        waitForIdle()
        assertFalse(muted)
        assertEquals(0.8f, TrailerVolume.level, 0.001f)
    }

    @Test
    fun unmutingAtZeroComesBackAtHalf() = runDesktopComposeUiTest {
        TrailerVolume.level = 0f
        var muted by mutableStateOf(true)
        setContent {
            TrailerVolumeButton(muted = muted, onToggleMute = { muted = !muted }, contentDescription = "Unmute", tag = "vol")
        }
        onNodeWithTag("vol").performClick()
        waitForIdle()
        assertFalse(muted)
        assertEquals(TrailerVolume.UnmuteFloor, TrailerVolume.level)
        assertEquals(TrailerVolume.UnmuteFloor, TrailerVolume.playerVolume(muted = false))
        assertEquals(0f, TrailerVolume.playerVolume(muted = true))
    }
}
