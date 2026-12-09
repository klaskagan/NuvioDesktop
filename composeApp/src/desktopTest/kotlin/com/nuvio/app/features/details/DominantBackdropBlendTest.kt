package com.nuvio.app.features.details

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DominantBackdropBlendTest {
    private val page = Color(0xFF0E0E10)

    @Test
    fun paleDominantColourStaysDark() {
        // NUVIO-BUG-103: a pale sky turned the whole Details page light grey.
        val tint = dominantBackdropBlendColor(Color(0xFFDDE6EE), page)
        assertTrue(tint.luminance() <= DominantBackdropMaxLuminance + 0.001f, "luminance ${tint.luminance()}")
        assertTrue(tint.blue >= tint.red, "keeps the cool hue")
    }

    @Test
    fun darkDominantColourIsUnchanged() {
        val dominant = Color(0xFF2A1A40)
        val expected = Color(
            page.red + (dominant.red - page.red) * 0.42f,
            page.green + (dominant.green - page.green) * 0.42f,
            page.blue + (dominant.blue - page.blue) * 0.42f,
        )
        val tint = dominantBackdropBlendColor(dominant, page)
        assertEquals(expected.red, tint.red, 0.001f)
        assertEquals(expected.blue, tint.blue, 0.001f)
    }
}
