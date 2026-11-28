package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.autosync.AutoSyncPreferencesRepository
import com.nuvio.app.features.player.AndroidPlaybackEngine
import com.nuvio.app.features.player.AvailableLanguageOptions
import com.nuvio.app.features.player.PlayerPlatformFeatures
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.StyledSubtitleText
import com.nuvio.app.features.player.SubtitleColorSwatches
import com.nuvio.app.features.player.SubtitleFontPicker
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.SubtitleStyleState
import com.nuvio.app.features.player.resetAppearance
import com.nuvio.app.features.player.subtitleFontLabel
import com.nuvio.app.features.player.subtitleFontSizeRangeSp
import com.nuvio.app.features.player.subtitleOutlineWidthRange
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.isIos
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Subtitles in the desktop redesign (design doc Pages → Watch → "Subtitles"). Every row
 * of today's page ([com.nuvio.app.features.settings.PlaybackSubtitleSettings],
 * [com.nuvio.app.features.settings.AutoSyncPlaybackSettingsRows] and
 * [com.nuvio.app.features.settings.SubtitleAppearanceSettings]) in four sections, beside a live
 * preview drawn from the same style values the player uses.
 */
@Composable
internal fun DesktopSubtitlesSettingsPage(
    topInset: Dp,
    onBack: (() -> Unit)?,
    backLabel: String,
    scrollToTopRequests: kotlinx.coroutines.flow.Flow<Unit>,
) {
    val settings by remember {
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val autoSyncOn by remember {
        AutoSyncPreferencesRepository.ensureLoaded()
        AutoSyncPreferencesRepository.preferredSubtitleAutoSyncOnStart
    }.collectAsStateWithLifecycle()
    val thorough by remember { AutoSyncPreferencesRepository.aggressiveMode }.collectAsStateWithLifecycle()
    val toleranceMs by remember { AutoSyncPreferencesRepository.syncToleranceMs }.collectAsStateWithLifecycle()

    val style = settings.subtitleStyle
    val setStyle: (SubtitleStyleState) -> Unit = PlayerSettingsRepository::setSubtitleStyle
    // An external player owns subtitles while it's on, unless it is sent them (as today).
    val languagesEnabled = !settings.externalPlayerEnabled || settings.externalPlayerForwardSubtitles
    val enabled = !settings.externalPlayerEnabled
    var showFonts by remember { mutableStateOf(false) }

    val none = stringResource(Res.string.settings_playback_option_none)
    val device = stringResource(Res.string.settings_playback_option_device_language)
    val forced = stringResource(Res.string.settings_playback_option_forced)
    val languages = AvailableLanguageOptions.map { RedesignMenuOption(it.code, stringResource(it.labelRes)) }
    val preferredOptions = listOf(
        RedesignMenuOption(SubtitleLanguageOption.NONE, none),
        RedesignMenuOption(SubtitleLanguageOption.DEVICE, device),
        RedesignMenuOption(SubtitleLanguageOption.FORCED, forced),
    ) + languages
    // The second language may be unset: "" stands for None in the menu.
    val secondOptions = listOf(RedesignMenuOption("", none), RedesignMenuOption(SubtitleLanguageOption.FORCED, forced)) + languages
    val colors = subtitleSwatches()
    val percentPattern = stringResource(Res.string.settings_redesign_value_percent, "\u0000")
    val percent: (Int) -> String = { percentPattern.replace("\u0000", it.toString()) }

    // Every string is resolved here, in the page's own composition. Lazy items compose inside
    // scroll handling, where a first blocking resource load never finishes (seen in UI tests).
    val s_settings_redesign_reset = stringResource(Res.string.settings_redesign_reset)
    val s_settings_subtitles_advanced_rendering = stringResource(Res.string.settings_subtitles_advanced_rendering)
    val s_settings_subtitles_advanced_rendering_description = stringResource(Res.string.settings_subtitles_advanced_rendering_description)
    val s_settings_subtitles_background_color = stringResource(Res.string.settings_subtitles_background_color)
    val s_settings_subtitles_background_opacity = stringResource(Res.string.settings_subtitles_background_opacity)
    val s_settings_subtitles_bold = stringResource(Res.string.settings_subtitles_bold)
    val s_settings_subtitles_corner_roundness = stringResource(Res.string.settings_subtitles_corner_roundness)
    val s_settings_subtitles_font = stringResource(Res.string.settings_subtitles_font)
    val s_settings_subtitles_forced = stringResource(Res.string.settings_subtitles_forced)
    val s_settings_subtitles_forced_description = stringResource(Res.string.settings_subtitles_forced_description)
    val s_settings_subtitles_hide_sdh = stringResource(Res.string.settings_subtitles_hide_sdh)
    val s_settings_subtitles_hide_sdh_description = stringResource(Res.string.settings_subtitles_hide_sdh_description)
    val s_settings_subtitles_only_preferred = stringResource(Res.string.settings_subtitles_only_preferred)
    val s_settings_subtitles_only_preferred_description = stringResource(Res.string.settings_subtitles_only_preferred_description)
    val s_settings_subtitles_outline = stringResource(Res.string.settings_subtitles_outline)
    val s_settings_subtitles_outline_color = stringResource(Res.string.settings_subtitles_outline_color)
    val s_settings_subtitles_outline_description = stringResource(Res.string.settings_subtitles_outline_description)
    val s_settings_subtitles_outline_width = stringResource(Res.string.settings_subtitles_outline_width)
    val s_settings_subtitles_preferred_language = stringResource(Res.string.settings_subtitles_preferred_language)
    val s_settings_subtitles_reset_style = stringResource(Res.string.settings_subtitles_reset_style)
    val s_settings_subtitles_reset_style_description = stringResource(Res.string.settings_subtitles_reset_style_description)
    val s_settings_subtitles_rewind = stringResource(Res.string.settings_subtitles_rewind)
    val s_settings_subtitles_rewind_description = stringResource(Res.string.settings_subtitles_rewind_description)
    val s_settings_subtitles_second_language = stringResource(Res.string.settings_subtitles_second_language)
    val s_settings_subtitles_second_language_description = stringResource(Res.string.settings_subtitles_second_language_description)
    val s_settings_subtitles_section_languages = stringResource(Res.string.settings_subtitles_section_languages)
    val s_settings_subtitles_section_rendering = stringResource(Res.string.settings_subtitles_section_rendering)
    val s_settings_subtitles_section_style = stringResource(Res.string.settings_subtitles_section_style)
    val s_settings_subtitles_section_sync = stringResource(Res.string.settings_subtitles_section_sync)
    val s_settings_subtitles_shadow = stringResource(Res.string.settings_subtitles_shadow)
    val s_settings_subtitles_shadow_description = stringResource(Res.string.settings_subtitles_shadow_description)
    val s_settings_subtitles_shadow_opacity = stringResource(Res.string.settings_subtitles_shadow_opacity)
    val s_settings_subtitles_shadow_size = stringResource(Res.string.settings_subtitles_shadow_size)
    val s_settings_subtitles_size = stringResource(Res.string.settings_subtitles_size)
    val s_settings_subtitles_style_description = stringResource(Res.string.settings_subtitles_style_description)
    val s_settings_subtitles_sync = stringResource(Res.string.settings_subtitles_sync)
    val s_settings_subtitles_sync_description = stringResource(Res.string.settings_subtitles_sync_description)
    val s_settings_subtitles_sync_search = stringResource(Res.string.settings_subtitles_sync_search)
    val s_settings_subtitles_sync_search_quick = stringResource(Res.string.settings_subtitles_sync_search_quick)
    val s_settings_subtitles_sync_search_quick_description = stringResource(Res.string.settings_subtitles_sync_search_quick_description)
    val s_settings_subtitles_sync_search_thorough = stringResource(Res.string.settings_subtitles_sync_search_thorough)
    val s_settings_subtitles_sync_search_thorough_description = stringResource(Res.string.settings_subtitles_sync_search_thorough_description)
    val s_settings_subtitles_text_color = stringResource(Res.string.settings_subtitles_text_color)
    val s_settings_subtitles_text_opacity = stringResource(Res.string.settings_subtitles_text_opacity)
    val s_settings_subtitles_tolerance = stringResource(Res.string.settings_subtitles_tolerance)
    val s_settings_subtitles_tolerance_description = stringResource(Res.string.settings_subtitles_tolerance_description)
    val s_settings_subtitles_vertical_offset = stringResource(Res.string.settings_subtitles_vertical_offset)
    val s_settings_subtitles_vertical_offset_description = stringResource(Res.string.settings_subtitles_vertical_offset_description)
    val msPattern = stringResource(Res.string.settings_redesign_value_ms, "\u0000")
    val dpPattern = stringResource(Res.string.settings_redesign_value_dp, "\u0000")
    val sizePattern = stringResource(Res.string.compose_player_font_size_value, "\u0000")
    val ms: (Int) -> String = { msPattern.replace("\u0000", it.toString()) }
    val dp: (Int) -> String = { dpPattern.replace("\u0000", it.toString()) }
    val sizeLabel: (Int) -> String = { sizePattern.replace("\u0000", it.toString()) }
    val fontLabel = subtitleFontLabel(style.appearance.fontId)
    val previewLine = stringResource(Res.string.settings_subtitles_preview_line)
    val sections = listOf(
        DesktopSettingsSection("languages", s_settings_subtitles_section_languages) {
            SettingsRow(s_settings_subtitles_preferred_language, first = true, enabled = languagesEnabled) {
                SettingsDropdown(
                    label = preferredOptions.firstOrNull { it.value == settings.preferredSubtitleLanguage }?.label ?: none,
                    options = preferredOptions,
                    selected = settings.preferredSubtitleLanguage,
                    onSelect = { PlayerSettingsRepository.setPreferredSubtitleLanguage(it) },
                    tag = "subtitles_preferred_language",
                )
            }
            SettingsRow(
                s_settings_subtitles_second_language,
                description = s_settings_subtitles_second_language_description,
                enabled = languagesEnabled,
            ) {
                val current = settings.secondaryPreferredSubtitleLanguage.orEmpty()
                SettingsDropdown(
                    label = secondOptions.firstOrNull { it.value == current }?.label ?: none,
                    options = secondOptions,
                    selected = current,
                    onSelect = { PlayerSettingsRepository.setSecondaryPreferredSubtitleLanguage(it.ifEmpty { null }) },
                    tag = "subtitles_second_language",
                )
            }
            SettingsToggleRow(
                s_settings_subtitles_only_preferred, style.showOnlyPreferredLanguages,
                { setStyle(style.copy(showOnlyPreferredLanguages = it)) },
                description = s_settings_subtitles_only_preferred_description, enabled = enabled,
            )
            SettingsToggleRow(
                s_settings_subtitles_forced, style.useForcedSubtitles,
                { setStyle(style.copy(useForcedSubtitles = it)) },
                description = s_settings_subtitles_forced_description, enabled = enabled,
            )
            SettingsToggleRow(
                s_settings_subtitles_hide_sdh, style.stripSdh,
                { setStyle(style.copy(stripSdh = it)) },
                description = s_settings_subtitles_hide_sdh_description, enabled = enabled,
            )
            if (PlayerPlatformFeatures.rewindSubtitles) {
                SettingsToggleRow(
                    s_settings_subtitles_rewind, settings.autoShowSubtitlesOnRewindEnabled,
                    PlayerSettingsRepository::setAutoShowSubtitlesOnRewindEnabled,
                    description = s_settings_subtitles_rewind_description, enabled = enabled,
                )
            }
        },
        DesktopSettingsSection("sync", s_settings_subtitles_section_sync) {
            SettingsToggleRow(
                s_settings_subtitles_sync, autoSyncOn,
                AutoSyncPreferencesRepository::setPreferredSubtitleAutoSyncOnStart,
                description = s_settings_subtitles_sync_description,
                first = true, enabled = enabled, tag = "subtitles_sync_toggle",
            )
            SettingsDependentRows(autoSyncOn) {
                SettingsRow(
                    s_settings_subtitles_sync_search,
                    description = if (thorough) s_settings_subtitles_sync_search_thorough_description
                        else s_settings_subtitles_sync_search_quick_description,
                    enabled = enabled,
                ) {
                    SettingsSegmented(
                        options = listOf(false, true),
                        selected = thorough,
                        label = { if (it) s_settings_subtitles_sync_search_thorough else s_settings_subtitles_sync_search_quick },
                        onSelect = AutoSyncPreferencesRepository::setAggressiveMode,
                        tag = "subtitles_sync_search",
                    )
                }
                // Tolerance drops Off (the sync toggle above covers it), so it lists only real shifts.
                val toleranceOptions = AutoSyncPreferencesRepository.syncToleranceOptionsMs.filter { it > 0 }
                    .map { RedesignMenuOption(it, ms(it)) }
                SettingsRow(
                    s_settings_subtitles_tolerance,
                    description = s_settings_subtitles_tolerance_description,
                    enabled = enabled, tag = "subtitles_tolerance_row",
                ) {
                    SettingsDropdown(
                        label = ms(toleranceMs),
                        options = toleranceOptions,
                        selected = toleranceMs,
                        onSelect = AutoSyncPreferencesRepository::setSyncToleranceMs,
                        tag = "subtitles_tolerance",
                    )
                }
            }
        },
        DesktopSettingsSection(
            "style", s_settings_subtitles_section_style,
            description = s_settings_subtitles_style_description,
        ) {
            SettingsRow(s_settings_subtitles_font, first = true, enabled = enabled) {
                SettingsValueButton(fontLabel, { if (enabled) showFonts = true }, tag = "subtitles_font")
            }
            SettingsRow(s_settings_subtitles_size, enabled = enabled) {
                SettingsSlider(
                    value = style.fontSizeSp, range = subtitleFontSizeRangeSp, step = 2,
                    valueText = sizeLabel(style.fontSizeSp),
                    contentDescription = s_settings_subtitles_size,
                    onValueChange = { setStyle(style.copy(fontSizeSp = it)) }, enabled = enabled, tag = "subtitles_size",
                )
            }
            SettingsToggleRow(
                s_settings_subtitles_bold, style.bold, { setStyle(style.copy(bold = it)) },
                enabled = enabled, tag = "subtitles_bold",
            )
            SettingsRow(s_settings_subtitles_text_color, enabled = enabled) {
                SettingsSwatches(colors, style.textColor, { setStyle(style.copy(textColor = it.copy(alpha = style.textColor.alpha))) }, tag = "subtitles_text_color")
            }
            SettingsRow(s_settings_subtitles_text_opacity, enabled = enabled) {
                val value = (style.textColor.alpha * 100).toIntRounded()
                SettingsSlider(
                    value = value, range = 0..100, step = 5, valueText = percent(value),
                    contentDescription = s_settings_subtitles_text_opacity,
                    onValueChange = { setStyle(style.copy(textColor = style.textColor.copy(alpha = it / 100f))) }, enabled = enabled,
                )
            }
            SettingsRow(s_settings_subtitles_background_color, enabled = enabled) {
                SettingsSwatches(
                    colors, style.backgroundColor,
                    { setStyle(style.copy(backgroundColor = it.copy(alpha = style.backgroundColor.alpha))) },
                    tag = "subtitles_background_color",
                )
            }
            SettingsRow(s_settings_subtitles_background_opacity, enabled = enabled) {
                val value = (style.backgroundColor.alpha * 100).toIntRounded()
                SettingsSlider(
                    value = value, range = 0..100, step = 5, valueText = percent(value),
                    contentDescription = s_settings_subtitles_background_opacity,
                    onValueChange = { setStyle(style.copy(backgroundColor = style.backgroundColor.copy(alpha = it / 100f))) },
                    enabled = enabled, tag = "subtitles_background_opacity",
                )
            }
            // Roundness only matters with a visible background.
            SettingsDependentRows(style.backgroundColor.alpha > 0f) {
                SettingsRow(s_settings_subtitles_corner_roundness, enabled = enabled) {
                    SettingsSlider(
                        value = style.appearance.backgroundRadius, range = 0..24, step = 2,
                        valueText = dp(style.appearance.backgroundRadius),
                        contentDescription = s_settings_subtitles_corner_roundness,
                        onValueChange = { setStyle(style.copy(appearance = style.appearance.copy(backgroundRadius = it))) }, enabled = enabled,
                    )
                }
            }
            SettingsToggleRow(
                s_settings_subtitles_outline, style.outlineEnabled, { setStyle(style.copy(outlineEnabled = it)) },
                description = s_settings_subtitles_outline_description, enabled = enabled, tag = "subtitles_outline",
            )
            SettingsDependentRows(style.outlineEnabled) {
                SettingsRow(s_settings_subtitles_outline_color, enabled = enabled) {
                    SettingsSwatches(colors, style.outlineColor, { setStyle(style.copy(outlineColor = it.copy(alpha = style.outlineColor.alpha))) }, tag = "subtitles_outline_color")
                }
                SettingsRow(s_settings_subtitles_outline_width, enabled = enabled) {
                    SettingsSlider(
                        value = style.outlineWidth, range = subtitleOutlineWidthRange, step = 1,
                        valueText = dp(style.outlineWidth),
                        contentDescription = s_settings_subtitles_outline_width,
                        onValueChange = { setStyle(style.copy(outlineWidth = it)) }, enabled = enabled,
                    )
                }
            }
            SettingsToggleRow(
                s_settings_subtitles_shadow, style.appearance.shadowEnabled,
                { setStyle(style.copy(appearance = style.appearance.copy(shadowEnabled = it))) },
                description = s_settings_subtitles_shadow_description, enabled = enabled, tag = "subtitles_shadow",
            )
            SettingsDependentRows(style.appearance.shadowEnabled) {
                SettingsRow(s_settings_subtitles_shadow_opacity, enabled = enabled) {
                    SettingsSlider(
                        value = style.appearance.shadowOpacity, range = 0..100, step = 5, valueText = percent(style.appearance.shadowOpacity),
                        contentDescription = s_settings_subtitles_shadow_opacity,
                        onValueChange = { setStyle(style.copy(appearance = style.appearance.copy(shadowOpacity = it))) }, enabled = enabled,
                    )
                }
                SettingsRow(s_settings_subtitles_shadow_size, enabled = enabled) {
                    SettingsSlider(
                        value = style.appearance.shadowSize, range = 1..8, step = 1,
                        valueText = dp(style.appearance.shadowSize),
                        contentDescription = s_settings_subtitles_shadow_size,
                        onValueChange = { setStyle(style.copy(appearance = style.appearance.copy(shadowSize = it))) }, enabled = enabled,
                    )
                }
            }
            SettingsRow(
                s_settings_subtitles_vertical_offset,
                description = s_settings_subtitles_vertical_offset_description, enabled = enabled,
            ) {
                SettingsSlider(
                    value = style.bottomOffset, range = 0..200, step = 5, valueText = style.bottomOffset.toString(),
                    contentDescription = s_settings_subtitles_vertical_offset,
                    onValueChange = { setStyle(style.copy(bottomOffset = it)) }, enabled = enabled, tag = "subtitles_vertical_offset",
                )
            }
            SettingsRow(
                s_settings_subtitles_reset_style,
                description = s_settings_subtitles_reset_style_description, enabled = enabled,
            ) {
                SettingsButton(s_settings_redesign_reset, { if (enabled) setStyle(style.resetAppearance()) }, tag = "subtitles_reset_style")
            }
        },
    ) + if (!isIos && settings.androidPlaybackEngine != AndroidPlaybackEngine.Libmpv) {
        // Render mode and resolution are Android only (hidden on desktop today too).
        listOf(
            DesktopSettingsSection("rendering", s_settings_subtitles_section_rendering) {
                SettingsToggleRow(
                    s_settings_subtitles_advanced_rendering, settings.useLibass, PlayerSettingsRepository::setUseLibass,
                    description = s_settings_subtitles_advanced_rendering_description, first = true, enabled = enabled,
                )
            },
        )
    } else emptyList()

    DesktopSettingsPageLayout(
        eyebrow = backLabel,
        title = stringResource(Res.string.settings_playback_page_subtitles),
        description = stringResource(Res.string.settings_subtitles_page_description),
        sections = sections,
        topInset = topInset,
        onBack = onBack,
        scrollToTopRequests = scrollToTopRequests,
        belowDescription = if (settings.externalPlayerEnabled) {
            {
                Text(
                    stringResource(Res.string.settings_subtitles_external_player_note),
                    style = redesignText(12.5.sp, color = RedesignColors.textSecondary, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else null,
        preview = { height -> SubtitleLivePreview(style, height, previewLine) },
    )

    if (showFonts) {
        SubtitleFontPicker(
            selectedId = style.appearance.fontId,
            onSelect = { setStyle(style.copy(appearance = style.appearance.copy(fontId = it))) },
            onDismiss = { showFonts = false },
        )
    }
}

private fun Float.toIntRounded(): Int = kotlin.math.round(this).toInt()

@Composable
private fun subtitleSwatches(): List<SettingsSwatch> {
    val names = listOf(
        Res.string.settings_color_white, Res.string.settings_color_yellow, Res.string.settings_color_cyan,
        Res.string.settings_color_red, Res.string.settings_color_mint, Res.string.settings_color_purple,
        Res.string.settings_color_orange, Res.string.settings_color_green, Res.string.settings_color_blue,
        Res.string.settings_color_black,
    ).map { stringResource(it) }
    return SubtitleColorSwatches.mapIndexed { index, color -> SettingsSwatch(color, names.getOrElse(index) { "" }) }
}

/**
 * A paused episode still with the subtitle drawn by the player's own [StyledSubtitleText] at the
 * player's scale and bottom inset (`StyledSubtitleOverlay`): text sized for a 360 dp-high video
 * shrinks with the frame. Each value change crossfades in 160 ms. The still is the newest Continue
 * Watching episode (chosen once, so it never swaps), over a bundled picture until it loads.
 */
@Composable
internal fun SubtitleLivePreview(style: SubtitleStyleState, height: Dp, line: String) {
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    var still by remember { mutableStateOf<String?>(null) }
    if (still == null) {
        still = progress.entries.sortedByDescending { it.lastUpdatedEpochMs }
            .firstNotNullOfOrNull { entry -> entry.episodeThumbnail?.takeIf { it.isNotBlank() } ?: entry.background?.takeIf { it.isNotBlank() } }
    }
    val shape = RoundedCornerShape(14.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("subtitle_live_preview")
            .semantics {
                contentDescription = line
                stateDescription = style.previewDescription()
            },
    ) {
        Image(
            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
        still?.let { url ->
            NuvioAsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
        val scale = (maxHeight / 360.dp).coerceAtMost(1f)
        val bottomInset = maxHeight * (0.0533f + style.bottomOffset.coerceIn(0, 200) / 1000f)
        Crossfade(targetState = style, animationSpec = tween(160), label = "subtitle_preview") { shown ->
            Box(
                Modifier.fillMaxSize().padding(start = 16.dp * scale, end = 16.dp * scale, bottom = bottomInset),
                contentAlignment = Alignment.BottomCenter,
            ) {
                StyledSubtitleText(line, shown, scale = scale)
            }
        }
    }
}

/** What the preview currently draws, for accessibility and tests. */
internal fun SubtitleStyleState.previewDescription(): String =
    "size=$fontSizeSp bold=$bold text=${textColor.value} background=${backgroundColor.value} outline=$outlineEnabled:$outlineWidth " +
        "shadow=${appearance.shadowEnabled}:${appearance.shadowOpacity}:${appearance.shadowSize} offset=$bottomOffset font=${appearance.fontId}"
