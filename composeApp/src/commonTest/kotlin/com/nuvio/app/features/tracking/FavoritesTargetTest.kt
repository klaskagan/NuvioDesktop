package com.nuvio.app.features.tracking

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FavoritesTargetTest {
    private class Fake(
        override val providerId: TrackingProviderId,
        override val supportsTitles: Boolean = true,
        override val supportsPeople: Boolean = false,
    ) : TrackingFavoritesProvider {
        override suspend fun isFavorite(profileId: Int, media: TrackingMediaReference): Boolean? = null
        override suspend fun setFavorite(profileId: Int, media: TrackingMediaReference, favorite: Boolean) = true
    }

    private val trakt = Fake(TrackingProviderId.TRAKT)
    private val wetrakr = Fake(TrackingProviderId.WETRAKR, supportsPeople = true)
    private val all = listOf(wetrakr, trakt)
    private val everyone = TrackingProviderId.entries.toSet()

    private fun titles(setting: String?, connected: Set<TrackingProviderId> = everyone) =
        favoritesTarget(all, connected, setting) { it.supportsTitles }?.providerId

    private fun people(setting: String?, connected: Set<TrackingProviderId> = everyone) =
        favoritesTarget(all, connected, setting) { it.supportsPeople }?.providerId

    @Test
    fun `automatic picks the first capable connected tracker in tracker order`() {
        assertEquals(TrackingProviderId.TRAKT, titles(null))
        assertEquals(TrackingProviderId.WETRAKR, titles(null, setOf(TrackingProviderId.WETRAKR)))
        assertEquals(TrackingProviderId.WETRAKR, people(null))
    }

    @Test
    fun `a picked source wins while it is connected and falls back when it is not`() {
        assertEquals(TrackingProviderId.WETRAKR, titles("wetrakr"))
        assertEquals(TrackingProviderId.TRAKT, titles("wetrakr", setOf(TrackingProviderId.TRAKT)))
    }

    @Test
    fun `a tracker that cannot keep a kind is never its source`() {
        // Trakt keeps titles only: picking it for people falls back to the tracker that keeps people.
        assertEquals(TrackingProviderId.WETRAKR, people("trakt"))
        assertNull(people(null, setOf(TrackingProviderId.TRAKT)))
    }

    @Test
    fun `off hides the kind even with capable trackers connected`() {
        assertNull(titles(FAVORITES_SOURCE_OFF))
        assertNull(people(FAVORITES_SOURCE_OFF))
    }

    @Test
    fun `an MDBList-only profile gets MDBList for titles and people`() {
        val mdblist = Fake(TrackingProviderId.MDBLIST, supportsPeople = true)
        val registered = listOf(wetrakr, trakt, mdblist)
        val connected = setOf(TrackingProviderId.MDBLIST)
        assertEquals(TrackingProviderId.MDBLIST, favoritesTarget(registered, connected, null) { it.supportsTitles }?.providerId)
        assertEquals(TrackingProviderId.MDBLIST, favoritesTarget(registered, connected, null) { it.supportsPeople }?.providerId)
        // A saved choice of a tracker that is not connected falls back to MDBList.
        assertEquals(TrackingProviderId.MDBLIST, favoritesTarget(registered, connected, "trakt") { it.supportsTitles }?.providerId)
    }

    @Test
    fun `a tracker that gains people support shows up without a code change`() {
        val traktWithPeople = Fake(TrackingProviderId.TRAKT, supportsPeople = true)
        assertEquals(TrackingProviderId.TRAKT, favoritesTarget(listOf(wetrakr, traktWithPeople), everyone, null) { it.supportsPeople }?.providerId)
    }
}
