package com.nuvio.app.features.player

import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.streams.isSelectableForPlayback
import com.nuvio.app.features.streams.requiresDebridDownload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.nuvio.app.core.i18n.localizedString
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_quality_buffer_failed
import nuvio.composeapp.generated.resources.player_quality_loading_background
import nuvio.composeapp.generated.resources.player_quality_none_alternative
import nuvio.composeapp.generated.resources.player_quality_none_torrent
import nuvio.composeapp.generated.resources.player_quality_restore_failed
import nuvio.composeapp.generated.resources.player_quality_sources_loading
import nuvio.composeapp.generated.resources.player_quality_switch_failed
import nuvio.composeapp.generated.resources.player_quality_switching
import org.jetbrains.compose.resources.getString

internal fun PlayerScreenRuntime.cancelPlayerQuality() {
    qualityGeneration++
    val pending = qualityJob
    pending?.cancel()
    qualityJob = null
    qualityChoices = emptyList()
    qualityRejectedSources.clear()
    qualityBusy = false
    qualityStatus = ""
    qualityRequestedHeight = 0
    qualitySwitching = false
    qualityReplacing = false
    qualityLoadError = null
}

internal fun PlayerScreenRuntime.openPlayerQualityMenu() {
    if (qualityChoices.isEmpty()) discoverPlayerQuality()
}

internal fun PlayerScreenRuntime.discoverPlayerQuality() {
    if (qualitySwitching) return
    if (activeTorrentInfoHash != null || activeSourceAudioUrl != null) {
        qualityChoices = emptyList()
        qualityStatus = localizedString(Res.string.player_quality_none_torrent)
        return
    }
    val decodedHeight = standardQualityHeight(playbackSnapshot.videoWidth, playbackSnapshot.videoHeight)
    val current = activeStream?.copy(url = activeSourceUrl)
    val statusVideo = isQualityStatusVideo(current, playbackSnapshot.durationMs)
    val currentPlaybackVerified = playbackSnapshot.durationMs > 0 &&
        !com.nuvio.app.features.watching.domain.isShortPlaceholderDuration(playbackSnapshot.durationMs)
    if (statusVideo) {
        val reason = if (current?.requiresDebridDownload == true) qualityDownloadRequiredReason() else qualityStatusVideoReason()
        qualityRejectedSources[activeSourceUrl] = reason
        current?.playerSourceIdentityKey()?.let { qualityRejectedSources[it] = reason }
    }
    val prefix = "${contentType ?: parentMetaType}::$activeVideoId::$activeSeasonNumber::$activeEpisodeNumber::"
    if (sourceStreamsState.requestToken?.startsWith(prefix) != true) {
        qualityChoices = quickQualityChoices(
            streams = emptyList(),
            current = current,
            currentHeight = decodedHeight.takeUnless { statusVideo },
            rejectedSources = qualityRejectedSources,
            currentPlaybackVerified = currentPlaybackVerified,
        )
        qualityStatus = if (qualityChoices.isEmpty()) localizedString(Res.string.player_quality_sources_loading) else ""
        return
    }
    val debridEnabled = DebridSettingsRepository.uiState.value.canResolvePlayableLinks
    val streams = sourceStreamsState.groups.flatMap { it.streams }.filter {
        it.isSelectableForPlayback(debridEnabled) && !it.shouldOpenExternally &&
            (it.playableDirectUrl != null || it.serverTarget != null ||
                com.nuvio.app.features.debrid.DirectDebridPlaybackResolver.shouldResolveToPlayableStream(it))
    }
    qualityChoices = quickQualityChoices(
        streams = streams,
        current = current,
        currentHeight = decodedHeight.takeUnless { statusVideo },
        preferredAudioLanguages = preferredAudioLanguageTargets,
        rejectedSources = qualityRejectedSources,
        currentPlaybackVerified = currentPlaybackVerified,
    )
    qualityStatus = if (qualityChoices.isEmpty()) localizedString(Res.string.player_quality_none_alternative) else ""
}

private data class RuntimeQualityCheckpoint(
    val playback: PlayerQualityCheckpoint,
    val url: String,
    val audio: String?,
    val headers: Map<String, String>,
    val responseHeaders: Map<String, String>,
    val streamType: String?,
    val requestedHeight: Int,
    val videoId: String?,
)

internal fun PlayerScreenRuntime.selectPlayerQuality(height: Int) {
    if (com.nuvio.app.features.party.PartyRepository.state.value.party != null) return
    val choice = qualityChoices.firstOrNull { it.height == height && it.disabledReason == null } ?: return
    if (choice.url.isNotBlank() && choice.url == activeSourceUrl) { qualityRequestedHeight = height; return }
    showQualityModal = false
    playerControlsCloseModalsToken += 1
    sourceSelectionGeneration++
    val generation = ++qualityGeneration
    val previousJob = qualityJob
    previousJob?.cancel()
    qualityBusy = true
    qualityLoadingHeight = height
    qualityJob = scope.launch {
        previousJob?.join()
        if (generation != qualityGeneration) return@launch
        qualitySwitching = true
        qualityLoadingHeight = height
        qualityBusy = true
        qualityStatus = getString(Res.string.player_quality_switching, "${height}p")
        var preparedChoice = choice
        var staged: BufferedPlayerQuality? = null
        var handoverCheckpoint: PlayerQualityCheckpoint? = null
        val adapter = object : QualitySwitchPlayback<RuntimeQualityCheckpoint> {
            override suspend fun capture(): RuntimeQualityCheckpoint {
                clearRewindSubtitles()
                val playback = playerController?.qualityCheckpoint() ?: error("Player unavailable")
                return RuntimeQualityCheckpoint(playback, activeSourceUrl, activeSourceAudioUrl, activeSourceHeaders,
                    activeSourceResponseHeaders, activeStreamType, qualityRequestedHeight, activeVideoId).also { capturedPaused = playback.paused }
            }
            override suspend fun loadAndRestore(candidate: PlayerQualityChoice, checkpoint: RuntimeQualityCheckpoint) {
                var stream = candidate.stream
                if (stream != null && com.nuvio.app.features.debrid.DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
                    val resolved = com.nuvio.app.features.debrid.DirectDebridPlaybackResolver.resolveToPlayableStream(stream, activeSeasonNumber, activeEpisodeNumber)
                    stream = (resolved as? com.nuvio.app.features.debrid.DirectDebridPlayableResult.Success)?.stream ?: error("Source resolution failed")
                }
                if (stream?.serverTarget != null) stream = com.nuvio.app.features.servers.ServerPlayback.prepare(stream)
                preparedChoice = if (stream != null) candidate.copy(url = stream.playableDirectUrl ?: error("Source unavailable"),
                    headers = sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request), stream = stream) else candidate
                check(preparedChoice.url.isNotBlank())
                qualityStatus = getString(Res.string.player_quality_loading_background, if (height == 2160) "4K" else "${height}p")
                staged = playerController?.prepareBufferedQuality(preparedChoice, checkpoint.playback)
                if (generation != qualityGeneration || activeVideoId != checkpoint.videoId || qualityDisposed) throw CancellationException("Stale quality switch")
                flushWatchProgress(if (staged == null) com.nuvio.app.features.tracking.TrackingScrobbleAction.PAUSE else com.nuvio.app.features.tracking.TrackingScrobbleAction.START)
                qualityReplacing = true
                val restored = staged?.promote() ?: checkpoint.playback
                handoverCheckpoint = restored
                capturedPaused = restored.paused
                shouldPlay = if (staged == null) false else !capturedPaused
                qualityLoadError = null
                errorMessage = null
                activeInitialPositionMs = restored.positionMs
                activeInitialProgressFraction = null
                initialSeekApplied = false
                activeSourceAudioUrl = null
                activeSourceHeaders = preparedChoice.headers
                activeSourceResponseHeaders = emptyMap()
                activeStreamType = preparedChoice.stream?.streamType ?: checkpoint.streamType
                activeSourceUrl = preparedChoice.url
            }
            override suspend fun verify(candidate: PlayerQualityChoice, checkpoint: RuntimeQualityCheckpoint) {
                if (staged == null) awaitQualitySource(preparedChoice.url, checkpoint.playback)
                else {
                    // Keep source-reset guards until Compose has adopted the existing renderer.
                    delay(16)
                    while (playerControllerSourceUrl != preparedChoice.url || playerController == null ||
                        playbackSnapshotKey != activePlaybackKey || playbackSnapshot.isLoading) {
                        if (qualityLoadError != null) error("Buffered player adoption failed")
                        delay(16)
                    }
                    initialSeekApplied = true
                }
                if (generation != qualityGeneration || activeVideoId != checkpoint.videoId) throw CancellationException("Stale quality switch")
            }
            override suspend fun rollback(checkpoint: RuntimeQualityCheckpoint) {
                // Navigation or explicit source selection owns any newer source.
                if (qualityDisposed || activeVideoId != checkpoint.videoId || activeSourceUrl != preparedChoice.url) return
                activeSourceAudioUrl = checkpoint.audio
                activeSourceHeaders = checkpoint.headers
                activeSourceResponseHeaders = checkpoint.responseHeaders
                activeStreamType = checkpoint.streamType
                activeInitialPositionMs = (handoverCheckpoint ?: checkpoint.playback).positionMs
                initialSeekApplied = false
                qualityLoadError = null
                errorMessage = null
                activeSourceUrl = checkpoint.url
                qualityRequestedHeight = checkpoint.requestedHeight
                awaitQualitySource(checkpoint.url, handoverCheckpoint ?: checkpoint.playback)
                preserveQualitySelectionFlags()
                shouldPlay = !(handoverCheckpoint ?: checkpoint.playback).paused
            }
            private var capturedPaused = true
            override suspend fun commit(candidate: PlayerQualityChoice) {
                qualityRequestedHeight = height
                preparedChoice.stream?.let { stream ->
                    activeStream = stream
                    activeSourceIdentityKey = stream.playerSourceIdentityKey()
                    activeSourceFilename = stream.behaviorHints.filename
                    activeStreamTitle = stream.streamLabel
                    activeStreamSubtitle = stream.streamSubtitle
                    activeStreamFilename = streamPlaybackFilename(stream, preparedChoice.url)
                    activeProviderName = stream.addonName
                    activeProviderAddonId = stream.addonId
                    currentStreamBingeGroup = stream.behaviorHints.bingeGroup
                    currentStreamFilename = stream.behaviorHints.filename
                    currentStreamInfoHash = stream.infoHash
                    externalSubtitles = stream.externalSubtitles
                }
                preserveQualitySelectionFlags()
                shouldPlay = !capturedPaused
            }
        }
        try {
            when (val result = QualitySwitchTransaction(adapter).switch(choice)) {
                QualitySwitchResult.Committed -> {
                    qualityStatus = ""
                    awaitQualityPlaybackStart(generation, preparedChoice.url)
                }
                is QualitySwitchResult.Rejected -> qualityStatus = result.reason
                is QualitySwitchResult.Failed -> {
                    val unavailable = result.cause as? QualitySourceUnavailableException
                    if (unavailable != null) {
                        // Resolver-backed choices have no URL in the list, so also key the rejection by source identity.
                        (listOf(choice.url, preparedChoice.url) + listOfNotNull(choice.stream?.playerSourceIdentityKey()))
                            .filter { it.isNotBlank() }
                            .forEach { qualityRejectedSources[it] = unavailable.reason }
                        qualityChoices = qualityChoices.map { option ->
                            val reason = qualityRejectedSources[option.url]
                                ?: option.stream?.playerSourceIdentityKey()?.let(qualityRejectedSources::get)
                            if (reason != null) option.copy(disabledReason = reason) else option
                        }
                    }
                    qualityStatus = unavailable?.reason ?: if (!qualityReplacing)
                        getString(Res.string.player_quality_buffer_failed)
                    else if (result.rollbackFailure == null)
                        getString(Res.string.player_quality_switch_failed)
                    else getString(Res.string.player_quality_restore_failed)
                    com.nuvio.app.core.ui.NuvioToastController.show(qualityStatus)
                }
            }
        } finally {
            // Cleanup must not keep a failed selection breathing while native disposal waits.
            if (generation == qualityGeneration) { qualityBusy = false; qualitySwitching = false; qualityReplacing = false }
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { staged?.cancel() }
            if (preparedChoice.stream?.serverTarget != null && activeSourceUrl != preparedChoice.url)
                com.nuvio.app.features.servers.ServerPlayback.stop(preparedChoice.url)
        }
    }
}

/** Upper bound for the busy gear after a committed switch. It never rolls the switch back. */
private const val QualityPlaybackStartWaitMs = 10_000L

/**
 * Keeps the Settings gear busy until the committed replacement really plays (NUVIO-BUG-4).
 * It runs after the transaction, so a user pause, a rebuffer or a newer action ends the wait
 * instead of rolling back a good switch. Paused switches settle at once.
 */
private suspend fun PlayerScreenRuntime.awaitQualityPlaybackStart(generation: Long, url: String) {
    kotlinx.coroutines.withTimeoutOrNull(QualityPlaybackStartWaitMs) {
        while (generation == qualityGeneration && shouldPlay && activeSourceUrl == url && qualityLoadError == null &&
            !(playbackSnapshot.isPlaying && playbackSnapshotKey == activePlaybackKey)) delay(16)
    }
}

private fun PlayerScreenRuntime.preserveQualitySelectionFlags() {
    preferredAudioSelectionApplied = true
    preferredSubtitleSelectionApplied = true
    trackPreferenceRestoreApplied = true
    isUserExplicitAudioSelection = true
    isUserExplicitSubtitleSelection = true
    refreshTracks()
}

private suspend fun PlayerScreenRuntime.awaitQualitySource(url: String, checkpoint: PlayerQualityCheckpoint) {
    // Allow Compose to dispose/recreate the old source before observing readiness.
    delay(100)
    while (true) {
        if (activeSourceUrl != url) throw CancellationException("Source changed")
        if (qualityLoadError != null) error("Native load failed")
        val controller = playerController
        if (playerControllerSourceUrl == url && controller != null && !playbackSnapshot.isLoading) {
            if (isQualityStatusVideo(null, playbackSnapshot.durationMs, checkpoint.durationMs)) {
                throw QualitySourceUnavailableException(qualityStatusVideoReason())
            }
            if (controller.restoreQuickQuality(checkpoint)) return
        }
        delay(100)
    }
}
