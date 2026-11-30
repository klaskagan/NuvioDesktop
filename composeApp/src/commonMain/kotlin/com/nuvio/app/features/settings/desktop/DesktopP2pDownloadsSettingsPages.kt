package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.downloads.sizeOnDiskBytes
import com.nuvio.app.features.downloads.rememberDownloadsFolderControls
import com.nuvio.app.features.p2p.P2pCacheClearResult
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.p2p.P2pStreamingEngine
import com.nuvio.app.features.p2p.P2pStreamingState
import com.nuvio.app.features.p2p.P2pConsentDialog
import com.nuvio.app.features.settings.formatP2pCacheBytes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → P2P streaming in the desktop redesign (design doc Pages → Watch → "P2P streaming").
 * Today's desktop rows: Allow P2P streams (turning it on asks for consent, as today), Hide torrent
 * stats, which collapses while P2P is off, and Clear torrent cache with its live usage, kept
 * visible so cached data can be cleared after P2P is turned off. Profile and cache size stay
 * mobile only, as today.
 */
@Composable
internal fun DesktopP2pSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val p2p by remember { P2pSettingsRepository.ensureLoaded(); P2pSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val cache by P2pStreamingEngine.cacheState.collectAsStateWithLifecycle()
    val streaming by P2pStreamingEngine.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var consent by remember { mutableStateOf(false) }
    var clearResult by remember { mutableStateOf<P2pCacheClearResult?>(null) }
    var clearFailed by remember { mutableStateOf(false) }
    val clearAvailable = streaming !is P2pStreamingState.Connecting && streaming !is P2pStreamingState.Streaming && !cache.isClearing

    val sSection = stringResource(Res.string.settings_p2p_section)
    val sAllow = stringResource(Res.string.settings_p2p_allow)
    val sAllowDescription = stringResource(Res.string.settings_p2p_subtitle)
    val sHideStats = stringResource(Res.string.settings_p2p_hide_stats)
    val sHideStatsDescription = stringResource(Res.string.settings_p2p_hide_stats_subtitle)
    val sClear = stringResource(Res.string.settings_p2p_clear)
    val sClearButton = stringResource(Res.string.settings_p2p_clear_button)
    val clearing = stringResource(Res.string.settings_p2p_clear_cache_clearing)
    val playbackActive = stringResource(Res.string.settings_p2p_clear_cache_playback_active)
    val failed = stringResource(Res.string.settings_p2p_clear_cache_failed)
    val pending = stringResource(Res.string.settings_p2p_clear_pending)
    val donePattern = stringResource(Res.string.settings_p2p_clear_cache_done, "\u0000")
    val usagePattern = stringResource(Res.string.settings_p2p_clear_cache_usage, "\u0000")
    val clearDescription = when {
        cache.isClearing -> clearing
        !clearAvailable -> playbackActive
        clearFailed -> failed
        clearResult != null -> donePattern.replace("\u0000", formatP2pCacheBytes(clearResult!!.reclaimedBytes))
        !cache.hasMeasurement -> pending
        else -> usagePattern.replace("\u0000", formatP2pCacheBytes(cache.usedBytes))
    }

    val sections = listOf(
        DesktopSettingsSection("p2p", sSection) {
            SettingsToggleRow(
                sAllow, p2p.p2pEnabled,
                { on -> if (on && !p2p.p2pEnabled) consent = true else P2pSettingsRepository.setP2pEnabled(on) },
                description = sAllowDescription, first = true, tag = "p2p_allow",
            )
            SettingsDependentRows(p2p.p2pEnabled) {
                SettingsToggleRow(
                    sHideStats, p2p.hideTorrentStats, P2pSettingsRepository::setHideTorrentStats,
                    description = sHideStatsDescription, tag = "p2p_hide_stats",
                )
            }
            SettingsRow(sClear, description = clearDescription, enabled = clearAvailable) {
                SettingsButton(sClearButton, {
                    if (!clearAvailable) return@SettingsButton
                    clearResult = null
                    clearFailed = false
                    scope.launch {
                        runCatching { P2pStreamingEngine.clearCache() }
                            .onSuccess { clearResult = it }
                            .onFailure { clearFailed = true }
                    }
                }, tag = "p2p_clear_cache")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_p2p),
        description = stringResource(Res.string.settings_dest_p2p_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    if (consent) {
        P2pConsentDialog(
            onEnableP2p = {
                P2pSettingsRepository.setP2pEnabled(true)
                consent = false
            },
            onDismiss = { consent = false },
        )
    }
}

/**
 * Settings → Downloads in the desktop redesign (design doc Pages → Watch → "Downloads"): the
 * download folder with Change, and Reset while a custom folder is set (as today), plus the space
 * finished downloads use (the Overview tile's numbers).
 */
@Composable
internal fun DesktopDownloadsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val downloads by remember { DownloadsRepository.ensureLoaded(); DownloadsRepository.uiState }.collectAsStateWithLifecycle()
    val folder = rememberDownloadsFolderControls()
    val done = downloads.completedItems

    val sSection = stringResource(Res.string.settings_downloads_section)
    val sFolder = stringResource(Res.string.settings_downloads_folder)
    val sChange = stringResource(Res.string.settings_overview_change)
    val sReset = stringResource(Res.string.downloads_folder_reset)
    val sSpace = stringResource(Res.string.settings_downloads_space)
    val countLabel = if (done.size == 1) stringResource(Res.string.settings_overview_downloads_count_one)
        else stringResource(Res.string.settings_overview_downloads_count, done.size)
    val sNone = stringResource(Res.string.settings_downloads_none)

    val sections = listOf(
        DesktopSettingsSection("folder", sSection) {
            SettingsRow(sFolder, description = folder.displayPath, first = true, tag = "downloads_folder") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsButton(sChange, folder.change, tag = "downloads_change")
                    if (folder.isCustom) SettingsButton(sReset, folder.reset, tag = "downloads_reset")
                }
            }
            SettingsRow(sSpace, description = if (done.isEmpty()) sNone else countLabel) {
                // No size next to "No finished downloads".
                if (done.isNotEmpty()) Text(
                    formatBytes(done.sumOf { it.sizeOnDiskBytes }),
                    style = redesignText(13.5.sp, color = RedesignColors.textSecondary),
                )
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_downloads),
        description = stringResource(Res.string.settings_dest_downloads_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}
