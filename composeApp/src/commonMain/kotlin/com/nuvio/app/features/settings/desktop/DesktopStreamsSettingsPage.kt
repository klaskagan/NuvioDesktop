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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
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
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.SOURCE_FALLBACK_MAX_SOURCES_RANGE
import com.nuvio.app.features.player.SOURCE_STARTUP_TIMEOUT_SECONDS_RANGE
import com.nuvio.app.features.player.SOURCE_STARTUP_TIMEOUT_SECONDS_STEP
import com.nuvio.app.features.player.STREAM_AUTO_PLAY_TIMEOUT_VALUES
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.settings.BadgeUrlManagerDialog
import com.nuvio.app.features.settings.StreamAutoPlayProviderSelectionDialog
import com.nuvio.app.features.settings.StreamAutoPlayRegexDialog
import com.nuvio.app.features.settings.badgeRulesPreview
import com.nuvio.app.features.settings.formatReuseCacheDuration
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamBadgePlacement
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Streams & sources in the desktop redesign (design doc Pages → Watch → "Streams &
 * sources"). Today's Stream Selection and Streams pages on one page with every desktop row kept:
 * what Play does (and its pattern), reusing the last link and for how long, how long to wait for
 * addons, which sources to use and the allowed addons and plugins, the fallback to the next
 * source, and how results look (addon logo, size badges and their position, badge packs, badges
 * in the player and their pack). Badge packs, allowed addons and plugins and the pattern still
 * open today's editors. The Background row stays phone only, as today.
 */
@Composable
internal fun DesktopStreamsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val badges by remember { StreamBadgeSettingsRepository.ensureLoaded(); StreamBadgeSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val addons by AddonRepository.uiState.collectAsStateWithLifecycle()
    val pluginsEnabled = AppFeaturePolicy.pluginsEnabled
    val plugins = if (pluginsEnabled) {
        val state by PluginRepository.uiState.collectAsStateWithLifecycle()
        state
    } else null
    val enabled = !settings.externalPlayerEnabled
    var editor by rememberSaveable { mutableStateOf<StreamsEditor?>(null) }

    val modeOptions = StreamAutoPlayMode.entries.map { RedesignMenuOption(it, stringResource(it.labelRes)) }
    val sModeDescription = stringResource(
        when (settings.streamAutoPlayMode) {
            StreamAutoPlayMode.MANUAL -> Res.string.settings_playback_stream_selection_mode_manual_description
            StreamAutoPlayMode.FIRST_STREAM -> Res.string.settings_playback_stream_selection_mode_first_stream_description
            StreamAutoPlayMode.REGEX_MATCH -> Res.string.settings_playback_stream_selection_mode_regex_description
        },
    )
    val sourceEntries = StreamAutoPlaySource.entries.filter { pluginsEnabled || it != StreamAutoPlaySource.ENABLED_PLUGINS_ONLY }
    val sourceOptions = sourceEntries.map { RedesignMenuOption(it, stringResource(it.labelRes(pluginsEnabled))) }
    val sSourceDescription = stringResource(
        when (settings.streamAutoPlaySource) {
            StreamAutoPlaySource.ALL_SOURCES -> if (pluginsEnabled) Res.string.settings_playback_source_scope_all_sources_description
                else Res.string.settings_playback_source_scope_all_addons_description
            StreamAutoPlaySource.INSTALLED_ADDONS_ONLY -> Res.string.settings_playback_source_scope_installed_addons_only_description
            StreamAutoPlaySource.ENABLED_PLUGINS_ONLY -> Res.string.settings_playback_source_scope_enabled_plugins_only_description
        },
    )
    val cacheOptions = listOf(1, 2, 3, 6, 12, 24, 48, 72, 168).map { RedesignMenuOption(it, formatReuseCacheDuration(it)) }
    val instant = stringResource(Res.string.settings_playback_timeout_instant)
    val unlimited = stringResource(Res.string.settings_playback_timeout_unlimited)
    val secondsPattern = stringResource(Res.string.settings_playback_timeout_seconds, -1)
    fun seconds(value: Int) = secondsPattern.replace("-1", value.toString())
    val waitOptions = STREAM_AUTO_PLAY_TIMEOUT_VALUES.map { value ->
        RedesignMenuOption(value, when (value) { 0 -> instant; Int.MAX_VALUE -> unlimited; else -> seconds(value) })
    }
    val allAddons = stringResource(Res.string.settings_playback_all_addons)
    val allPlugins = stringResource(Res.string.settings_playback_all_plugins)
    val countPattern = stringResource(Res.string.settings_playback_selected_count, -1)
    fun selected(count: Int) = countPattern.replace("-1", count.toString())
    val notSet = stringResource(Res.string.settings_playback_not_set)
    val sameAsStream = stringResource(Res.string.settings_stream_player_badges_same)
    val packOptions = listOf(RedesignMenuOption("", sameAsStream)) +
        badges.rules.normalized().imports.map { RedesignMenuOption(it.sourceUrl, it.sourceUrl) }
    val packsSummary = badgeRulesPreview(badges.rules)
    val placementLabels = mapOf(
        StreamBadgePlacement.TOP to stringResource(Res.string.settings_stream_badge_position_top),
        StreamBadgePlacement.BOTTOM to stringResource(Res.string.settings_stream_badge_position_bottom),
    )

    val sPicking = stringResource(Res.string.settings_streams_section_picking)
    val sMode = stringResource(Res.string.settings_streams_when_play)
    val sPattern = stringResource(Res.string.settings_streams_pattern)
    val sReuse = stringResource(Res.string.settings_streams_reuse)
    val sReuseDescription = stringResource(Res.string.settings_playback_reuse_last_link_description)
    val sKeepFor = stringResource(Res.string.settings_streams_keep_for)
    val sWait = stringResource(Res.string.settings_streams_wait)
    val sWaitDescription = stringResource(Res.string.settings_playback_stream_timeout_description)
    val sSources = stringResource(Res.string.settings_streams_sources)
    val sAllowedAddons = stringResource(Res.string.settings_streams_allowed_addons)
    val sAllowedPlugins = stringResource(Res.string.settings_streams_allowed_plugins)
    val sFails = stringResource(Res.string.settings_streams_section_fails)
    val sTryNext = stringResource(Res.string.settings_streams_try_next)
    val sTryNextDescription = stringResource(Res.string.settings_playback_fallback_next_source_description)
    val sTryNextManual = stringResource(Res.string.settings_streams_try_next_manual)
    val sToTry = stringResource(Res.string.settings_streams_sources_to_try)
    val sStartTime = stringResource(Res.string.settings_streams_start_time)
    val sResults = stringResource(Res.string.settings_streams_section_results)
    val sLogo = stringResource(Res.string.settings_streams_addon_logo)
    val sLogoDescription = stringResource(Res.string.settings_stream_addon_logo_description)
    val sSize = stringResource(Res.string.settings_streams_size_badges)
    val sSizeDescription = stringResource(Res.string.settings_stream_size_badges_description)
    val sPosition = stringResource(Res.string.settings_streams_badge_position)
    val sPacks = stringResource(Res.string.settings_streams_badge_packs)
    val sInPlayer = stringResource(Res.string.settings_streams_badges_in_player)
    val sInPlayerDescription = stringResource(Res.string.settings_stream_badges_in_player_description)
    val sPlayerPack = stringResource(Res.string.settings_streams_player_pack)
    val sEdit = stringResource(Res.string.settings_home_edit)

    val sections = listOf(
        DesktopSettingsSection("picking", sPicking) {
            SettingsRow(sMode, description = sModeDescription, first = true) {
                SettingsDropdown(
                    label = modeOptions.first { it.value == settings.streamAutoPlayMode }.label,
                    options = modeOptions, selected = settings.streamAutoPlayMode,
                    onSelect = PlayerSettingsRepository::setStreamAutoPlayMode, tag = "streams_mode",
                )
            }
            SettingsDependentRows(settings.streamAutoPlayMode == StreamAutoPlayMode.REGEX_MATCH) {
                SettingsRow(sPattern, description = settings.streamAutoPlayRegex.ifBlank { notSet }) {
                    SettingsButton(sEdit, { editor = StreamsEditor.Pattern }, tag = "streams_pattern")
                }
            }
            SettingsToggleRow(
                sReuse, settings.streamReuseLastLinkEnabled, PlayerSettingsRepository::setStreamReuseLastLinkEnabled,
                description = sReuseDescription, tag = "streams_reuse",
            )
            SettingsDependentRows(settings.streamReuseLastLinkEnabled) {
                SettingsRow(sKeepFor) {
                    SettingsDropdown(
                        label = formatReuseCacheDuration(settings.streamReuseLastLinkCacheHours),
                        options = cacheOptions, selected = settings.streamReuseLastLinkCacheHours,
                        onSelect = PlayerSettingsRepository::setStreamReuseLastLinkCacheHours, tag = "streams_keep_for",
                    )
                }
            }
            SettingsRow(sWait, description = sWaitDescription) {
                SettingsDropdown(
                    label = waitOptions.firstOrNull { it.value == settings.streamAutoPlayTimeoutSeconds }?.label ?: seconds(settings.streamAutoPlayTimeoutSeconds),
                    options = waitOptions, selected = settings.streamAutoPlayTimeoutSeconds,
                    onSelect = PlayerSettingsRepository::setStreamAutoPlayTimeoutSeconds, tag = "streams_wait",
                )
            }
            // Sources and allowed addons only steer automatic picking: in Manual mode the list shows
            // every source, and next-episode autoplay uses all of them (NUVIO-BUG-85).
            SettingsDependentRows(settings.streamAutoPlayMode != StreamAutoPlayMode.MANUAL) {
                SettingsRow(sSources, description = sSourceDescription) {
                    SettingsDropdown(
                        label = sourceOptions.firstOrNull { it.value == settings.streamAutoPlaySource }?.label.orEmpty(),
                        options = sourceOptions, selected = settings.streamAutoPlaySource,
                        onSelect = PlayerSettingsRepository::setStreamAutoPlaySource, tag = "streams_sources",
                    )
                }
                SettingsDependentRows(settings.streamAutoPlaySource != StreamAutoPlaySource.ENABLED_PLUGINS_ONLY) {
                    val count = settings.streamAutoPlaySelectedAddons.size
                    SettingsRow(sAllowedAddons, description = if (count == 0) allAddons else selected(count)) {
                        SettingsButton(sEdit, { editor = StreamsEditor.Addons }, tag = "streams_allowed_addons")
                    }
                }
                if (pluginsEnabled) {
                    SettingsDependentRows(settings.streamAutoPlaySource != StreamAutoPlaySource.INSTALLED_ADDONS_ONLY) {
                        val count = settings.streamAutoPlaySelectedPlugins.size
                        SettingsRow(sAllowedPlugins, description = if (count == 0) allPlugins else selected(count)) {
                            SettingsButton(sEdit, { editor = StreamsEditor.Plugins }, tag = "streams_allowed_plugins")
                        }
                    }
                }
            }
        },
        DesktopSettingsSection("fails", sFails) {
            // Trying the next source needs sources to be picked for you.
            if (settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL) {
                SettingsRow(sTryNext, description = sTryNextManual, first = true, enabled = false)
            } else {
                SettingsToggleRow(
                    sTryNext, settings.streamAutoPlayFallbackOnFailure, PlayerSettingsRepository::setStreamAutoPlayFallbackOnFailure,
                    description = sTryNextDescription, first = true, enabled = enabled, tag = "streams_try_next",
                )
                SettingsDependentRows(settings.streamAutoPlayFallbackOnFailure) {
                    SettingsRow(sToTry, enabled = enabled) {
                        SettingsSlider(
                            value = settings.streamAutoPlayFallbackMaxSources, range = SOURCE_FALLBACK_MAX_SOURCES_RANGE, step = 1,
                            valueText = settings.streamAutoPlayFallbackMaxSources.toString(), contentDescription = sToTry,
                            onValueChange = PlayerSettingsRepository::setStreamAutoPlayFallbackMaxSources, enabled = enabled, tag = "streams_to_try",
                        )
                    }
                    SettingsRow(sStartTime, enabled = enabled) {
                        SettingsSlider(
                            value = settings.streamAutoPlayFallbackStartupTimeoutSeconds, range = SOURCE_STARTUP_TIMEOUT_SECONDS_RANGE,
                            step = SOURCE_STARTUP_TIMEOUT_SECONDS_STEP,
                            valueText = seconds(settings.streamAutoPlayFallbackStartupTimeoutSeconds), contentDescription = sStartTime,
                            onValueChange = PlayerSettingsRepository::setStreamAutoPlayFallbackStartupTimeoutSeconds, enabled = enabled,
                        )
                    }
                }
            }
        },
        DesktopSettingsSection("results", sResults) {
            SettingsToggleRow(sLogo, badges.showAddonLogo, StreamBadgeSettingsRepository::setShowAddonLogo, description = sLogoDescription, first = true, tag = "streams_addon_logo")
            SettingsToggleRow(sSize, badges.showFileSizeBadges, StreamBadgeSettingsRepository::setShowFileSizeBadges, description = sSizeDescription, tag = "streams_size_badges")
            SettingsRow(sPosition) {
                SettingsSegmented(
                    options = StreamBadgePlacement.entries, selected = badges.badgePlacement,
                    label = { placementLabels.getValue(it) }, onSelect = StreamBadgeSettingsRepository::setBadgePlacement,
                    tag = "streams_badge_position",
                )
            }
            SettingsRow(sPacks, description = packsSummary) {
                SettingsButton(sEdit, { editor = StreamsEditor.BadgePacks }, tag = "streams_badge_packs")
            }
            SettingsToggleRow(
                sInPlayer, badges.showInPlayer, StreamBadgeSettingsRepository::setShowInPlayer,
                description = sInPlayerDescription, enabled = badges.rules.hasImport, tag = "streams_badges_in_player",
            )
            SettingsDependentRows(badges.showInPlayer && badges.rules.hasImport) {
                SettingsRow(sPlayerPack) {
                    val current = badges.rules.imports.firstOrNull { it.sourceUrl.equals(badges.playerBadgeSource, ignoreCase = true) }?.sourceUrl.orEmpty()
                    SettingsDropdown(
                        label = packOptions.firstOrNull { it.value == current }?.label ?: sameAsStream,
                        options = packOptions, selected = current,
                        onSelect = StreamBadgeSettingsRepository::setPlayerBadgeSource, tag = "streams_player_pack",
                    )
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_streams),
        description = stringResource(Res.string.settings_dest_streams_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = { height ->
            SourcesLivePreview(
                showLogo = badges.showAddonLogo,
                showSize = badges.showFileSizeBadges,
                badgesOnTop = badges.badgePlacement == StreamBadgePlacement.TOP,
                height = height,
            )
        },
    )

    when (editor) {
        StreamsEditor.Pattern -> StreamAutoPlayRegexDialog(
            initialRegex = settings.streamAutoPlayRegex,
            onSave = {
                PlayerSettingsRepository.setStreamAutoPlayRegex(it)
                editor = null
            },
            onDismiss = { editor = null },
        )
        StreamsEditor.Addons -> StreamAutoPlayProviderSelectionDialog(
            title = sAllowedAddons,
            allLabel = allAddons,
            items = addons.addons.enabledAddons().mapNotNull { it.manifest }
                .filter { manifest -> manifest.resources.any { it.name == "stream" } }
                .map { it.name }.distinct().sorted(),
            selectedItems = settings.streamAutoPlaySelectedAddons,
            onSelectionSaved = {
                PlayerSettingsRepository.setStreamAutoPlaySelectedAddons(it)
                editor = null
            },
            onDismiss = { editor = null },
        )
        StreamsEditor.Plugins -> StreamAutoPlayProviderSelectionDialog(
            title = sAllowedPlugins,
            allLabel = allPlugins,
            items = plugins?.scrapers.orEmpty().filter { it.enabled }.map { it.name }.distinct(),
            selectedItems = settings.streamAutoPlaySelectedPlugins,
            onSelectionSaved = {
                PlayerSettingsRepository.setStreamAutoPlaySelectedPlugins(it)
                editor = null
            },
            onDismiss = { editor = null },
        )
        StreamsEditor.BadgePacks -> BadgeUrlManagerDialog(currentRules = badges.rules, onDismiss = { editor = null })
        null -> Unit
    }
}

private enum class StreamsEditor { Pattern, Addons, Plugins, BadgePacks }

/**
 * Three sources as the Sources sheet lists them, drawn with the result settings: the addon logo
 * and name, a file size badge above or below the source's details, over the blurred backdrop.
 */
@Composable
private fun SourcesLivePreview(showLogo: Boolean, showSize: Boolean, badgesOnTop: Boolean, height: Dp) {
    val shape = RoundedCornerShape(16.dp)
    // Sample sources: addon, the stream's own title, details and size.
    class Sample(val quality: String, val addon: String, val title: String, val details: String, val size: String)
    val rows = listOf(
        Sample("4K", "Torrentio · Real-Debrid", "Severance.S02E04.2160p.DV.HDR10", "DV · HDR10 · Atmos · English", "14.2 GB"),
        Sample("1080p", "Comet · Real-Debrid", "Severance.S02E04.1080p.WEB-DL", "WEB-DL · 5.1 · English", "6.8 GB"),
        Sample("1080p", "MediaFusion", "Severance S02E04 1080p BluRay", "BluRay · 2.0 · English", "9.1 GB"),
    )
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("streams_live_preview")
            .semantics { stateDescription = "logo=$showLogo size=$showSize top=$badgesOnTop" },
    ) {
        Image(
            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(20.dp),
        )
        Box(Modifier.fillMaxSize().background(Color(0xFF08090B).copy(alpha = 0.6f)))
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            rows.forEachIndexed { index, row ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (index == 0) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreviewChip(row.quality)
                    AnimatedVisibility(showLogo, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF4F5BD5)))
                    }
                    Column(Modifier.weight(1f)) {
                        AnimatedVisibility(showSize && badgesOnTop) { PreviewChip(row.size, Modifier.padding(bottom = 4.dp)) }
                        // The addon's logo and name, or the stream's own title when they're hidden.
                        Text(if (showLogo) row.addon else row.title, maxLines = 1, style = redesignText(12.5.sp, FontWeight.SemiBold))
                        Text(row.details, maxLines = 1, style = redesignText(11.sp, color = RedesignColors.textMuted))
                        AnimatedVisibility(showSize && !badgesOnTop) { PreviewChip(row.size, Modifier.padding(top = 4.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewChip(text: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(text, style = redesignText(10.5.sp, FontWeight.SemiBold, RedesignColors.textSecondary))
    }
}
