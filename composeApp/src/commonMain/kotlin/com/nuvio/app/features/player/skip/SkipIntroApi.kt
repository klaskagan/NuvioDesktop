package com.nuvio.app.features.player.skip

import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException

/** What a service said about a key someone wants to save. */
internal enum class KeyCheckResult { Valid, Rejected, Unreachable }

internal object SkipIntroApi {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val ANISKIP_BASE = "https://api.aniskip.com/v2/"
    private const val ANIMESKIP_BASE = "https://api.anime-skip.com/"

    // --- IntroDb ---

    suspend fun getIntroDbMovieSegments(
        imdbId: String,
        baseUrl: String = IntroDbConfig.URL.trimEnd('/'),
        fetchText: (suspend (String) -> String)? = null,
    ): IntroDbSegmentsResponse? {
        if (baseUrl.isBlank()) return null
        return try {
            val url = introDbMovieSegmentsUrl(baseUrl, imdbId)
            val text = if (fetchText != null) fetchText(url) else httpGetText(url)
            json.decodeFromString<IntroDbSegmentsResponse>(text)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getIntroDbSegments(
        imdbId: String,
        season: Int,
        episode: Int,
    ): IntroDbSegmentsResponse? {
        val baseUrl = IntroDbConfig.URL.trimEnd('/')
        if (baseUrl.isBlank()) return null
        val url = "$baseUrl/segments?imdb_id=$imdbId&season=$season&episode=$episode"
        return try {
            val text = httpGetText(url)
            json.decodeFromString<IntroDbSegmentsResponse>(text)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun submitIntro(
        apiKey: String,
        request: SubmitIntroRequest,
    ): Boolean {
        val baseUrl = IntroDbConfig.URL.trimEnd('/')
        if (baseUrl.isBlank() || apiKey.isBlank()) return false
        val url = "$baseUrl/submit"
        val body = json.encodeToString(SubmitIntroRequest.serializer(), request)
        val headers = mapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json"
        )
        return try {
            val response = com.nuvio.app.features.addons.httpRequestRaw(
                method = "POST",
                url = url,
                headers = headers,
                body = body
            )
            response.status == 200 || response.status == 201
        } catch (_: Exception) {
            false
        }
    }

    suspend fun verifyIntroDbApiKey(apiKey: String): Boolean {
        val baseUrl = IntroDbConfig.URL.trimEnd('/')
        if (baseUrl.isBlank() || apiKey.isBlank()) return false
        val url = "$baseUrl/submit"
        val headers = mapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json"
        )
        return try {
            val response = com.nuvio.app.features.addons.httpRequestRaw(
                method = "POST",
                url = url,
                headers = headers,
                body = "{}"
            )
            
            // 400 means Auth passed but payload was empty/invalid -> Key is Valid
            if (response.status == 400) return true
            
            // 200/201 would also mean valid (though unexpected with empty body)
            if (response.status == 200 || response.status == 201) return true
            
            // Explicitly handle auth failures
            if (response.status == 401 || response.status == 403) return false
            
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * [verifyIntroDbApiKey], telling a refused key from a service that didn't answer. A build with
     * no IntroDB address has nothing to ask, so the key is taken as is.
     */
    suspend fun checkIntroDbApiKey(apiKey: String): KeyCheckResult {
        val baseUrl = IntroDbConfig.URL.trimEnd('/')
        if (baseUrl.isBlank()) return KeyCheckResult.Valid
        return checkKey {
            com.nuvio.app.features.addons.httpRequestRaw(
                method = "POST",
                url = "$baseUrl/submit",
                headers = mapOf("Authorization" to "Bearer $apiKey", "Content-Type" to "application/json"),
                body = "{}",
            )
        }
    }

    /** Asks Anime Skip for nothing but its schema's root type, so an error naming the client is about the ID. */
    suspend fun checkAnimeSkipClientId(clientId: String): KeyCheckResult = checkKey(
        refused = { it.contains("\"errors\"") && it.contains("client", ignoreCase = true) },
    ) {
        com.nuvio.app.features.addons.httpRequestRaw(
            method = "POST",
            url = "${ANIMESKIP_BASE}graphql",
            headers = mapOf("X-Client-ID" to clientId, "Content-Type" to "application/json"),
            body = "{\"query\":\"{ __typename }\"}",
        )
    }

    private suspend fun checkKey(
        refused: (body: String) -> Boolean = { false },
        request: suspend () -> com.nuvio.app.features.addons.RawHttpResponse,
    ): KeyCheckResult = try {
        val response = request()
        if (refused(response.body)) KeyCheckResult.Rejected else keyCheckResult(response.status)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        KeyCheckResult.Unreachable
    }

    // --- AniSkip ---

    suspend fun getAniSkipTimes(
        malId: String,
        episode: Int,
    ): AniSkipResponse? {
        val types = "types=op&types=ed&types=recap&types=mixed-op&types=mixed-ed"
        val url = "${ANISKIP_BASE}skip-times/$malId/$episode?$types&episodeLength=0"
        return try {
            val text = httpGetText(url)
            json.decodeFromString<AniSkipResponse>(text)
        } catch (_: Exception) {
            null
        }
    }

    // --- Anime-Skip GraphQL ---

    suspend fun queryAnimeSkip(clientId: String, graphqlQuery: String): AnimeSkipGraphqlResponse? {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("query", kotlinx.serialization.json.JsonPrimitive(graphqlQuery))
            }
        )
        val headers = mapOf(
            "X-Client-ID" to clientId,
            "Content-Type" to "application/json",
        )
        return try {
            val text = httpPostJsonWithHeaders(ANIMESKIP_BASE + "graphql", body, headers)
            json.decodeFromString<AnimeSkipGraphqlResponse>(text)
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Only an authorization answer refuses a key. Another client error means the key passed and the
 * empty request didn't (IntroDB answers 400 to a valid key), a busy or broken server says nothing.
 */
internal fun keyCheckResult(status: Int): KeyCheckResult = when (status) {
    401, 403 -> KeyCheckResult.Rejected
    408, 429 -> KeyCheckResult.Unreachable
    in 200..299, in 400..499 -> KeyCheckResult.Valid
    else -> KeyCheckResult.Unreachable
}

internal fun introDbMovieSegmentsUrl(baseUrl: String, imdbId: String): String =
    "${baseUrl.trimEnd('/')}/segments?imdb_id=$imdbId&is_movie=true"
