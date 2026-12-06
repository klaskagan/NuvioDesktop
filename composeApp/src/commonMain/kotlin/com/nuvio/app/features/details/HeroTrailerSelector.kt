package com.nuvio.app.features.details

internal fun selectHeroTrailer(trailers: List<MetaTrailer>): MetaTrailer? {
    val preferredAudio = trailers.preferredAudioTrailerKeys()
    return trailers
        .asSequence()
        .filter { it.isPlayableYouTubeTrailerCandidate() }
        .distinctBy { it.key }
        .maxWithOrNull(
            compareBy<MetaTrailer>(
                { it.key in preferredAudio },
                { it.heroTrailerPriority() },
                { it.heroTrailerSizePriority() },
                { it.publishedAt.orEmpty() },
                { it.size ?: 0 },
                { it.name },
            ),
        )
}

/**
 * Details' trailer order on desktop: trailers and teasers before every other clip (an interview
 * uploaded in 4K once played instead of the official trailer), then the larger upload.
 */
internal fun rankDesktopHeroTrailers(trailers: List<MetaTrailer>): List<MetaTrailer> {
    val preferredAudio = trailers.preferredAudioTrailerKeys()
    return trailers
        .filter { it.isPlayableYouTubeTrailerCandidate() }
        .sortedWith(
            compareByDescending<MetaTrailer> { it.key in preferredAudio }
                .thenByDescending { it.isTrailerOrTeaser() }
                .thenByDescending { it.size ?: 0 }
                .thenByDescending { it.heroTrailerPriority() }
                .thenByDescending { it.publishedAt.orEmpty() },
        )
        .distinctBy { it.key }
}

/**
 * The trailers and teasers spoken in the best preferred audio language on offer (Settings →
 * Audio), which go before every other upload whatever its size. Empty when the trailers leave
 * no language to choose, so a single-language list keeps its order.
 */
private fun List<MetaTrailer>.preferredAudioTrailerKeys(): Set<String> {
    val trailers = filter { it.isPlayableYouTubeTrailerCandidate() && it.isTrailerOrTeaser() }
    val best = trailers.mapNotNull { it.audioLanguageRank }.minOrNull() ?: return emptySet()
    if (trailers.all { it.audioLanguageRank == best }) return emptySet()
    return trailers.filter { it.audioLanguageRank == best }.mapTo(mutableSetOf()) { it.key }
}

private fun MetaTrailer.isTrailerOrTeaser(): Boolean =
    type.equals("Trailer", ignoreCase = true) || type.equals("Teaser", ignoreCase = true)

internal fun MetaTrailer.youtubePlaybackUrl(): String =
    key.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        ?: "https://www.youtube.com/watch?v=$key"

private fun MetaTrailer.isPlayableYouTubeTrailerCandidate(): Boolean =
    key.isNotBlank() && site.equals("YouTube", ignoreCase = true)

private fun MetaTrailer.heroTrailerPriority(): Int {
    val isSeriesTrailer = seasonNumber != null
    val isTrailerType = type.equals("Trailer", ignoreCase = true)
    return when {
        !isSeriesTrailer && isTrailerType && official -> 70
        !isSeriesTrailer && isTrailerType -> 60
        !isSeriesTrailer && official -> 50
        !isSeriesTrailer -> 40
        isTrailerType && official -> 30
        isTrailerType -> 20
        official -> 10
        else -> 0
    }
}

private fun MetaTrailer.heroTrailerSizePriority(): Int =
    when {
        (size ?: 0) >= 2160 -> 4
        (size ?: 0) >= 1440 -> 3
        (size ?: 0) >= 1080 -> 2
        (size ?: 0) >= 720 -> 1
        else -> 0
    }

internal fun MetaTrailer.logPreviewResolution(surface: String, title: String, resolved: Boolean) {
    val status = if (resolved) "resolved" else "unavailable"
    println("[TrailerPreview] $status surface=$surface title=$title url=${youtubePlaybackUrl()}")
}
