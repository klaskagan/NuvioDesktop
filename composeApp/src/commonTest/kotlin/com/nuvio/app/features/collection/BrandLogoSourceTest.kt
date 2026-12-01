package com.nuvio.app.features.collection

import kotlin.test.Test
import kotlin.test.assertEquals

class BrandLogoSourceTest {
    @Test
    fun aStudioFilteredDiscoverRowUsesItsFirstCompany() {
        // A service's Marvel row: discover filtered by Marvel Studios (420), not a company source.
        val marvel = CollectionSource(provider = "tmdb", tmdbSourceType = "DISCOVER", filters = TmdbCollectionFilters(withCompanies = "420"))
        assertEquals(TmdbCollectionSourceType.COMPANY to 420, TmdbCollectionSourceResolver.brandOf(marvel))
        val dc = marvel.copy(filters = TmdbCollectionFilters(withCompanies = "184898|128064|9993"))
        assertEquals(TmdbCollectionSourceType.COMPANY to 184898, TmdbCollectionSourceResolver.brandOf(dc))
    }

    @Test
    fun companyAndNetworkSourcesUseTheirOwnId() {
        assertEquals(TmdbCollectionSourceType.COMPANY to 1, TmdbCollectionSourceResolver.brandOf(CollectionSource(provider = "tmdb", tmdbSourceType = "COMPANY", tmdbId = 1)))
        assertEquals(TmdbCollectionSourceType.NETWORK to 2739, TmdbCollectionSourceResolver.brandOf(CollectionSource(provider = "tmdb", tmdbSourceType = "NETWORK", tmdbId = 2739)))
        assertEquals(null, TmdbCollectionSourceResolver.brandOf(CollectionSource(provider = "tmdb", tmdbSourceType = "DISCOVER")))
    }
}
