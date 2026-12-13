package com.nuvio.app.features.player

import com.nuvio.app.features.streams.requiresDebridDownload
import com.nuvio.app.core.i18n.localizedString
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_quality_requires_download
import nuvio.composeapp.generated.resources.player_quality_status_video
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamDebridCacheState
import com.nuvio.app.features.streams.languageRank
import com.nuvio.app.features.streams.streamRowInfo

/** Resolution tiers, rather than cropped frame heights (e.g. 1280x688 is 720p). */
internal fun standardQualityHeight(width: Int, height: Int): Int? = when {
    width >= 7680 || height >= 4320 -> 4320
    width >= 3840 || height >= 2160 -> 2160
    width >= 2560 || height >= 1440 -> 1440
    width >= 1920 || height >= 1080 -> 1080
    width >= 1280 || height >= 720 -> 720
    height >= 576 -> 576
    width >= 854 || height >= 480 -> 480
    width >= 640 || height >= 360 -> 360
    width > 0 || height > 0 -> 240
    else -> null
}

internal fun reportedStreamQuality(stream: StreamItem): Int? {
    val text = (listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints.filename) + stream.badges.map { it.name }).joinToString(" ")
    // Prefer the stream's leading quality label to resolution-like numbers elsewhere in a filename.
    val explicit = Regex("(?i)(?<![0-9])(4320|2160|1440|1080|720|576|480|360|240)[pi]\\b").find(text)?.groupValues?.get(1)?.toIntOrNull()
    if (explicit != null) return explicit
    if (Regex("(?i)\\b8k\\b").containsMatchIn(text)) return 4320
    if (Regex("(?i)\\b(4k|uhd)\\b").containsMatchIn(text)) return 2160
    val dimensions = Regex("(?i)\\b(\\d{3,4})x(\\d{3,4})\\b").find(text)
    return dimensions?.let { standardQualityHeight(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
}

/** Localized reasons shown under a disabled Quality entry. */
internal fun qualityDownloadRequiredReason(): String = localizedString(Res.string.player_quality_requires_download)
internal fun qualityStatusVideoReason(): String = localizedString(Res.string.player_quality_status_video)

internal class QualitySourceUnavailableException(val reason: String) : IllegalStateException(reason)

/** Inspect only media already loaded for playback/preparation, never probe the source list. */
internal fun isQualityStatusVideo(stream: StreamItem?, durationMs: Long, expectedDurationMs: Long = 0): Boolean {
    if (!com.nuvio.app.features.watching.domain.isShortPlaceholderDuration(durationMs)) return false
    return (expectedDurationMs > 0 && !com.nuvio.app.features.watching.domain.isShortPlaceholderDuration(expectedDurationMs)) ||
        (stream != null && (quickQualityAvailability(stream) != 1 || stream.isAddonDebridCandidate ||
            stream.addonName.contains("torrentio", ignoreCase = true)))
}

/** Rank the known source metadata within each tier without probing or reloading sources. */
internal fun quickQualityChoices(
    streams: List<StreamItem>,
    current: StreamItem? = null,
    currentHeight: Int? = null,
    preferredAudioLanguages: List<String> = emptyList(),
    rejectedSources: Map<String, String> = emptyMap(),
    currentPlaybackVerified: Boolean = false,
): List<PlayerQualityChoice> {
    val preferredLanguages = preferredAudioLanguages.map { it.substringBefore('-') }.distinct()
    // An active URL alone is not proof of availability: it can be a provider's short status clip (NUVIO-BUG-4).
    fun rejection(stream: StreamItem): String? = stream.playableDirectUrl?.let(rejectedSources::get)
        ?: stream.playerSourceIdentityKey()?.let(rejectedSources::get)
        ?: qualityDownloadRequiredReason().takeIf { stream.requiresDebridDownload && !(stream == current && currentPlaybackVerified) }
    fun availability(stream: StreamItem): Int = if (rejection(stream) != null) 2 else quickQualityAvailability(stream)
    return (streams + listOfNotNull(current?.takeIf { it.playableDirectUrl != null }))
        .mapNotNull { stream ->
            (if (stream == current) currentHeight ?: reportedStreamQuality(stream) else reportedStreamQuality(stream))
                ?.let { it to stream }
        }
        .groupBy({ it.first }, { it.second })
        .toList().sortedByDescending { it.first }
        .mapIndexed { index, (height, candidates) ->
            val stream = current?.takeIf { it.playableDirectUrl != null && rejection(it) == null &&
                (currentHeight ?: reportedStreamQuality(it)) == height }
                ?: preferredQualitySource(candidates, preferredLanguages, ::availability)
            PlayerQualityChoice(index, height, stream.playableDirectUrl.orEmpty(),
                sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request), stream,
                disabledReason = rejection(stream))
        }
}

private fun preferredQualitySource(
    candidates: List<StreamItem>,
    preferredLanguages: List<String>,
    availabilityOf: (StreamItem) -> Int,
): StreamItem {
    if (preferredLanguages.isEmpty() || candidates.size == 1) return candidates.minBy(availabilityOf)

    return candidates.map { stream ->
        val availability = availabilityOf(stream)
        val languageRank = if (availability == 2) Int.MAX_VALUE else streamRowInfo(stream).languageRank(preferredLanguages)
        QualitySourceRank(stream, availability, languageRank)
    }.minWith(compareBy<QualitySourceRank> { it.availability == 2 }
        .thenBy { it.languageRank }
        .thenBy { it.availability }).stream
}

private data class QualitySourceRank(val stream: StreamItem, val availability: Int, val languageRank: Int)

/** Addon-provided ready/download markers do not require native debrid credentials. */
internal fun quickQualityAvailability(stream: StreamItem): Int {
    val name = stream.name.orEmpty()
    return when {
        stream.requiresDebridDownload -> 2
        stream.debridCacheStatus?.state == StreamDebridCacheState.CACHED ||
            stream.clientResolve?.isCached == true || Regex("\\[[^]\\r\\n]+\\+]").containsMatchIn(name) -> 0
        else -> 1
    }
}
