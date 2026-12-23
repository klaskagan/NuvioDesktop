package com.nuvio.app.features.mdblist

import com.nuvio.app.core.i18n.UserFacingException
import com.nuvio.app.core.i18n.userMessage
import com.nuvio.app.features.tracking.TrackingExternalIds
import com.nuvio.app.features.tracking.TrackingFavoritePerson
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.testing.AppStringsTest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MdbListFavoritesProviderTest : AppStringsTest() {
    private val harness = MdbListTestHarness().also { it.connected(expiresIn = 30L * 24 * 3_600_000) }
    private val provider = MdbListFavoritesProvider(harness.api, harness.store, now = { harness.now }) { max ->
        if (max == null) "limit reached" else "limit of $max reached"
    }
    private val profile = harness.store.scope().profileId

    private fun activities(collectedAt: String) =
        harness.reply(body = """{"watched_at":"2026-12-01T10:00:00Z","collected_at":"$collectedAt","server_time":"2026-12-09T10:00:00Z"}""")

    private fun collection(movies: String = "[]", shows: String = "[]", cursor: String? = null) = harness.reply(
        body = """{"movies":$movies,"shows":$shows,"pagination":{"limit":1000${cursor?.let { ",\"next_cursor\":\"$it\"" }.orEmpty()}}}"""
    )

    private fun movie(title: String = "Heat") = TrackingMediaReference(
        kind = TrackingMediaKind.MOVIE, title = title, year = 1995, ids = TrackingExternalIds(imdb = "tt0113277", tmdb = 949),
    )

    @Test
    fun `collection pages decode into newest collected first with posters`() = runTest {
        activities("2026-12-09T09:00:00Z")
        collection(
            movies = """[{"collected_at":"2026-12-01T10:00:00Z","movie":{"title":"Heat","year":1995,"poster":"/heat.jpg","ids":{"imdb":"tt0113277","tmdb":949}}}]""",
            cursor = "page-2",
        )
        collection(movies = """[{"collected_at":"2026-12-05T10:00:00Z","movie":{"title":"Alien","ids":{"tmdb":348}}},{"collected_at":"2026-12-05T10:00:00Z","movie":{"ids":{"tmdb":1}}}]""")
        collection(shows = """[{"collected_at":"2026-12-08T10:00:00Z","show":{"title":"Severance","year":2022,"ids":{"tmdb":95396,"tvdb":371980}}}]""")

        val entries = provider.listFavorites(profile)!!

        assertEquals(listOf("Severance", "Alien", "Heat"), entries.map { it.title })
        assertEquals(TrackingMediaKind.SHOW, entries.first().kind)
        assertEquals("371980", entries.first().ids.tvdb)
        assertEquals("https://image.tmdb.org/t/p/w500/heat.jpg", entries.last().poster)
        val reads = harness.engine.requests.filter { it.path == "/sync/collection" }
        assertEquals(listOf("movie", "movie", "show"), reads.map { it.query["mediatype"] })
        assertEquals("poster", reads.first().query["append_to_response"])
        assertEquals("1000", reads.first().query["limit"])
        assertNull(reads.first().query["cursor"])
        assertEquals("page-2", reads[1].query["cursor"])
        assertEquals(true, provider.isFavorite(profile, movie()))
        assertEquals(4, harness.engine.requests.size)
    }

    @Test
    fun `adding and removing a title writes the collection with ids only`() = runTest {
        harness.reply(body = """{"added":{"movies":1},"not_found":{"movies":[]}}""")
        harness.reply(body = """{"deleted":{"shows":1},"not_found":{"shows":[]}}""")
        val show = TrackingMediaReference(kind = TrackingMediaKind.SHOW, title = "Severance", ids = TrackingExternalIds(tmdb = 95396))

        assertTrue(provider.setFavorite(profile, movie(), true))
        assertTrue(provider.setFavorite(profile, show, false))

        val (add, remove) = harness.engine.requests
        assertEquals(MdbListHttpMethod.POST, add.method)
        assertEquals("/sync/collection", add.path)
        val item = Json.parseToJsonElement(add.body).jsonObject.getValue("movies").jsonArray.single().jsonObject
        assertEquals(setOf("ids"), item.keys)
        assertEquals("tt0113277", item.getValue("ids").jsonObject.getValue("imdb").jsonPrimitive.content)
        assertEquals("/sync/collection/remove", remove.path)
        assertEquals(setOf("shows"), Json.parseToJsonElement(remove.body).jsonObject.keys)
    }

    @Test
    fun `a title MDBList did not find is a failed save`() = runTest {
        harness.reply(body = """{"added":{"movies":0},"not_found":{"movies":[{"ids":{"imdb":"tt0113277"}}]}}""")
        assertFalse(provider.setFavorite(profile, movie(), true))
    }

    @Test
    fun `a saved change answers the heart at once and an added title is listed with its poster`() = runTest {
        activities("2026-12-09T09:00:00Z")
        collection(movies = """[{"collected_at":"2026-12-01T10:00:00Z","movie":{"title":"Alien","ids":{"tmdb":348}}}]""")
        collection()
        assertEquals(false, provider.isFavorite(profile, movie()))
        harness.reply(body = """{"added":{"movies":1}}""")
        assertTrue(provider.setFavorite(profile, movie(), true))
        val before = harness.engine.requests.size

        // The heart reads the updated copy, no request.
        assertEquals(true, provider.isFavorite(profile, movie()))
        assertEquals(before, harness.engine.requests.size)

        // The listing reads MDBList again, so the new title comes with its poster (review 9 Dec 2026:
        // the stub from Details showed a grey placeholder until the cache ran out).
        activities("2026-12-09T09:05:00Z")
        collection(movies = """[{"collected_at":"2026-12-09T09:05:00Z","movie":{"title":"Heat","poster":"/heat.jpg","ids":{"imdb":"tt0113277","tmdb":949}}},{"collected_at":"2026-12-01T10:00:00Z","movie":{"title":"Alien","ids":{"tmdb":348}}}]""")
        collection()
        val listed = provider.listFavorites(profile)!!
        assertEquals(listOf("Heat", "Alien"), listed.map { it.title })
        assertEquals("https://image.tmdb.org/t/p/w500/heat.jpg", listed.first().poster)

        // A removal keeps updating the copy: no further collection read.
        harness.reply(body = """{"deleted":{"movies":1}}""")
        assertTrue(provider.setFavorite(profile, movie(), false))
        val afterRemove = harness.engine.requests.size
        assertEquals(listOf("Alien"), provider.listFavorites(profile)!!.map { it.title })
        assertEquals(afterRemove, harness.engine.requests.size)
    }

    @Test
    fun `the collection is fetched again only when collected_at moves`() = runTest {
        activities("2026-12-09T09:00:00Z")
        collection(movies = """[{"collected_at":"2026-12-01T10:00:00Z","movie":{"title":"Heat","ids":{"tmdb":949}}}]""")
        collection()
        provider.listFavorites(profile)
        assertEquals(3, harness.engine.requests.size)

        // Inside five minutes: the cached copy, no request.
        harness.now += 60_000L
        provider.listFavorites(profile)
        assertEquals(3, harness.engine.requests.size)

        // After five minutes with the same collected_at: one activities read, no collection read.
        harness.now += MdbListFavoritesProvider.CACHE_MS
        activities("2026-12-09T09:00:00Z")
        assertEquals(listOf("Heat"), provider.listFavorites(profile)!!.map { it.title })
        assertEquals(4, harness.engine.requests.size)
        assertEquals("/sync/last_activities", harness.engine.requests.last().path)

        // collected_at moved: the collection is read again.
        harness.now += MdbListFavoritesProvider.CACHE_MS
        activities("2026-12-09T11:00:00Z")
        collection()
        collection(shows = """[{"collected_at":"2026-12-09T11:00:00Z","show":{"title":"Severance","ids":{"tmdb":95396}}}]""")
        assertEquals(listOf("Severance"), provider.listFavorites(profile)!!.map { it.title })
        assertEquals(7, harness.engine.requests.size)
    }

    @Test
    fun `favorite people rows are read under every likely field name`() {
        val people = decodeMdbListFavoritePeople(Json.parseToJsonElement("""{"people":[
          {"tmdb":31,"name":"Tom Hanks","profile":"/hanks.jpg","favorited_at":"2026-12-08T10:00:00Z"},
          {"tmdb_id":"1032","name":"Martin Scorsese","profile_path":"/ms.jpg","created_at":"2026-12-07 10:00:00","known_for_department":"Directing"},
          {"person":{"ids":{"tmdb":500},"name":"Tom Cruise"}},
          {"id":287,"name":"Brad Pitt"},
          {"name":"No id"}
        ],"pagination":{"total":4,"has_more":false,"offset":0,"limit":100}}""").jsonObject)

        assertEquals(listOf(31, 1032, 500, 287), people.map { it.tmdbId })
        assertEquals("https://image.tmdb.org/t/p/w342/hanks.jpg", people[0].profilePhoto)
        assertEquals("https://image.tmdb.org/t/p/w342/ms.jpg", people[1].profilePhoto)
        assertEquals(mdbListTimestamp("2026-12-08T10:00:00Z"), people[0].listedAtEpochMs)
        assertEquals(mdbListTimestamp("2026-12-07T10:00:00Z"), people[1].listedAtEpochMs)
        assertEquals("Directing", people[1].department)
        assertEquals("Tom Cruise", people[2].name)
    }

    @Test
    fun `favorite people are paged by offset until has_more ends`() = runTest {
        val first = (1..100).joinToString(",") { """{"tmdb":$it,"name":"P$it"}""" }
        harness.reply(body = """{"people":[$first],"pagination":{"total":101,"has_more":true,"offset":0,"limit":100}}""")
        harness.reply(body = """{"people":[{"tmdb":101,"name":"P101"}],"pagination":{"total":101,"has_more":false,"offset":100,"limit":100}}""")

        val people = provider.listFavoritePeople(profile)!!

        assertEquals(101, people.size)
        assertEquals(listOf("0", "100"), harness.engine.requests.map { it.query["offset"] })
        assertEquals("/people/favorites", harness.engine.requests.first().path)
        assertEquals(true, provider.isPersonFavorite(profile, 101))
        assertEquals(false, provider.isPersonFavorite(profile, 999))
        assertEquals(2, harness.engine.requests.size)
    }

    @Test
    fun `favoriting a person sends name, profile path and role and unfavoriting deletes`() = runTest {
        harness.reply(body = """{"status":"favorited","favorite_count":3,"favorite_max":20}""")
        harness.reply(body = """{"status":"unfavorited","favorite_count":2,"favorite_max":20}""")
        val scorsese = TrackingFavoritePerson(1032, "Martin Scorsese", "https://image.tmdb.org/t/p/w342/ms.jpg", department = "Directing")

        assertTrue(provider.setPersonFavorite(profile, 1032, true, scorsese))
        assertTrue(provider.setPersonFavorite(profile, 1032, false))

        val (put, delete) = harness.engine.requests
        assertEquals(MdbListHttpMethod.PUT, put.method)
        assertEquals("/people/1032/favorite", put.path)
        val body = Json.parseToJsonElement(put.body).jsonObject
        assertEquals("Martin Scorsese", body.getValue("name").jsonPrimitive.content)
        assertEquals("/ms.jpg", body.getValue("profile").jsonPrimitive.content)
        assertEquals("director", body.getValue("role").jsonPrimitive.content)
        assertEquals(MdbListHttpMethod.DELETE, delete.method)
        assertEquals("/people/1032/favorite", delete.path)
        assertEquals("""{"role":"actor"}""", mdbListFavoritePersonBody(null))
    }

    @Test
    fun `a 403 on favoriting a person is the tier limit message`() = runTest {
        harness.reply(403, """{"error":"Favorite Cast limit reached","favorite_count":20,"favorite_max":20}""")
        val error = expectMdbListFailure<UserFacingException> { provider.setPersonFavorite(profile, 31, true) }
        assertEquals("limit of 20 reached", error.userMessage())

        harness.reply(403, """{"error":"forbidden"}""")
        assertEquals("limit reached", expectMdbListFailure<UserFacingException> { provider.setPersonFavorite(profile, 31, true) }.userMessage())
    }

    @Test
    fun `the limit message is a string resource with the count`() = runTest {
        val localized = MdbListFavoritesProvider(harness.api, harness.store)
        harness.reply(403, """{"error":"limit","favorite_max":5}""")
        val message = expectMdbListFailure<UserFacingException> { localized.setPersonFavorite(profile, 31, true) }.userMessage()
        assertEquals("You've reached MDBList's limit of 5 favorite people", message)
    }

    @Test
    fun `another profile or a signed-out account reads and writes nothing`() = runTest {
        assertNull(provider.listFavorites(profile + 1))
        assertNull(provider.listFavoritePeople(profile + 1))
        assertFalse(provider.setFavorite(profile + 1, movie(), true))
        assertFalse(provider.setPersonFavorite(profile + 1, 31, true))
        assertTrue(harness.engine.requests.isEmpty())
    }
}
