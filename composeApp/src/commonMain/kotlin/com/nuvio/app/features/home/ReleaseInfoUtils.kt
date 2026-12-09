package com.nuvio.app.features.home

import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.core.time.isEpisodeReleaseAired

private val yearRegex = Regex("""\b(19|20)\d{2}\b""")

internal fun MetaPreview.isUnreleased(
    todayIsoDate: String,
    nowEpochMs: Long = EpisodeReleaseDatePlatform.nowEpochMs(),
): Boolean {
    rawReleaseDate
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { rawReleased ->
            isEpisodeReleaseAired(rawReleased, nowEpochMs)?.let { hasAired ->
                return !hasAired
            }
        }

    val info = releaseInfo ?: return false
    isEpisodeReleaseAired(info.trim(), nowEpochMs)?.let { hasAired ->
        return !hasAired
    }

    val releaseYear = yearRegex.find(info)?.value?.toIntOrNull() ?: return false
    val currentYear = todayIsoDate.take(4).toIntOrNull() ?: return false
    return releaseYear > currentYear
}

internal fun HomeCatalogSection.filterReleasedItems(
    todayIsoDate: String,
    nowEpochMs: Long = EpisodeReleaseDatePlatform.nowEpochMs(),
): HomeCatalogSection {
    val filteredItems = items.filterReleasedItems(todayIsoDate, nowEpochMs)
    return if (filteredItems.size == items.size) this else copy(items = filteredItems)
}

internal fun List<MetaPreview>.filterReleasedItems(
    todayIsoDate: String,
    nowEpochMs: Long = EpisodeReleaseDatePlatform.nowEpochMs(),
): List<MetaPreview> = filterNot { item -> item.isUnreleased(todayIsoDate, nowEpochMs) }

/**
 * Cinemeta gives a series that has finished, or a one-season series, an open range such as
 * "2026–". With an ended or cancelled status that reads as still running next to the ENDED badge,
 * so the dash is dropped; "2026–2026" also becomes "2026" (NUVIO-BUG-94). Running series keep
 * their open range.
 */
internal fun releaseInfoForStatus(releaseInfo: String, status: String?): String {
    val info = releaseInfo.trim()
    val finished = status?.trim()?.lowercase() in setOf("ended", "cancelled", "canceled")
    Regex("""^(\d{4})\s*[–-]\s*$""").matchEntire(info)?.let { if (finished) return it.groupValues[1] }
    Regex("""^(\d{4})\s*[–-]\s*(\d{4})$""").matchEntire(info)?.let {
        if (it.groupValues[1] == it.groupValues[2]) return it.groupValues[1]
    }
    return releaseInfo
}
