package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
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

    /**
     * Hovering never blinks (user, 12 Dec 2026). Drawn frame by frame: the button's fill stays exactly its
     * resting colour (no hover tint, and never the pill stacked on the button, which was 35 % brighter for
     * two or three frames at each end), the icon and the pill only ever move one way, and the open pill is
     * one even surface across the button's lower edge.
     */
    @Test
    fun hoverNeverBlinksTheButtonOrThePill() = runDesktopComposeUiTest(width = 200, height = 260) {
        setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF404040)).testTag("stage").padding(40.dp)) {
                TrailerVolumeButton(muted = false, onToggleMute = {}, contentDescription = "Mute", tag = "vol")
            }
        }
        waitForIdle()
        val button = onNodeWithTag("vol").fetchSemanticsNode().boundsInRoot
        val left = button.left.toInt()
        val top = button.top.toInt()
        val side = button.width.toInt()
        mainClock.autoAdvance = false

        class Frame(val fill: Float, val icon: Float, val below: Float, val column: List<Float>)
        fun frame(): Frame {
            val pixels = onNodeWithTag("stage").captureToImage().toPixelMap()
            fun mean(x0: Int, y0: Int, x1: Int, y1: Int): Float {
                var sum = 0f
                for (y in y0 until y1) for (x in x0 until x1) sum += pixels[x, y].luminance()
                return sum / ((x1 - x0) * (y1 - y0)) * 255f
            }
            return Frame(
                // The fill beside the icon, the icon itself, and where the pill grows.
                fill = mean(left + 2, top + 12, left + 8, top + 28),
                icon = mean(left + 10, top + 10, left + 30, top + 30),
                below = mean(left + 4, top + side + 4, left + side - 4, top + side + 100),
                // A strip of plain fill running down from the button into the pill, row by row.
                column = (top + 14 until top + side + 80).map { y -> mean(left + 2, y, left + 8, y + 1) },
            )
        }

        val rest = frame()
        onNodeWithTag("vol").performMouseInput { moveTo(center) }
        val opening = List(40) { mainClock.advanceTimeByFrame(); frame() }
        onNodeWithTag("stage").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(150f, 240f)) }
        val closing = List(60) { mainClock.advanceTimeByFrame(); frame() }

        (opening + closing).forEachIndexed { index, frame ->
            assertEquals(rest.fill, frame.fill, 0.4f, "The button's fill changed on frame $index")
        }
        fun rises(name: String, values: List<Float>) = values.zipWithNext().forEachIndexed { index, (before, after) ->
            assertTrue(after >= before - 0.3f, "$name went back on frame ${index + 1}: $before then $after")
        }
        rises("The icon, opening,", listOf(rest.icon) + opening.map { it.icon })
        rises("The pill, opening,", listOf(rest.below) + opening.map { it.below })
        rises("The icon, closing,", (listOf(opening.last().icon) + closing.map { it.icon }).reversed())
        rises("The pill, closing,", (listOf(opening.last().below) + closing.map { it.below }).reversed())

        assertTrue(opening.last().below > rest.below + 10f, "The pill opened: ${rest.below} to ${opening.last().below}")
        opening.last().column.forEachIndexed { row, value ->
            assertEquals(rest.fill, value, 0.4f, "The open pill is one even surface (row $row from the button's middle)")
        }
        assertEquals(rest.below, closing.last().below, 0.3f, "The pill closed")
        assertEquals(rest.icon, closing.last().icon, 0.3f, "The icon is back at rest")
    }

    /** Controls that are dimmed (a reel playing untouched) dim the popup part of the pill with the button. */
    @Test
    fun aDimmedSurfaceDimsBothPartsOfThePillAlike() = runDesktopComposeUiTest(width = 200, height = 260) {
        setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF404040)).testTag("stage").padding(40.dp)) {
                TrailerVolumeButton(
                    muted = false, onToggleMute = {}, contentDescription = "Mute", tag = "vol",
                    modifier = Modifier.graphicsLayer { alpha = 0.5f },
                    surroundingAlpha = { 0.5f },
                )
            }
        }
        waitForIdle()
        val button = onNodeWithTag("vol").fetchSemanticsNode().boundsInRoot
        onNodeWithTag("vol").performMouseInput { moveTo(center) }
        waitUntil(timeoutMillis = 3_000) { runCatching { onNodeWithTag("vol_slider").assertExists() }.isSuccess }
        waitForIdle()
        val pixels = onNodeWithTag("stage").captureToImage().toPixelMap()
        val x = button.left.toInt() + 5
        val inButton = pixels[x, button.top.toInt() + 20].luminance() * 255f
        val inPopup = pixels[x, button.bottom.toInt() + 40].luminance() * 255f
        val bare = pixels[5, 5].luminance() * 255f
        assertTrue(inButton > bare + 1f, "The dimmed fill still shows: $bare to $inButton")
        assertEquals(inButton, inPopup, 0.4f, "Button and popup parts share one brightness")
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
