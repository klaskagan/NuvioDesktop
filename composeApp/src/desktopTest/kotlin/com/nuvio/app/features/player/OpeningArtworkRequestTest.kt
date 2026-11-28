package com.nuvio.app.features.player

import coil3.PlatformContext
import coil3.request.crossfadeMillis
import kotlin.test.Test
import kotlin.test.assertEquals

class OpeningArtworkRequestTest {
    /**
     * The opening reveals itself over the page playback starts from once its backdrop loads. A
     * crossfading backdrop is still mostly black at that moment, which showed as a dark dip
     * ("Dark flash when playback starts from Home"), so the request must not crossfade even though
     * the app's image loader does by default.
     */
    @Test fun openingBackdropPaintsWithoutCrossfade() {
        val request = openingArtworkRequest(PlatformContext.INSTANCE, "https://example.com/backdrop.jpg")
        assertEquals(0, request.crossfadeMillis)
        assertEquals("https://example.com/backdrop.jpg", request.data)
    }
}
