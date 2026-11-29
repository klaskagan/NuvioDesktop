package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.PlayerControlPicture
import com.nuvio.app.features.player.PlayerControlsState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopPlayerBrightnessTest {
    @Test
    fun levelsStayInsideTheSliderRangeAndSnapToWholePercent() {
        assertEquals(0.2f, 0.05f.coerceDesktopBrightness())
        assertEquals(1.5f, 3f.coerceDesktopBrightness())
        assertEquals(0.63f, 0.6312f.coerceDesktopBrightness())
        assertEquals(1f, Float.NaN.coerceDesktopBrightness())
    }

    @Test
    fun onlyLevelsAbove100PercentChangeMpvGamma() {
        // Dimming is the controls page's black layer, so mpv stays neutral at and below 100 %.
        assertEquals(0, desktopBrightnessMpvGamma(0.2f))
        assertEquals(0, desktopBrightnessMpvGamma(1f))
        assertEquals(6, desktopBrightnessMpvGamma(1.1f))
        assertEquals(30, desktopBrightnessMpvGamma(1.5f))
        assertEquals(30, desktopBrightnessMpvGamma(9f))
    }

    @Test
    fun controlsJsonCarriesLevelsAbove100Percent() {
        val state = PlayerControlsState(picture = PlayerControlPicture(brightnessLabel = "Brightness", brightness = 1.4f))
        val payload = Json.parseToJsonElement(state.toControlsJson(false) {}).jsonObject
        assertEquals(1.4f, payload.getValue("brightness").jsonPrimitive.float)
        assertEquals("Brightness", payload.getValue("brightnessLabel").jsonPrimitive.content)
    }
}
