package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchPerson
import com.nuvio.app.features.search.SearchTitleType
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktop.OverviewControl
import com.nuvio.app.features.settings.desktop.OverviewKeyedControl
import com.nuvio.app.core.ui.RedesignMenuOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
    // People: Search's own people from the title search, in All only.
    private fun person(name: String, id: Int = name.hashCode(), department: String? = "Acting", known: List<String> = emptyList()) =
        SearchPerson(tmdbId = id, name = name, profilePhoto = "https://img/$id.jpg", department = department, knownForTitles = known)
            .toPaletteItem { "Known for $it" }

    private fun titleRow(name: String) =
        MetaPreview(id = "tt-$name", type = "movie", name = name, releaseInfo = "2010").toPaletteItem("Film", "Series")

    @Test fun peopleFollowTitlesUpToThreeInSearchOrder() {
        val people = listOf("Tom Hardy", "Tom Holland", "Tom Hanks", "Tom Cruise").map { person(it) }
        val sections = buildPaletteSections(
            query = "tom",
            scope = PaletteScope.All,
            goTo = emptyList(),
            settingsMatches = emptyList(),
            titles = listOf(titleRow("Tomb Raider")),
            people = people,
        )
        // "Tomb Raider" leads as Top hit (a title beats a person on the same score).
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.People), sections.map { it.group })
        assertEquals("Tomb Raider", sections[0].items.single().label)
        assertEquals(listOf("Tom Hardy", "Tom Holland", "Tom Hanks"), sections[1].items.map { it.label })
        val withLocal = buildPaletteSections("tom", PaletteScope.All, listOf(place("Tomorrow")), emptyList(), listOf(titleRow("Tomb Raider")), people = people)
        // Titles, then People, then Go to.
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Titles, PaletteGroup.People), withLocal.map { it.group })
        assertEquals(PaletteTarget.Tab(AppScreenTab.Home), withLocal[0].items.single().target)
    }

    @Test fun peopleShowOnlyInAll() {
        val people = listOf(person("Christopher Nolan", department = "Directing"))
        listOf(PaletteScope.Movies, PaletteScope.Shows, PaletteScope.Settings).forEach { scope ->
            val sections = buildPaletteSections("nolan", scope, emptyList(), emptyList(), people = people)
            assertTrue(sections.rows.none { it.target is PaletteTarget.Person }, "$scope")
        }
        // A word start of the name: the person leads as Top hit in All.
        val inAll = buildPaletteSections("nolan", PaletteScope.All, emptyList(), emptyList(), people = people)
        assertEquals(listOf(PaletteGroup.TopHit), inAll.map { it.group })
        assertEquals(PaletteTarget.Person::class, inAll.rows.single().target::class)
        assertEquals(listOf(PaletteGroup.People), buildPaletteSections("chris nol", PaletteScope.All, emptyList(), emptyList(), people = people).map { it.group })
    }

    @Test fun aPersonsExactNameLeadsAsTopHit() {
        val sections = buildPaletteSections(
            query = "keanu reeves",
            scope = PaletteScope.All,
            goTo = emptyList(),
            settingsMatches = emptyList(),
            titles = listOf(titleRow("John Wick")),
            people = listOf(person("Keanu Reeves", known = listOf("John Wick", "The Matrix")), person("Keanu Pires")),
        )
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Titles, PaletteGroup.People), sections.map { it.group })
        val top = sections[0].items.single()
        assertEquals("Keanu Reeves", top.label)
        assertEquals("Acting · Known for John Wick, The Matrix", top.subtitle)
        assertEquals("https://img/${"Keanu Reeves".hashCode()}.jpg", top.poster)
        assertEquals(listOf("Keanu Pires"), sections[2].items.map { it.label })
    }

    @Test fun aPickedPersonComesBackFromRecents() {
        val item = person("Greta Gerwig", id = 45400, department = "Directing", known = listOf("Barbie"))
        val pick = assertNotNull(item.toRecentPick())
        val restored = pick.target() as PaletteTarget.Person
        assertEquals(45400, restored.person.tmdbId)
        assertEquals("Greta Gerwig", restored.person.name)
        assertEquals("https://img/45400.jpg", restored.person.profilePhoto)
        // The department survives, so the person page still leads with crew credits.
        assertTrue(restored.person.isDirector)
        assertEquals(item.subtitle, pick.subtitle)
        // Saved and loaded as JSON like every pick, and picks saved before people still load.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val roundTrip = json.decodeFromString<List<PaletteRecentPick>>(json.encodeToString(listOf(pick)))
        assertEquals(restored, roundTrip.single().target())
        val old = json.decodeFromString<List<PaletteRecentPick>>("""[{"key":"title:movie:tt1","kind":"title","label":"Heat","id":"tt1","type":"movie"}]""")
        assertTrue(old.single().target() is PaletteTarget.Title)
    }

    // Settings hits show their value and ⌘↵ changes it (design "Settings hits", owner 6 Dec 2026).
    private fun settingRow(key: String, label: String = key, subtitle: String = "Look › Home") = PaletteItem(
        "setting:$key", label, PaletteGroup.Settings, PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.Advanced)), subtitle,
    )

    @Test fun aSwitchSaysOnOrOffAndItsChangeFlipsIt() {
        val changes = mutableListOf<Boolean>()
        val value = assertNotNull(OverviewControl.Toggle(false) { changes += it }.paletteValue("On", "Off"))
        assertEquals("Off", value.label)
        value.change!!()
        assertEquals(listOf(true), changes)
        assertEquals("On", OverviewControl.Toggle(true) {}.paletteValue("On", "Off")?.label)
    }

    @Test fun aChoiceShowsItsLabelAndStepsToTheNextOptionWrapping() {
        val picked = mutableListOf<String>()
        val labels = mapOf("off" to "Off", "ask" to "Ask", "auto" to "Auto")
        val auto = assertNotNull(OverviewControl.Choice(listOf("off", "ask", "auto"), "auto", labels) { picked += it }.paletteValue("On", "Off"))
        assertEquals("Auto", auto.label)
        auto.change!!()
        assertEquals(listOf("off"), picked)
        OverviewControl.Choice(listOf("off", "ask", "auto"), "off", labels) { picked += it }.paletteValue("On", "Off")!!.change!!()
        assertEquals(listOf("off", "ask"), picked)
        // More than four options only show the value.
        val five = (1..5).map { "$it" }
        assertNull(OverviewControl.Choice(five, "1", five.associateWith { it }) {}.paletteValue("On", "Off")?.change)
    }

    @Test fun aMenuShowsItsSelectedOptionAndAnActionShowsNothing() {
        val menu = OverviewControl.Menu("English", listOf(RedesignMenuOption("en", "English"), RedesignMenuOption("lt", "Lithuanian")), "lt") {}
        val value = assertNotNull(menu.paletteValue("On", "Off"))
        assertEquals("Lithuanian", value.label)
        assertNull(value.change)
        assertNull(OverviewControl.Action("Sync now", {}).paletteValue("On", "Off"))
    }

    @Test fun onlySettingRowsWithAControlThatShowOnTheirPageGetAValue() {
        val controls = mapOf(
            "amoled" to OverviewKeyedControl(OverviewControl.Toggle(true) {}),
            "hover-trailers" to OverviewKeyedControl(OverviewControl.Toggle(false) {}),
            "playback-p2p-enabled" to OverviewKeyedControl(OverviewControl.Toggle(false) {}, asksFirst = true),
            "Home" to OverviewKeyedControl(OverviewControl.Toggle(false) {}),
        )
        val rows = listOf(
            settingRow("amoled"), settingRow("hover-trailers"), settingRow("playback-p2p-enabled"), settingRow("no-control"),
            PaletteItem("rail:Home", "Home", PaletteGroup.Settings, PaletteTarget.SettingsRailPage(SettingsPage.Advanced)),
        ).withSettingValues(controls, hiddenKeys = setOf("hover-trailers"), on = "On", off = "Off").associate { it.key to it.value }
        assertEquals(PaletteSettingValue("On", {}), rows["setting:amoled"])
        assertTrue(rows.getValue("setting:amoled")!!.changeable)
        // Hidden behind an off switch: no value, nothing to change.
        assertNull(rows["setting:hover-trailers"])
        // Turning P2P on asks first on its page: the value shows, the change stays there.
        assertEquals(false, rows["setting:playback-p2p-enabled"]?.changeable)
        assertEquals("Off", rows["setting:playback-p2p-enabled"]?.label)
        assertNull(rows["setting:no-control"])
        // A rail page row shows no value.
        assertNull(rows["rail:Home"])
    }

    @Test fun aHiddenRowsTurnOnLineNeverMovesSettingRows() {
        // Changing a switch from the palette can hide another row: its subtitle gains the Turn on line.
        val shown = listOf(settingRow("a", "Sound alpha"), settingRow("b", "Sound beta"))
        val hidden = listOf(settingRow("a", "Sound alpha"), settingRow("b", "Sound beta", subtitle = "Look › Home · Turn on Preview to see it"))
        fun order(rows: List<PaletteItem>) = buildPaletteSections("preview", PaletteScope.Settings, emptyList(), rows).rows.map { it.key }
        assertEquals(order(shown), order(hidden))
    }
}
