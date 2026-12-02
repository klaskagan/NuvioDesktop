package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-29: the opening's Resume pill, Choose source and status fade, they never pop. */
class OpeningExtrasFadeTest {
    private val dir = File("src/desktopMain/resources/player-ui")
    private val ids = listOf("openingStatus", "openingExtras", "openingResume", "openingChooseSource", "openingProgressTrack")

    @Test
    fun theOpeningExtrasAreNeverToggledWithTheHiddenAttribute() {
        val html = File(dir, "controls.html").readText()
        val js = File(dir, "controls.js").readText()
        ids.forEach { id ->
            assertFalse(Regex("id=\"$id\"[^>]*\\shidden").containsMatchIn(html), "$id starts hidden")
            assertFalse(Regex("\\b$id\\.hidden\\b").containsMatchIn(js), "$id toggles hidden")
            assertTrue(js.contains("$id.classList.toggle(\"concealed\""), "$id fades through concealed")
        }
    }

    @Test
    fun concealedFadesOpacityInsteadOfRemovingDisplay() {
        val css = File(dir, "controls.css").readText()
        val rule = css.substringAfter(".opening-extras.concealed,").substringBefore("}")
        assertTrue(rule.contains("opacity: 0"))
        assertFalse(rule.contains("display"))
        assertTrue(css.contains("transition: opacity 220ms ease, visibility 220ms ease;"))
    }
}
