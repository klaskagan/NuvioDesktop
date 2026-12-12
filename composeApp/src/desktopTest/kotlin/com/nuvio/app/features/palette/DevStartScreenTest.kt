package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.settings.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DevStartScreenTest {
    private fun palette(target: PaletteTarget) = DevStartScreen.Palette(target)

    @Test fun tabsAndHomeSectionsAreTheirPaletteTargets() {
        assertEquals(palette(PaletteTarget.Tab(AppScreenTab.Home)), parseDevStartScreen("home"))
        assertEquals(palette(PaletteTarget.Tab(AppScreenTab.Favorites)), parseDevStartScreen(" Favorites "))
        assertEquals(palette(PaletteTarget.HomeSection(HomeTab.Movies)), parseDevStartScreen("home/movies"))
        assertEquals(palette(PaletteTarget.HomeSection(HomeTab.MyLists)), parseDevStartScreen("home/my-lists"))
        assertEquals(palette(PaletteTarget.HomeSection(HomeTab.ForYou)), parseDevStartScreen("Home/For you"))
        assertEquals(palette(PaletteTarget.Downloads), parseDevStartScreen("downloads"))
        assertEquals(palette(PaletteTarget.TrailerReels), parseDevStartScreen("reels"))
        assertEquals(palette(PaletteTarget.TrailerReels), parseDevStartScreen("Trailer-Reels"))
    }

    @Test fun settingsPagesMatchByNameOrByTheEndOfTheirName() {
        assertEquals(palette(PaletteTarget.Tab(AppScreenTab.Settings)), parseDevStartScreen("settings"))
        assertEquals(palette(PaletteTarget.SettingsRailPage(SettingsPage.Appearance)), parseDevStartScreen("settings/appearance"))
        assertEquals(palette(PaletteTarget.SettingsRailPage(SettingsPage.PlaybackSubtitles)), parseDevStartScreen("settings/subtitles"))
        assertEquals(palette(PaletteTarget.SettingsRailPage(SettingsPage.PlaybackSubtitles)), parseDevStartScreen("settings/playback-subtitles"))
        // "Playback" is a page of its own, not the start of several.
        assertEquals(palette(PaletteTarget.SettingsRailPage(SettingsPage.Playback)), parseDevStartScreen("settings/playback"))
        assertNull(parseDevStartScreen("settings/no-such-page"))
    }

    @Test fun searchKeepsItsTextAndDetailsBecomeAnAppLink() {
        assertEquals(palette(PaletteTarget.Tab(AppScreenTab.Search)), parseDevStartScreen("search"))
        assertEquals(DevStartScreen.Search("the bear"), parseDevStartScreen("search/the bear"))
        assertEquals(DevStartScreen.AppUrl("nuvio://meta?type=movie&id=tt0111161"), parseDevStartScreen("details/movie/tt0111161"))
        assertEquals(DevStartScreen.AppUrl("nuvio://meta?type=series&id=tmdb%3A1399"), parseDevStartScreen("details/series/tmdb:1399"))
        assertEquals(DevStartScreen.AppUrl("nuvio://downloads"), parseDevStartScreen("nuvio://downloads"))
        assertEquals(
            palette(PaletteTarget.Folder("nuvio-streaming", "streaming_hbo-max", "HBO Max")),
            parseDevStartScreen("service/hbo-max"),
        )
        assertNull(parseDevStartScreen("service/no-such-service"))
    }

    @Test fun paletteOpensThePaletteItself() {
        assertEquals(DevStartScreen.OpenPalette, parseDevStartScreen("palette"))
        assertEquals(DevStartScreen.OpenPalette, parseDevStartScreen("command-palette"))
        assertNull(parseDevStartScreen("palette/extra"))
    }

    @Test fun specsThatNameNothingAreRefused() {
        listOf("", "  ", "nowhere", "home/nowhere", "details/movie", "details/person/1", "library/extra").forEach {
            assertNull(parseDevStartScreen(it), it)
        }
    }
}
