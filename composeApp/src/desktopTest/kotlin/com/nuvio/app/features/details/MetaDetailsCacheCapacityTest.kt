package com.nuvio.app.features.details

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-166: a Trakt refresh reads the details of up to 110 titles back through this cache. While
 * it held 64, each of the 110 pushed out one that the same pass still needed, so every pass missed
 * all of them and went back to the addons.
 */
class MetaDetailsCacheCapacityTest {
    @AfterTest
    fun clear() {
        MetaDetailsRepository.clear()
    }

    @Test
    fun theCacheKeepsEveryTitleOneTraktRefreshReads() {
        MetaDetailsRepository.clear()
        val titles = (1..TRAKT_HYDRATION_TITLES).map { MetaDetails(id = "tt$it", type = "series", name = "Show $it") }
        titles.forEach(MetaDetailsRepository::showCachedForTest)

        val dropped = titles.count { !MetaDetailsRepository.isCachedForTest(it.type, it.id) }
        assertEquals(0, dropped, "titles the same refresh would have to fetch again")
    }

    private companion object {
        /** METADATA_HYDRATION_LIMIT in TraktProgressRepository. */
        const val TRAKT_HYDRATION_TITLES = 110
    }
}
