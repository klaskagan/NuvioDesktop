package com.nuvio.app.features.go3

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.StreamingRowLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Go3BrowseTest {
    private fun item(id: Long, title: String, year: Int?, series: Boolean = false, original: String = title, free: Boolean = false) =
        Go3Item(id, series, "slug-$id", title, original, year, free = free)

    private fun result(name: String, year: String?, type: String = "movie") = MetaPreview("tmdb:$name-$year", type, name, releaseInfo = year)

    @Test
    fun aGo3TitleMatchesNuviosTitleOfTheSameNameTypeAndYear() {
        val results = listOf(result("Dune", "1984"), result("Dune", "2021"), result("Dune", "2021", type = "series"))
        assertEquals("tmdb:Dune-2021", Go3Match.pick(item(1, "Kopa", 2021, original = "Dune"), results)?.id)
        assertNull(Go3Match.pick(item(2, "Dune", 2000), results))
    }

    @Test
    fun aSeriesMayBeListedUpToTwoYearsApart() {
        val results = listOf(result("The Office", "2005", type = "series"))
        assertEquals("tmdb:The Office-2005", Go3Match.pick(item(3, "The Office", 2007, series = true), results)?.id)
        assertNull(Go3Match.pick(item(4, "The Office", 2008, series = true), results))
    }

    @Test
    fun withoutAYearOnlyASingleNamedTitleCounts() {
        assertEquals("tmdb:Heat-1995", Go3Match.pick(item(5, "Heat", null), listOf(result("Heat", "1995")))?.id)
        assertNull(Go3Match.pick(item(6, "Heat", null), listOf(result("Heat", "1995"), result("Heat", "1986"))))
    }

    @Test
    fun aTitleIsInThePlanWhenGo3OwnsItOrGivesItToEveryone() {
        assertTrue(Go3Browse.inPlan(item(7, "A", 2020), setOf(7L)))
        assertTrue(Go3Browse.inPlan(item(8, "B", 2020, free = true), emptySet()))
        assertFalse(Go3Browse.inPlan(item(9, "C", 2020), setOf(7L)))
    }

    @Test
    fun movedGo3RowsKeepTheirSavedOrderAndNewRowsKeepGo3sPlace() {
        val layout = StreamingRowLayout().withGo3Order(listOf("go3:3", "go3:1"))
        val rows = listOf("go3:1", "go3:2", "go3:3", "go3:4")
        assertEquals(listOf("go3:3", "go3:2", "go3:1", "go3:4"), layout.arrangeGo3(rows) { it })
        // Another tab's order is kept when this tab saves its own.
        val next = layout.withGo3Order(listOf("go3:9", "go3:8"))
        assertEquals(listOf("go3:9", "go3:8", "go3:3", "go3:1"), next.go3Order)
    }

    @Test
    fun go3RowOrderAndHiddenRowsSurviveSaving() {
        val layout = StreamingRowLayout().withGo3Order(listOf("go3:2", "go3:1")).withGo3Hidden("go3:5", true)
        val decoded = StreamingRowLayout.decode(layout.encode())
        assertEquals(listOf("go3:2", "go3:1"), decoded.go3Order)
        assertEquals(setOf("go3:5"), decoded.go3Hidden)
        assertEquals(emptySet(), decoded.withGo3Hidden("go3:5", false).go3Hidden)
    }

    private class PlanSource(var failure: Exception?) : Go3BrowseSource {
        var remembered: Boolean? = true
        override val rememberedSignedIn: Boolean? get() = remembered
        override fun rememberSignedIn(signedIn: Boolean) { remembered = signedIn }
        override suspend fun page(slug: String, language: String): Go3Page = error("unused")
        override suspend fun section(id: Long, language: String): Go3Section = error("unused")
        override suspend fun catalogue(query: Go3CatalogueQuery, language: String): List<Go3Item> = emptyList()
        override suspend fun owned(): Set<Long> = failure?.let { throw it } ?: setOf(1L)
        override fun language(): String = "LT"
    }

    /** One unreadable plan check (helper starting or busy) hid the Go3 row from every later launch. */
    @Test
    fun onlyGo3SayingNoOneIsSignedInSignsNuvioOut() = kotlinx.coroutines.test.runTest {
        val previous = Go3Browse.source
        try {
            val plan = PlanSource(failure = Go3PlanUnknown())
            Go3Browse.reset()
            Go3Browse.source = plan
            assertNull(Go3Browse.ownedOrNull())
            assertEquals(true, plan.remembered)
            assertTrue(Go3Browse.signedIn.value)

            plan.failure = Go3SignedOut()
            Go3Browse.forgetAccount()
            assertNull(Go3Browse.ownedOrNull())
            assertEquals(false, plan.remembered)
            assertFalse(Go3Browse.signedIn.value)
        } finally {
            Go3Browse.source = previous
            Go3Browse.reset()
        }
    }

    @Test
    fun anEventPageSplitsTheCompetitionFromTheMatch() {
        assertEquals("Premier League" to "Aston Villa – Everton", go3SplitTitle("Premier League. Aston Villa – Everton"))
        assertEquals(null to "Žalgiris – Rytas", go3SplitTitle("Žalgiris – Rytas"))
        assertEquals("Basketball · NCAA" to "Duke - Florida", go3SplitTitle("Basketball: NCAA. Duke - Florida"))
        assertEquals("Israel - Latvia", go3SplitTitle("Basketball: FIBA Basketball World Cup Qualifiers. Israel - Latvia").second)
    }

    private class SportSource : Go3BrowseSource {
        override val rememberedSignedIn: Boolean? get() = true
        override fun rememberSignedIn(signedIn: Boolean) {}
        override suspend fun page(slug: String, language: String) = Go3Page(
            hero = emptyList(),
            sections = listOf(
                Go3Section(50, "Sports categories", categories = listOf(Go3Category(1, "Football", "f.png"), Go3Category(2, "Luge"))),
            ),
        )
        override suspend fun section(id: Long, language: String): Go3Section = error("unused")
        override suspend fun catalogue(query: Go3CatalogueQuery, language: String): List<Go3Item> = emptyList()
        override suspend fun owned(): Set<Long> = setOf(1L)
        override fun language(): String = "EN"
        // Premier League and Football have programmes; Luge and every other competition have none.
        override suspend fun categoryCount(id: Long): Int = if (id == 6886315L || id == 1L) 3 else 0
        override suspend fun competitions(language: String) =
            listOf(Go3Category(6886205, "UEFA Champions League"), Go3Category(6886315, "Premier League", "pl.png"))
        override suspend fun categoryEvents(id: Long, language: String) = listOf(
            event(5, "replay"), event(4, "listed"), event(3, "upcoming"), event(2, "upcoming"), event(1, "live"),
        )
        private fun event(n: Int, state: String) = Go3Event("go3:programme:$n", "Match $n", "https://go3.lt/watch/m,programme-$n", null, state, "")
    }

    /** Sport leads with Go3's competition badges; a badge with nothing listed is left out. */
    @Test
    fun sportShowsBadgesWithProgrammesAndABadgeListsLiveThenSoonestUpcomingThenReplays() = kotlinx.coroutines.test.runTest {
        val previous = Go3Browse.source
        try {
            Go3Browse.reset()
            Go3Browse.source = SportSource()
            val rows = Go3Browse.tab(Go3Tab.Sport)!!.rows.filter { it.badges }
            assertEquals(listOf("Competitions", "Sports categories"), rows.map { it.title })
            assertEquals(listOf("Premier League"), rows[0].items.map { it.name })
            assertEquals("pl.png", rows[0].items.single().poster)
            assertEquals(listOf("Football"), rows[1].items.map { it.name })
            assertEquals(1L, Go3Browse.categoryId(rows[1].items.single()))
            assertNull(Go3Browse.categoryId(MetaPreview("go3:programme:1", "sport", "Match")))

            val grid = Go3Browse.categoryItems(6886315L)!!.map { it.id.removePrefix("go3:programme:") }
            // The past programme without a recording (4) can't be watched and is left out.
            assertEquals(listOf("1", "2", "3", "5"), grid)
            assertEquals(listOf("live", "upcoming", "upcoming", "replay"), Go3Browse.categoryItems(6886315L)!!.map { it.status })
        } finally {
            Go3Browse.source = previous
            Go3Browse.reset()
        }
    }
}
