package com.nuvio.app.features.tmdb

import com.nuvio.app.features.addons.httpGetText

/** Shares identical TMDB API GETs without retaining raw responses between requests. */
internal class TmdbApiRequests(private val requestText: suspend (String) -> String) {
    private val responses = LandscapeArtworkCache<String>(capacity = 0)

    suspend fun get(url: String): String = checkNotNull(responses.get(url) { requestText(url) })

    companion object {
        val shared = TmdbApiRequests(::httpGetText)
    }
}
