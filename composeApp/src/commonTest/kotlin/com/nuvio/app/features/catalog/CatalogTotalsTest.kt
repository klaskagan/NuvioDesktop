package com.nuvio.app.features.catalog

import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogTotalsTest {
    @Test
    fun aWholeListShowsItsLoadedCount() {
        assertEquals("12", catalogCountLabel(known = 12, sourceTotal = null, hasMore = false))
    }

    @Test
    fun aLongerListShowsTheSourcesTotal() {
        // Lucasfilm on TMDB: 40 loaded, total_results 58.
        assertEquals("58", catalogCountLabel(known = 40, sourceTotal = 58, hasMore = true))
    }

    @Test
    fun aSourceWithoutATotalShowsPlus() {
        // Addon catalogs report no total; the list is not paged through to count it.
        assertEquals("40+", catalogCountLabel(known = 40, sourceTotal = null, hasMore = true))
    }
}
