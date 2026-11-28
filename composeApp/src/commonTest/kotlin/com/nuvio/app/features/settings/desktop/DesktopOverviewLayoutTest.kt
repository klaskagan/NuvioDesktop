package com.nuvio.app.features.settings.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopOverviewLayoutTest {
    private val profile = tileId(DesktopSettingsDestination.Profiles)
    private val look = tileId(DesktopSettingsDestination.Appearance)
    private val downloads = tileId(DesktopSettingsDestination.Downloads)
    private val subs = cardId(OverviewCardKeys.PreferredSubtitles)
    private val autoplay = cardId(OverviewCardKeys.AutoPlayNext)

    @Test fun newProfilesStartWithFiveTilesAndSixCards() {
        val layout = DesktopOverviewLayout.of(null)
        assertEquals(5, layout.tiles.size)
        assertEquals(6, layout.cards.size)
    }

    @Test fun anEmptyStoredListStaysEmpty() {
        // Removing everything is a choice: it must not come back as the default.
        assertEquals(emptyList(), DesktopOverviewLayout.of(emptyList()).ids)
    }

    @Test fun storedListsDropBlanksRepeatsAndMalformedIds() {
        val layout = DesktopOverviewLayout.of(listOf(subs, " ", subs, "nonsense", "tile:", profile))
        assertEquals(listOf(subs, profile), layout.ids)
    }

    @Test fun unknownIdsAreKeptForOtherBuilds() {
        val layout = DesktopOverviewLayout.of(listOf("tile:SomeFuturePage", "card:some-future-row"))
        assertEquals(2, layout.ids.size)
        assertEquals(null, layout.tiles.single().overviewTileDestination())
    }

    @Test fun addPutsItemsAtTheEndOnceOnly() {
        val layout = DesktopOverviewLayout(listOf(profile, subs)).add(look).add(look).add(autoplay)
        assertEquals(listOf(profile, look), layout.tiles)
        assertEquals(listOf(subs, autoplay), layout.cards)
    }

    @Test fun moveOntoShiftsWithinOneKindOnly() {
        val layout = DesktopOverviewLayout(listOf(profile, look, downloads, subs, autoplay))
        assertEquals(listOf(downloads, profile, look), layout.moveOnto(downloads, profile).tiles)
        // A tile dropped on a card stays where it was.
        assertEquals(layout, layout.moveOnto(profile, subs))
    }

    @Test fun stepSkipsHiddenItems() {
        val layout = DesktopOverviewLayout(listOf(profile, look, downloads))
        assertEquals(listOf(look, downloads, profile), layout.step(profile, 1, hidden = setOf(look)).tiles)
        assertEquals(layout, layout.step(profile, -1))
    }

    @Test fun removeDropsTheItem() {
        assertEquals(listOf(profile), DesktopOverviewLayout(listOf(profile, subs)).remove(subs).ids)
    }
}
