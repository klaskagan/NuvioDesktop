package com.nuvio.app.features.player

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.isDebridServiceLink
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import com.nuvio.app.isDesktop
import com.nuvio.app.isIos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_source_fallback_searching
import nuvio.composeapp.generated.resources.compose_player_source_fallback_trying
import org.jetbrains.compose.resources.getString

private const val SOURCE_FALLBACK_POLL_COUNT = 30
private const val SOURCE_FALLBACK_POLL_INTERVAL_MS = 500L

private val log = Logger.withTag("PlayerSourceFallback")

/**
 * Plays [stream] at [url] in place of the current source. Before playback has started the
 * pending resume position is kept, otherwise playback continues from the current position.
 */
internal fun PlayerScreenRuntime.playReplacementSource(stream: StreamItem, url: String, videoId: String) {
    if (playerSettingsUiState.streamReuseLastLinkEnabled) {
        saveDirectStreamForReuse(stream, url, videoId, activeSeasonNumber, activeEpisodeNumber)
    }
    if (activeSourceUrl == autoSelectedSourceUrl) autoSelectedSourceUrl = url
    if (initialLoadCompleted) {
        activeInitialPositionMs = playbackSnapshot.positionMs.coerceAtLeast(0L)
        activeInitialProgressFraction = null
    }
    flushWatchProgress()
    stopActiveP2pStream()
    externalSubtitles = stream.externalSubtitles
    activeSourceUrl = url
    activeSourceAudioUrl = null
    activeSourceHeaders = sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request)
    activeSourceResponseHeaders = sanitizePlaybackResponseHeaders(stream.behaviorHints.proxyHeaders?.response)
    activeStreamType = stream.streamType
    activeSourceIdentityKey = stream.playerSourceIdentityKey() ?: activeSourceIdentityKey
    activeSourceFilename = stream.behaviorHints.filename
    activeStreamTitle = stream.streamLabel
    activeStreamSubtitle = stream.streamSubtitle
    activeStreamFilename = streamPlaybackFilename(stream, url)
    activeProviderName = stream.addonName
    activeProviderAddonId = stream.addonId
    activeStream = stream
    currentStreamBingeGroup = stream.behaviorHints.bingeGroup
    activeSubtitleExtras = SubtitleRequestExtras.from(stream.behaviorHints, url)
    currentStreamFilename = stream.behaviorHints.filename
    currentStreamInfoHash = stream.infoHash
    showSourcesPanel = false
    controlsVisible = true
}

/** Shows [message] as the playback error unless the next matching source is tried instead. */
internal fun PlayerScreenRuntime.showErrorUnlessSourceFallback(message: String?) {
    if (tryFallbackToNextSourceAfterError(message)) return
    errorMessage = message
    controlsVisible = !playerControlsLocked
}

/**
 * When the auto-selected source fails before playback starts, quietly plays the next source that
 * auto source selection would pick, up to the configured number of further sources. It never
 * applies to a source the user picked, and it excludes the engine switch on error.
 *
 * Returns `true` when a fallback was started and the error must not be shown yet.
 */
internal fun PlayerScreenRuntime.tryFallbackToNextSourceAfterError(message: String?): Boolean {
    if (sourceFallbackJob?.isActive == true) return true
    val settings = playerSettingsUiState
    if (!settings.streamAutoPlayFallbackActive) return false
    if (!isIos && !isDesktop && settings.autoSwitchPlaybackEngineOnError) return false
    if (initialLoadCompleted) return false
    val failedUrl = activeSourceUrl
    if (failedUrl.isBlank() || failedUrl != autoSelectedSourceUrl) return false
    if (sourceFallbackAttempts >= settings.streamAutoPlayFallbackMaxSources) return false
    return launchSourceFallback(failedUrl, message)
}

/**
 * When the source auto source selection picked turns out to be a debrid "downloading" status clip
 * (Torrentio's "Torrent is being downloaded to debrid"), it is not instant whatever its "[TB+]"
 * marker said, so the next ready source is played in its place (NUVIO-BUG-122). This applies even
 * with fallback on failure off: auto selection only ever means instant sources. A source the user
 * picked, Manual mode and the external player are left alone. When no other ready source exists
 * the clip keeps playing, as before.
 *
 * Returns `true` when a search for another source was started.
 */
internal fun PlayerScreenRuntime.tryFallbackFromDebridStatusClip(): Boolean {
    if (sourceFallbackJob?.isActive == true) return false
    if (!isShortPlaceholderDuration(playbackSnapshot.durationMs)) return false
    val clipUrl = activeSourceUrl
    if (clipUrl.isBlank() || clipUrl != autoSelectedSourceUrl || clipUrl == statusClipFallbackUrl) return false
    val settings = playerSettingsUiState
    if (settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL || settings.externalPlayerEnabled) return false
    if (activeStream?.isDebridServiceLink != true) return false
    if (sourceFallbackAttempts >= settings.streamAutoPlayFallbackMaxSources) return false
    statusClipFallbackUrl = clipUrl
    log.i { "Auto-selected source is a debrid download status clip, trying the next ready source" }
    return launchSourceFallback(clipUrl, failureMessage = null)
}

/**
 * Searches for and plays the next source auto selection would pick after [failedUrl]. When none
 * plays, [failureMessage] is shown as the error, or with null the current playback stays.
 */
private fun PlayerScreenRuntime.launchSourceFallback(failedUrl: String, failureMessage: String?): Boolean {
    val message = failureMessage
    val videoId = activeVideoId ?: return false

    activeStream?.playerSourceIdentityKey()?.let(sourceFallbackTriedKeys::add)
    val failedInfoHash = activeStream?.p2pInfoHash ?: currentStreamInfoHash
    val failedTorrentHash = activeTorrentInfoHash
    val failedAddonId = activeProviderAddonId
    val season = activeSeasonNumber
    val episode = activeEpisodeNumber
    val failedName = activeStream?.addonName?.takeIf { it.isNotBlank() }
        ?: activeProviderName.takeIf { it.isNotBlank() }
        ?: activeStreamTitle
    if (message != null) errorMessage = null

    sourceFallbackJob = scope.launch {
        sourceFallbackStatus = getString(Res.string.compose_player_source_fallback_searching, failedName)
        try {
            // Joins the shared source search, so results the stream screen already found are reused.
            PlayerStreamsRepository.loadSources(
                type = contentType ?: parentMetaType,
                videoId = videoId,
                season = season,
                episode = episode,
            )
            var polls = 0
            while (sourceFallbackAttempts < playerSettingsUiState.streamAutoPlayFallbackMaxSources) {
                val state = PlayerStreamsRepository.sourceState.value
                val next = nextSourceFallbackCandidate(
                    streams = state.groups.flatMap { it.streams },
                    settings = playerSettingsUiState,
                    triedKeys = sourceFallbackTriedKeys,
                    failedAddonId = failedAddonId,
                    failedInfoHash = failedInfoHash,
                    failedTorrentHash = failedTorrentHash,
                )
                if (next == null) {
                    val searchDone = state.emptyStateReason != null || (!state.isAnyLoading && state.groups.isNotEmpty())
                    if (searchDone || polls >= SOURCE_FALLBACK_POLL_COUNT) break
                    delay(SOURCE_FALLBACK_POLL_INTERVAL_MS)
                    polls++
                    continue
                }
                next.playerSourceIdentityKey()?.let(sourceFallbackTriedKeys::add)
                sourceFallbackAttempts++

                val playable = when (
                    val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(next, season, episode)
                ) {
                    is DirectDebridPlayableResult.Success -> resolved.stream
                    else -> null
                }
                val url = playable?.playableDirectUrl
                val torrent = playable?.takeIf {
                    isP2pStream(it) && P2pSettingsRepository.isVisible && p2pSettingsUiState.p2pEnabled
                }
                if (playable == null || (torrent == null && (url.isNullOrBlank() || url == failedUrl))) {
                    log.d { "Fallback source from ${next.addonName} has no playable link, trying the next one" }
                    continue
                }
                log.i { "Source failed to start, falling back to ${playable.streamLabel} from ${playable.addonName}" }
                val maxSources = playerSettingsUiState.streamAutoPlayFallbackMaxSources
                sourceFallbackStatus = getString(
                    Res.string.compose_player_source_fallback_trying,
                    failedName,
                    playable.fallbackStatusName(),
                    sourceFallbackAttempts + 1,
                    maxSources + 1,
                )
                if (torrent != null) {
                    switchToP2pSourceStream(torrent)
                    autoSelectedSourceUrl = activeSourceUrl
                } else {
                    playReplacementSource(playable, checkNotNull(url), videoId)
                }
                return@launch
            }
        } finally {
            PlayerStreamsRepository.stopSourcesLoading()
        }
        // The last source that failed may have been saved for reuse.
        removeFailedStreamFromCache()
        sourceFallbackStatus = ""
        if (message != null) {
            errorMessage = message
            controlsVisible = !playerControlsLocked
        }
    }
    return true
}

/** "RealDebrid 4K": how the opening's status line and the error card name a source. */
internal fun StreamItem.fallbackStatusName(): String {
    val label = name.orEmpty().lines().joinToString(" ") { it.trim() }.trim()
    val addon = addonName.trim()
    val combined = when {
        label.isBlank() -> addon
        addon.isBlank() || label.startsWith(addon, ignoreCase = true) -> label
        else -> "$addon $label"
    }
    return combined.ifBlank { streamLabel }.let { if (it.length > 40) it.take(39).trimEnd() + "…" else it }
}

/**
 * The best stream auto source selection would pick from [streams], leaving out the sources
 * already tried and other copies of the torrent that failed.
 */
internal fun nextSourceFallbackCandidate(
    streams: List<StreamItem>,
    settings: PlayerSettingsUiState,
    triedKeys: Set<String>,
    failedAddonId: String?,
    failedInfoHash: String?,
    installedAddonNames: Set<String> = AddonRepository.uiState.value.addons.enabledAddons().map { it.displayTitle }.toSet(),
    debridEnabled: Boolean = DebridSettingsRepository.snapshot().canResolvePlayableLinks,
    activeResolverProviderId: String? = DebridSettingsRepository.snapshot().activeResolverProviderId,
    failedTorrentHash: String? = null,
): StreamItem? {
    val untried = streams.filterNot { stream ->
        val key = stream.playerSourceIdentityKey()
        (key != null && key in triedKeys) ||
            stream.matchesFailedP2pTorrent(failedTorrentHash, triedKeys) ||
            (failedInfoHash != null && stream.addonId == failedAddonId &&
                stream.p2pInfoHash.equals(failedInfoHash, ignoreCase = true))
    }
    return StreamAutoPlaySelector.evaluateAutoPlayStream(
        streams = untried,
        mode = settings.streamAutoPlayMode,
        regexPattern = settings.streamAutoPlayRegex,
        source = settings.streamAutoPlaySource,
        installedAddonNames = installedAddonNames,
        selectedAddons = settings.streamAutoPlaySelectedAddons,
        selectedPlugins = settings.streamAutoPlaySelectedPlugins,
        debridEnabled = debridEnabled,
        activeResolverProviderId = activeResolverProviderId,
    ).readyStreams.firstOrNull()
}

internal fun StreamItem.matchesFailedP2pTorrent(failedTorrentHash: String?, triedKeys: Set<String>): Boolean {
    if (playableDirectUrl != null) return false
    val hash = p2pInfoHash?.trim()?.lowercase() ?: return false
    return hash.equals(failedTorrentHash, ignoreCase = true) || triedKeys.any { it.startsWith("torrent:$hash:") }
}
