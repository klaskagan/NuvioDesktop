package com.nuvio.app.features.tmdb

import com.nuvio.app.core.cache.BoundedCacheMap
import com.nuvio.app.isDesktop

import co.touchlab.kermit.Logger
import io.ktor.http.encodeURLParameter
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.details.MetaCompany
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.MetaTrailer
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.MoreLikeThisSource
import com.nuvio.app.features.details.PersonDetail
import com.nuvio.app.features.details.PersonTaggedImage
import kotlinx.coroutines.CancellationException
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

object TmdbMetadataService {
    private val log = Logger.withTag("TmdbMetadata")
    private val json = Json { ignoreUnknownKeys = true }

    fun cachedOriginalTitle(tmdbId: String, type: String): String? {
        val mediaType = TmdbService.normalizeMediaType(type)
        val prefix = "$tmdbId:$mediaType:"
        return synchronized(enrichmentCacheLock) {
            enrichmentCache.entries.firstOrNull { it.key.startsWith(prefix) }?.value?.originalTitle
        }
    }

    private val enrichmentCache = BoundedCacheMap<String, TmdbEnrichment>(200)
    private val enrichmentCacheLock = SynchronizedObject()
    private val episodeCache = BoundedCacheMap<String, Map<Pair<Int, Int>, TmdbEpisodeEnrichment>>(100)
    private val moreLikeThisCache = BoundedCacheMap<String, List<MetaPreview>>(200)
    private val collectionCache = BoundedCacheMap<String, Pair<String?, List<MetaPreview>>>(100)
    private val trailerCache = BoundedCacheMap<String, List<MetaTrailer>>(200)
    private val personCacheLock = SynchronizedObject()
    private val personCache = BoundedCacheMap<String, PersonDetail>(100)
    private val entityBrowseCache = BoundedCacheMap<String, TmdbEntityBrowseData>(50)
    private val entityHeaderCache = BoundedCacheMap<String, TmdbEntityHeader>(100)
    private val entityRailCache = BoundedCacheMap<String, List<MetaPreview>>(100)
    private val entityTitleCountCache = BoundedCacheMap<String, Int>(200)
    private val backdropCache = linkedMapOf<String, String?>()
    private val backdropCacheMutex = Mutex()
    private val backdropRequests = Semaphore(4)
    private const val SEASON_ENRICHMENT_CHUNK = 6

    // Every per-season request (episodes, season trailers) shares these slots. OkHttp allows 5
    // concurrent requests per host and a long show (Y&R, General Hospital) has 50+ seasons: fired
    // all at once they queued the cast, details and ratings requests behind them, so the shared
    // deadline expired before the core data arrived and the Cast tab vanished (NUVIO-BUG-10).
    // One limiter serves both the in-deadline path and the background enrichSeasonWork (NUVIO-BUG-6),
    // so the two can never add up to more than SEASON_FAN_OUT_CONCURRENCY at once.
    private val seasonFanOutSlots = Semaphore(SEASON_FAN_OUT_CONCURRENCY)

    internal suspend fun <T> inSeasonFanOutSlot(block: suspend () -> T): T =
        seasonFanOutSlots.withPermit { block() }

    private val landscapeArtworkCache = LandscapeArtworkCache<TmdbLandscapeArtwork>()
    private val detailsWithImagesCache = LandscapeArtworkCache<TmdbDetailsResponse>(capacity = 128)

    private suspend fun fetchDetailsWithImages(id: String, type: String, language: String): TmdbDetailsResponse? {
        val key = "$id:$type:$language:${TmdbSettingsRepository.effectiveApiKey()}"
        return detailsWithImagesCache.get(key) {
            val details = fetch<TmdbDetailsResponse>(endpoint = "$type/$id",
                query = tmdbArtworkDetailsQuery(language)) ?: return@get null
            val images = details.images.withFallbackLogos(language) {
                // Only needed when the selected/English/neutral payload has no usable logo.
                // The standalone endpoint supplies all languages, including native title logos.
                fetch<TmdbImagesResponse>(endpoint = "$type/$id/images")
            }
            details.copy(images = images)
        }
    }

    internal suspend fun fetchLandscapeArtwork(id: String, type: String, language: String): TmdbLandscapeArtwork? =
        withContext(Dispatchers.Default) {
            val mediaType = TmdbService.normalizeMediaType(type)
            if (mediaType != "movie" && mediaType != "tv") return@withContext null
            val normalized = normalizeTmdbLanguage(language)
            val key = "$id:$mediaType:$normalized:${TmdbSettingsRepository.effectiveApiKey()}"
            landscapeArtworkCache.get(key) {
                backdropRequests.withPermit {
                    val tmdbId = TmdbService.ensureTmdbId(id, mediaType) ?: return@withPermit null
                    val response = fetchDetailsWithImages(tmdbId, mediaType, normalized) ?: return@withPermit null
                    val images = response.images
                    val paths = images.selectLandscapeImagePaths(normalized, response.originalLanguage)
                    TmdbLandscapeArtwork(
                        backdrop = buildImageUrl(paths.backdrop, "w1280"),
                        logo = buildImageUrl(paths.logo, "w500"),
                        cleanBackdrop = buildImageUrl(images.selectCleanLandscapeBackdropPath(), "w780"),
                    )
                }
            }
        }

    suspend fun fetchLocalizedBackdrop(id: String, type: String, language: String): String? =
        withContext(Dispatchers.Default) {
            val mediaType = TmdbService.normalizeMediaType(type)
            if (mediaType != "movie" && mediaType != "tv") return@withContext null
            val normalizedLanguage = normalizeTmdbLanguage(language)
            backdropRequests.withPermit {
                val tmdbId = TmdbService.ensureTmdbId(id, mediaType) ?: return@withPermit null
                val cacheKey = "$tmdbId:$mediaType:$normalizedLanguage"
                backdropCacheMutex.withLock {
                    if (backdropCache.containsKey(cacheKey)) return@withPermit backdropCache[cacheKey]
                }
                val images = fetch<TmdbImagesResponse>(
                    endpoint = "$mediaType/$tmdbId/images",
                    query = mapOf("include_image_language" to tmdbImageLanguages(normalizedLanguage)),
                ) ?: return@withPermit null
                val backdrop = buildImageUrl(
                    images.backdrops.selectBestLocalizedImagePath(normalizedLanguage),
                    "w1280",
                )
                backdropCacheMutex.withLock {
                    backdropCache[cacheKey] = backdrop
                    if (backdropCache.size > 256) backdropCache.remove(backdropCache.keys.first())
                }
                backdrop
            }
        }

    suspend fun fetchPersonDetail(
        personId: Int,
        preferCrewCredits: Boolean? = null,
    ): PersonDetail? = withContext(Dispatchers.Default) {
        val settings = TmdbSettingsRepository.snapshot()
        if (!settings.enabled) return@withContext null
        val language = normalizeTmdbLanguage(settings.language)
        val cacheKey = "$personId:${preferCrewCredits?.toString() ?: "auto"}:$language"
        synchronized(personCacheLock) { personCache[cacheKey] }?.let { return@withContext it }

        try {
            val (person, credits) = coroutineScope {
                val personDeferred = async {
                    fetch<TmdbPersonResponse>(
                        endpoint = "person/$personId",
                        // The desktop person page's Photos and About tabs; one request either way.
                        query = mapOf(
                            "language" to language,
                            "append_to_response" to "images,tagged_images",
                            "include_image_language" to "null,en",
                        ),
                    )
                }
                val creditsDeferred = async {
                    fetch<TmdbPersonCombinedCreditsResponse>(
                        endpoint = "person/$personId/combined_credits",
                        query = mapOf("language" to language),
                    )
                }
                personDeferred.await() to creditsDeferred.await()
            }

            if (person == null || credits == null) return@withContext null

            val isCjkLanguage = language.startsWith("ja") ||
                language.startsWith("ko") ||
                language.startsWith("zh")
            val shouldFetchEnglishPerson = language != "en" &&
                (
                    person.biography.isNullOrBlank() ||
                        (
                            !isCjkLanguage &&
                                person.name != null &&
                                containsCjkOrHangul(person.name) &&
                                (person.originalName == null || containsCjkOrHangul(person.originalName))
                            )
                    )
            val shouldFetchEnglishCredits = language != "en" &&
                !isCjkLanguage &&
                personCreditsContainCjkTitles(credits)

            val (englishPerson, englishCredits) = if (shouldFetchEnglishPerson || shouldFetchEnglishCredits) {
                coroutineScope {
                    val englishPersonDeferred = async {
                        if (shouldFetchEnglishPerson) {
                            runCatching {
                                fetch<TmdbPersonResponse>(
                                    endpoint = "person/$personId",
                                    query = mapOf("language" to "en"),
                                )
                            }.getOrNull()
                        } else {
                            null
                        }
                    }
                    val englishCreditsDeferred = async {
                        if (shouldFetchEnglishCredits) {
                            runCatching {
                                fetch<TmdbPersonCombinedCreditsResponse>(
                                    endpoint = "person/$personId/combined_credits",
                                    query = mapOf("language" to "en"),
                                )
                            }.getOrNull()
                        } else {
                            null
                        }
                    }
                    englishPersonDeferred.await() to englishCreditsDeferred.await()
                }
            } else {
                null to null
            }
            val englishTitlesById = englishCreditTitlesById(englishCredits)

            val biography = if (person.biography.isNullOrBlank() && language != "en") {
                englishPerson?.biography
            } else {
                person.biography
            }?.takeIf { it.isNotBlank() }

            val preferCrew = preferCrewCredits ?: shouldPreferCrewCredits(person.knownForDepartment)

            val filmography = mapPersonFilmography(credits, language, englishTitlesById, preferCrew)
            val detail = PersonDetail(
                tmdbId = person.id ?: personId,
                name = resolvePersonName(
                    localizedName = person.name,
                    originalName = person.originalName,
                    fallbackEnglishName = englishPerson?.name,
                    preferredLanguage = language,
                ) ?: runBlocking { getString(Res.string.generic_unknown) },
                biography = biography,
                birthday = person.birthday?.takeIf { it.isNotBlank() },
                deathday = person.deathday?.takeIf { it.isNotBlank() },
                placeOfBirth = person.placeOfBirth?.takeIf { it.isNotBlank() },
                profilePhoto = buildImageUrl(person.profilePath, "w500"),
                knownFor = person.knownForDepartment?.takeIf { it.isNotBlank() },
                creditGenreIds = filmography.genreIds,
                actingCredits = filmography.actingCredits,
                allCredits = filmography.allCredits,
                movieCredits = filmography.movies,
                tvCredits = filmography.series,
                directedKeys = filmography.directedKeys,
                careerCredits = filmography.careerCredits,
                imdbId = person.imdbId?.takeIf { it.startsWith("nm") },
                alsoKnownAs = person.alsoKnownAs.map(String::trim).filter { it.isNotBlank() && it != person.name }.distinct(),
                portraits = person.images?.profiles.orEmpty()
                    .sortedByDescending { it.voteAverage ?: 0.0 }
                    .mapNotNull { buildImageUrl(it.filePath, "original") },
                taggedImages = person.taggedImages?.results.orEmpty().mapNotNull { image ->
                    val url = buildImageUrl(image.filePath, "original") ?: return@mapNotNull null
                    PersonTaggedImage(
                        url = url,
                        thumbnail = buildImageUrl(image.filePath, "w780") ?: url,
                        title = (image.media?.title ?: image.media?.name)?.takeIf { it.isNotBlank() },
                        // The title the image is from, so the viewer's caption can open it.
                        mediaKey = image.media?.id?.takeIf { it > 0 }?.let { id ->
                            when (image.mediaType) {
                                "movie" -> "movie:tmdb:$id"
                                "tv" -> "series:tmdb:$id"
                                else -> null
                            }
                        },
                        aspectRatio = (image.aspectRatio ?: if (image.imageType == "poster") 0.667 else 1.778).toFloat(),
                    )
                },
                taggedImageTotal = person.taggedImages?.totalResults ?: 0,
            )
            synchronized(personCacheLock) { personCache[cacheKey] = detail }
            detail
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.w(e) { "Failed to fetch person detail for $personId" }
            null
        }
    }

    private val knownForCache = BoundedCacheMap<Pair<Int, String>, List<MetaPreview>>(100)
    private val knownForCacheLock = SynchronizedObject()

    internal fun cachedPersonKnownFor(personId: Int): List<MetaPreview>? {
        val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
        return synchronized(knownForCacheLock) { knownForCache[personId to language] }
    }

    suspend fun fetchPersonKnownFor(person: PersonDetail): List<MetaPreview> =
        withContext(Dispatchers.Default) {
            val personId = person.tmdbId
            val name = person.name
            val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
            val key = personId to language
            synchronized(knownForCacheLock) { knownForCache[key] }?.let { return@withContext it }
            val websiteKeys = kotlinx.coroutines.withTimeoutOrNull(4_000) {
                try {
                    // This public page exposes the full curated order; no API key goes to the website.
                    val page = httpRequestRaw(
                        method = "GET",
                        url = "https://www.themoviedb.org/person/$personId?language=${language.encodeURLParameter()}",
                        headers = mapOf("Accept" to "text/html"),
                        body = "",
                    )
                    if (page.status in 200..299) websiteKnownForKeys(page.body) else emptyList()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    emptyList()
                }
            }.orEmpty()
            if (websiteKeys.isNotEmpty()) {
                val credits = person.allCredits.associateBy { "${it.type}:${it.id}" }
                val titles = coroutineScope {
                    websiteKeys.map { (type, id) ->
                        async {
                            val appType = if (type == "tv") "series" else "movie"
                            credits["$appType:tmdb:$id"] ?: fetch<TmdbPersonCredit>(
                                "$type/$id", mapOf("language" to language),
                            )?.copy(mediaType = type)?.toPreview(language, emptyMap())
                        }
                    }.mapNotNull { it.await() }
                }
                if (titles.size == websiteKeys.size) {
                    synchronized(knownForCacheLock) { knownForCache[key] = titles }
                    return@withContext titles
                }
                if (titles.isNotEmpty()) return@withContext titles
            }
            if (name.isBlank()) return@withContext emptyList()
            var page = 1
            while (true) {
                val response = fetch<TmdbPersonSearchResponse>("search/person", mapOf(
                    "query" to name, "language" to language, "page" to page.toString(),
                )) ?: return@withContext emptyList()
                val items = mapPersonKnownFor(response, personId, language)
                if (items != null) {
                    synchronized(knownForCacheLock) { knownForCache[key] = items }
                    return@withContext items
                }
                if (page >= response.totalPages.coerceAtMost(500) || response.results.isEmpty()) break
                page++
            }
            synchronized(knownForCacheLock) { knownForCache[key] = emptyList() }
            emptyList()
        }

    /** TMDB person search for the Search screen; empty when TMDB is disabled or the request fails. */
    suspend fun searchPeople(query: String): List<com.nuvio.app.features.search.SearchPerson> =
        withContext(Dispatchers.Default) {
            val settings = TmdbSettingsRepository.snapshot()
            val trimmed = query.trim()
            if (!settings.enabled || trimmed.isEmpty()) return@withContext emptyList()
            val language = normalizeTmdbLanguage(settings.language)
            val response = fetch<TmdbPersonSearchResponse>(
                endpoint = "search/person",
                query = mapOf("query" to trimmed, "language" to language, "include_adult" to "false"),
            ) ?: return@withContext emptyList()
            response.results.mapNotNull { result ->
                val name = result.name?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
                com.nuvio.app.features.search.SearchPerson(
                    tmdbId = result.id,
                    name = name,
                    profilePhoto = buildImageUrl(result.profilePath, "w185"),
                    department = result.knownForDepartment?.takeIf(String::isNotBlank),
                    popularity = result.popularity,
                    originalName = result.originalName,
                    knownForVotes = result.knownFor.sumOf { it.voteCount ?: 0 },
                    knownForTitles = result.knownFor
                        .mapNotNull { (it.title ?: it.name)?.trim()?.takeIf(String::isNotEmpty) }
                        .distinct()
                        .take(3),
                )
            }
        }

    private fun shouldPreferCrewCredits(knownForDepartment: String?): Boolean {
        val department = knownForDepartment?.trim()?.lowercase() ?: return false
        return department.isNotBlank() && department != "acting" && department != "actors"
    }

    suspend fun fetchEntityBrowse(
        entityKind: TmdbEntityKind,
        entityId: Int,
        sourceType: String,
        fallbackName: String? = null,
    ): TmdbEntityBrowseData? = withContext(Dispatchers.Default) {
        val settings = TmdbSettingsRepository.snapshot()
        if (!settings.enabled) return@withContext null
        val language = normalizeTmdbLanguage(settings.language)
        val normalizedSourceType = normalizeEntitySourceType(sourceType)
        val cacheKey = "${entityKind.routeValue}:$entityId:$normalizedSourceType:$language"
        entityBrowseCache[cacheKey]?.let { return@withContext it }

        val (header, rails) = coroutineScope {
            val headerDeferred = async {
                fetchEntityHeader(
                    entityKind = entityKind,
                    entityId = entityId,
                    fallbackName = fallbackName,
                    language = language,
                )
            }
            val railDeferreds = buildEntityMediaOrder(entityKind, normalizedSourceType)
                .flatMap { mediaType ->
                    TmdbEntityRailType.entries.map { railType ->
                        async {
                            val pageResult = fetchEntityRailPage(
                                entityKind = entityKind,
                                entityId = entityId,
                                mediaType = mediaType,
                                railType = railType,
                                language = language,
                                page = 1,
                            )
                            if (pageResult.items.isEmpty()) {
                                null
                            } else {
                                TmdbEntityRail(
                                    mediaType = mediaType,
                                    railType = railType,
                                    items = pageResult.items,
                                    currentPage = 1,
                                    hasMore = pageResult.hasMore,
                                )
                            }
                        }
                    }
                }
            headerDeferred.await() to railDeferreds.awaitAll().filterNotNull()
        }

        if (header == null && rails.isEmpty()) return@withContext null

        val data = TmdbEntityBrowseData(
            header = header ?: TmdbEntityHeader(
                id = entityId,
                kind = entityKind,
                name = fallbackName?.takeIf { it.isNotBlank() } ?: runBlocking { getString(Res.string.generic_unknown) },
                logo = null,
                originCountry = null,
                secondaryLabel = null,
                description = null,
            ),
            rails = rails,
        )
        entityBrowseCache[cacheKey] = data
        data
    }

    suspend fun fetchEntityRailPage(
        entityKind: TmdbEntityKind,
        entityId: Int,
        mediaType: TmdbEntityMediaType,
        railType: TmdbEntityRailType,
        language: String,
        page: Int,
    ): TmdbEntityRailPageResult {
        if (entityKind == TmdbEntityKind.NETWORK && mediaType == TmdbEntityMediaType.MOVIE) {
            return TmdbEntityRailPageResult(items = emptyList(), hasMore = false)
        }

        val cacheKey = "${entityKind.routeValue}:$entityId:${mediaType.value}:${railType.value}:$language:page:$page"
        entityRailCache[cacheKey]?.let { cached ->
            return TmdbEntityRailPageResult(items = cached, hasMore = cached.isNotEmpty())
        }

        val voteCountFloor = if (railType == TmdbEntityRailType.TOP_RATED) ENTITY_TOP_RATED_VOTE_FLOOR else null

        val result = try {
            val sortBy = when (mediaType) {
                TmdbEntityMediaType.MOVIE -> when (railType) {
                    TmdbEntityRailType.POPULAR -> "popularity.desc"
                    TmdbEntityRailType.TOP_RATED -> "vote_average.desc"
                    TmdbEntityRailType.RECENT -> "primary_release_date.desc"
                }
                TmdbEntityMediaType.TV -> when (railType) {
                    TmdbEntityRailType.POPULAR -> "popularity.desc"
                    TmdbEntityRailType.TOP_RATED -> "vote_average.desc"
                    TmdbEntityRailType.RECENT -> "first_air_date.desc"
                }
            }

            val endpoint = when (mediaType) {
                TmdbEntityMediaType.MOVIE -> "discover/movie"
                TmdbEntityMediaType.TV -> "discover/tv"
            }

            suspend fun loadDiscover(requestLanguage: String): TmdbDiscoverResponse? {
                val queryParams = buildMap {
                    put("language", requestLanguage)
                    put("page", page.toString())
                    put("sort_by", sortBy)
                    when (mediaType) {
                        TmdbEntityMediaType.MOVIE -> {
                            put("with_companies", entityId.toString())
                        }
                        TmdbEntityMediaType.TV -> {
                            if (entityKind == TmdbEntityKind.COMPANY) put("with_companies", entityId.toString())
                            if (entityKind == TmdbEntityKind.NETWORK) put("with_networks", entityId.toString())
                        }
                    }
                    if (voteCountFloor != null) put("vote_count.gte", voteCountFloor.toString())
                }
                return fetch<TmdbDiscoverResponse>(endpoint = endpoint, query = queryParams)
            }

            val response = loadDiscover(language)
            val results = response?.results.orEmpty()
            val totalPages = response?.totalPages ?: page

            val isCjkLanguage = language.startsWith("ja") ||
                language.startsWith("ko") ||
                language.startsWith("zh")
            val englishTitlesById = if (
                language != "en" &&
                !isCjkLanguage &&
                discoverResultsContainCjkTitles(results)
            ) {
                englishDiscoverTitlesById(loadDiscover("en")?.results.orEmpty())
            } else {
                emptyMap()
            }

            val mappedItems = results
                .filter { it.id > 0 }
                .mapNotNull { item ->
                    mapEntityDiscoverResult(
                        result = item,
                        mediaType = mediaType,
                        preferredLanguage = language,
                        englishTitlesById = englishTitlesById,
                    )
                }
                .take(ENTITY_RAIL_MAX_ITEMS)

            TmdbEntityRailPageResult(
                items = mappedItems,
                hasMore = page < totalPages && mappedItems.isNotEmpty(),
            )
        } catch (e: Exception) {
            log.w(e) { "Failed to fetch entity rail ${railType.value}/${mediaType.value} for $entityId" }
            TmdbEntityRailPageResult(items = emptyList(), hasMore = false)
        }

        if (result.items.isNotEmpty()) {
            entityRailCache[cacheKey] = result.items
        }
        return result
    }

    /** The header alone (logo, country, headquarters, description), for the desktop page that loads its rows itself. */
    internal suspend fun entityHeader(
        entityKind: TmdbEntityKind,
        entityId: Int,
        fallbackName: String?,
    ): TmdbEntityHeader? = withContext(Dispatchers.Default) {
        val settings = TmdbSettingsRepository.snapshot()
        if (!settings.enabled) return@withContext null
        fetchEntityHeader(entityKind, entityId, fallbackName, normalizeTmdbLanguage(settings.language))
    }

    /**
     * How many films and shows TMDB lists for a company or network, from the discover totals. Null
     * when neither request answered. The loaded rows can't say: they hold 20 titles each and overlap.
     */
    internal suspend fun entityTitleCount(entityKind: TmdbEntityKind, entityId: Int): Int? = withContext(Dispatchers.Default) {
        if (!TmdbSettingsRepository.snapshot().enabled) return@withContext null
        val cacheKey = "${entityKind.routeValue}:$entityId"
        entityTitleCountCache[cacheKey]?.let { return@withContext it }
        val totals = coroutineScope {
            TmdbEntityMediaType.entries.map { mediaType ->
                async {
                    val filter = when {
                        entityKind == TmdbEntityKind.COMPANY -> "with_companies"
                        mediaType == TmdbEntityMediaType.TV -> "with_networks"
                        // A network has no films.
                        else -> return@async 0
                    }
                    fetch<TmdbDiscoverResponse>(
                        endpoint = "discover/${mediaType.value}",
                        query = mapOf(filter to entityId.toString(), "page" to "1", "include_adult" to "false"),
                    )?.totalResults
                }
            }.awaitAll()
        }
        if (totals.all { it == null }) return@withContext null
        totals.filterNotNull().sum().also { entityTitleCountCache[cacheKey] = it }
    }

    private suspend fun fetchEntityHeader(
        entityKind: TmdbEntityKind,
        entityId: Int,
        fallbackName: String?,
        language: String,
    ): TmdbEntityHeader? {
        val cacheKey = "${entityKind.routeValue}:$entityId:$language:header"
        entityHeaderCache[cacheKey]?.let { return it }

        val header = try {
            when (entityKind) {
                TmdbEntityKind.COMPANY -> {
                    val body = fetch<TmdbCompanyDetailsResponse>(endpoint = "company/$entityId")
                    body?.let {
                        TmdbEntityHeader(
                            id = it.id,
                            kind = entityKind,
                            name = it.name?.takeIf { n -> n.isNotBlank() }
                                ?: fallbackName?.takeIf { n -> n.isNotBlank() }
                                ?: runBlocking { getString(Res.string.generic_unknown) },
                            logo = buildImageUrl(it.logoPath, "w500"),
                            originCountry = it.originCountry?.takeIf { c -> c.isNotBlank() },
                            secondaryLabel = it.headquarters?.takeIf { h -> h.isNotBlank() },
                            description = it.description?.takeIf { d -> d.isNotBlank() },
                        )
                    }
                }
                TmdbEntityKind.NETWORK -> {
                    val body = fetch<TmdbNetworkDetailsResponse>(endpoint = "network/$entityId")
                    body?.let {
                        TmdbEntityHeader(
                            id = it.id,
                            kind = entityKind,
                            name = it.name?.takeIf { n -> n.isNotBlank() }
                                ?: fallbackName?.takeIf { n -> n.isNotBlank() }
                                ?: runBlocking { getString(Res.string.generic_unknown) },
                            logo = buildImageUrl(it.logoPath, "w500"),
                            originCountry = it.originCountry?.takeIf { c -> c.isNotBlank() },
                            secondaryLabel = it.headquarters?.takeIf { h -> h.isNotBlank() },
                            description = null,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            log.w(e) { "Failed to fetch ${entityKind.routeValue} header for $entityId" }
            null
        } ?: fallbackName?.takeIf { it.isNotBlank() }?.let {
            TmdbEntityHeader(
                id = entityId,
                kind = entityKind,
                name = it,
                logo = null,
                originCountry = null,
                secondaryLabel = null,
                description = null,
            )
        }

        if (header != null) {
            entityHeaderCache[cacheKey] = header
        }
        return header
    }

    private val streamingProvidersCache = BoundedCacheMap<String, List<String>>(500)
    private val streamingProvidersMutex = Mutex()

    /**
     * The services that stream a title in [region] (subscription first, then free and with ads),
     * by TMDB's display order. Empty when it streams nowhere there; null when TMDB can't say (no
     * key, an id TMDB doesn't know, or a failed request), so callers can fall back.
     */
    internal suspend fun streamingProviders(id: String, type: String, region: String): List<String>? =
        withContext(Dispatchers.Default) {
            val mediaType = TmdbService.normalizeMediaType(type)
            if (mediaType != "movie" && mediaType != "tv") return@withContext null
            val tmdbId = TmdbService.ensureTmdbId(id, mediaType) ?: return@withContext null
            val key = "$mediaType:$tmdbId:${region.uppercase()}"
            streamingProvidersMutex.withLock { streamingProvidersCache[key] }?.let { return@withContext it }
            val response = fetch<TmdbWatchProvidersResponse>(endpoint = "$mediaType/$tmdbId/watch/providers")
                ?: return@withContext null
            val country = response.results[region.uppercase()]
            val names = country?.let { (it.flatrate + it.free + it.ads) }
                .orEmpty()
                .sortedBy { it.displayPriority }
                .map { it.providerName }
                .filter { it.isNotBlank() }
                .distinct()
                .let(::primaryStreamingServices)
            streamingProvidersMutex.withLock { streamingProvidersCache[key] = names }
            names
        }

    internal suspend fun watchRegions(): Map<String, String> =
        (fetch<TmdbWatchRegions>(endpoint = "watch/providers/regions", query = mapOf(
            "language" to normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language),
        )) ?: error("TMDB watch regions unavailable")).results.associate {
            it.code to (it.nativeName ?: it.englishName ?: it.code)
        }

    internal suspend fun searchDiscoveryPage(
        television: Boolean,
        page: Int,
        filters: Map<String, String>,
        titleQuery: String? = null,
    ): TmdbEntityRailPageResult {
        val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
        val type = if (television) TmdbEntityMediaType.TV else TmdbEntityMediaType.MOVIE
        val medium = if (television) "tv" else "movie"
        val action = if (titleQuery == null) "discover" else "search"
        val order = if (titleQuery == null) mapOf("sort_by" to "popularity.desc") else emptyMap()
        val parameters = order + filters + mapOf("language" to language, "page" to page.toString(), "include_adult" to "false")
        val response = fetch<TmdbDiscoverResponse>(
            endpoint = "$action/$medium",
            query = if (titleQuery == null) parameters else parameters + ("query" to titleQuery),
        ) ?: error("TMDB search request failed")
        val items = response.results.mapNotNull { result ->
            mapEntityDiscoverResult(result, type, language, emptyMap(), requireArtwork = false)
        }
        return TmdbEntityRailPageResult(items, page < minOf(response.totalPages ?: page, 500))
    }

    private fun mapEntityDiscoverResult(
        result: TmdbDiscoverResult,
        mediaType: TmdbEntityMediaType,
        preferredLanguage: String,
        englishTitlesById: Map<Int, String>,
        requireArtwork: Boolean = true,
    ): MetaPreview? {
        val title = resolvePersonName(
            localizedName = result.title ?: result.name,
            originalName = result.originalTitle ?: result.originalName,
            fallbackEnglishName = englishTitlesById[result.id],
            preferredLanguage = preferredLanguage,
        ) ?: return null

        val poster = buildImageUrl(result.posterPath, "w500")
            ?: buildImageUrl(result.backdropPath, "w780")
        if (requireArtwork && poster == null) return null
        val releaseInfo = when (mediaType) {
            TmdbEntityMediaType.MOVIE -> result.releaseDate?.take(4)
            TmdbEntityMediaType.TV -> result.firstAirDate?.take(4)
        }
        return MetaPreview(
            id = "tmdb:${result.id}",
            type = if (mediaType == TmdbEntityMediaType.TV) "series" else "movie",
            name = title,
            poster = poster,
            banner = buildImageUrl(result.backdropPath, if (isDesktop) "w1280" else "w780"),
            logo = null,
            description = result.overview?.takeIf { it.isNotBlank() },
            releaseInfo = releaseInfo,
            rawReleaseDate = result.releaseDate ?: result.firstAirDate,
            popularity = result.popularity,
            sortRating = result.voteAverage,
            voteCount = result.voteCount,
            tmdbGenreIds = result.genreIds,
        )
    }

    private fun buildEntityMediaOrder(
        entityKind: TmdbEntityKind,
        sourceType: String,
    ): List<TmdbEntityMediaType> {
        if (entityKind == TmdbEntityKind.NETWORK) {
            return listOf(TmdbEntityMediaType.TV)
        }
        return when (sourceType) {
            "movie" -> listOf(TmdbEntityMediaType.MOVIE, TmdbEntityMediaType.TV)
            else -> listOf(TmdbEntityMediaType.TV, TmdbEntityMediaType.MOVIE)
        }
    }

    private fun normalizeEntitySourceType(sourceType: String): String {
        return when (sourceType.trim().lowercase()) {
            "movie" -> "movie"
            "tv", "series", "show" -> "tv"
            else -> "tv"
        }
    }

    suspend fun enrichMeta(
        meta: MetaDetails,
        fallbackItemId: String,
        settings: TmdbSettings,
        timeoutMs: Long,
        deferSeasonWork: Boolean = false,
    ): MetaDetails = enrichMetaWithinDeadline(
        meta = meta,
        settings = settings,
        timeoutMs = timeoutMs,
        resolveTmdbId = { tmdbType ->
            TmdbService.ensureTmdbId(meta.id, tmdbType, fallbackImdbId = meta.imdbId)
                ?: TmdbService.ensureTmdbId(fallbackItemId, tmdbType, fallbackImdbId = meta.imdbId)
        },
        // With deferSeasonWork the per-season episode and trailer calls (hundreds for a soap) are
        // left to enrichSeasonWork, so the board is not held back by them (NUVIO-BUG-6).
        fetchCore = { tmdbId, tmdbType ->
            fetchEnrichment(
                tmdbId, tmdbType, settings.language, settings,
                includeSeasonTrailers = !deferSeasonWork,
            )
        },
        fetchEpisodes = { tmdbId, seasons ->
            if (deferSeasonWork) emptyMap() else fetchEpisodeEnrichment(tmdbId, seasons, settings.language)
        },
    )

    internal suspend fun enrichMetaWithinDeadline(
        meta: MetaDetails,
        settings: TmdbSettings,
        timeoutMs: Long,
        resolveTmdbId: suspend (String) -> String?,
        fetchCore: suspend (String, String) -> TmdbEnrichment?,
        fetchEpisodes: suspend (String, List<Int>) -> Map<Pair<Int, Int>, TmdbEpisodeEnrichment>,
    ): MetaDetails {
        if (!settings.enabled) return meta

        var enrichment: TmdbEnrichment? = null
        var episodeMap: Map<Pair<Int, Int>, TmdbEpisodeEnrichment> = emptyMap()
        withTimeoutOrNull(timeoutMs) {
            val tmdbType = normalizeMetaType(meta.type)
            val tmdbId = resolveTmdbId(tmdbType) ?: return@withTimeoutOrNull
            // The same deadline bounds both branches. Keep completed results when the other
            // branch runs out of time, so episode requests cannot erase cast and show details.
            coroutineScope {
                launch { enrichment = fetchCore(tmdbId, tmdbType) }
                if (tmdbType == "tv" && (settings.useEpisodes || settings.useSeasonPosters)) {
                    val seasons = meta.videos.mapNotNull { it.season }.distinct()
                    if (seasons.isNotEmpty()) {
                        launch { episodeMap = fetchEpisodes(tmdbId, seasons) }
                    }
                }
            }
        }

        return applyEnrichment(meta, enrichment, episodeMap, settings)
    }


    /**
     * The season-by-season work [enrichMeta] skips when called with deferSeasonWork: episode
     * titles, stills and runtimes, and the per-season trailers. Each result is handed to
     * [onUpdate] as a transform of the meta, so the caller can apply it to whatever state
     * is current. Priority seasons (first and latest) arrive first.
     */
    suspend fun enrichSeasonWork(
        meta: MetaDetails,
        fallbackItemId: String,
        settings: TmdbSettings,
        onUpdate: suspend ((MetaDetails) -> MetaDetails) -> Unit,
    ) {
        if (!settings.enabled) return
        val tmdbType = normalizeMetaType(meta.type)
        if (tmdbType != "tv") return
        val tmdbId = TmdbService.ensureTmdbId(meta.id, tmdbType, fallbackImdbId = meta.imdbId)
            ?: TmdbService.ensureTmdbId(fallbackItemId, tmdbType, fallbackImdbId = meta.imdbId)
            ?: return
        val numericId = tmdbId.toIntOrNull() ?: return
        val language = normalizeTmdbLanguage(settings.language)
        coroutineScope {
            if (settings.useEpisodes || settings.useSeasonPosters) {
                launch {
                    val seasons = meta.videos.mapNotNull { it.season }.distinct()
                    for (chunk in orderSeasonsForEnrichment(seasons).chunked(SEASON_ENRICHMENT_CHUNK)) {
                        val episodes = fetchEpisodeEnrichment(tmdbId, chunk, language)
                        if (episodes.isNotEmpty()) {
                            onUpdate { current ->
                                applyEnrichment(current, null, episodes, settings)
                            }
                        }
                    }
                }
            }
            if (settings.useTrailers) {
                launch {
                    val trailers = fetchTrailers(numericId, tmdbType, language, includeSeasons = true)
                    if (trailers.isNotEmpty()) {
                        onUpdate { current -> current.copy(trailers = trailers) }
                    }
                }
            }
        }
    }

    suspend fun fetchStandaloneMeta(
        type: String,
        id: String,
        settings: TmdbSettings,
    ): MetaDetails? {
        val tmdbId = id
            .takeIf { it.startsWith("tmdb:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.substringBefore(':')
            ?.toIntOrNull()
            ?: return null
        val tmdbType = normalizeMetaType(type)
        val enrichment = fetchEnrichment(
            tmdbId = tmdbId.toString(),
            mediaType = tmdbType,
            language = settings.language,
            settings = settings,
        ) ?: return null

        return buildStandaloneMeta(
            type = type,
            id = id,
            tmdbId = tmdbId,
            enrichment = enrichment,
        )
    }

    internal fun buildStandaloneMeta(
        type: String,
        id: String,
        tmdbId: Int,
        enrichment: TmdbEnrichment,
    ): MetaDetails =
        MetaDetails(
            id = id,
            type = type,
            name = enrichment.localizedTitle ?: "TMDB $tmdbId",
            poster = enrichment.poster,
            background = enrichment.backdrop,
            logo = enrichment.logo,
            description = enrichment.description,
            releaseInfo = enrichment.releaseInfo,
            releaseDate = enrichment.releaseInfo,
            lastAirDate = enrichment.lastAirDate,
            metaSource = "TMDB",
            status = enrichment.status,
            imdbRating = enrichment.rating?.formatRating(),
            ageRating = enrichment.ageRating,
            runtime = enrichment.runtimeMinutes?.formatRuntime(),
            genres = enrichment.genres,
            director = enrichment.director,
            writer = enrichment.writer,
            cast = enrichment.people,
            productionCompanies = enrichment.productionCompanies,
            networks = enrichment.networks,
            country = enrichment.countries.takeIf { it.isNotEmpty() }?.joinToString(", "),
            language = enrichment.language,
            budgetUsd = enrichment.budgetUsd?.takeIf { it > 0 },
            revenueUsd = enrichment.revenueUsd?.takeIf { it > 0 },
            moreLikeThis = enrichment.moreLikeThis,
            moreLikeThisSource = MoreLikeThisSource.TMDB.takeIf { enrichment.moreLikeThis.isNotEmpty() },
            collectionName = enrichment.collectionName,
            collectionItems = enrichment.collectionItems,
            trailers = enrichment.trailers,
        )

    internal fun applyEnrichment(
        meta: MetaDetails,
        enrichment: TmdbEnrichment?,
        episodeMap: Map<Pair<Int, Int>, TmdbEpisodeEnrichment>,
        settings: TmdbSettings,
    ): MetaDetails {
        if (enrichment == null && episodeMap.isEmpty()) return meta

        var updated = meta

        if (enrichment != null && settings.useArtwork) {
            updated = updated.copy(
                background = enrichment.backdrop ?: updated.background,
                poster = enrichment.poster ?: updated.poster,
                logo = enrichment.logo ?: updated.logo,
            )
        }

        if (enrichment != null && settings.useBasicInfo) {
            updated = updated.copy(
                name = enrichment.localizedTitle ?: updated.name,
                description = enrichment.description ?: updated.description,
                imdbRating = updated.imdbRating?.takeIf { it.isNotBlank() }
                    ?: enrichment.rating?.formatRating(),
                genres = enrichment.genres.ifEmpty { updated.genres },
            )
        }

        if (enrichment != null && settings.useDetails) {
            updated = updated.copy(
                status = enrichment.status ?: updated.status,
                releaseDate = enrichment.releaseInfo?.takeIf { it.length >= 10 } ?: updated.releaseDate,
                ageRating = enrichment.ageRating ?: updated.ageRating,
                runtime = enrichment.runtimeMinutes?.formatRuntime() ?: updated.runtime,
                country = enrichment.countries.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: updated.country,
                language = enrichment.language ?: updated.language,
                budgetUsd = enrichment.budgetUsd?.takeIf { it > 0 } ?: updated.budgetUsd,
                revenueUsd = enrichment.revenueUsd?.takeIf { it > 0 } ?: updated.revenueUsd,
            )
        }

        if (enrichment != null && settings.useCredits) {
            updated = updated.copy(
                director = enrichment.director.ifEmpty { updated.director },
                writer = enrichment.writer.ifEmpty { updated.writer },
                cast = enrichment.people.ifEmpty { updated.cast },
            )
        }

        if (enrichment != null && settings.useProductions && enrichment.productionCompanies.isNotEmpty()) {
            updated = updated.copy(productionCompanies = enrichment.productionCompanies)
        }

        if (enrichment != null && settings.useNetworks && enrichment.networks.isNotEmpty()) {
            updated = updated.copy(networks = enrichment.networks)
        }

        if (episodeMap.isNotEmpty()) {
            updated = updated.copy(
                videos = meta.videos.map { video ->
                    val key = video.season?.let { season ->
                        video.episode?.let { episode -> season to episode }
                    }
                    val enrichmentForEpisode = key?.let(episodeMap::get)
                    if (enrichmentForEpisode == null) {
                        video
                    } else {
                        video.copy(
                            title = if (settings.useEpisodes) {
                                enrichmentForEpisode.title ?: video.title
                            } else {
                                video.title
                            },
                            overview = if (settings.useEpisodes) {
                                enrichmentForEpisode.overview ?: video.overview
                            } else {
                                video.overview
                            },
                            released = video.released,
                            thumbnail = if (settings.useEpisodes) {
                                enrichmentForEpisode.thumbnail ?: video.thumbnail
                            } else {
                                video.thumbnail
                            },
                            seasonPoster = if (settings.useSeasonPosters) {
                                enrichmentForEpisode.seasonPoster ?: video.seasonPoster
                            } else {
                                video.seasonPoster
                            },
                            runtime = if (settings.useEpisodes) {
                                enrichmentForEpisode.runtimeMinutes ?: video.runtime
                            } else {
                                video.runtime
                            },
                        )
                    }
                },
            )
        }

        if (enrichment != null && settings.useMoreLikeThis) {
            val userMoreLikeThisSource = run {
                com.nuvio.app.features.tracking.TrackingSettingsRepository.ensureLoaded()
                com.nuvio.app.features.tracking.TrackingSettingsRepository.uiState.value.moreLikeThisSource
            }
            val tmdbIsPreferredSource = userMoreLikeThisSource == com.nuvio.app.features.trakt.MoreLikeThisSourcePreference.TMDB
            if (tmdbIsPreferredSource || updated.moreLikeThis.isEmpty()) {
                updated = updated.copy(
                    moreLikeThis = enrichment.moreLikeThis,
                    moreLikeThisSource = MoreLikeThisSource.TMDB.takeIf { enrichment.moreLikeThis.isNotEmpty() },
                )
            }
        }

        if (enrichment != null && settings.useCollections) {
            updated = updated.copy(
                collectionName = enrichment.collectionName,
                collectionItems = enrichment.collectionItems,
            )
        }

        if (enrichment != null && settings.useTrailers && enrichment.trailers.isNotEmpty()) {
            updated = updated.copy(trailers = enrichment.trailers)
        }

        return updated
    }

    private suspend fun fetchEnrichment(
        tmdbId: String,
        mediaType: String,
        language: String,
        settings: TmdbSettings,
        includeSeasonTrailers: Boolean = true,
    ): TmdbEnrichment? = withContext(Dispatchers.Default) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        // Trailers follow the audio language, so a changed one must not reuse the old entry.
        val trailerLanguages = if (settings.useTrailers) currentTrailerAudioLanguages().joinToString(",") else ""
        val cacheKey = "$tmdbId:$mediaType:$normalizedLanguage:$trailerLanguages"
        // A full entry also satisfies a request that defers the season trailers, not the reverse,
        // so the deferred (core-only) result lives under its own key.
        val coreCacheKey = "$cacheKey:core"
        synchronized(enrichmentCacheLock) {
            enrichmentCache[cacheKey] ?: (if (includeSeasonTrailers) null else enrichmentCache[coreCacheKey])
        }?.let { return@withContext it }

        val numericId = tmdbId.toIntOrNull() ?: return@withContext null

        val response = coroutineScope {
            // Explicit image languages retain neutral art alongside localized details. Both
            // cards and Details share this response, without a second localized details call.
            val artworkDetails = async { fetchDetailsWithImages(numericId.toString(), mediaType, normalizedLanguage) }
            val details = artworkDetails
            val credits = async {
                if (mediaType == "tv") {
                    fetch<TmdbAggregateCreditsResponse>(
                        endpoint = "tv/$numericId/aggregate_credits",
                        query = mapOf("language" to normalizedLanguage),
                    )?.toStandard()
                } else {
                    fetch<TmdbCreditsResponse>(
                        endpoint = "movie/$numericId/credits",
                        query = mapOf("language" to normalizedLanguage),
                    )
                }
            }
            val images = async { artworkDetails.await()?.images }
            val ageRating = async {
                when (mediaType) {
                    "tv" -> fetch<TmdbTvContentRatingsResponse>(
                        endpoint = "tv/$numericId/content_ratings",
                    )?.results.orEmpty().selectTvAgeRating(normalizedLanguage)
                    else -> fetch<TmdbMovieReleaseDatesResponse>(
                        endpoint = "movie/$numericId/release_dates",
                    )?.results.orEmpty().selectMovieAgeRating(normalizedLanguage)
                }
            }
            val moreLikeThis = async {
                if (settings.useMoreLikeThis && (mediaType == "movie" || mediaType == "tv")) {
                    fetchMoreLikeThis(
                        tmdbId = numericId,
                        mediaType = mediaType,
                        language = normalizedLanguage,
                    )
                } else {
                    emptyList()
                }
            }
            val trailers = async {
                if (settings.useTrailers && (mediaType == "movie" || mediaType == "tv")) {
                    // Season trailers fetch one request per season: never let them hold the cast back.
                    withTimeoutOrNull(TRAILERS_BUDGET_MS) {
                        fetchTrailers(
                            tmdbId = numericId,
                            mediaType = mediaType,
                            language = normalizedLanguage,
                            includeSeasons = includeSeasonTrailers,
                        )
                    }.orEmpty()
                } else {
                    emptyList()
                }
            }
            Quadruple(
                first = details.await(),
                second = credits.await(),
                third = images.await(),
                fourth = EnrichmentPayload(
                    ageRating = ageRating.await(),
                    moreLikeThis = moreLikeThis.await(),
                    trailers = trailers.await(),
                ),
            )
        }

        val details = response.first ?: return@withContext null
        val credits = response.second
        val images = response.third
        val englishFallbackNames = fetchEnglishFallbackNames(
            numericId = numericId,
            mediaType = mediaType,
            language = normalizedLanguage,
            details = details,
            credits = credits,
        )

        val genres = details.genres.mapNotNull { it.name?.trim()?.takeIf(String::isNotBlank) }
        val description = details.overview?.trim()?.takeIf(String::isNotBlank)
        val releaseInfo = details.releaseDate ?: details.firstAirDate
        val localizedTitle = listOf(details.title, details.name).firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotBlank) }
        val people = buildPeople(
            details = details,
            credits = credits,
            mediaType = mediaType,
            preferredLanguage = normalizedLanguage,
            englishFallbackNames = englishFallbackNames,
        )
        val directors = buildDirectors(
            details = details,
            credits = credits,
            mediaType = mediaType,
            preferredLanguage = normalizedLanguage,
            englishFallbackNames = englishFallbackNames,
        )
        val writers = buildWriters(
            credits = credits,
            mediaType = mediaType,
            hasDirectors = directors.isNotEmpty(),
            preferredLanguage = normalizedLanguage,
            englishFallbackNames = englishFallbackNames,
        )
        val lastAirDate = details.lastAirDate?.trim()?.takeIf(String::isNotBlank)
            ?.takeIf { mediaType == "tv" }
        val enrichment = TmdbEnrichment(
            localizedTitle = localizedTitle,
            originalTitle = details.originalTitle ?: details.originalName,
            description = description,
            genres = genres,
            backdrop = buildImageUrl(details.backdropPath, "w1280"),
            logo = buildImageUrl(images?.selectLandscapeImagePaths(normalizedLanguage, details.originalLanguage)?.logo, "w500"),
            poster = buildImageUrl(details.posterPath, "w500"),
            people = people,
            director = directors,
            writer = writers,
            releaseInfo = releaseInfo,
            lastAirDate = lastAirDate,
            rating = details.voteAverage,
            runtimeMinutes = details.runtime ?: details.episodeRunTime.firstOrNull(),
            ageRating = response.fourth.ageRating,
            status = details.status?.trim()?.takeIf(String::isNotBlank),
            countries = details.productionCountries
                .mapNotNull { it.iso31661?.trim()?.takeIf(String::isNotBlank) }
                .ifEmpty { details.originCountry.filter(String::isNotBlank) },
            language = details.originalLanguage?.trim()?.takeIf(String::isNotBlank),
            budgetUsd = details.budget?.takeIf { mediaType == "movie" },
            revenueUsd = details.revenue?.takeIf { mediaType == "movie" },
            productionCompanies = details.productionCompanies.mapNotNull { it.toMetaCompany() },
            networks = details.networks.mapNotNull { it.toMetaCompany() },
            collectionName = details.belongsToCollection?.name?.trim()?.takeIf(String::isNotBlank),
            collectionItems = if (settings.useCollections && details.belongsToCollection?.id != null) {
                fetchCollection(
                    collectionId = details.belongsToCollection.id,
                    language = normalizedLanguage,
                ).second
            } else {
                emptyList()
            },
            moreLikeThis = response.fourth.moreLikeThis,
            trailers = response.fourth.trailers,
        )

        if (!enrichment.hasContent()) return@withContext null
        synchronized(enrichmentCacheLock) {
            enrichmentCache[if (includeSeasonTrailers) cacheKey else coreCacheKey] = enrichment
        }
        enrichment
    }

    private suspend fun fetchEnglishFallbackNames(
        numericId: Int,
        mediaType: String,
        language: String,
        details: TmdbDetailsResponse,
        credits: TmdbCreditsResponse?,
    ): Map<Int, String> {
        if (
            language.startsWith("en") ||
            language.startsWith("ja") ||
            language.startsWith("ko") ||
            language.startsWith("zh")
        ) {
            return emptyMap()
        }
        val needsFallback = credits?.cast.orEmpty().any { member ->
            personNameNeedsEnglishFallback(member.name, member.originalName)
        } || credits?.crew.orEmpty().any { member ->
            personNameNeedsEnglishFallback(member.name, member.originalName)
        } || details.createdBy.any { creator ->
            personNameNeedsEnglishFallback(creator.name, creator.originalName)
        }
        if (!needsFallback) return emptyMap()

        return runCatching {
            val englishCredits = fetch<TmdbCreditsResponse>(
                endpoint = "$mediaType/$numericId/credits",
                query = mapOf("language" to "en-US"),
            )
            val englishTvDetails = if (mediaType == "tv" && details.createdBy.isNotEmpty()) {
                fetch<TmdbDetailsResponse>(
                    endpoint = "tv/$numericId",
                    query = mapOf("language" to "en-US"),
                )
            } else {
                null
            }
            buildMap {
                englishCredits?.cast.orEmpty().forEach { member ->
                    val id = member.id
                    val name = member.name?.trim()?.takeIf { it.isNotBlank() }
                    if (id != null && name != null) put(id, name)
                }
                englishCredits?.crew.orEmpty().forEach { member ->
                    val id = member.id
                    val name = member.name?.trim()?.takeIf { it.isNotBlank() }
                    if (id != null && name != null) put(id, name)
                }
                englishTvDetails?.createdBy.orEmpty().forEach { creator ->
                    val id = creator.id
                    val name = creator.name?.trim()?.takeIf { it.isNotBlank() }
                    if (id != null && name != null) put(id, name)
                }
            }
        }.getOrElse { error ->
            log.w(error) { "Failed to fetch English credits fallback for $numericId" }
            emptyMap()
        }
    }

    private suspend fun fetchEpisodeEnrichment(
        tmdbId: String,
        seasonNumbers: List<Int>,
        language: String,
    ): Map<Pair<Int, Int>, TmdbEpisodeEnrichment> = withContext(Dispatchers.Default) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        val numericId = tmdbId.toIntOrNull() ?: return@withContext emptyMap()
        val normalizedSeasons = seasonNumbers.distinct().sorted()
        if (normalizedSeasons.isEmpty()) return@withContext emptyMap()

        val cacheKey = "$numericId:${normalizedSeasons.joinToString(",")}:$normalizedLanguage"
        episodeCache[cacheKey]?.let { return@withContext it }

        val pairs = coroutineScope {
            normalizedSeasons.map { season ->
                async {
                    val details = inSeasonFanOutSlot {
                        fetch<TmdbSeasonDetailsResponse>(
                            endpoint = "tv/$numericId/season/$season",
                            query = mapOf("language" to normalizedLanguage),
                        )
                    } ?: return@async emptyMap()

                    details.episodes
                        .mapNotNull { episode ->
                            val episodeNumber = episode.episodeNumber ?: return@mapNotNull null
                            (season to episodeNumber) to TmdbEpisodeEnrichment(
                                title = episode.name?.trim()?.takeIf(String::isNotBlank),
                                overview = episode.overview?.trim()?.takeIf(String::isNotBlank),
                                thumbnail = buildImageUrl(episode.stillPath, "w500"),
                                seasonPoster = buildImageUrl(details.posterPath, "w500"),
                                airDate = episode.airDate?.trim()?.takeIf(String::isNotBlank),
                                runtimeMinutes = episode.runtime,
                            )
                        }
                        .toMap()
                }
            }.awaitAll()
        }

        val merged = pairs.fold(emptyMap<Pair<Int, Int>, TmdbEpisodeEnrichment>()) { acc, value -> acc + value }
        if (merged.isNotEmpty()) {
            episodeCache[cacheKey] = merged
        }
        merged
    }

    private suspend inline fun <reified T> fetch(
        endpoint: String,
        query: Map<String, String> = emptyMap(),
    ): T? {
        val apiKey = TmdbSettingsRepository.effectiveApiKey().takeIf(String::isNotBlank) ?: return null
        val url = buildTmdbUrl(endpoint = endpoint, apiKey = apiKey, query = query)
        return runCatching {
            json.decodeFromString<T>(TmdbApiRequests.shared.get(url))
        }.onFailure { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            log.w { "TMDB request failed for $endpoint: ${error.message}" }
        }.getOrNull()
    }

    private suspend fun fetchMoreLikeThis(
        tmdbId: Int,
        mediaType: String,
        language: String,
    ): List<MetaPreview> {
        val cacheKey = "$tmdbId:$mediaType:$language:recommendations"
        moreLikeThisCache[cacheKey]?.let { return it }

        val response = fetch<TmdbRecommendationResponse>(
            endpoint = "$mediaType/$tmdbId/recommendations",
            query = mapOf("language" to language),
        ) ?: return emptyList()

        val items = mapRecommendations(response.results, mediaType).take(12)
        moreLikeThisCache[cacheKey] = items
        return items
    }

    internal suspend fun movieRecommendationPage(tmdbId: String, page: Int): Pair<List<MetaPreview>, Int?>? =
        recommendationPage(tmdbId, "movie", page)

    /**
     * A film's trailers, as Details gets them ([fetchTrailers] and its cache): the preferred audio
     * languages ranked, each video with its published date. Trailer reels pick one with
     * `rankDesktopHeroTrailers`.
     */
    internal suspend fun movieTrailers(tmdbId: Int): List<MetaTrailer> {
        val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
        return fetchTrailers(tmdbId, "movie", language, includeSeasons = false)
    }

    /**
     * One page of a TMDB film list (`movie/upcoming`, `movie/now_playing`, `trending/movie/day`,
     * `trending/movie/week`, `movie/{id}/recommendations`), with genre ids, for Trailer reels' daily mix.
     */
    internal suspend fun movieListPage(endpoint: String, page: Int = 1): List<TmdbMovieListItem> {
        val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
        val response = fetch<TmdbMovieListResponse>(
            endpoint = endpoint,
            query = mapOf("language" to language, "page" to page.toString()),
        ) ?: return emptyList()
        return response.results.filter { it.id > 0 && (it.mediaType == null || it.mediaType == "movie") }
            .mapNotNull { item ->
                val title = item.title?.trim()?.takeIf(String::isNotBlank)
                    ?: item.originalTitle?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                TmdbMovieListItem(
                    tmdbId = item.id,
                    title = title,
                    genreIds = item.genreIds,
                    backdrop = buildImageUrl(item.backdropPath, "w1280"),
                    poster = buildImageUrl(item.posterPath, "w500"),
                    overview = item.overview?.trim()?.takeIf(String::isNotBlank),
                    releaseDate = item.releaseDate?.takeIf(String::isNotBlank),
                    voteAverage = item.voteAverage,
                    voteCount = item.voteCount,
                    popularity = item.popularity ?: 0.0,
                )
            }
    }

    /**
     * A title's backdrops and posters for the Details gallery. Text-free images (no language) and
     * English ones; [mediaType] is "movie" or "tv".
     */
    internal suspend fun galleryImages(tmdbId: String, mediaType: String): List<TmdbGalleryImage> {
        val response = fetch<TmdbGalleryResponse>(
            endpoint = "$mediaType/$tmdbId/images",
            query = mapOf("include_image_language" to "en,null"),
        ) ?: return emptyList()
        fun List<TmdbGalleryFile>.toImages(kind: TmdbGalleryKind) = mapNotNull { file ->
            val path = file.filePath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TmdbGalleryImage(
                kind = kind,
                url = buildImageUrl(path, "original") ?: return@mapNotNull null,
                thumbnail = buildImageUrl(path, if (kind == TmdbGalleryKind.Poster) "w342" else "w780"),
                width = file.width,
                height = file.height,
                vote = file.voteAverage ?: 0.0,
                textFree = file.language == null,
            )
        }
        return response.backdrops.toImages(TmdbGalleryKind.Backdrop) + response.posters.toImages(TmdbGalleryKind.Poster)
    }

    /** An episode's stills ("tv/{id}/season/{s}/episode/{e}/images"), best voted first, full size with a w780 thumbnail. */
    internal suspend fun episodeStills(tmdbId: String, season: Int, episode: Int): List<TmdbGalleryImage> {
        val response = fetch<TmdbEpisodeImagesResponse>(endpoint = "tv/$tmdbId/season/$season/episode/$episode/images") ?: return emptyList()
        return response.stills.mapNotNull { file ->
            val path = file.filePath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TmdbGalleryImage(
                kind = TmdbGalleryKind.Backdrop,
                url = buildImageUrl(path, "original") ?: return@mapNotNull null,
                thumbnail = buildImageUrl(path, "w780"),
                width = file.width,
                height = file.height,
                vote = file.voteAverage ?: 0.0,
                textFree = true,
            )
        }.sortedByDescending { it.vote }
    }

    /** One page of TMDB's recommendations for a film ([mediaType] "movie") or a series ("tv"). */
    internal suspend fun recommendationPage(tmdbId: String, mediaType: String, page: Int): Pair<List<MetaPreview>, Int?>? {
        val language = normalizeTmdbLanguage(TmdbSettingsRepository.snapshot().language)
        val response = fetch<TmdbRecommendationResponse>(
            endpoint = "$mediaType/$tmdbId/recommendations",
            query = mapOf("language" to language, "page" to page.toString()),
        ) ?: return null
        return mapRecommendations(response.results, mediaType) to response.totalPages
    }

    private fun mapRecommendations(results: List<TmdbRecommendationItem>, mediaType: String): List<MetaPreview> =
        results
            .filter { it.id > 0 }
            .mapNotNull { recommendation ->
                val inferredType = when (recommendation.mediaType?.lowercase()) {
                    "tv" -> "series"
                    "movie" -> "movie"
                    else -> if (mediaType == "tv") "series" else "movie"
                }
                val title = recommendation.title
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
                    ?: recommendation.name?.trim()?.takeIf(String::isNotBlank)
                    ?: recommendation.originalTitle?.trim()?.takeIf(String::isNotBlank)
                    ?: recommendation.originalName?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null

                MetaPreview(
                    id = "tmdb:${recommendation.id}",
                    type = inferredType,
                    name = title,
                    poster = buildImageUrl(recommendation.posterPath, "w500")
                        ?: buildImageUrl(recommendation.backdropPath, "w780"),
                    banner = buildImageUrl(recommendation.backdropPath, "w1280"),
                    posterShape = PosterShape.Poster,
                    description = recommendation.overview?.trim()?.takeIf(String::isNotBlank),
                    releaseInfo = (recommendation.releaseDate ?: recommendation.firstAirDate)?.take(4),
                    rawReleaseDate = recommendation.releaseDate ?: recommendation.firstAirDate,
                    imdbRating = recommendation.voteAverage?.formatRating(),
                )
            }

    private suspend fun fetchCollection(
        collectionId: Int,
        language: String,
    ): Pair<String?, List<MetaPreview>> {
        val cacheKey = "$collectionId:$language:collection"
        collectionCache[cacheKey]?.let { return it }

        val response = fetch<TmdbCollectionResponse>(
            endpoint = "collection/$collectionId",
            query = mapOf("language" to language),
        ) ?: return null to emptyList()

        val items = response.parts
            .sortedBy { it.releaseDate?.takeIf(String::isNotBlank) ?: "9999" }
            .mapNotNull { part ->
                val title = part.title?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                MetaPreview(
                    id = "tmdb:${part.id}",
                    type = "movie",
                    name = title,
                    poster = buildImageUrl(part.backdropPath, "w780")
                        ?: buildImageUrl(part.posterPath, "w500"),
                    banner = buildImageUrl(part.backdropPath, "w1280"),
                    posterShape = PosterShape.Landscape,
                    description = part.overview?.trim()?.takeIf(String::isNotBlank),
                    releaseInfo = part.releaseDate?.take(4),
                    rawReleaseDate = part.releaseDate,
                    imdbRating = part.voteAverage?.formatRating(),
                )
            }

        val result = response.name?.trim()?.takeIf(String::isNotBlank) to items
        collectionCache[cacheKey] = result
        return result
    }

    private suspend fun fetchTrailers(
        tmdbId: Int,
        mediaType: String,
        language: String,
        includeSeasons: Boolean = true,
    ): List<MetaTrailer> {
        val audioLanguages = currentTrailerAudioLanguages()
        val videoLanguages = trailerVideoLanguages(audioLanguages, language)
        val cacheKey = "$tmdbId:$mediaType:$language:${audioLanguages.joinToString(",")}:trailers" + if (includeSeasons) "" else ":core"
        trailerCache[cacheKey]?.let { return it }

        val allVideos = mutableListOf<MetaTrailer>()

        val primaryVideos = fetchTmdbVideos(
            endpoint = "$mediaType/$tmdbId/videos",
            language = language,
            videoLanguages = videoLanguages,
        )
        allVideos += primaryVideos.map { video ->
            video.toMetaTrailer(
                seasonNumber = null,
                displayName = video.name,
            )
        }

        if (mediaType == "tv" && includeSeasons) {
            val details = fetch<TmdbDetailsResponse>(
                endpoint = "tv/$tmdbId",
                query = mapOf("language" to language),
            )
            val seasonCount = (details?.numberOfSeasons ?: 0).coerceAtLeast(0)
            if (seasonCount > 0) {
                val seasonVideos = coroutineScope {
                    (1..seasonCount).map { seasonNumber ->
                        async {
                            seasonNumber to inSeasonFanOutSlot {
                                fetchTmdbVideos(
                                    endpoint = "tv/$tmdbId/season/$seasonNumber/videos",
                                    language = language,
                                    videoLanguages = videoLanguages,
                                )
                            }
                        }
                    }.awaitAll()
                }

                seasonVideos.forEach { (seasonNumber, videos) ->
                    allVideos += videos.map { video ->
                        video.toMetaTrailer(
                            seasonNumber = seasonNumber,
                            displayName = runBlocking {
                                getString(
                                    Res.string.trailer_season_label,
                                    seasonNumber,
                                    video.name.orEmpty(),
                                )
                            },
                        )
                    }
                }
            }
        }

        val preferredLang = language.substringBefore('-').lowercase()

        val byCategory = linkedMapOf<String, MutableList<MetaTrailer>>()
        allVideos
            .asSequence()
            .filter { trailer ->
                trailer.site.equals("YouTube", ignoreCase = true) && trailer.key.isNotBlank()
            }
            .distinctBy { it.key }
            .map { it.copy(audioLanguageRank = trailerAudioLanguageRank(it.iso6391, audioLanguages)) }
            .forEach { trailer ->
                byCategory.getOrPut(
                    trailer.type.ifBlank { runBlocking { getString(Res.string.generic_trailer) } },
                ) { mutableListOf() }
                    .add(trailer)
            }

        byCategory.values.forEach { trailers ->
            trailers.sortWith(
                compareBy<MetaTrailer> {
                    when {
                        it.seasonNumber != null -> 0
                        else -> 1
                    }
                }
                    .thenByDescending { it.seasonNumber ?: Int.MIN_VALUE }
                    .thenBy { it.audioLanguageRank ?: Int.MAX_VALUE }
                    .thenBy {
                        val lang = it.iso6391?.trim()?.lowercase()
                        when {
                            lang == preferredLang -> 0
                            lang == "en" -> 1
                            else -> 2
                        }
                    }
                    .thenByDescending { it.official }
                    .thenByDescending { it.publishedAt.orEmpty() }
            )
        }

        val sortedCategories = byCategory.keys.sortedWith(
            compareBy<String> { category ->
                when {
                    category.equals(
                        runBlocking { getString(Res.string.generic_trailer) },
                        ignoreCase = true,
                    ) -> 0
                    byCategory[category].orEmpty().any { it.official } -> 1
                    else -> 2
                }
            }.thenBy { it.lowercase() }
        )

        val result = sortedCategories.flatMap { byCategory[it].orEmpty() }
        trailerCache[cacheKey] = result
        return result
    }

    private suspend fun fetchTmdbVideos(
        endpoint: String,
        language: String,
        videoLanguages: String? = null,
    ): List<TmdbVideoResult> {
        val response = fetch<TmdbVideosResponse>(
            endpoint = endpoint,
            query = mapOf("language" to language, "include_video_language" to videoLanguages.orEmpty()),
        )
        return response?.results.orEmpty()
    }
}

internal data class TmdbEnrichment(
    val originalTitle: String? = null,
    val localizedTitle: String?,
    val description: String?,
    val genres: List<String>,
    val backdrop: String?,
    val logo: String?,
    val poster: String?,
    val people: List<MetaPerson>,
    val director: List<String>,
    val writer: List<String>,
    val releaseInfo: String?,
    val lastAirDate: String? = null,
    val rating: Double?,
    val runtimeMinutes: Int?,
    val ageRating: String?,
    val status: String?,
    val countries: List<String>,
    val language: String?,
    val productionCompanies: List<MetaCompany>,
    val networks: List<MetaCompany>,
    val collectionName: String? = null,
    val collectionItems: List<MetaPreview> = emptyList(),
    val moreLikeThis: List<MetaPreview> = emptyList(),
    val trailers: List<MetaTrailer> = emptyList(),
    val budgetUsd: Long? = null,
    val revenueUsd: Long? = null,
) {
    fun hasContent(): Boolean =
        localizedTitle != null ||
            description != null ||
            genres.isNotEmpty() ||
            backdrop != null ||
            logo != null ||
            poster != null ||
            people.isNotEmpty() ||
            director.isNotEmpty() ||
            writer.isNotEmpty() ||
            releaseInfo != null ||
            lastAirDate != null ||
            rating != null ||
            runtimeMinutes != null ||
            ageRating != null ||
            status != null ||
            countries.isNotEmpty() ||
            language != null ||
            (budgetUsd ?: 0) > 0 ||
            (revenueUsd ?: 0) > 0 ||
            productionCompanies.isNotEmpty() ||
            networks.isNotEmpty() ||
            collectionItems.isNotEmpty() ||
            moreLikeThis.isNotEmpty() ||
            trailers.isNotEmpty()
}

private data class EnrichmentPayload(
    val ageRating: String?,
    val moreLikeThis: List<MetaPreview>,
    val trailers: List<MetaTrailer>,
)

internal data class TmdbEpisodeEnrichment(
    val title: String?,
    val overview: String?,
    val thumbnail: String?,
    val seasonPoster: String? = null,
    val airDate: String?,
    val runtimeMinutes: Int?,
)

private fun normalizeMetaType(type: String): String =
    when (type.trim().lowercase()) {
        "series", "tv", "show", "tvshow" -> "tv"
        else -> "movie"
    }

internal fun normalizeTmdbLanguage(language: String?): String {
    val raw = language
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.replace('_', '-')
        ?: return "en"
    val parts = raw.split("-")
    val normalized = if (parts.size == 2) {
        "${parts[0].lowercase()}-${parts[1].uppercase()}"
    } else {
        raw.lowercase()
    }
    return when (normalized) {
        "es-419" -> "es-MX"
        else -> normalized
    }
}

internal fun discoverResultsContainCjkTitles(results: List<TmdbDiscoverResult>): Boolean {
    return results.any { result ->
        containsCjkOrHangul(result.title ?: result.name ?: return@any false)
    }
}

internal fun englishDiscoverTitlesById(results: List<TmdbDiscoverResult>): Map<Int, String> {
    val titles = linkedMapOf<Int, String>()
    results.forEach { result ->
        val text = result.title?.trim()?.takeIf { it.isNotBlank() }
            ?: result.name?.trim()?.takeIf { it.isNotBlank() }
            ?: return@forEach
        if (!containsCjkOrHangul(text)) {
            titles.getOrPut(result.id) { text }
        }
    }
    return titles
}

private fun personCreditsContainCjkTitles(credits: TmdbPersonCombinedCreditsResponse?): Boolean {
    if (credits == null) return false
    return credits.cast.any { containsCjkOrHangul(it.title ?: it.name ?: return@any false) } ||
        credits.crew.any { containsCjkOrHangul(it.title ?: it.name ?: return@any false) }
}

private fun englishCreditTitlesById(credits: TmdbPersonCombinedCreditsResponse?): Map<Pair<String?, Int>, String> {
    if (credits == null) return emptyMap()
    val titles = linkedMapOf<Pair<String?, Int>, String>()
    fun putTitle(type: String?, id: Int, title: String?, name: String?) {
        val text = title?.trim()?.takeIf { it.isNotBlank() }
            ?: name?.trim()?.takeIf { it.isNotBlank() }
            ?: return
        if (!containsCjkOrHangul(text)) {
            titles.getOrPut(type to id) { text }
        }
    }
    credits.cast.forEach { putTitle(it.mediaType, it.id, it.title, it.name) }
    credits.crew.forEach { putTitle(it.mediaType, it.id, it.title, it.name) }
    return titles
}

private const val TMDB_TALK_GENRE_ID = 10767
private val TALK_SHOW_HOST_CHARACTER_REGEX = Regex("\\b(co-?)?host(s|ess)?\\b", RegexOption.IGNORE_CASE)

internal fun isTalkShowGuestAppearance(genreIds: List<Int>, character: String?): Boolean {
    if (genreIds.none { it == TMDB_TALK_GENRE_ID }) return false
    return character?.let { TALK_SHOW_HOST_CHARACTER_REGEX.containsMatchIn(it) } != true
}

internal fun containsCjkOrHangul(text: String): Boolean {
    return text.any { ch ->
        ch in '\u3040'..'\u30FF' ||  // Hiragana + Katakana
            ch in '\u4E00'..'\u9FFF' ||  // CJK Unified Ideographs
            ch in '\u3400'..'\u4DBF' ||  // CJK Extension A
            ch in '\uAC00'..'\uD7AF' ||  // Hangul Syllables
            ch in '\u1100'..'\u11FF' ||  // Hangul Jamo
            ch in '\u3130'..'\u318F'     // Hangul Compatibility Jamo
    }
}

internal fun resolvePersonName(
    localizedName: String?,
    originalName: String?,
    fallbackEnglishName: String? = null,
    preferredLanguage: String,
): String? {
    val name = localizedName?.trim()?.takeIf { it.isNotBlank() }
    val original = originalName?.trim()?.takeIf { it.isNotBlank() }
    val fallback = fallbackEnglishName?.trim()?.takeIf { it.isNotBlank() }

    if (name == null) return original ?: fallback
    val lang = preferredLanguage.lowercase()

    if (lang.startsWith("ja") || lang.startsWith("ko") || lang.startsWith("zh")) {
        return name
    }

    if (!containsCjkOrHangul(name)) {
        return name
    }

    if (original != null && !containsCjkOrHangul(original)) {
        return original
    }

    if (fallback != null && !containsCjkOrHangul(fallback)) {
        return fallback
    }

    return fallback ?: original ?: name
}

private fun personNameNeedsEnglishFallback(name: String?, originalName: String?): Boolean {
    return !name.isNullOrBlank() &&
        containsCjkOrHangul(name) &&
        (originalName.isNullOrBlank() || containsCjkOrHangul(originalName))
}

private fun resolvedPersonDisplayName(
    localizedName: String?,
    originalName: String?,
    personId: Int?,
    preferredLanguage: String,
    englishFallbackNames: Map<Int, String>,
): String? = resolvePersonName(
    localizedName = localizedName,
    originalName = originalName,
    fallbackEnglishName = personId?.let { englishFallbackNames[it] },
    preferredLanguage = preferredLanguage,
)?.takeIf { it.isNotBlank() }

private fun buildPeople(
    details: TmdbDetailsResponse,
    credits: TmdbCreditsResponse?,
    mediaType: String,
    preferredLanguage: String,
    englishFallbackNames: Map<Int, String>,
): List<MetaPerson> {
    val creators = if (mediaType == "tv") {
        details.createdBy.mapNotNull { creator ->
            val name = resolvedPersonDisplayName(
                localizedName = creator.name,
                originalName = creator.originalName,
                personId = creator.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            ) ?: return@mapNotNull null
            MetaPerson(
                name = name,
                role = runBlocking { getString(Res.string.person_role_creator) },
                photo = buildImageUrl(creator.profilePath, "w500"),
                tmdbId = creator.id,
            )
        }
    } else {
        emptyList()
    }

    val directors = credits?.crew.orEmpty()
        .filter { it.job.equals("Director", ignoreCase = true) }
        .mapNotNull { crew ->
            val name = resolvedPersonDisplayName(
                localizedName = crew.name,
                originalName = crew.originalName,
                personId = crew.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            ) ?: return@mapNotNull null
            MetaPerson(
                name = name,
                role = runBlocking { getString(Res.string.person_role_director) },
                photo = buildImageUrl(crew.profilePath, "w500"),
                tmdbId = crew.id,
            )
        }

    val writers = credits?.crew.orEmpty()
        .filter { crew ->
            val job = crew.job?.lowercase().orEmpty()
            job.contains("writer") || job.contains("screenplay")
        }
        .mapNotNull { crew ->
            val name = resolvedPersonDisplayName(
                localizedName = crew.name,
                originalName = crew.originalName,
                personId = crew.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            ) ?: return@mapNotNull null
            MetaPerson(
                name = name,
                role = runBlocking { getString(Res.string.person_role_writer) },
                photo = buildImageUrl(crew.profilePath, "w500"),
                tmdbId = crew.id,
            )
        }

    val cast = credits?.cast.orEmpty()
        .mapNotNull { castMember ->
            val name = resolvedPersonDisplayName(
                localizedName = castMember.name,
                originalName = castMember.originalName,
                personId = castMember.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            ) ?: return@mapNotNull null
            MetaPerson(
                name = name,
                role = castMember.character?.trim()?.takeIf(String::isNotBlank),
                photo = buildImageUrl(castMember.profilePath, "w500"),
                tmdbId = castMember.id,
                episodeCount = castMember.episodeCount,
            )
        }

    val primaryCrew = when {
        mediaType == "tv" && creators.isNotEmpty() -> creators
        mediaType != "tv" && directors.isNotEmpty() -> directors
        else -> writers
    }

    return (primaryCrew + cast)
        .dedupePeople()
}

private fun buildDirectors(
    details: TmdbDetailsResponse,
    credits: TmdbCreditsResponse?,
    mediaType: String,
    preferredLanguage: String,
    englishFallbackNames: Map<Int, String>,
): List<String> {
    if (mediaType == "tv") {
        return details.createdBy
            .mapNotNull { creator ->
                resolvedPersonDisplayName(
                    localizedName = creator.name,
                    originalName = creator.originalName,
                    personId = creator.id,
                    preferredLanguage = preferredLanguage,
                    englishFallbackNames = englishFallbackNames,
                )
            }
            .distinct()
    }

    return credits?.crew.orEmpty()
        .filter { it.job.equals("Director", ignoreCase = true) }
        .mapNotNull { crew ->
            resolvedPersonDisplayName(
                localizedName = crew.name,
                originalName = crew.originalName,
                personId = crew.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            )
        }
        .distinct()
}

private fun buildWriters(
    credits: TmdbCreditsResponse?,
    mediaType: String,
    hasDirectors: Boolean,
    preferredLanguage: String,
    englishFallbackNames: Map<Int, String>,
): List<String> {
    if (hasDirectors) {
        return emptyList()
    }

    return credits?.crew.orEmpty()
        .filter { crew ->
            val job = crew.job?.lowercase().orEmpty()
            job.contains("writer") || job.contains("screenplay")
        }
        .mapNotNull { crew ->
            resolvedPersonDisplayName(
                localizedName = crew.name,
                originalName = crew.originalName,
                personId = crew.id,
                preferredLanguage = preferredLanguage,
                englishFallbackNames = englishFallbackNames,
            )
        }
        .distinct()
}

private fun List<MetaPerson>.dedupePeople(): List<MetaPerson> {
    val merged = linkedMapOf<String, MetaPerson>()
    forEach { person ->
        val key = person.name.lowercase() + "|" + person.role.orEmpty().lowercase()
        val existing = merged[key]
        merged[key] = if (existing == null) {
            person
        } else {
            existing.copy(photo = existing.photo ?: person.photo)
        }
    }
    return merged.values.toList()
}

internal fun buildImageUrl(path: String?, size: String): String? {
    val clean = path?.trim()?.takeIf(String::isNotBlank) ?: return null
    return tmdbRasterImageUrl("https://image.tmdb.org/t/p/$size$clean")
}

private fun Double.formatRating(): String =
    if (this == 0.0) {
        "0.0"
    } else {
        (kotlin.math.round(this * 10.0) / 10.0).toString()
    }

private fun Int.formatRuntime(): String = "${this}m"

private fun List<TmdbMovieReleaseDateCountry>.selectMovieAgeRating(normalizedLanguage: String): String? {
    val preferredRegions = preferredAgeRatingRegions(normalizedLanguage)
    val byRegion = associateBy { it.iso31661?.uppercase() }
    preferredRegions.forEach { region ->
        val rating = byRegion[region]
            ?.releaseDates
            .orEmpty()
            .mapNotNull { it.certification?.trim() }
            .firstOrNull(String::isNotBlank)
        if (!rating.isNullOrBlank()) return rating
    }
    return asSequence()
        .flatMap { it.releaseDates.asSequence() }
        .mapNotNull { it.certification?.trim() }
        .firstOrNull(String::isNotBlank)
}

private fun List<TmdbTvContentRating>.selectTvAgeRating(normalizedLanguage: String): String? {
    val preferredRegions = preferredAgeRatingRegions(normalizedLanguage)
    val byRegion = associateBy { it.iso31661?.uppercase() }
    preferredRegions.forEach { region ->
        val rating = byRegion[region]?.rating?.trim()
        if (!rating.isNullOrBlank()) return rating
    }
    return mapNotNull { it.rating?.trim() }.firstOrNull(String::isNotBlank)
}

private fun TmdbCompany.toMetaCompany(): MetaCompany? {
    val name = name?.trim()?.takeIf(String::isNotBlank) ?: return null
    return MetaCompany(
        name = name,
        logo = buildImageUrl(logoPath, "w300"),
        tmdbId = id,
    )
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

@Serializable
private data class TmdbDetailsResponse(
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val title: String? = null,
    val name: String? = null,
    val images: TmdbImagesResponse = TmdbImagesResponse(),
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("last_air_date") val lastAirDate: String? = null,
    val status: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val runtime: Int? = null,
    val budget: Long? = null,
    val revenue: Long? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    @SerialName("production_countries") val productionCountries: List<TmdbProductionCountry> = emptyList(),
    @SerialName("origin_country") val originCountry: List<String> = emptyList(),
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("created_by") val createdBy: List<TmdbCreator> = emptyList(),
    val genres: List<TmdbNamedItem> = emptyList(),
    @SerialName("production_companies") val productionCompanies: List<TmdbCompany> = emptyList(),
    val networks: List<TmdbCompany> = emptyList(),
    @SerialName("belongs_to_collection") val belongsToCollection: TmdbCollectionRef? = null,
    @SerialName("number_of_seasons") val numberOfSeasons: Int? = null,
)

@Serializable
private data class TmdbVideosResponse(
    val results: List<TmdbVideoResult> = emptyList(),
)

/** A film from a TMDB list page ([TmdbMetadataService.movieListPage]). */
internal data class TmdbMovieListItem(
    val tmdbId: Int,
    val title: String,
    val genreIds: List<Int> = emptyList(),
    val backdrop: String? = null,
    val poster: String? = null,
    val overview: String? = null,
    val releaseDate: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val popularity: Double = 0.0,
)

@Serializable
private data class TmdbMovieListResponse(
    val results: List<TmdbMovieListResult> = emptyList(),
)

@Serializable
private data class TmdbMovieListResult(
    val id: Int = 0,
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("vote_count") val voteCount: Int? = null,
    val popularity: Double? = null,
    @SerialName("media_type") val mediaType: String? = null,
)

@Serializable
private data class TmdbVideoResult(
    val id: String? = null,
    val key: String? = null,
    val name: String? = null,
    val site: String? = null,
    val size: Int? = null,
    val type: String? = null,
    val official: Boolean? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("iso_639_1") val iso6391: String? = null,
)

private fun TmdbVideoResult.toMetaTrailer(
    seasonNumber: Int?,
    displayName: String?,
): MetaTrailer {
    val videoKey = key?.trim().orEmpty()
    val videoName = name?.trim().takeUnless { it.isNullOrBlank() } ?: runBlocking { getString(Res.string.generic_trailer) }
    val trailerId = id?.trim().takeUnless { it.isNullOrBlank() } ?: videoKey
    return MetaTrailer(
        id = trailerId,
        key = videoKey,
        name = videoName,
        site = site?.trim().takeUnless { it.isNullOrBlank() } ?: "YouTube",
        size = size,
        type = type?.trim().takeUnless { it.isNullOrBlank() } ?: runBlocking { getString(Res.string.generic_trailer) },
        official = official == true,
        publishedAt = publishedAt,
        seasonNumber = seasonNumber,
        displayName = displayName,
        iso6391 = iso6391?.trim()?.takeIf { it.isNotBlank() },
    )
}

@Serializable
private data class TmdbNamedItem(
    val name: String? = null,
)

@Serializable
private data class TmdbProductionCountry(
    @SerialName("iso_3166_1") val iso31661: String? = null,
)

@Serializable
private data class TmdbCreator(
    val name: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val id: Int? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class TmdbCreditsResponse(
    val cast: List<TmdbCastMember> = emptyList(),
    val crew: List<TmdbCrewMember> = emptyList(),
)

@Serializable
private data class TmdbAggregateCreditsResponse(
    val cast: List<TmdbAggregateCastMember> = emptyList(),
    val crew: List<TmdbAggregateCrewMember> = emptyList(),
) {
    fun toStandard(): TmdbCreditsResponse = TmdbCreditsResponse(
        cast = cast.map { member ->
            TmdbCastMember(
                id = member.id,
                name = member.name,
                character = member.roles.firstOrNull()?.character,
                profilePath = member.profilePath,
                episodeCount = member.totalEpisodeCount ?: member.roles.sumOf { it.episodeCount ?: 0 }.takeIf { it > 0 },
            )
        },
        crew = crew.flatMap { member ->
            member.jobs.map { job ->
                TmdbCrewMember(
                    id = member.id,
                    name = member.name,
                    job = job.job,
                    profilePath = member.profilePath,
                )
            }
        },
    )
}

@Serializable
private data class TmdbAggregateCastMember(
    val id: Int? = null,
    val name: String? = null,
    val roles: List<TmdbAggregateRole> = emptyList(),
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("total_episode_count") val totalEpisodeCount: Int? = null,
)

@Serializable
private data class TmdbAggregateRole(
    val character: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
)

@Serializable
private data class TmdbAggregateCrewMember(
    val id: Int? = null,
    val name: String? = null,
    val department: String? = null,
    val jobs: List<TmdbAggregateJob> = emptyList(),
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class TmdbAggregateJob(
    val job: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
)

@Serializable
private data class TmdbCastMember(
    val id: Int? = null,
    val name: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    /** A series' episodes this person appears in (aggregate credits only). */
    @kotlinx.serialization.Transient val episodeCount: Int? = null,
)

@Serializable
private data class TmdbCrewMember(
    val id: Int? = null,
    val name: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val job: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class TmdbMovieReleaseDatesResponse(
    val results: List<TmdbMovieReleaseDateCountry> = emptyList(),
)

@Serializable
private data class TmdbMovieReleaseDateCountry(
    @SerialName("iso_3166_1") val iso31661: String? = null,
    @SerialName("release_dates") val releaseDates: List<TmdbReleaseDate> = emptyList(),
)

@Serializable
private data class TmdbReleaseDate(
    val certification: String? = null,
)

@Serializable
private data class TmdbTvContentRatingsResponse(
    val results: List<TmdbTvContentRating> = emptyList(),
)

@Serializable
private data class TmdbTvContentRating(
    @SerialName("iso_3166_1") val iso31661: String? = null,
    val rating: String? = null,
)

@Serializable
private data class TmdbCompany(
    val id: Int? = null,
    val name: String? = null,
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class TmdbCollectionRef(
    val id: Int? = null,
    val name: String? = null,
)

@Serializable
private data class TmdbRecommendationResponse(
    @SerialName("total_pages") val totalPages: Int? = null,
    val results: List<TmdbRecommendationItem> = emptyList(),
)

@Serializable
private data class TmdbRecommendationItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("media_type") val mediaType: String? = null,
)

@Serializable
private data class TmdbCollectionResponse(
    val name: String? = null,
    val parts: List<TmdbCollectionPart> = emptyList(),
)

@Serializable
private data class TmdbCollectionPart(
    val id: Int,
    val title: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
)

@Serializable
private data class TmdbSeasonDetailsResponse(
    @SerialName("poster_path") val posterPath: String? = null,
    val episodes: List<TmdbEpisodeResponse> = emptyList(),
)

@Serializable
private data class TmdbEpisodeResponse(
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val runtime: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
)

// ─── Person Detail Models ───

@Serializable
private data class TmdbPersonResponse(
    val id: Int? = null,
    val name: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("also_known_as") val alsoKnownAs: List<String> = emptyList(),
    val images: TmdbPersonImages? = null,
    @SerialName("tagged_images") val taggedImages: TmdbPersonTaggedImages? = null,
)

@Serializable
private data class TmdbPersonImages(val profiles: List<TmdbPersonImage> = emptyList())

@Serializable
private data class TmdbPersonImage(
    @SerialName("file_path") val filePath: String? = null,
    @SerialName("aspect_ratio") val aspectRatio: Double? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
)

@Serializable
private data class TmdbPersonTaggedImages(
    val results: List<TmdbPersonTaggedImage> = emptyList(),
    @SerialName("total_results") val totalResults: Int? = null,
)

@Serializable
private data class TmdbPersonTaggedImage(
    @SerialName("file_path") val filePath: String? = null,
    @SerialName("aspect_ratio") val aspectRatio: Double? = null,
    @SerialName("image_type") val imageType: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val media: TmdbPersonTaggedMedia? = null,
)

@Serializable
private data class TmdbPersonTaggedMedia(val id: Int? = null, val title: String? = null, val name: String? = null)

// ─── Entity Browse (Company / Network) Models ───

private const val ENTITY_RAIL_MAX_ITEMS = 20
private const val ENTITY_TOP_RATED_VOTE_FLOOR = 200

enum class TmdbEntityKind(val routeValue: String) {
    COMPANY("company"),
    NETWORK("network");

    companion object {
        fun fromRouteValue(value: String): TmdbEntityKind = when (value.trim().lowercase()) {
            "network" -> NETWORK
            else -> COMPANY
        }
    }
}

enum class TmdbEntityMediaType(val value: String) {
    MOVIE("movie"),
    TV("tv"),
}

enum class TmdbEntityRailType(val value: String) {
    POPULAR("popular"),
    TOP_RATED("top_rated"),
    RECENT("recent"),
}

data class TmdbEntityHeader(
    val id: Int,
    val kind: TmdbEntityKind,
    val name: String,
    val logo: String?,
    val originCountry: String?,
    val secondaryLabel: String?,
    val description: String?,
)

data class TmdbEntityRail(
    val mediaType: TmdbEntityMediaType,
    val railType: TmdbEntityRailType,
    val items: List<MetaPreview>,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
)

data class TmdbEntityBrowseData(
    val header: TmdbEntityHeader,
    val rails: List<TmdbEntityRail>,
)

data class TmdbEntityRailPageResult(
    val items: List<MetaPreview>,
    val hasMore: Boolean,
)

@Serializable
private data class TmdbCompanyDetailsResponse(
    val id: Int,
    val name: String? = null,
    val description: String? = null,
    val headquarters: String? = null,
    val homepage: String? = null,
    @SerialName("logo_path") val logoPath: String? = null,
    @SerialName("origin_country") val originCountry: String? = null,
)

@Serializable
private data class TmdbNetworkDetailsResponse(
    val id: Int,
    val name: String? = null,
    val headquarters: String? = null,
    val homepage: String? = null,
    @SerialName("logo_path") val logoPath: String? = null,
    @SerialName("origin_country") val originCountry: String? = null,
)

/**
 * TMDB lists a service once per way to reach it ("Paramount Plus", "Paramount+ Amazon Channel",
 * "Paramount Plus Apple TV Channel", "Netflix Standard with Ads"). Keep the services themselves:
 * drop store channels and tiers of a service already listed, unless nothing else is left.
 */
internal fun primaryStreamingServices(names: List<String>): List<String> {
    val direct = names.filter { !it.contains("Channel", ignoreCase = true) }.ifEmpty { names }
    val kept = mutableListOf<String>()
    direct.forEach { name ->
        val key = name.lowercase().replace("+", " plus").replace(Regex("\\s+"), " ").trim()
        val covered = kept.any { existing ->
            val existingKey = existing.lowercase().replace("+", " plus").replace(Regex("\\s+"), " ").trim()
            key.startsWith(existingKey) || existingKey.startsWith(key)
        }
        if (!covered) kept += name
    }
    return kept
}

@Serializable
private data class TmdbWatchProvidersResponse(val results: Map<String, TmdbWatchProviderCountry> = emptyMap())

@Serializable
private data class TmdbWatchProviderCountry(
    val flatrate: List<TmdbWatchProvider> = emptyList(),
    val free: List<TmdbWatchProvider> = emptyList(),
    val ads: List<TmdbWatchProvider> = emptyList(),
)

@Serializable
private data class TmdbWatchProvider(
    @SerialName("provider_name") val providerName: String = "",
    @SerialName("display_priority") val displayPriority: Int = Int.MAX_VALUE,
)

@Serializable
private data class TmdbWatchRegions(val results: List<TmdbWatchRegion> = emptyList())

@Serializable
private data class TmdbWatchRegion(
    @SerialName("iso_3166_1") val code: String,
    @SerialName("english_name") val englishName: String? = null,
    @SerialName("native_name") val nativeName: String? = null,
)

@Serializable
private data class TmdbDiscoverResponse(
    val page: Int? = null,
    val results: List<TmdbDiscoverResult> = emptyList(),
    @SerialName("total_pages") val totalPages: Int? = null,
    @SerialName("total_results") val totalResults: Int? = null,
)

@Serializable
internal data class TmdbDiscoverResult(
    val id: Int,
    val popularity: Double? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("vote_count") val voteCount: Int? = null,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
)

internal const val SEASON_FAN_OUT_CONCURRENCY = 3
private const val TRAILERS_BUDGET_MS = 2_500L

internal data class TmdbLandscapeArtwork(val backdrop: String?, val logo: String?, val cleanBackdrop: String? = null)

internal enum class TmdbGalleryKind { Backdrop, Poster }

internal data class TmdbGalleryImage(
    val kind: TmdbGalleryKind,
    val url: String,
    val thumbnail: String?,
    val width: Int?,
    val height: Int?,
    val vote: Double,
    val textFree: Boolean,
)

@Serializable
private data class TmdbEpisodeImagesResponse(val stills: List<TmdbGalleryFile> = emptyList())

@Serializable
private data class TmdbGalleryResponse(
    val backdrops: List<TmdbGalleryFile> = emptyList(),
    val posters: List<TmdbGalleryFile> = emptyList(),
)

@Serializable
private data class TmdbGalleryFile(
    @SerialName("file_path") val filePath: String? = null,
    @SerialName("iso_639_1") val language: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val width: Int? = null,
    val height: Int? = null,
)

/** First regular season and the latest season first, then the rest newest to oldest. */
internal fun orderSeasonsForEnrichment(seasons: List<Int>): List<Int> {
    val distinct = seasons.distinct().sorted()
    if (distinct.size <= 2) return distinct
    val first = distinct.firstOrNull { it > 0 } ?: distinct.first()
    val last = distinct.last()
    return listOf(first, last).distinct() + distinct.filter { it != first && it != last }.reversed()
}
