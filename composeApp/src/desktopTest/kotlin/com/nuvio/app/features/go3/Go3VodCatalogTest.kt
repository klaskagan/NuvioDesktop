package com.nuvio.app.features.go3

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Go3VodCatalogTest {
    private val requests = mutableListOf<Request>()

    private fun api() = Go3Api(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        synchronized(requests) { requests += request }
        val path = request.url.encodedPath
        val body = when {
            path == "/api/products/vods" ->
                """{"meta":{"totalCount":3},"items":[
                  {"id":1021233,"type":"VOD","slug":"helovinas","title":"Helovinas","originalTitle":"Halloween","year":2007,"duration":6365,"payable":true},
                  {"id":6177050,"type":"VOD","slug":"faking-it","title":"Faking It","originalTitle":"Faking It","year":2023,"payable":true},
                  {"id":7803886,"type":"SERIAL","slug":"lazaro-projektas","title":"Lazaro projektas","originalTitle":"The Lazarus Project","year":2022,"payable":true},
                  {"id":1,"type":"CLIP","slug":"clip","title":"Clip","originalTitle":"Halloween","year":2007}]}"""
            path == "/api/products/vods/1021233" ->
                """{"id":1021233,"hd":true,"audioLanguages":[{"key":"rus"},{"key":"usa"}],"subtitleLanguages":[{"key":"ltu"},{"key":"lva"}]}"""
            path == "/api/products/vods/serials/7803886/seasons" -> """[{"id":7803887,"number":1}]"""
            path == "/api/products/vods/serials/7803886/seasons/7803887/episodes" ->
                """[{"id":7373394,"episode":1,"slug":"serija-1","payable":true},{"id":7373395,"episode":2,"slug":"serija-2","payable":true}]"""
            else -> """{"codeNumber":404}"""
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(if (body.contains("404")) 404 else 200).message("OK")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build())

    private fun film(name: String, year: Int) = Go3TitleRequest(false, name, year, null, null, null)

    @Test
    fun anOwnedFilmOpensOnItsGo3WatchPageWithItsLanguages() = runBlocking {
        val catalog = Go3VodCatalog(api(), accountProducts = { setOf(1021233L) }, language = { "LT" })
        val stream = catalog.find(film("Halloween", 2007)).single()
        assertEquals("https://go3.lt/watch/helovinas,vod-1021233", stream.externalUrl)
        assertTrue(stream.shouldOpenExternally)
        assertEquals("go3", stream.addonId)
        assertEquals("Go3 1080p", stream.name)
        assertTrue(stream.description!!.contains("Audio RU EN"))
        assertTrue(stream.description!!.contains("Subs (LT LV)"))
        assertTrue(!stream.description!!.contains("Sign in"))
        // Every metadata call is the public API: no account header or cookie.
        synchronized(requests) { requests.forEach { assertNull(it.header("Cookie")); assertNull(it.header("Authorization")) } }
    }

    @Test
    fun aTitleOutsideThePlanIsNotOffered() = runBlocking {
        val catalog = Go3VodCatalog(api(), accountProducts = { setOf(1021233L) }, language = { "LT" })
        assertEquals(emptyList(), catalog.find(film("Faking It", 2023)))
    }

    @Test
    fun anEpisodeOpensOnItsOwnWatchPageWhenOwned() = runBlocking {
        val catalog = Go3VodCatalog(api(), accountProducts = { setOf(7373394L) }, language = { "LT" })
        val request = Go3TitleRequest(true, "The Lazarus Project", 2022, null, season = 1, episode = 1)
        assertEquals("https://go3.lt/watch/serija-1,episode-7373394", catalog.find(request).single().externalUrl)
        assertEquals(emptyList(), catalog.find(request.copy(episode = 2)))
        assertEquals(emptyList(), catalog.find(request.copy(season = 3)))
    }

    @Test
    fun withoutTheAccountTheSourceIsOfferedWithASignInNote() = runBlocking {
        val catalog = Go3VodCatalog(api(), accountProducts = { error("signed out") }, language = { "LT" })
        val stream = catalog.find(film("Faking It", 2023)).single()
        assertTrue(stream.description!!.contains("Sign in to Go3"))
    }

    @Test
    fun theAccountIsAskedOnceAndTheTitleListLoadsOnce() = runBlocking {
        var asked = 0
        val catalog = Go3VodCatalog(api(), accountProducts = { asked++; setOf(1021233L) }, language = { "LT" })
        catalog.find(film("Halloween", 2007))
        catalog.find(film("Halloween", 2007))
        assertEquals(1, asked)
        assertEquals(1, synchronized(requests) { requests.count { it.url.encodedPath == "/api/products/vods" } })
        assertEquals(listOf("VOD", "SERIAL"), synchronized(requests) { requests.first().url.queryParameterValues("type[]") })
    }

    @Test
    fun theGo3GroupAsksWithTheItemsNameYearAndEpisode() = runBlocking {
        val asked = mutableListOf<Go3TitleRequest>()
        Go3Streams.finder = { asked += it; emptyList() }
        try {
            val meta = { type: String, id: String ->
                com.nuvio.app.features.details.MetaDetails(id = id, type = type, name = "The Lazarus Project", releaseInfo = "2022–2023", runtime = "45 min")
            }
            val source = Go3Streams.source("series", "tt15791034:1:4", null, null) { type, id -> meta(type, id) }!!
            assertEquals("go3", source.loadingGroup().addonId)
            source.load()
            assertEquals(Go3TitleRequest(true, "The Lazarus Project", 2022, 45, 1, 4), asked.single())
            assertNull(Go3Streams.source("sport", "go3:programme:1", null, null))
            assertNull(Go3Streams.source("series", "tt15791034", null, null))
        } finally {
            Go3Streams.finder = null
        }
        assertNull(Go3Streams.source("movie", "tt0373883", null, null))
    }

    @Test
    fun titlesAreAskedInNuviosLanguageAndReloadWhenItChanges() = runBlocking {
        var language = "EN"
        val catalog = Go3VodCatalog(api(), accountProducts = { setOf(1021233L) }, language = { language })
        catalog.titles()
        catalog.titles()
        language = "RU"
        catalog.titles()
        val asked = synchronized(requests) { requests.filter { it.url.encodedPath == "/api/products/vods" }.map { it.url.queryParameter("lang") } }
        assertEquals(listOf("EN", "RU"), asked)
    }
}
