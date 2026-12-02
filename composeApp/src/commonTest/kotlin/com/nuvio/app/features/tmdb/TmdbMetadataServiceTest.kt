package com.nuvio.app.features.tmdb

import com.nuvio.app.features.details.MetaCompany
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.MetaVideo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TmdbMetadataServiceTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `episode timeout keeps credits and show details`() = runTest {
        val episode = MetaVideo(id = "ep1", title = "Addon episode", season = 1, episode = 1)
        val meta = MetaDetails(id = "tt1234567", type = "series", name = "Addon series", videos = listOf(episode))
        val person = MetaPerson(name = "Cast member", role = "Lead")
        val network = MetaCompany(name = "Station")
        var episodeRequestCancelled = false

        val result = TmdbMetadataService.enrichMetaWithinDeadline(
            meta = meta,
            settings = TmdbSettings(enabled = true, useMoreLikeThis = false),
            timeoutMs = 5_000,
            resolveTmdbId = { "123" },
            fetchCore = { _, _ ->
                delay(100)
                TmdbEnrichment(
                    localizedTitle = "TMDB series",
                    description = null,
                    genres = emptyList(),
                    backdrop = null,
                    logo = null,
                    poster = null,
                    people = listOf(person),
                    director = emptyList(),
                    writer = emptyList(),
                    releaseInfo = null,
                    rating = null,
                    runtimeMinutes = null,
                    ageRating = null,
                    status = "Returning Series",
                    countries = emptyList(),
                    language = null,
                    productionCompanies = emptyList(),
                    networks = listOf(network),
                )
            },
            fetchEpisodes = { _, seasons ->
                assertEquals(listOf(1), seasons)
                try {
                    awaitCancellation()
                } finally {
                    episodeRequestCancelled = true
                }
            },
        )

        assertEquals(5_000L, testScheduler.currentTime)
        assertTrue(episodeRequestCancelled)
        assertEquals(listOf(person), result.cast)
        assertEquals(listOf(network), result.networks)
        assertEquals("Returning Series", result.status)
        assertEquals(listOf(episode), result.videos)
    }

    @Test
    fun `season fan-out leaves request slots free for the core data`() = runTest {
        var running = 0
        var peak = 0
        kotlinx.coroutines.coroutineScope {
            val scope = this
            (1..40).map {
                scope.async {
                    TmdbMetadataService.inSeasonFanOutSlot {
                        running++
                        peak = maxOf(peak, running)
                        delay(100)
                        running--
                    }
                }
            }.forEach { it.await() }
        }
        assertEquals(SEASON_FAN_OUT_CONCURRENCY, peak)
        assertTrue(SEASON_FAN_OUT_CONCURRENCY < 5, "OkHttp allows 5 requests per host")
    }

    @Test
    fun `core timeout preserves completed episode enrichment`() = runTest {
        val episode = MetaVideo(id = "ep1", title = "Addon episode", season = 1, episode = 1)
        val meta = MetaDetails(id = "tt1234567", type = "series", name = "Addon series", videos = listOf(episode))
        val result = TmdbMetadataService.enrichMetaWithinDeadline(
            meta = meta,
            settings = TmdbSettings(enabled = true, useMoreLikeThis = false),
            timeoutMs = 5_000,
            resolveTmdbId = { "123" },
            fetchCore = { _, _ -> awaitCancellation() },
            fetchEpisodes = { _, _ ->
                mapOf((1 to 1) to TmdbEpisodeEnrichment(
                    title = "TMDB episode", overview = null, thumbnail = null, airDate = null, runtimeMinutes = null,
                ))
            },
        )

        assertEquals(meta.name, result.name)
        assertEquals("TMDB episode", result.videos.single().title)
    }

    @Test
    fun `buildStandaloneMeta maps tmdb enrichment without addon meta`() {
        val enrichment = TmdbEnrichment(
            localizedTitle = "TMDB Movie",
            description = "TMDB description",
            genres = listOf("Adventure"),
            backdrop = "backdrop",
            logo = "logo",
            poster = "poster",
            people = listOf(MetaPerson(name = "Cast Member", role = "Hero")),
            director = listOf("Director"),
            writer = listOf("Writer"),
            releaseInfo = "2026-01-01",
            rating = 8.4,
            runtimeMinutes = 105,
            ageRating = "PG-13",
            status = "Released",
            countries = listOf("US", "GB"),
            language = "en",
            productionCompanies = listOf(MetaCompany(name = "Studio")),
            networks = emptyList(),
        )

        val result = TmdbMetadataService.buildStandaloneMeta(
            type = "movie",
            id = "tmdb:123",
            tmdbId = 123,
            enrichment = enrichment,
        )

        assertEquals("tmdb:123", result.id)
        assertEquals("movie", result.type)
        assertEquals("TMDB Movie", result.name)
        assertEquals("TMDB description", result.description)
        assertEquals("8.4", result.imdbRating)
        assertEquals("105m", result.runtime)
        assertEquals("US, GB", result.country)
        assertEquals(listOf("Cast Member"), result.cast.map { it.name })
        assertEquals(listOf("Studio"), result.productionCompanies.map { it.name })
    }

    @Test
    fun `movie financial details map independently on both metadata paths`() {
        val base = MetaDetails(id = "tt1234567", type = "movie", name = "Addon Movie")
        val settings = TmdbSettings(enabled = true)
        val enrichment = TmdbEnrichment(
            localizedTitle = null,
            description = null,
            genres = emptyList(),
            backdrop = null,
            logo = null,
            poster = null,
            people = emptyList(),
            director = emptyList(),
            writer = emptyList(),
            releaseInfo = null,
            rating = null,
            runtimeMinutes = null,
            ageRating = null,
            status = null,
            countries = emptyList(),
            language = null,
            productionCompanies = emptyList(),
            networks = emptyList(),
        )

        assertFalse(enrichment.hasContent())
        assertFalse(enrichment.copy(budgetUsd = 0, revenueUsd = 0).hasContent())
        val revenueOnly = enrichment.copy(budgetUsd = 0, revenueUsd = 2_923_706_026L)
        val budgetOnly = enrichment.copy(budgetUsd = 237_000_000L)
        for ((payload, expected) in listOf(
            revenueOnly to (null to 2_923_706_026L),
            budgetOnly to (237_000_000L to null),
        )) {
            assertTrue(payload.hasContent())
            val standalone = TmdbMetadataService.buildStandaloneMeta("movie", "tmdb:123", 123, payload)
            val enriched = TmdbMetadataService.applyEnrichment(base, payload, emptyMap(), settings)
            assertEquals(expected, standalone.budgetUsd to standalone.revenueUsd)
            assertEquals(expected, enriched.budgetUsd to enriched.revenueUsd)
            assertTrue(standalone.hasMovieFinancialDetails)
            assertTrue(enriched.hasMovieFinancialDetails)
            assertFalse(enriched.copy(type = "series").hasMovieFinancialDetails)
        }

        val disabled = TmdbMetadataService.applyEnrichment(
            base, revenueOnly, emptyMap(), settings.copy(useDetails = false),
        )
        assertNull(disabled.revenueUsd)
        assertFalse(disabled.hasMovieFinancialDetails)
    }

    @Test
    fun `applyEnrichment replaces enabled metadata groups`() {
        val base = MetaDetails(
            id = "tt1234567",
            type = "series",
            name = "Original",
            description = "Addon description",
            videos = listOf(
                MetaVideo(
                    id = "ep1",
                    title = "Episode 1",
                    released = "2023-12-31T19:00:00Z",
                    season = 1,
                    episode = 1,
                ),
            ),
        )
        val enrichment = TmdbEnrichment(
            localizedTitle = "Localized",
            description = "TMDB description",
            genres = listOf("Drama", "Mystery"),
            backdrop = "https://example.com/backdrop.jpg",
            logo = "https://example.com/logo.png",
            poster = "https://example.com/poster.jpg",
            people = listOf(MetaPerson(name = "Person", role = "Creator")),
            director = listOf("Director Name"),
            writer = emptyList(),
            releaseInfo = "2024-01-01",
            rating = 8.4,
            runtimeMinutes = 52,
            ageRating = "TV-MA",
            status = "Returning Series",
            countries = listOf("US"),
            language = "en",
            productionCompanies = listOf(MetaCompany(name = "A24")),
            networks = listOf(MetaCompany(name = "HBO")),
        )
        val episodes = mapOf(
            (1 to 1) to TmdbEpisodeEnrichment(
                title = "Pilot",
                overview = "Episode overview",
                thumbnail = "https://example.com/thumb.jpg",
                airDate = "2024-01-01",
                runtimeMinutes = 58,
            ),
        )

        val result = TmdbMetadataService.applyEnrichment(
            meta = base,
            enrichment = enrichment,
            episodeMap = episodes,
            settings = TmdbSettings(enabled = true),
        )

        assertEquals("Localized", result.name)
        assertEquals("TMDB description", result.description)
        assertEquals(listOf("Drama", "Mystery"), result.genres)
        assertEquals("8.4", result.imdbRating)
        assertEquals("TV-MA", result.ageRating)
        assertEquals("52m", result.runtime)
        assertEquals(listOf("Director Name"), result.director)
        assertEquals(listOf("A24"), result.productionCompanies.map { it.name })
        assertEquals(listOf("HBO"), result.networks.map { it.name })
        assertEquals("Pilot", result.videos.first().title)
        assertEquals(58, result.videos.first().runtime)
        assertEquals("2023-12-31T19:00:00Z", result.videos.first().released)
    }

    @Test
    fun `applyEnrichment does not replace episode release dates from TMDB`() {
        val addonRelease = "2023-12-31T19:00:00Z"
        val base = MetaDetails(
            id = "tt1234567",
            type = "series",
            name = "Original",
            videos = listOf(
                MetaVideo(
                    id = "ep1",
                    title = "Episode 1",
                    released = addonRelease,
                    season = 1,
                    episode = 1,
                ),
            ),
        )
        val episodes = mapOf(
            (1 to 1) to TmdbEpisodeEnrichment(
                title = null,
                overview = null,
                thumbnail = null,
                airDate = "2024-01-01",
                runtimeMinutes = null,
            ),
        )

        val result = TmdbMetadataService.applyEnrichment(
            meta = base,
            enrichment = null,
            episodeMap = episodes,
            settings = TmdbSettings(enabled = true),
        )

        assertEquals(addonRelease, result.videos.first().released)
    }

    @Test
    fun `applyEnrichment does not replace top level release dates from TMDB`() {
        val base = MetaDetails(
            id = "tt1234567",
            type = "series",
            name = "Original",
            releaseInfo = "2023-12-31T19:00:00Z",
            lastAirDate = "2023-12-31T20:00:00Z",
        )
        val enrichment = TmdbEnrichment(
            localizedTitle = null,
            description = null,
            genres = emptyList(),
            backdrop = null,
            logo = null,
            poster = null,
            people = emptyList(),
            director = emptyList(),
            writer = emptyList(),
            releaseInfo = "2024-01-01",
            lastAirDate = "2024-12-31",
            rating = null,
            runtimeMinutes = null,
            ageRating = null,
            status = null,
            countries = emptyList(),
            language = null,
            productionCompanies = emptyList(),
            networks = emptyList(),
        )

        val result = TmdbMetadataService.applyEnrichment(
            meta = base,
            enrichment = enrichment,
            episodeMap = emptyMap(),
            settings = TmdbSettings(enabled = true),
        )

        assertEquals(base.releaseInfo, result.releaseInfo)
        assertEquals(base.lastAirDate, result.lastAirDate)
    }

    @Test
    fun `applyEnrichment preserves disabled groups`() {
        val base = MetaDetails(
            id = "tt7654321",
            type = "movie",
            name = "Original",
            description = "Original description",
            videos = listOf(
                MetaVideo(
                    id = "movie",
                    title = "Original title",
                ),
            ),
        )
        val enrichment = TmdbEnrichment(
            localizedTitle = "Localized",
            description = "TMDB description",
            genres = listOf("Sci-Fi"),
            backdrop = "backdrop",
            logo = "logo",
            poster = "poster",
            people = listOf(MetaPerson(name = "Cast Member")),
            director = listOf("Director"),
            writer = listOf("Writer"),
            releaseInfo = "2025-05-05",
            rating = 7.2,
            runtimeMinutes = 124,
            ageRating = "PG-13",
            status = "Released",
            countries = listOf("US"),
            language = "en",
            productionCompanies = listOf(MetaCompany(name = "Studio")),
            networks = emptyList(),
        )

        val result = TmdbMetadataService.applyEnrichment(
            meta = base,
            enrichment = enrichment,
            episodeMap = emptyMap(),
            settings = TmdbSettings(
                enabled = true,
                useArtwork = false,
                useBasicInfo = false,
                useDetails = false,
                useCredits = false,
                useProductions = false,
                useNetworks = false,
                useEpisodes = false,
            ),
        )

        assertEquals(base.name, result.name)
        assertEquals(base.description, result.description)
        assertEquals(base.genres, result.genres)
        assertEquals(base.director, result.director)
        assertEquals(base.cast, result.cast)
        assertEquals(base.productionCompanies, result.productionCompanies)
    }

    @Test
    fun `containsCjkOrHangul detects Japanese Chinese and Korean scripts`() {
        assertTrue(containsCjkOrHangul("田中敦子"))
        assertTrue(containsCjkOrHangul("成龙"))
        assertTrue(containsCjkOrHangul("김수현"))
        assertFalse(containsCjkOrHangul("Atsuko Tanaka"))
        assertFalse(containsCjkOrHangul("Scarlett Johansson"))
    }

    @Test
    fun `isTalkShowGuestAppearance skips talk show guests but keeps hosts and other series`() {
        assertTrue(isTalkShowGuestAppearance(listOf(10767, 35), "Self - Guest"))
        assertTrue(isTalkShowGuestAppearance(listOf(10767), "Self"))
        assertTrue(isTalkShowGuestAppearance(listOf(10767), null))
        assertFalse(isTalkShowGuestAppearance(listOf(10767), "Self - Host"))
        assertFalse(isTalkShowGuestAppearance(listOf(10767), "Co-Host"))
        assertFalse(isTalkShowGuestAppearance(listOf(18, 80), "Self"))
        assertFalse(isTalkShowGuestAppearance(emptyList(), "Detective Ghost"))
        assertTrue(isTalkShowGuestAppearance(listOf(10767), "Ghost"))
    }

    @Test
    fun `resolvePersonName falls back Japanese names to Romaji for non-Japanese locales`() {
        assertEquals(
            "Atsuko Tanaka",
            resolvePersonName("田中敦子", "Atsuko Tanaka", null, "tr-TR"),
        )
        assertEquals(
            "Atsuko Tanaka",
            resolvePersonName("田中敦子", "田中敦子", "Atsuko Tanaka", "de-DE"),
        )
    }

    @Test
    fun `resolvePersonName keeps Japanese names when user language is Japanese`() {
        assertEquals(
            "田中敦子",
            resolvePersonName("田中敦子", "Atsuko Tanaka", "Atsuko Tanaka", "ja-JP"),
        )
    }

    @Test
    fun `resolvePersonName falls back Hangul names to Latin for non-Korean locales`() {
        assertEquals(
            "Kim Soo-hyun",
            resolvePersonName("김수현", "Kim Soo-hyun", null, "de-DE"),
        )
        assertEquals(
            "Kim Soo-hyun",
            resolvePersonName("김수현", "김수현", "Kim Soo-hyun", "fr-FR"),
        )
    }

    @Test
    fun `resolvePersonName keeps Hangul when user language is Korean`() {
        assertEquals(
            "김수현",
            resolvePersonName("김수현", "Kim Soo-hyun", "Kim Soo-hyun", "ko-KR"),
        )
    }

    @Test
    fun `resolvePersonName falls back Chinese hanzi to stage name for non-Chinese locales`() {
        assertEquals(
            "Jackie Chan",
            resolvePersonName("成龙", "Jackie Chan", null, "es-ES"),
        )
        assertEquals(
            "Jackie Chan",
            resolvePersonName("成龙", "成龙", "Jackie Chan", "en-US"),
        )
    }

    @Test
    fun `resolvePersonName keeps hanzi when user language is Chinese`() {
        assertEquals(
            "成龙",
            resolvePersonName("成龙", "Jackie Chan", "Jackie Chan", "zh-CN"),
        )
    }

    @Test
    fun `resolvePersonName leaves already-Latin names unchanged`() {
        assertEquals(
            "Scarlett Johansson",
            resolvePersonName("Scarlett Johansson", "Scarlett Johansson", null, "tr-TR"),
        )
        assertEquals(
            "Tom Hanks",
            resolvePersonName("Tom Hanks", "Tom Hanks", null, "ja-JP"),
        )
    }

    @Test
    fun `resolvePersonName handles null and blank inputs`() {
        assertEquals("Takuya Kimura", resolvePersonName(null, "Takuya Kimura", null, "tr-TR"))
        assertEquals("Scarlett Johansson", resolvePersonName("Scarlett Johansson", null, null, "tr-TR"))
        assertNull(resolvePersonName(null, null, null, "tr-TR"))
        assertEquals(
            "Takuya Kimura",
            resolvePersonName("  木村拓哉  ", "Takuya Kimura", null, "fr-FR"),
        )
    }

    @Test
    fun `resolvePersonName falls back CJK filmography titles to English`() {
        assertEquals(
            "Ghost in the Shell: Stand Alone Complex",
            resolvePersonName(
                "攻殻機動隊 STAND ALONE COMPLEX",
                "攻殻機動隊 STAND ALONE COMPLEX",
                "Ghost in the Shell: Stand Alone Complex",
                "pl-PL",
            ),
        )
        assertEquals(
            "Make My Day",
            resolvePersonName("Make My Day", "Make My Day", null, "pl-PL"),
        )
    }

    @Test
    fun `resolvePersonName keeps CJK filmography titles for Japanese locale`() {
        assertEquals(
            "攻殻機動隊 STAND ALONE COMPLEX",
            resolvePersonName(
                "攻殻機動隊 STAND ALONE COMPLEX",
                "攻殻機動隊 STAND ALONE COMPLEX",
                "Ghost in the Shell: Stand Alone Complex",
                "ja-JP",
            ),
        )
    }

    @Test
    fun `network browse falls back CJK titles to English`() {
        val localizedResults = listOf(
            TmdbDiscoverResult(
                id = 57775,
                name = "ちびまる子ちゃん",
                originalName = "ちびまる子ちゃん",
                posterPath = "/maruko.jpg",
                firstAirDate = "1990-01-07",
            ),
            TmdbDiscoverResult(
                id = 37854,
                name = "One Piece",
                originalName = "ワンピース",
                posterPath = "/op.jpg",
                firstAirDate = "1999-10-20",
            ),
        )
        val englishResults = listOf(
            TmdbDiscoverResult(
                id = 57775,
                name = "Chibi Maruko-chan",
                originalName = "ちびまる子ちゃん",
                posterPath = "/maruko.jpg",
            ),
        )

        assertTrue(discoverResultsContainCjkTitles(localizedResults))
        val englishTitlesById = englishDiscoverTitlesById(englishResults)

        val titles = localizedResults.associate { result ->
            result.id to resolvePersonName(
                localizedName = result.title ?: result.name,
                originalName = result.originalTitle ?: result.originalName,
                fallbackEnglishName = englishTitlesById[result.id],
                preferredLanguage = "tr-TR",
            )
        }

        assertEquals("Chibi Maruko-chan", titles[57775])
        assertEquals("One Piece", titles[37854])
    }

    @Test
    fun `season enrichment order puts first and latest seasons ahead of the rest`() {
        assertEquals(listOf(1, 54, 53, 52, 2), orderSeasonsForEnrichment(listOf(1, 2, 52, 53, 54)))
        assertEquals(listOf(0, 1), orderSeasonsForEnrichment(listOf(1, 0)))
        assertEquals(listOf(1, 3, 2), orderSeasonsForEnrichment(listOf(3, 1, 2, 1)))
        assertEquals(listOf(1, 4, 3, 2, 0), orderSeasonsForEnrichment(listOf(0, 1, 2, 3, 4)))
    }

    @Test
    fun `late episode enrichment merges into a meta without touching other fields`() {
        val meta = MetaDetails(
            id = "tt1",
            type = "series",
            name = "Soap",
            videos = listOf(
                MetaVideo(id = "tt1:1:1", title = "Episode 1", season = 1, episode = 1),
                MetaVideo(id = "tt1:2:1", title = "Episode 1", season = 2, episode = 1),
            ),
        )
        val episodes = mapOf(
            (2 to 1) to TmdbEpisodeEnrichment(
                title = "Real title",
                overview = "Overview",
                thumbnail = "still",
                airDate = null,
                runtimeMinutes = 44,
            ),
        )

        val result = TmdbMetadataService.applyEnrichment(
            meta = meta,
            enrichment = null,
            episodeMap = episodes,
            settings = TmdbSettings(enabled = true),
        )

        assertEquals("Episode 1", result.videos[0].title)
        assertEquals("Real title", result.videos[1].title)
        assertEquals("still", result.videos[1].thumbnail)
        assertEquals("Soap", result.name)
    }
}
