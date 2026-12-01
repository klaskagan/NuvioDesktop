package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.settings.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandPaletteModelsTest {
    private fun place(label: String, tab: AppScreenTab = AppScreenTab.Home) =
        PaletteItem("goto:$label", label, PaletteGroup.GoTo, PaletteTarget.Tab(tab))

    private fun setting(label: String, keywords: String = "") =
        PaletteItem("setting:$label", label, PaletteGroup.Settings, PaletteTarget.SettingsRailPage(SettingsPage.Advanced), keywords = keywords)

    @Test fun rankingGoesExactPrefixWordStartAnywhereThenLettersInOrder() {
        val q = "sub"
        val scores = listOf("Sub", "Subtitles", "Forward Subtitles", "Unsubscribe", "Somewhere ub b").map { paletteMatchScore(it, q) }
        assertEquals(listOf(1000, 800, 600, 400, 150), scores)
        assertNull(paletteMatchScore("Library", "sub"))
        // Every word somewhere in the name or its extra words.
        assertEquals(300, paletteMatchScore("Preferred Language", "language preferred"))
        assertEquals(300, paletteMatchScore("Preferred Language", "subtitles", keywords = "watch subtitles"))
    }

    @Test fun topHitLeadsThenGroupsInTheirFixedOrder() {
        val sections = buildPaletteSections(
            query = "fav",
            scope = PaletteScope.All,
            goTo = listOf(place("Library"), place("Favorites", AppScreenTab.Favorites)),
            settingsMatches = listOf(setting("Favorite films and shows"), setting("Favorite people")),
        )
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Settings), sections.map { it.group })
        assertEquals("Favorites", sections.first().items.single().label)
        // The Top hit is not repeated in its own group, and empty groups are left out.
        assertEquals(listOf("Favorite films and shows", "Favorite people"), sections[1].items.map { it.label })
    }

    @Test fun aWeakMatchNeverLeadsAsTopHit() {
        val sections = buildPaletteSections("lbr", PaletteScope.All, listOf(place("Library")), emptyList())
        assertEquals(listOf(PaletteGroup.GoTo), sections.map { it.group })
    }

    @Test fun settingsScopeShowsOnlySettingsAndMovieScopeHidesLocalRows() {
        val goTo = listOf(place("Subtitles place"))
        val settings = listOf(setting("Subtitles"))
        val inSettings = buildPaletteSections("subtitles", PaletteScope.Settings, goTo, settings)
        assertTrue(inSettings.flatMap { it.items }.none { it.group == PaletteGroup.GoTo })
        assertEquals("Subtitles", inSettings.rows.first().label)
        assertTrue(buildPaletteSections("subtitles", PaletteScope.Movies, goTo, settings).isEmpty())
    }

    @Test fun settingsFoundByTheirOtherWordsStay() {
        // Settings search found it through its description: the palette keeps it.
        val sections = buildPaletteSections("hdr", PaletteScope.All, emptyList(), listOf(setting("Tone mapping")))
        assertEquals(listOf("Tone mapping"), sections.rows.map { it.label })
    }

    @Test fun settingsOnTheMatchingPageComeBeforeOnesFoundByDescription() {
        val other = setting("Playback", keywords = "playback forward subtitles").copy(key = "setting:playback", subtitle = "Watch › Player")
        val onPage = setting("Font").copy(key = "setting:font", subtitle = "Watch › Subtitles")
        val sections = buildPaletteSections("subtit", PaletteScope.All, emptyList(), listOf(other, onPage))
        assertEquals(listOf("Font", "Playback"), sections.rows.map { it.label })
    }

    @Test fun scopesWrapBothWays() {
        assertEquals(PaletteScope.Movies, PaletteScope.All.next())
        assertEquals(PaletteScope.All, PaletteScope.Settings.next())
        assertEquals(PaletteScope.Settings, PaletteScope.All.previous())
    }
}
