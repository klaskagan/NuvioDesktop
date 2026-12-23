package com.nuvio.app.features.go3

import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Go3BrowseCatalogTest {
    private fun page(json: String): JsonArray = Json.parseToJsonElement(json).jsonArray

    private val film = """
        {"id": 11, "type": "VOD", "slug": "kopa-2", "title": "Kopa 2", "originalTitle": "Dune: Part Two", "year": 2024,
         "rating": 13, "payable": true, "genres": [{"name": "Fantastika"}, {"name": "Disney"}],
         "images": {"3x4": [{"mainUrl": "//static3.go3.tv/scale/go3/poster.jpg"}],
                    "16x9": [{"mainUrl": "//static3.go3.tv/scale/go3/wide.jpg"}]}}
    """

    @Test
    fun aPageKeepsItsHeroAndRowsOfTitlesAndLeavesBannersOut() {
        val decoded = Go3BrowseCatalog.decodePage(
            page(
                """[
                {"id": 1, "layout": "HERO", "title": "", "elements": [{"item": $film}]},
                {"id": 2, "layout": "BANNER", "title": "Promo", "elements": [{"item": $film}]},
                {"id": 3, "layout": "ONE_LINE", "title": "Trending", "meta": {"totalCount": 40},
                 "elements": [{"item": $film}, {"item": {"id": 12, "type": "EPISODE", "slug": "e", "title": "Ep"}}]}
                ]""",
            ),
            Instant.EPOCH,
        )
        assertEquals(listOf(11L), decoded.hero.map { it.id })
        assertEquals(listOf("Trending"), decoded.sections.map { it.title })
        val row = decoded.sections.single()
        assertEquals(40, row.total)
        assertEquals(listOf(11L), row.titles.map { it.id })
    }

    @Test
    fun aTitleCarriesItsArtAgeAndGenresWithoutStoreNames() {
        val item = Go3BrowseCatalog.decodePage(page("""[{"id": 3, "layout": "COLLECTION", "title": "New", "elements": [$film]}]"""), Instant.EPOCH)
            .sections.single().titles.single()
        assertEquals("Dune: Part Two", item.originalTitle)
        assertEquals(13, item.age)
        assertEquals(listOf("Fantastika"), item.genres)
        assertEquals(false, item.free)
        assertTrue(item.poster.orEmpty().startsWith("https://static3.go3.tv/"))
        assertTrue(item.landscape.orEmpty().contains("dstw=960"))
        assertEquals("https://go3.lt/watch/kopa-2,vod-11", item.watchUrl)
    }

    @Test
    fun aRowWithoutANameOrTitlesIsLeftOut() {
        val decoded = Go3BrowseCatalog.decodePage(
            page("""[{"id": 4, "layout": "ONE_LINE", "title": " ", "elements": [$film]}, {"id": 5, "layout": "ONE_LINE", "title": "Empty", "elements": []}]"""),
            Instant.EPOCH,
        )
        assertTrue(decoded.sections.isEmpty())
        assertNull(Go3BrowseCatalog.decodeItem(Json.parseToJsonElement("""{"id": 6, "type": "VOD", "slug": "../x", "title": "Bad"}""") as kotlinx.serialization.json.JsonObject))
    }
}
