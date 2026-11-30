package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.player.MovieRecommendationTiming
import com.nuvio.app.features.player.PlayerPlatformFeatures
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.formatPlaybackSpeedLabel
import com.nuvio.app.features.settings.FootballLineupsSettings
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Player in the desktop redesign (design doc Pages → Watch → "Player"). Today's desktop
 * Player and Interface rows: loading screen and steps, pause overlay, seek thumbnails, chapters and
 * the chapter name, content warnings, hold to speed and its speed, and film recommendations with
 * their timing. Play with and Classic controls stay off desktop as today (no external player, no
 * classic layout). Football lineups keep today's block here until Integrations is redrawn.
 */
@Composable
internal fun DesktopPlayerSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val enabled = !settings.externalPlayerEnabled

    val speedOptions = listOf(1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f).map { RedesignMenuOption(it, formatPlaybackSpeedLabel(it)) }
    val timingLabels = MovieRecommendationTiming.entries.associateWith { stringResource(it.labelRes) }
    val sControls = stringResource(Res.string.settings_player_section_controls)
    val sLoading = stringResource(Res.string.settings_player_loading_screen)
    val sLoadingDescription = stringResource(Res.string.settings_playback_show_loading_overlay_description)
    val sSteps = stringResource(Res.string.settings_player_loading_steps)
    val sStepsDescription = stringResource(Res.string.playback_show_loading_status_sub)
    val sPause = stringResource(Res.string.settings_player_pause_overlay)
    val sPauseDescription = stringResource(Res.string.settings_playback_pause_overlay_description)
    val sSeek = stringResource(Res.string.settings_player_seek_thumbnails)
    val sSeekDescription = stringResource(Res.string.settings_playback_seek_preview_description)
    val sChapters = stringResource(Res.string.settings_player_chapters)
    val sChaptersDescription = stringResource(Res.string.settings_playback_chapters_description)
    val sChapterName = stringResource(Res.string.settings_player_chapter_name)
    val sChapterNameDescription = stringResource(Res.string.settings_playback_chapter_title_description)
    val sWarnings = stringResource(Res.string.settings_player_content_warnings)
    val sWarningsDescription = stringResource(Res.string.settings_playback_parental_guide_description)
    val sHold = stringResource(Res.string.settings_player_hold_to_speed)
    val sHoldDescription = stringResource(Res.string.settings_player_hold_to_speed_description)
    val sHoldSpeed = stringResource(Res.string.settings_player_hold_speed)
    val sEnd = stringResource(Res.string.settings_player_section_end)
    val sRecommendations = stringResource(Res.string.settings_player_recommendations)
    val sRecommendationsDescription = stringResource(Res.string.settings_playback_movie_recommendations_description)
    val sTiming = stringResource(Res.string.settings_player_recommendations_timing)
    val sTimingDescription = stringResource(Res.string.settings_playback_movie_recommendation_timing_description)
    val sLineups = stringResource(Res.string.settings_player_section_lineups)
    val previewChapter = stringResource(Res.string.settings_player_preview_chapter)
    val previewWarning = stringResource(Res.string.settings_player_preview_warning)
    val previewPaused = stringResource(Res.string.settings_player_preview_paused)

    val sections = buildList {
        add(DesktopSettingsSection("controls", sControls) {
            SettingsToggleRow(sLoading, settings.showLoadingOverlay, PlayerSettingsRepository::setShowLoadingOverlay, description = sLoadingDescription, first = true, tag = "player_loading")
            SettingsToggleRow(sSteps, settings.showPlayerLoadingStatus, PlayerSettingsRepository::setShowPlayerLoadingStatus, description = sStepsDescription, tag = "player_loading_steps")
            SettingsToggleRow(sPause, settings.pauseOverlayEnabled, PlayerSettingsRepository::setPauseOverlayEnabled, description = sPauseDescription, tag = "player_pause_overlay")
            if (PlayerPlatformFeatures.seekPreview) {
                SettingsToggleRow(sSeek, settings.seekPreviewEnabled, PlayerSettingsRepository::setSeekPreviewEnabled, description = sSeekDescription, tag = "player_seek_thumbnails")
            }
            SettingsToggleRow(
                sChapters, settings.androidExoChaptersEnabled, PlayerSettingsRepository::setAndroidExoChaptersEnabled,
                description = sChaptersDescription, enabled = enabled, tag = "player_chapters",
            )
            // The chapter name needs chapters on the bar.
            SettingsDependentRows(settings.androidExoChaptersEnabled) {
                SettingsToggleRow(
                    sChapterName, settings.chapterTitleEnabled, PlayerSettingsRepository::setChapterTitleEnabled,
                    description = sChapterNameDescription, enabled = enabled, tag = "player_chapter_name",
                )
            }
            SettingsToggleRow(sWarnings, settings.showParentalGuide, PlayerSettingsRepository::setShowParentalGuide, description = sWarningsDescription, tag = "player_content_warnings")
            SettingsToggleRow(
                sHold, settings.holdToSpeedEnabled, PlayerSettingsRepository::setHoldToSpeedEnabled,
                description = sHoldDescription, enabled = enabled, tag = "player_hold_to_speed",
            )
            SettingsDependentRows(settings.holdToSpeedEnabled && enabled) {
                SettingsRow(sHoldSpeed) {
                    SettingsDropdown(
                        label = formatPlaybackSpeedLabel(settings.holdToSpeedValue),
                        options = speedOptions, selected = settings.holdToSpeedValue,
                        onSelect = PlayerSettingsRepository::setHoldToSpeedValue, tag = "player_hold_speed",
                    )
                }
            }
        })
        if (PlayerPlatformFeatures.movieRecommendations) {
            add(DesktopSettingsSection("end", sEnd) {
                SettingsToggleRow(
                    sRecommendations, settings.movieRecommendationsEnabled, PlayerSettingsRepository::setMovieRecommendationsEnabled,
                    description = sRecommendationsDescription, first = true, tag = "player_recommendations",
                )
                SettingsDependentRows(settings.movieRecommendationsEnabled) {
                    SettingsRow(sTiming, description = sTimingDescription) {
                        SettingsSegmented(
                            options = MovieRecommendationTiming.entries, selected = settings.movieRecommendationTiming,
                            label = { timingLabels.getValue(it) }, onSelect = PlayerSettingsRepository::setMovieRecommendationTiming,
                            tag = "player_recommendations_timing",
                        )
                    }
                }
            })
        }
        // Football lineups move to Integrations with that page's redraw. Today's block stays here until then.
        add(DesktopSettingsSection("lineups", sLineups, grouped = false) { FootballLineupsSettings(isTablet = true) })
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_player),
        description = stringResource(Res.string.settings_dest_player_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = { height ->
            PlayerLivePreview(
                pauseOverlay = settings.pauseOverlayEnabled,
                seekThumbnail = PlayerPlatformFeatures.seekPreview && settings.seekPreviewEnabled,
                chapters = settings.androidExoChaptersEnabled,
                chapterName = settings.androidExoChaptersEnabled && settings.chapterTitleEnabled,
                warning = settings.showParentalGuide,
                height = height,
                chapterLabel = previewChapter,
                warningLabel = previewWarning,
                pausedLabel = previewPaused,
            )
        },
    )
}

/**
 * The player paused on your newest Continue Watching episode, drawing what the controls show:
 * the pause details, the seek bar with chapter ticks and the chapter name, a seek thumbnail over
 * the bar, and the content warning chip. Each part fades in 200 ms as its row changes.
 */
@Composable
private fun PlayerLivePreview(
    pauseOverlay: Boolean,
    seekThumbnail: Boolean,
    chapters: Boolean,
    chapterName: Boolean,
    warning: Boolean,
    height: Dp,
    chapterLabel: String,
    warningLabel: String,
    pausedLabel: String,
) {
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    var art by remember { mutableStateOf<Pair<String?, String>?>(null) }
    if (art == null) {
        val entry = progress.entries.sortedByDescending { it.lastUpdatedEpochMs }.firstOrNull { !it.episodeThumbnail.isNullOrBlank() || !it.background.isNullOrBlank() }
        art = (entry?.episodeThumbnail?.takeIf { it.isNotBlank() } ?: entry?.background) to entry?.title.orEmpty()
    }
    val (still, title) = art ?: (null to "")
    val shape = RoundedCornerShape(16.dp)
    val fade = fadeIn(tween(200)) to fadeOut(tween(160))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("player_live_preview")
            .semantics { stateDescription = "pause=$pauseOverlay seek=$seekThumbnail chapters=$chapters chapterName=$chapterName warning=$warning" },
    ) {
        Image(painterResource(Res.drawable.seasonal_adventure_background), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        still?.let { NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        AnimatedVisibility(pauseOverlay, enter = fade.first, exit = fade.second) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp, bottom = 40.dp)) {
                    Text(pausedLabel, style = redesignText(10.sp, FontWeight.SemiBold, RedesignColors.textSecondary))
                    Text(title, maxLines = 1, style = redesignText(15.sp, FontWeight.Bold))
                }
            }
        }
        AnimatedVisibility(warning, enter = fade.first, exit = fade.second, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(warningLabel, style = redesignText(9.5.sp, FontWeight.SemiBold))
            }
        }
        val barWidth = maxWidth - 32.dp
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            AnimatedVisibility(seekThumbnail, enter = fade.first, exit = fade.second) {
                Box(
                    Modifier.offset(x = barWidth * 0.55f - 40.dp).padding(bottom = 8.dp).width(80.dp).height(45.dp)
                        .clip(RoundedCornerShape(6.dp)).border(1.5.dp, Color.White, RoundedCornerShape(6.dp)),
                ) {
                    Image(painterResource(Res.drawable.seasonal_adventure_background), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    still?.let { NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
            }
            AnimatedVisibility(chapterName, enter = fade.first, exit = fade.second) {
                Text(chapterLabel, style = redesignText(10.sp, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 6.dp))
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(0.38f).height(4.dp).background(Color.White))
                if (chapters) {
                    listOf(0.22f, 0.47f, 0.71f).forEach { at ->
                        Box(Modifier.offset(x = barWidth * at).width(2.dp).height(4.dp).background(Color.Black))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text("21:07 / 54:30", style = redesignText(10.sp, color = RedesignColors.textSecondary))
            }
        }
    }
}
