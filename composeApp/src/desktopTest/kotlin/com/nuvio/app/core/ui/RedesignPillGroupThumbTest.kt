package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A freshly composed pill group (a Settings Overview tile scrolled back into the lazy grid) shows
 * its thumb on the selected option at once. It used to slide in from the track's start every time,
 * so "Cinematic" on the Background card jumped while scrolling. A selection change still slides.
 */
@OptIn(ExperimentalTestApi::class)
class RedesignPillGroupThumbTest {
    @Test
    fun newGroupPlacesTheThumbWithoutSlidingAndLaterChangesSlide() = runDesktopComposeUiTest(width = 600, height = 200) {
        var selected by mutableStateOf("Cinematic")
        mainClock.autoAdvance = false
        setContent {
            NuvioTheme {
                Box(Modifier.requiredSize(600.dp, 100.dp)) {
                    RedesignPillGroup(
                        options = listOf("Normal", "Cinematic", "Dominant Color"),
                        selected = selected,
                        label = { it },
                        onSelect = {},
                    )
                }
            }
        }
        // A few frames in: far less than the 220 ms slide.
        repeat(3) { mainClock.advanceTimeByFrame() }
        fun thumbLeft() = onNodeWithTag(RedesignPillThumbTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        fun optionLeft(label: String) = onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val cinematic = optionLeft("Cinematic")
        assertTrue(abs(thumbLeft() - cinematic) < 30f, "thumb started at ${thumbLeft()}, Cinematic sits at $cinematic")

        val start = thumbLeft()
        selected = "Dominant Color"
        repeat(4) { mainClock.advanceTimeByFrame() }
        val midway = thumbLeft()
        mainClock.advanceTimeBy(600)
        val end = thumbLeft()
        assertTrue(end > start + 40f, "thumb should end on Dominant Color: $start → $end")
        assertTrue(midway > start + 1f && midway < end - 1f, "a change should slide: $start → $midway → $end")
    }
}
