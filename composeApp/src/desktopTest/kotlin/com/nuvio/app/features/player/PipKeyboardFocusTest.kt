package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-33: in the picture-in-picture window Tab never reached Restore (macOS WKWebView tabs
 * only between form fields), the seek bar drew a square outline, and focusing a control scrolled
 * the clipped player so Play was cut off at the top.
 */
class PipKeyboardFocusTest {
    private val dir = File("src/desktopMain/resources/player-ui")
    private val css = File(dir, "controls.css").readText()
    private val js = File(dir, "controls.js").readText()
    private val html = File(dir, "controls.html").readText()

    private fun rule(selector: String): String {
        val start = css.lastIndexOf("$selector {")
        assertTrue(start >= 0, "missing rule $selector")
        return css.substring(start, css.indexOf('}', start))
    }

    @Test
    fun pipClipsTheRoundedPlayerWithoutMakingItScrollable() {
        val pip = rule(".player.pip-mode")
        assertTrue(pip.contains("overflow: clip;"), pip)
        assertFalse(Regex("\\.player\\.pip-mode\\s*\\{[^}]*overflow:\\s*hidden").containsMatchIn(css))
        val reset = js.substringAfter("const resetOverlayDocumentScroll").substringBefore("};")
        assertTrue(reset.contains("document.body, root]"), reset)
        assertTrue(js.contains("root.addEventListener(\"scroll\", resetOverlayDocumentScroll"))
    }

    @Test
    fun tabInPipCyclesThroughItsControlsInVisualOrder() {
        val order = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
            .findAll(js.substringAfter("const PIP_TAB_ORDER = [").substringBefore("];"))
            .map { it.groupValues[1].replace("\\\"", "\"") }
            .toList()
        assertEquals(
            listOf(
                "#pipLockButton", "#pipButton", "#pipCloseButton",
                ".action-pill.transport [data-command=\"seekBack\"]", "#toggle",
                ".action-pill.transport [data-command=\"seekForward\"]", "#seek", "#timeLabel",
            ),
            order,
        )
        order.forEach { selector ->
            val needle = if (selector.startsWith("#")) "id=\"${selector.drop(1)}\"" else selector.substringAfter("[").substringBefore("]")
            assertTrue(html.contains(needle), "controls.html has no $selector")
        }
        val keydown = js.substringAfter("document.addEventListener(\"keydown\", event => {").take(400)
        assertTrue(keydown.trimStart().startsWith("if (event.key === \"Tab\" && state.isInPip"), keydown)
        assertTrue(keydown.contains("movePipTabFocus(event.shiftKey)") && keydown.contains("event.preventDefault()"))
        assertTrue(js.contains("targets[next].focus({ preventScroll: true })"))
        assertTrue(js.contains("isPipLocked ? [pipLockBadge]"), "a locked PiP tabs only to Unlock")
    }

    @Test
    fun pipFocusUsesTheRedesignRingsNotASquareOutline() {
        assertTrue(rule(".scrub:focus-visible").contains("outline: none;"))
        val knob = rule(".seek-wrap:has(.scrub:focus-visible) .seek-knob,\n.seek-wrap:has(.scrub.pip-key-focus) .seek-knob")
        assertTrue(knob.contains("0 0 0 4px rgba(255, 255, 255, .7)"), knob)
        val header = rule(
            ".player.pip-mode .header-button:focus-visible,\n.player.pip-mode .header-button.pip-key-focus,\n" +
                ".player.pip-locked .pip-lock-badge:focus-visible,\n.player.pip-locked .pip-lock-badge.pip-key-focus",
        )
        assertTrue(header.contains("outline: none;") && header.contains("var(--rd-hairline-focused)"), header)
        assertTrue(
            rule(".player.pip-mode .pip-lock-button:focus-visible,\n.player.pip-mode .pip-lock-button.pip-key-focus")
                .contains("var(--rd-hairline-focused)"),
        )
    }

    /** Seen live 8 Dec 2026: Tab moved focus in the PiP window but no ring showed, because WebKit
     *  does not match :focus-visible for focus moved by script. The Tab code marks the control. */
    @Test
    fun tabFocusInPipIsMarkedForTheRingBecauseWebKitSkipsFocusVisible() {
        val move = js.substringAfter("const movePipTabFocus").substringBefore("\n};")
        assertTrue(move.contains("classList.add(\"pip-key-focus\")"), move)
        assertTrue(move.contains("classList.remove(\"pip-key-focus\")"), "the mark leaves on blur")
        assertTrue(css.contains(".player.pip-mode button.action.pip-key-focus"), "transport buttons get the ring")
        assertTrue(css.contains(".player.pip-mode button.action.playback-action.pip-key-focus"), "Play gets its ring")
    }
}
