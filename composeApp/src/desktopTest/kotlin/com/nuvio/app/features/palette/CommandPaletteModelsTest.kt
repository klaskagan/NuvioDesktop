package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchTitleType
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

    private fun title(name: String, type: String = "movie", year: String? = null, rating: String? = null) =
        MetaPreview(id = "tt-$name", type = type, name = name, releaseInfo = year, imdbRating = rating)

    @Test fun titleRowsShowYearTypeAndScoreAndCopyAsTitleAndYear() {
        val bear = title("The Bear", type = "series", year = "2022", rating = "8.5")
        assertEquals("2022 · Series · ★ 8.5", bear.toPaletteItem("Film", "Series").subtitle)
        assertEquals("1972 · Film", title("The Godfather", year = "1972").toPaletteItem("Film", "Series").subtitle)
        assertEquals("The Bear (2022)", bear.paletteCopyText())
        assertEquals("Untitled", title("Untitled").paletteCopyText())
    }

    @Test fun fiveTitlesShowUnderATitleThatLeadsAsTopHit() {
        val titles = listOf("The Bear", "The Dark Knight", "The Godfather", "The Pitt", "The Terminal", "The Matrix", "The Thing")
            .map { title(it).toPaletteItem("Film", "Series") }
        val sections = buildPaletteSections("the", PaletteScope.All, emptyList(), emptyList(), titles)
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Titles), sections.map { it.group })
        assertEquals("The Bear", sections[0].items.single().label)
        assertEquals(listOf("The Dark Knight", "The Godfather", "The Pitt", "The Terminal", "The Matrix"), sections[1].items.map { it.label })
        // Scoped to Movies: the heading is the scope, and nothing leads as Top hit.
        assertEquals(listOf(PaletteGroup.Titles), buildPaletteSections("the", PaletteScope.Movies, emptyList(), emptyList(), titles).map { it.group })
    }

    @Test fun loadingTitlesHoldAPlaceholderGroupInTheirPlace() {
        val sections = buildPaletteSections("lib", PaletteScope.All, listOf(place("Library")), emptyList(), titlesLoading = true)
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Titles), sections.map { it.group })
        assertTrue(sections[1].loading)
        assertTrue(sections[1].items.isEmpty())
        // Settings never searches titles, so it never waits for them.
        assertTrue(buildPaletteSections("lib", PaletteScope.Settings, emptyList(), emptyList(), titlesLoading = true).isEmpty())
    }

    @Test fun titleTypesSplitLikeSearchTabs() {
        assertEquals(SearchTitleType.Movies, PaletteScope.Movies.titleType)
        assertNull(PaletteScope.All.titleType)
        assertTrue(SearchTitleType.Movies.matches("movie"))
        assertTrue(SearchTitleType.Shows.matches("series"))
        assertTrue(SearchTitleType.Shows.matches("tv"))
        assertTrue(!SearchTitleType.Shows.matches("Movie"))
    }

    @Test fun scopesStopAtTheEnds() {
        assertEquals(PaletteScope.Movies, PaletteScope.All.next())
        assertEquals(PaletteScope.Settings, PaletteScope.Shows.next())
        assertEquals(PaletteScope.Settings, PaletteScope.Settings.next())
        assertEquals(PaletteScope.Shows, PaletteScope.Settings.previous())
        assertEquals(PaletteScope.All, PaletteScope.All.previous())
    }
}
