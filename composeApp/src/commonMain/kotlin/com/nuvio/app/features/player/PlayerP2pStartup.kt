package com.nuvio.app.features.player

import com.nuvio.app.core.i18n.userMessage
import com.nuvio.app.features.p2p.P2pStreamRequest
import com.nuvio.app.features.p2p.P2pStreamingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_error_failed_start_torrent
import nuvio.composeapp.generated.resources.player_error_source_startup_timeout
import org.jetbrains.compose.resources.getString

private const val TORRENT_STARTUP_TIMEOUT_SECONDS = 40

internal suspend fun PlayerScreenRuntime.startP2pPlayback(
    request: P2pStreamRequest,
    genericUnknownLabel: String,
    startStream: suspend (P2pStreamRequest) -> String = P2pStreamingEngine::startStream,
) {
    val timeoutSeconds = if (autoSelectedSourceUrl == activeSourceUrl && playerSettingsUiState.streamAutoPlayFallbackActive) {
        playerSettingsUiState.streamAutoPlayFallbackStartupTimeoutSeconds
    } else {
        TORRENT_STARTUP_TIMEOUT_SECONDS
    }
    val localUrl = try {
        withTimeoutOrNull(timeoutSeconds * 1_000L) { startStream(request) }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        failP2pStartup(request, getString(Res.string.player_error_failed_start_torrent, error.userMessage() ?: genericUnknownLabel))
        return
    }

    if (localUrl == null) {
        failP2pStartup(request, getString(Res.string.player_error_source_startup_timeout, timeoutSeconds))
        return
    }
    if (activeTorrentInfoHash == request.infoHash && activeTorrentFileIdx == request.fileIdx) {
        activeSourceAudioUrl = null
        activeSourceHeaders = emptyMap()
        activeSourceResponseHeaders = emptyMap()
        p2pResolvedSourceUrl = localUrl
    }
}

private fun PlayerScreenRuntime.failP2pStartup(request: P2pStreamRequest, message: String) {
    if (activeTorrentInfoHash != request.infoHash || activeTorrentFileIdx != request.fileIdx) return
    removeFailedStreamFromCache()
    showErrorUnlessSourceFallback(message)
}
