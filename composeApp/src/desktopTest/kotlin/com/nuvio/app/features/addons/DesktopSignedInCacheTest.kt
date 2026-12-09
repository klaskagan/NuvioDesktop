package com.nuvio.app.features.addons

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-114: signed-in calls skip the URL-keyed HTTP cache; addon calls keep using it. */
class DesktopSignedInCacheTest {
    @Test
    fun signedInRequestsAreNotStored() {
        val request = buildDesktopRequest("GET", "https://api.trakt.tv/sync/history", mapOf("Authorization" to "Bearer abc"), "")
        assertTrue(request.cacheControl.noStore)
        val cookie = buildDesktopRequest("GET", "https://example.com/me", mapOf("cookie" to "session=1"), "")
        assertTrue(cookie.cacheControl.noStore)
    }

    @Test
    fun addonRequestsStayCacheable() {
        val request = buildDesktopRequest("GET", "https://v3-cinemeta.strem.io/catalog/movie/top.json", mapOf("Accept" to "application/json"), "")
        assertFalse(request.cacheControl.noStore)
        assertFalse(desktopRequestCarriesCredentials(mapOf("Authorization" to " ")))
    }
}
