package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-5: the player page's opening backdrop must not be its own compositing layer. As one,
 * macOS blended the vignette over it after colour-matching each layer to the display, so the
 * page's shadows were darker than the app's opening and the picture dimmed at the hand-off.
 */
class OpeningBackdropLayerTest {
    private val css = File("src/desktopMain/resources/player-ui/controls.css").readText()

    /** Declarations of the last rule whose selector list has [selector], which is the one that wins. */
    private fun lastRule(selector: String): Map<String, String> {
        val rule = Regex("""(?m)^(?=\S)([^{}@/]+)\{([^}]*)\}""").findAll(css).last { match ->
            match.groupValues[1].split(',').any { it.trim() == selector }
        }
        return rule.groupValues[2].split(';').mapNotNull { declaration ->
            val name = declaration.substringBefore(':', "").trim()
            if (name.isEmpty()) null else name to declaration.substringAfter(':').trim()
        }.toMap()
    }

    @Test
    fun theLoadedBackdropIsNotPromotedToItsOwnLayer() {
        val rule = lastRule(".opening-overlay.has-artwork .opening-artwork.image-loaded")
        assertEquals("auto", rule["will-change"])
        assertEquals("none", rule["transform"])
        assertEquals("none", rule["filter"])
        assertEquals("none", rule["animation"])
    }

    @Test
    fun theFirstOpeningHasNoBackdropFadeRunning() {
        // A running opacity transition promotes the backdrop for its duration.
        val rule = lastRule(".opening-overlay.instant .opening-artwork")
        assertTrue(rule["transition"].orEmpty().startsWith("none"))
    }
}
