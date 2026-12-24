package com.nuvio.app.features.search

import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonExtraProperty
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.testing.FakeDesktopHttp
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A search for "Ada Vale": TMDB knows the actor (40 films) and three namesakes, and one addon that
 * plays IMDb ids only has a film named after them. Nothing reaches the network.
 */
internal object PersonSearchFixture {
    const val QUERY = "Ada Vale"
    const val TOP_RESULT = "tt7000001"
    const val CREDITS = 40

    fun install(streamTypes: List<String> = listOf("movie", "series")): ManagedAddon {
        TmdbSettingsRepository.setEnabled(true)
        TmdbSettingsRepository.setApiKey("test-key")
        val manifest = AddonManifest(
            id = "search-fixture", name = "Search fixture", description = "", version = "1.0.0",
            resources = listOf(
                AddonResource("catalog", listOf("movie")),
                AddonResource("stream", streamTypes, idPrefixes = listOf("tt")),
            ),
            types = listOf("movie", "series"),
            catalogs = listOf(AddonCatalog("movie", "find", "Find", extra = listOf(AddonExtraProperty("search", isRequired = true)))),
            transportUrl = "https://addon.invalid/manifest.json",
        )
        val addon = ManagedAddon("https://addon.invalid/manifest.json", manifest)
        AddonRepository.clearLocalState()
        @Suppress("UNCHECKED_CAST")
        (AddonRepository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(AddonRepository) as MutableStateFlow<AddonsUiState>)
            .value = AddonsUiState(listOf(addon))
        AddonRepository.javaClass.getDeclaredField("initialized").apply { isAccessible = true }.setBoolean(AddonRepository, true)
        return addon
    }

    /** [lookupDelayMs] is how long TMDB takes over each IMDb id. */
    fun http(lookupDelayMs: Long = 0): FakeDesktopHttp = FakeDesktopHttp { request, _ ->
        val path = request.url.encodedPath
        when {
            request.url.host == "addon.invalid" ->
                """{"metas":[{"id":"$TOP_RESULT","type":"movie","name":"$QUERY","releaseInfo":"2020","poster":"https://img.invalid/top.jpg"}]}"""
            path.endsWith("/external_ids") -> {
                Thread.sleep(lookupDelayMs)
                """{"imdb_id":"tt${path.filter(Char::isDigit)}"}"""
            }
            path.endsWith("/search/person") -> (1..4).joinToString(",", """{"results":[""", "]}") { n ->
                val name = if (n == 1) QUERY else "$QUERY $n"
                """{"id":$n,"name":"$name","profile_path":"/p$n.jpg","known_for_department":"Acting","popularity":${50 - n},""" +
                    """"known_for":[{"id":5001,"media_type":"movie","title":"Film 1","vote_count":900}]}"""
            }
            path.endsWith("/combined_credits") -> (1..CREDITS).joinToString(",", """{"cast":[""", """],"crew":[]}""") { n ->
                """{"id":${5000 + n},"media_type":"movie","title":"Film $n","character":"Lead","poster_path":"/f$n.jpg",""" +
                    """"release_date":"2010-01-01","vote_count":${1000 - n},"genre_ids":[18]}"""
            }
            path.endsWith("/person/1") -> """{"id":1,"name":"$QUERY","known_for_department":"Acting","profile_path":"/p1.jpg"}"""
            else -> null
        }
    }
}
