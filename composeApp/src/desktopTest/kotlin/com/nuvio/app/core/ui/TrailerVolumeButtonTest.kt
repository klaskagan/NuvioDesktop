package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The shared trailer volume control: the sound button's capsule opens to its left on hover (the button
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
    fun hoverOpensTheSliderToTheLeftAndItSetsTheSharedLevel() = runDesktopComposeUiTest {
        var muted by mutableStateOf(false)
        setContent {
            Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.TopEnd) {
                TrailerVolumeButton(muted = muted, onToggleMute = { muted = !muted }, contentDescription = "Mute", tag = "vol")
            }
        }
        val button = onNodeWithTag("vol").getBoundsInRoot()
        assertEquals(button, onNodeWithTag("vol_capsule").getBoundsInRoot(), "Closed, the capsule is the button")
        openSlider()
        assertEquals(button, onNodeWithTag("vol").getBoundsInRoot(), "The button stays where it was")
        val capsule = onNodeWithTag("vol_capsule").getBoundsInRoot()
        assertEquals(DpRect(button.left - 120.dp, button.top, button.right, button.bottom), capsule, "It opens to the left only")

        // Louder towards the speaker: a press near the far end turns the trailer down.
        onNodeWithTag("vol_slider").performMouseInput { click(Offset(width * 0.35f, height / 2f)) }
        waitForIdle()
        assertTrue(TrailerVolume.level in 0.1f..0.45f, "level ${TrailerVolume.level}")
        assertFalse(muted)

        // Down to the quiet end mutes it; picking a level again unmutes it.
        onNodeWithTag("vol_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        waitForIdle()
        assertTrue(muted)
        onNodeWithTag("vol_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0.8f) }
        waitForIdle()
        assertFalse(muted)
        assertEquals(0.8f, TrailerVolume.level, 0.001f)
    }

    /** A drag follows the pointer off the capsule and keeps it open; it closes once the pointer lets go outside. */
    @Test
    fun draggingOffTheCapsuleKeepsItOpenUntilThePointerLetsGo() = runDesktopComposeUiTest {
        var muted by mutableStateOf(false)
        setContent {
            Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.TopEnd) {
                TrailerVolumeButton(muted = muted, onToggleMute = { muted = !muted }, contentDescription = "Mute", tag = "vol")
            }
        }
        openSlider()
        onNodeWithTag("vol_slider").performMouseInput {
            moveTo(center)
            press()
            moveTo(Offset(-60f, height + 80f))
        }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("vol_slider").assertExists()
        assertEquals(0f, TrailerVolume.level)
        assertTrue(muted, "Past the quiet end mutes")
        onNodeWithTag("vol_slider").performMouseInput { release() }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("vol_slider").assertDoesNotExist()
    }

    /** On a plate with the expand button, the plate widens around the capsule and the expand button stays put. */
    @Test
    fun aPlateWidensWithTheCapsuleAndItsOtherButtonStaysPut() = runDesktopComposeUiTest {
        setContent {
            Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.TopEnd) {
                Row(Modifier.testTag("plate").padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrailerVolumeButton(muted = false, onToggleMute = {}, contentDescription = "Mute", tag = "vol")
                    Box(Modifier.size(40.dp).testTag("expand"))
                }
            }
        }
        val plate = onNodeWithTag("plate").getBoundsInRoot()
        val expand = onNodeWithTag("expand").getBoundsInRoot()
        openSlider()
        assertEquals(expand, onNodeWithTag("expand").getBoundsInRoot())
        assertEquals(plate.copy(left = plate.left - 120.dp), onNodeWithTag("plate").getBoundsInRoot())
    }

    private fun ComposeUiTest.openSlider() {
        onNodeWithTag("vol").performMouseInput { moveTo(center) }
        waitUntil(timeoutMillis = 3_000) { runCatching { onNodeWithTag("vol_slider").assertExists() }.isSuccess }
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    /**
     * Hovering never blinks (user, 12 Dec 2026). Drawn frame by frame: the button's fill stays exactly its
     * resting colour (no hover tint, and never a second surface stacked on the button, which was 35 %
     * brighter for two or three frames at each end), the icon and the capsule only ever move one way, and the
     * open capsule is one even surface across the button's left edge.
     */
    @Test
    fun hoverNeverBlinksTheButtonOrTheCapsule() = runDesktopComposeUiTest(width = 260, height = 200) {
        setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF404040)).testTag("stage").padding(40.dp), contentAlignment = Alignment.TopEnd) {
                TrailerVolumeButton(muted = false, onToggleMute = {}, contentDescription = "Mute", tag = "vol")
            }
        }
        waitForIdle()
        val button = onNodeWithTag("vol").fetchSemanticsNode().boundsInRoot
        val left = button.left.toInt()
        val top = button.top.toInt()
        mainClock.autoAdvance = false

        class Frame(val fill: Float, val icon: Float, val beside: Float, val row: List<Float>)
        fun frame(): Frame {
            val pixels = onNodeWithTag("stage").captureToImage().toPixelMap()
            fun mean(x0: Int, y0: Int, x1: Int, y1: Int): Float {
                var sum = 0f
                for (y in y0 until y1) for (x in x0 until x1) sum += pixels[x, y].luminance()
                return sum / ((x1 - x0) * (y1 - y0)) * 255f
            }
            return Frame(
                // The fill over the icon, the icon itself, and where the capsule grows.
                fill = mean(left + 12, top + 2, left + 28, top + 8),
                icon = mean(left + 10, top + 10, left + 30, top + 30),
                beside = mean(left - 100, top + 4, left - 4, top + 36),
                // A strip of plain fill running from the button into the capsule, over the icon and the track.
                row = (left - 80 until left + 26).map { x -> mean(x, top + 2, x + 1, top + 8) },
            )
        }

        val rest = frame()
        onNodeWithTag("vol").performMouseInput { moveTo(center) }
        val opening = List(40) { mainClock.advanceTimeByFrame(); frame() }
        onNodeWithTag("stage").performMouseInput { moveTo(Offset(20f, 180f)) }
        val closing = List(60) { mainClock.advanceTimeByFrame(); frame() }

        (opening + closing).forEachIndexed { index, frame ->
            assertEquals(rest.fill, frame.fill, 0.4f, "The button's fill changed on frame $index")
        }
        fun rises(name: String, values: List<Float>) = values.zipWithNext().forEachIndexed { index, (before, after) ->
            assertTrue(after >= before - 0.3f, "$name went back on frame ${index + 1}: $before then $after")
        }
        rises("The icon, opening,", listOf(rest.icon) + opening.map { it.icon })
        rises("The capsule, opening,", listOf(rest.beside) + opening.map { it.beside })
        rises("The icon, closing,", (listOf(opening.last().icon) + closing.map { it.icon }).reversed())
        rises("The capsule, closing,", (listOf(opening.last().beside) + closing.map { it.beside }).reversed())

        assertTrue(opening.last().beside > rest.beside + 10f, "The capsule opened: ${rest.beside} to ${opening.last().beside}")
        opening.last().row.forEachIndexed { column, value ->
            assertEquals(rest.fill, value, 0.4f, "The open capsule is one even surface (column $column)")
        }
        assertEquals(rest.beside, closing.last().beside, 0.3f, "The capsule closed")
        assertEquals(rest.icon, closing.last().icon, 0.3f, "The icon is back at rest")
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
