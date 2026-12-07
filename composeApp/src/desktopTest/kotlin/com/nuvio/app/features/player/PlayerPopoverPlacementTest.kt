package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-35: the Settings, Audio & subtitles and Chapters popovers sat 64 px above the bar's
 * bottom, which is lower than the top of the seek row, so they covered the right end of the seek
 * bar and the time label at every width. They now share the side panels' edges: 12 above the seek
 * track and below the top buttons. Measured in the served controls page at 800, 1024 and 1792 wide.
 */
class PlayerPopoverPlacementTest {
    private val css = File("src/desktopMain/resources/player-ui/controls.css").readText()

    /** Top-level declarations for [selector], later rules overriding earlier ones (media blocks ignored). */
    private fun declarations(selector: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        Regex("""(?m)^(?=\S)([^{}@/]+)\{([^}]*)\}""").findAll(css)
            .filter { match -> match.groupValues[1].split(',').any { it.trim() == selector } }
            .forEach { match ->
                match.groupValues[2].split(';').forEach { declaration ->
                    val name = declaration.substringBefore(':', "").trim()
                    if (name.isNotEmpty()) result[name] = declaration.substringAfter(':').trim()
                }
            }
        return result
    }

    @Test
    fun popoversOpenAboveTheSeekBarLikeTheSidePanels() {
        val sidePanel = declarations(".side-panel")
        assertEquals("var(--side-panel-bottom)", sidePanel["bottom"])
        for (popover in listOf(".settings-menu", ".tracks-popover", ".chapters-popover")) {
            val rule = declarations(popover)
            assertEquals("var(--side-panel-bottom)", rule["bottom"], "$popover bottom")
            assertEquals(
                "calc(100% - var(--side-panel-top) - var(--side-panel-bottom))",
                rule["max-height"],
                "$popover max-height",
            )
        }
    }

    @Test
    fun thePanelBottomClearsTheSeekRow() {
        // Measured: this ends 12 above the seek track and 4 above the seek row at every breakpoint.
        val root = Regex("""--side-panel-bottom:\s*([^;]+);""").find(css)!!.groupValues[1].trim()
        assertEquals("calc(var(--slider-bottom) + var(--recommendation-lift, 0px) + 88px)", root)
    }
}
