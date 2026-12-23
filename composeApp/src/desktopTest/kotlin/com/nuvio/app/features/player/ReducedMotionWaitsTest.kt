package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals

/**
 * Reduce motion drops animations, never the time a prompt stays readable: Skip intro left at once,
 * and the paused details and content warning lost their 5 seconds. The behaviour itself is checked
 * in a browser by `scripts/test-reduced-motion-controls.cjs`.
 */
class ReducedMotionWaitsTest {
    @Test
    fun reduceMotionNeverShortensAReadingTime() {
        val js = File("src/desktopMain/resources/player-ui/controls.js").readText()
        // A second or more is a wait, not an animation step.
        val shortened = Regex("prefersReducedMotion \\? 1 : (\\d+)|animationDelay\\((\\d+)\\)").findAll(js)
            .filter { match -> match.groupValues.drop(1).any { (it.toIntOrNull() ?: 0) >= 1000 } }
            .map { it.value }.toList()
        assertEquals(emptyList(), shortened)
    }
}
