package com.nuvio.app.features.library

import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingLibraryTabKind
import com.nuvio.app.features.tracking.TrackingProviderId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Home design "Up next · library sources": each source's Save list is found without naming it. */
class LibrarySaveListTest {
    private fun tab(key: String, kind: TrackingLibraryTabKind) =
        TrackingLibraryTab(key = key, title = key, providerId = TrackingProviderId.TRAKT, kind = kind)

    @Test
    fun watchlistSourcesSaveToTheirWatchlist() {
        // Trakt and MDBList flip their watchlist key and leave the other lists alone.
        val tabs = listOf(tab("watchlist", TrackingLibraryTabKind.WATCHLIST), tab("for-nuvio", TrackingLibraryTabKind.PERSONAL))
        val key = defaultSaveListKey(tabs) { current -> current + ("watchlist" to (current["watchlist"] != true)) }
        assertEquals("watchlist", key)
    }

    @Test
    fun statusSourcesSaveToTheirPlanningStatus() {
        // WeTrakr and Simkl clear every status and turn on one: Planning / Plan to Watch.
        val tabs = listOf("watching", "planning", "watched").map { tab(it, TrackingLibraryTabKind.STATUS) }
        val key = defaultSaveListKey(tabs) { current -> current.mapValues { false } + ("planning" to true) }
        assertEquals("planning", key)
    }

    @Test
    fun aSourceWithNoListsHasNoSaveList() {
        assertNull(defaultSaveListKey(emptyList()) { it })
    }
}
