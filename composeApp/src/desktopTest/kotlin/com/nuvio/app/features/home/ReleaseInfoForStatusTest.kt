package com.nuvio.app.features.home

import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-94: an ended series no longer shows an open year range next to its ENDED badge. */
class ReleaseInfoForStatusTest {
    @Test
    fun finishedSeriesCloseTheRange() {
        assertEquals("2026", releaseInfoForStatus("2026–", "Ended"))
        assertEquals("2019", releaseInfoForStatus("2019-", "Canceled"))
        assertEquals("2026", releaseInfoForStatus("2026–2026", null))
    }

    @Test
    fun runningSeriesAndRealRangesStay() {
        assertEquals("2005–", releaseInfoForStatus("2005–", "Returning Series"))
        assertEquals("2005–", releaseInfoForStatus("2005–", null))
        assertEquals("2011–2019", releaseInfoForStatus("2011–2019", "Ended"))
        assertEquals("2024-05-01", releaseInfoForStatus("2024-05-01", "Ended"))
    }
}
