package com.nuvio.app.features.watched

import co.touchlab.kermit.Logger
import com.nuvio.app.core.cache.BoundedCacheMap
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.simkl.SimklSyncRepository
import com.nuvio.app.features.simkl.toSimklShowIdSiblings
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.effectiveWatchProgressSource
import com.nuvio.app.features.tracking.providerId
import com.nuvio.app.features.trakt.TraktProgressRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watching.domain.isSeriesLikeWatchingContentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val BADGE_RESOLUTION_CONCURRENCY = 2
private const val AMBIGUOUS_MARKER = "__ambiguous__"
private const val SERIES_BADGE_MEMO_LIMIT = 4000

private val log = Logger.withTag("WatchedBadgeBulk")

/**
 * What an earlier pass learned about a watched show (NUVIO-BUG-166): its episode list, cut down to
 * what the badge needs, and what it was read with ([readWith]: the day, the addons, the show's
 * watched episodes). The pass runs after every watch change and used to read the details of every
 * watched show again each time. Now a show is looked up again only when one of those three changes;
 * the badge itself is worked out on every pass, from [episodes]. A lookup that fails or brings no
 * episode list is not remembered, so the next pass tries it again.
 */
private class SeriesBadgeMemo(val readWith: String, val episodes: MetaDetails)

private val seriesBadgeMemos = BoundedCacheMap<String, SeriesBadgeMemo>(SERIES_BADGE_MEMO_LIMIT)

/** Per show: how many episodes are marked watched, the latest of them, and how many are finished in progress. */
private fun seriesWatchedStates(
    watchedItems: List<WatchedItem>,
    progressEntries: List<WatchProgressEntry>,
): Map<String, String> {
    val states = mutableMapOf<String, IntArray>()
    watchedItems.forEach { item ->
        val season = item.season ?: return@forEach
        val episode = item.episode ?: return@forEach
        if (!item.type.isSeriesLikeWatchingContentType(includeAnime = true)) return@forEach
        val state = states.getOrPut(item.id) { intArrayOf(0, -1, -1, 0) }
        state[0]++
        if (season > state[1] || (season == state[1] && episode > state[2])) {
            state[1] = season
            state[2] = episode
        }
    }
    progressEntries.forEach { entry ->
        if (
            entry.parentMetaType.isSeriesLikeWatchingContentType(includeAnime = true) &&
            entry.isEpisode &&
            entry.isEffectivelyCompleted
        ) {
            states.getOrPut(entry.parentMetaId) { intArrayOf(0, -1, -1, 0) }[3]++
        }
    }
    return states.mapValues { (_, state) -> state.joinToString(":") }
}

/** The part of a show's details the badge needs: which episodes there are and when they came out. */
private fun MetaDetails.badgeEpisodes(): MetaDetails = copy(
    description = null,
    cast = emptyList(),
    moreLikeThis = emptyList(),
    collectionItems = emptyList(),
    trailers = emptyList(),
    links = emptyList(),
    videos = videos.map { video ->
        video.copy(title = "", thumbnail = null, seasonPoster = null, overview = null, streams = emptyList())
    },
)

suspend fun resolveWatchedBadgesBulk(
    watchedItems: List<WatchedItem>,
    progressEntries: List<WatchProgressEntry>,
    todayIsoDate: String = CurrentDateProvider.todayIsoDate(),
): Boolean = withContext(Dispatchers.Default) {
    val completedProgressVideoIds = progressEntries
        .asSequence()
        .filter { entry -> entry.isEffectivelyCompleted }
        .mapTo(mutableSetOf()) { entry -> entry.videoId }
    val touchedSeriesIds = buildSet {
        watchedItems.forEach { item ->
            if (
                item.type.isSeriesLikeWatchingContentType(includeAnime = true) &&
                item.season != null &&
                item.episode != null
            ) {
                add(item.id)
            }
        }
        progressEntries.forEach { entry ->
            if (
                entry.parentMetaType.isSeriesLikeWatchingContentType(includeAnime = true) &&
                entry.isEpisode &&
                entry.isEffectivelyCompleted
            ) {
                add(entry.parentMetaId)
            }
        }
        WatchedRepository.baseFullyWatchedSeriesKeys().mapNotNullTo(this, ::extractContentIdFromWatchedKey)
    }
    if (touchedSeriesIds.isEmpty()) return@withContext true

    // Use the full watchedKeys from UI state which includes extra keys from
    // provider alternate IDs (e.g. Simkl anime alternate MAL/Kitsu keys).
    val watchedKeys = WatchedRepository.uiState.value.watchedKeys
    val watchedStates = seriesWatchedStates(watchedItems, progressEntries)
    val profileId = ProfileRepository.activeProfileId
    // The details come from the addons: what was read while one was still loading, or before one
    // was added, is read again.
    val addonsState = AddonRepository.uiState.value.addons.enabledAddons()
        .filter { addon -> addon.manifest != null }
        .joinToString("|") { addon -> addon.manifestUrl }
        .hashCode()

    log.i { "Bulk badge resolution starting: ${touchedSeriesIds.size} series candidates" }

    val semaphore = Semaphore(BADGE_RESOLUTION_CONCURRENCY)
    val resolutions = coroutineScope {
        touchedSeriesIds.map { contentId ->
            async {
                semaphore.withPermit {
                    val memoKey = "$profileId|$contentId"
                    val readWith = "$todayIsoDate|$addonsState|${watchedStates[contentId].orEmpty()}"
                    val memo = seriesBadgeMemos[memoKey]?.takeIf { it.readWith == readWith }
                    val meta = if (memo != null) {
                        memo.episodes
                    } else {
                        val fetched = try {
                            MetaDetailsRepository.fetch(type = "series", id = contentId, cacheResult = false)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                        if (
                            fetched == null ||
                            !fetched.type.isSeriesLikeWatchingContentType(includeAnime = true) ||
                            fetched.videos.isEmpty()
                        ) {
                            return@withPermit null
                        }
                        fetched.badgeEpisodes().also { episodes ->
                            seriesBadgeMemos[memoKey] = SeriesBadgeMemo(readWith, episodes)
                        }
                    }
                    val isFullyWatched = WatchedRepository.calculateFullyWatchedSeriesState(
                        meta = meta,
                        todayIsoDate = todayIsoDate,
                        isEpisodeWatched = { episode ->
                            val keys = watchedItemKeys(meta.type, meta.id, episode.season, episode.episode)
                            if (keys.any(watchedKeys::contains)) {
                                true
                            } else {
                                val episodeNumber = episode.episode
                                if (episodeNumber != null) {
                                    com.nuvio.app.features.simkl.SimklAnimeWatchedFallback.isWatched(episode.id, episodeNumber)
                                } else {
                                    false
                                }
                            }
                        },
                        isEpisodeCompleted = { episode ->
                            meta.episodePlaybackId(episode) in completedProgressVideoIds
                        },
                    )
                    watchedItemKey(meta.type, meta.id) to isFullyWatched
                }
            }
        }
    }.awaitAll()
    val resolvedStates = resolutions.filterNotNull().toMap(linkedMapOf())

    WatchedRepository.updateFullyWatchedSeriesStates(resolvedStates)
    log.i { "Bulk badge resolution complete: resolved ${resolutions.count { it != null }}/${touchedSeriesIds.size}" }

    expandFullyWatchedWithSiblings()
    resolutions.count { it != null } == touchedSeriesIds.size
}

fun expandFullyWatchedWithSiblings() {
    val siblingMap = getActiveProviderSiblingMap()
    if (siblingMap.isEmpty()) {
        WatchedRepository.setExpandedFullyWatchedSeriesKeys(emptySet())
        return
    }

    // Use base keys (without previous sibling expansion) to avoid feedback loops
    val baseKeys = WatchedRepository.baseFullyWatchedSeriesKeys()
    if (baseKeys.isEmpty()) {
        WatchedRepository.setExpandedFullyWatchedSeriesKeys(emptySet())
        return
    }

    // Compute only the sibling-derived keys (not including base keys themselves)
    val siblingKeys = buildSet {
        for (key in baseKeys) {
            val contentId = extractContentIdFromWatchedKey(key) ?: continue
            val siblings = siblingMap[contentId] ?: continue
            siblings.forEach { siblingId ->
                if (siblingId != contentId && !siblingId.startsWith(AMBIGUOUS_MARKER)) {
                    val siblingKey = rebuildWatchedKeyWithSiblingId(key, siblingId)
                    if (siblingKey != null) add(siblingKey)
                }
            }
        }
    }

    if (siblingKeys != WatchedRepository.currentExpandedSiblingKeys()) {
        log.i { "Sibling expansion: ${baseKeys.size} base keys -> +${siblingKeys.size} sibling keys" }
        WatchedRepository.setExpandedFullyWatchedSeriesKeys(siblingKeys)
    }
}

private fun getActiveProviderSiblingMap(): Map<String, Set<String>> {
    val source = TrackingSettingsRepository.uiState.value.watchProgressSource
    val effectiveSource = effectiveWatchProgressSource(
        requestedSource = source,
        isProviderAuthenticated = { providerId ->
            com.nuvio.app.features.tracking.TrackingProviderRegistry.isAuthenticated(providerId)
        },
    )
    return effectiveSource.providerId?.let {
        com.nuvio.app.features.tracking.TrackingProviderRegistry.progressProvider(it)?.showIdSiblings()
    }.orEmpty()
}

private fun extractContentIdFromWatchedKey(key: String): String? {
    // Format: "type:contentId:season:episode"
    // Split from the end to handle contentIds with colons (like "tmdb:123")
    val parts = key.split(':')
    if (parts.size < 4) return null
    // Last two parts are season and episode (-1:-1)
    // First part is type, everything in between is contentId
    val type = parts.first()
    val season = parts[parts.size - 2]
    val episode = parts.last()
    if (season.toIntOrNull() == null || episode.toIntOrNull() == null) return null
    val contentId = parts.subList(1, parts.size - 2).joinToString(":")
    return contentId.takeIf { it.isNotBlank() }
}

private fun rebuildWatchedKeyWithSiblingId(originalKey: String, siblingId: String): String? {
    val parts = originalKey.split(':')
    if (parts.size < 4) return null
    val type = parts.first()
    return watchedItemKey(type = type, id = siblingId)
}
