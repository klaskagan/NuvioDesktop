package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.poster.CustomPosterScreen
import com.nuvio.app.core.poster.CustomPosterUrlRepository
import com.nuvio.app.core.ui.AnimatedArtworkMode
import com.nuvio.app.core.ui.CardDepthStyleRepository
import com.nuvio.app.core.ui.HoverPreviewOpenDelayStepMillis
import com.nuvio.app.core.ui.HoverPreviewTrailerStartStepSeconds
import com.nuvio.app.core.ui.MaxHoverPreviewOpenDelayMillis
import com.nuvio.app.core.ui.MaxHoverPreviewTrailerStartSeconds
import com.nuvio.app.core.ui.MinHoverPreviewOpenDelayMillis
import com.nuvio.app.core.ui.MinHoverPreviewTrailerStartSeconds
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.core.ui.PosterHoverStyle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.CardDepthFineTuneSheet
import com.nuvio.app.core.build.TrailerPlaybackMode
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.core.build.AppFeaturePolicy
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Posters & hover in the desktop redesign (design doc Pages → Look → "Posters & hover").
 * Every row of today's Poster Card Style and Hover Preview pages: card width and corners, labels,
 * landscape posters and logos, animated artwork, the depth effect with its targets and Fine-tune,
 * hover behaviour and trailers, and the custom poster source. Rows that depend on a toggle hide.
 */
@Composable
internal fun DesktopPostersSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
) {
    val poster by remember { PosterCardStyleRepository.ensureLoaded(); PosterCardStyleRepository.uiState }.collectAsStateWithLifecycle()
    val depth by remember { CardDepthStyleRepository.ensureLoaded(); CardDepthStyleRepository.uiState }.collectAsStateWithLifecycle()
    val customPattern by remember { CustomPosterUrlRepository.ensureLoaded(); CustomPosterUrlRepository.pattern }.collectAsStateWithLifecycle()
    val customScreens by CustomPosterUrlRepository.enabledScreens.collectAsStateWithLifecycle()
    var draftPattern by rememberSaveable(customPattern) { mutableStateOf(customPattern) }
    var showFineTune by remember { mutableStateOf(false) }
    val trailersInApp = AppFeaturePolicy.trailerPlaybackMode == TrailerPlaybackMode.IN_APP

    // Every string is resolved here, in the page's own composition (lazy items compose inside scroll handling).
    val widthOptions = listOf(
        RedesignMenuOption(104, stringResource(Res.string.settings_poster_width_compact)),
        RedesignMenuOption(112, stringResource(Res.string.settings_poster_width_dense)),
        RedesignMenuOption(120, stringResource(Res.string.settings_poster_width_standard)),
        RedesignMenuOption(126, stringResource(Res.string.settings_poster_width_balanced)),
        RedesignMenuOption(134, stringResource(Res.string.settings_poster_width_comfort)),
        RedesignMenuOption(140, stringResource(Res.string.settings_poster_width_large)),
    )
    val radiusOptions = listOf(
        RedesignMenuOption(0, stringResource(Res.string.settings_poster_radius_sharp)),
        RedesignMenuOption(4, stringResource(Res.string.settings_poster_radius_subtle)),
        RedesignMenuOption(8, stringResource(Res.string.settings_poster_radius_classic)),
        RedesignMenuOption(12, stringResource(Res.string.settings_poster_radius_rounded)),
        RedesignMenuOption(16, stringResource(Res.string.settings_poster_radius_pill)),
    )
    val dpPattern = stringResource(Res.string.settings_redesign_value_dp, "\u0000")
    val dp: (Int) -> String = { dpPattern.replace("\u0000", it.toString()) }
    val artworkLabels = mapOf(
        AnimatedArtworkMode.Always to stringResource(Res.string.settings_poster_animated_artwork_always),
        AnimatedArtworkMode.OnHover to stringResource(Res.string.settings_poster_animated_artwork_on_hover),
        AnimatedArtworkMode.Off to stringResource(Res.string.settings_poster_animated_artwork_off),
    )
    val edgeLabels = mapOf(
        28 to stringResource(Res.string.settings_card_depth_edge_subtle),
        42 to stringResource(Res.string.settings_card_depth_edge_balanced),
        56 to stringResource(Res.string.settings_card_depth_edge_bold),
    )
    val sheenLabels = mapOf(
        0 to stringResource(Res.string.settings_card_depth_sheen_off),
        10 to stringResource(Res.string.settings_card_depth_sheen_soft),
        16 to stringResource(Res.string.settings_card_depth_sheen_bright),
    )
    val coverageLabels = mapOf(
        0 to stringResource(Res.string.settings_card_depth_coverage_top),
        50 to stringResource(Res.string.settings_card_depth_coverage_half),
        100 to stringResource(Res.string.settings_card_depth_coverage_full),
    )
    val surfaceLabels = mapOf(
        NuvioCardDepthSurface.Posters to stringResource(Res.string.settings_card_depth_surface_posters),
        NuvioCardDepthSurface.ContinueWatching to stringResource(Res.string.settings_card_depth_surface_continue_watching),
        NuvioCardDepthSurface.EpisodeCards to stringResource(Res.string.settings_card_depth_surface_episodes),
        NuvioCardDepthSurface.Cast to stringResource(Res.string.settings_card_depth_surface_cast),
        NuvioCardDepthSurface.Trailers to stringResource(Res.string.settings_card_depth_surface_trailers),
    )
    val screenLabels = mapOf(
        CustomPosterScreen.HOME to stringResource(Res.string.settings_custom_poster_screen_home),
        CustomPosterScreen.CONTINUE_WATCHING to stringResource(Res.string.settings_custom_poster_screen_continue_watching),
        CustomPosterScreen.COLLECTIONS to stringResource(Res.string.settings_custom_poster_screen_collections),
        CustomPosterScreen.LIBRARY to stringResource(Res.string.settings_custom_poster_screen_library),
        CustomPosterScreen.SEARCH to stringResource(Res.string.settings_custom_poster_screen_search),
        CustomPosterScreen.DETAILS to stringResource(Res.string.settings_custom_poster_screen_details),
    )
    val hoverLabels = mapOf(
        PosterHoverStyle.ActionsQuickLook to stringResource(Res.string.settings_hover_style_actions),
        PosterHoverStyle.InlineExpand to stringResource(Res.string.settings_hover_style_inline),
    )
    val hoverFooter = stringResource(
        if (poster.hoverStyle == PosterHoverStyle.InlineExpand) Res.string.settings_hover_style_inline_footer
        else Res.string.settings_hover_style_actions_footer,
    )
    val delayPattern = stringResource(Res.string.settings_hover_preview_delay_value, "\u0000")
    val delayText: (Int) -> String = { ms ->
        delayPattern.replace("\u0000", if (ms % 1_000 == 0) "${ms / 1_000}" else "${ms / 1_000}.${(ms % 1_000) / 100}")
    }
    val startPattern = stringResource(Res.string.settings_hover_preview_trailer_start_time_value, -1)
    val startText: (Int) -> String = { startPattern.replace("-1", it.toString()) }

    val sPosters = stringResource(Res.string.settings_posters_section_posters)
    val sWidth = stringResource(Res.string.settings_posters_width)
    val sCorners = stringResource(Res.string.settings_posters_corners)
    val sTitles = stringResource(Res.string.settings_posters_show_titles)
    val sLandscape = stringResource(Res.string.settings_posters_landscape)
    val sLandscapeDescription = stringResource(Res.string.settings_posters_landscape_description)
    val sLogo = stringResource(Res.string.settings_posters_landscape_logo)
    val sLogoDescription = stringResource(Res.string.settings_posters_landscape_logo_description)
    val sArtwork = stringResource(Res.string.settings_posters_animated_artwork)
    val sResetPosters = stringResource(Res.string.settings_posters_reset)
    val sReset = stringResource(Res.string.settings_redesign_reset)
    val sDepth = stringResource(Res.string.settings_posters_section_depth)
    val sDepthDescription = stringResource(Res.string.settings_card_depth_description)
    val sDepthToggle = stringResource(Res.string.settings_posters_depth_effect)
    val sEdge = stringResource(Res.string.settings_card_depth_edge)
    val sSheen = stringResource(Res.string.settings_card_depth_sheen)
    val sCoverage = stringResource(Res.string.settings_card_depth_edge_coverage)
    val sApplyTo = stringResource(Res.string.settings_card_depth_apply_to)
    val sFineTune = stringResource(Res.string.settings_card_depth_fine_tune)
    val sFineTuneDescription = stringResource(Res.string.settings_posters_fine_tune_description)
    val sResetDepth = stringResource(Res.string.settings_posters_reset_depth)
    val sHover = stringResource(Res.string.settings_posters_section_hover)
    val sHoverPreview = stringResource(Res.string.settings_posters_hover_preview)
    val sHoverPreviewDescription = stringResource(Res.string.settings_hover_preview_enabled_description)
    val sOnHover = stringResource(Res.string.settings_posters_on_hover)
    val sDelay = stringResource(Res.string.settings_posters_open_delay)
    val sDelayDescription = stringResource(Res.string.settings_hover_preview_delay_description)
    val sTrailers = stringResource(Res.string.settings_posters_hover_trailers)
    val sTrailersDescription = stringResource(Res.string.settings_hover_preview_trailer_enabled_description)
    val sSound = stringResource(Res.string.settings_posters_hover_sound)
    val sSoundDescription = stringResource(Res.string.settings_hover_preview_trailer_sound_enabled_description)
    val sStart = stringResource(Res.string.settings_posters_trailer_start)
    val sStartDescription = stringResource(Res.string.settings_hover_preview_trailer_start_time_description)
    val sCustom = stringResource(Res.string.settings_posters_section_custom)
    val sCustomSource = stringResource(Res.string.settings_posters_custom_source)
    val sCustomDescription = stringResource(Res.string.settings_custom_poster_description)
    val sCustomPlaceholder = stringResource(Res.string.settings_custom_poster_placeholder)
    val sCustomActive = stringResource(Res.string.settings_custom_poster_active)
    val sSave = stringResource(Res.string.settings_custom_poster_save)
    val sClear = stringResource(Res.string.settings_custom_poster_clear)
    val sUseOn = stringResource(Res.string.settings_posters_custom_use_on)
    val sOff = stringResource(Res.string.settings_overview_off)

    val sections = listOf(
        DesktopSettingsSection("posters", sPosters) {
            SettingsRow(sWidth, first = true) {
                SettingsDropdown(
                    label = widthOptions.firstOrNull { it.value == poster.widthDp }?.label ?: dp(poster.widthDp),
                    options = widthOptions, selected = poster.widthDp,
                    onSelect = PosterCardStyleRepository::setWidthDp, tag = "posters_width",
                )
            }
            SettingsRow(sCorners) {
                SettingsDropdown(
                    label = radiusOptions.firstOrNull { it.value == poster.cornerRadiusDp }?.label ?: dp(poster.cornerRadiusDp),
                    options = radiusOptions, selected = poster.cornerRadiusDp,
                    onSelect = PosterCardStyleRepository::setCornerRadiusDp, tag = "posters_corners",
                )
            }
            SettingsToggleRow(sTitles, !poster.hideLabelsEnabled, { PosterCardStyleRepository.setHideLabelsEnabled(!it) }, tag = "posters_titles")
            SettingsToggleRow(sLandscape, poster.catalogLandscapeModeEnabled, PosterCardStyleRepository::setCatalogLandscapeModeEnabled, description = sLandscapeDescription)
            SettingsToggleRow(sLogo, poster.alwaysShowLandscapeClearlogo, PosterCardStyleRepository::setAlwaysShowLandscapeClearlogo, description = sLogoDescription)
            SettingsRow(sArtwork) {
                SettingsSegmented(
                    options = artworkLabels.keys.toList(), selected = poster.animatedArtworkMode,
                    label = { artworkLabels.getValue(it) }, onSelect = PosterCardStyleRepository::setAnimatedArtworkMode,
                    tag = "posters_artwork",
                )
            }
            SettingsRow(sResetPosters) { SettingsButton(sReset, PosterCardStyleRepository::resetToDefaults, tag = "posters_reset") }
        },
        DesktopSettingsSection("depth", sDepth, description = sDepthDescription) {
            SettingsToggleRow(sDepthToggle, depth.enabled, CardDepthStyleRepository::setEnabled, first = true, tag = "posters_depth")
            SettingsDependentRows(depth.enabled) {
                SettingsRow(sEdge) {
                    SettingsSegmented(edgeLabels.keys.toList(), depth.edgeStrength, { edgeLabels.getValue(it) }, CardDepthStyleRepository::setEdgeStrength, tag = "posters_edge")
                }
                SettingsRow(sSheen) {
                    SettingsSegmented(sheenLabels.keys.toList(), depth.sheenStrength, { sheenLabels.getValue(it) }, CardDepthStyleRepository::setSheenStrength, tag = "posters_sheen")
                }
                SettingsRow(sCoverage) {
                    SettingsSegmented(coverageLabels.keys.toList(), depth.edgeCoverage, { coverageLabels.getValue(it) }, CardDepthStyleRepository::setEdgeCoverage, tag = "posters_coverage")
                }
                SettingsRow(sApplyTo) {
                    SettingsToggleChips(
                        options = surfaceLabels.keys.toList(),
                        selected = surfaceLabels.keys.filter { depth.isSurfaceEnabled(it) }.toSet(),
                        label = { surfaceLabels.getValue(it) },
                        onToggle = CardDepthStyleRepository::setSurfaceEnabled,
                        tag = "posters_depth_surface",
                    )
                }
                SettingsRow(sFineTune, description = sFineTuneDescription, onClick = { showFineTune = true }, tag = "posters_fine_tune") {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
                }
                SettingsRow(sResetDepth) { SettingsButton(sReset, CardDepthStyleRepository::resetToDefaults, tag = "posters_reset_depth") }
            }
        },
        DesktopSettingsSection("hover", sHover) {
            SettingsToggleRow(sHoverPreview, poster.hoverPreviewEnabled, PosterCardStyleRepository::setHoverPreviewEnabled, description = sHoverPreviewDescription, first = true, tag = "posters_hover_preview")
            SettingsDependentRows(poster.hoverPreviewEnabled) {
                SettingsRow(sOnHover, description = hoverFooter) {
                    SettingsSegmented(hoverLabels.keys.toList(), poster.hoverStyle, { hoverLabels.getValue(it) }, PosterCardStyleRepository::setHoverStyle, tag = "posters_hover_style")
                }
                // The delay only paces Inline expand: the action strip shows at once.
                SettingsDependentRows(poster.hoverStyle == PosterHoverStyle.InlineExpand) {
                    SettingsRow(sDelay, description = sDelayDescription) {
                        SettingsSlider(
                            value = poster.hoverPreviewOpenDelayMillis,
                            range = MinHoverPreviewOpenDelayMillis..MaxHoverPreviewOpenDelayMillis,
                            step = HoverPreviewOpenDelayStepMillis,
                            valueText = delayText(poster.hoverPreviewOpenDelayMillis),
                            contentDescription = sDelay,
                            onValueChange = PosterCardStyleRepository::setHoverPreviewOpenDelayMillis,
                            tag = "posters_open_delay",
                        )
                    }
                }
                if (trailersInApp) {
                    SettingsToggleRow(sTrailers, poster.hoverPreviewTrailerEnabled, PosterCardStyleRepository::setHoverPreviewTrailerEnabled, description = sTrailersDescription, tag = "posters_hover_trailers")
                    SettingsDependentRows(poster.hoverPreviewTrailerEnabled) {
                        SettingsToggleRow(sSound, poster.hoverPreviewTrailerSoundEnabled, PosterCardStyleRepository::setHoverPreviewTrailerSoundEnabled, description = sSoundDescription)
                        SettingsRow(sStart, description = sStartDescription) {
                            SettingsSlider(
                                value = poster.hoverPreviewTrailerStartSeconds,
                                range = MinHoverPreviewTrailerStartSeconds..MaxHoverPreviewTrailerStartSeconds,
                                step = HoverPreviewTrailerStartStepSeconds,
                                valueText = startText(poster.hoverPreviewTrailerStartSeconds),
                                contentDescription = sStart,
                                onValueChange = PosterCardStyleRepository::setHoverPreviewTrailerStartSeconds,
                            )
                        }
                    }
                }
            }
        },
        DesktopSettingsSection("custom", sCustom) {
            SettingsRow(sCustomSource, description = sCustomDescription, first = true) {
                Text(
                    if (customPattern.isBlank()) sOff else sCustomActive,
                    style = redesignText(13.5.sp, color = RedesignColors.textSecondary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(140.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsTextField(
                    value = draftPattern, onValueChange = { draftPattern = it }, placeholder = sCustomPlaceholder,
                    monospace = true, singleLine = false, modifier = Modifier.weight(1f), tag = "posters_custom_pattern",
                )
                if (draftPattern.trim() != customPattern) {
                    SettingsButton(sSave, { CustomPosterUrlRepository.setPattern(draftPattern) }, tag = "posters_custom_save")
                }
                if (customPattern.isNotBlank()) {
                    SettingsButton(sClear, {
                        draftPattern = ""
                        CustomPosterUrlRepository.clearPattern()
                    }, tag = "posters_custom_clear")
                }
            }
            SettingsDependentRows(customPattern.isNotBlank()) {
                SettingsRow(sUseOn) {
                    SettingsToggleChips(
                        options = screenLabels.keys.toList(),
                        selected = customScreens,
                        label = { screenLabels.getValue(it) },
                        onToggle = CustomPosterUrlRepository::setScreenEnabled,
                        tag = "posters_custom_screen",
                    )
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_posters),
        description = stringResource(Res.string.settings_dest_posters_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = { height ->
            PostersLivePreview(
                widthDp = poster.widthDp,
                cornerDp = poster.cornerRadiusDp,
                showTitles = !poster.hideLabelsEnabled,
                depth = depth.enabled && depth.isSurfaceEnabled(NuvioCardDepthSurface.Posters),
                edge = depth.edgeStrength,
                sheen = depth.sheenStrength,
                hover = poster.hoverPreviewEnabled,
                inline = poster.hoverStyle == PosterHoverStyle.InlineExpand,
                height = height,
                rowTitle = stringResource(Res.string.settings_home_section_continue_watching),
            )
        },
    )

    if (showFineTune) {
        CardDepthFineTuneSheet(
            initialEdgeStrength = depth.edgeStrength,
            initialSheenStrength = depth.sheenStrength,
            initialEdgeCoverage = depth.edgeCoverage,
            onDismiss = { showFineTune = false },
        )
    }
}

/**
 * A row of posters drawn with today's card width and corners (scaled to the preview), titles
 * under them when shown, the depth effect's lit edge and sheen, and the second poster hovered:
 * lifted with the action strip, or widened into a landscape card for Inline expand. Values
 * animate in 200 ms.
 */
@Composable
private fun PostersLivePreview(
    widthDp: Int,
    cornerDp: Int,
    showTitles: Boolean,
    depth: Boolean,
    edge: Int,
    sheen: Int,
    hover: Boolean,
    inline: Boolean,
    height: Dp,
    rowTitle: String,
) {
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    var art by remember { mutableStateOf<List<PosterArt>?>(null) }
    if (art == null) {
        art = progress.entries.sortedByDescending { it.lastUpdatedEpochMs }
            .filter { !it.poster.isNullOrBlank() }.distinctBy { it.parentMetaId }.take(4)
            .map { PosterArt(it.poster, it.background?.takeIf { b -> b.isNotBlank() }, it.title) }
    }
    val posters = art.orEmpty()
    // Cards keep today's width ratio and grow with the preview (0.6 of their size at 270 dp tall).
    val scale = 0.6f * (height / 270.dp).coerceIn(1f, 1.6f)
    val cardWidth by animateDpAsState((widthDp * scale).dp, tween(200), label = "preview_width")
    val corner by animateDpAsState((cornerDp * scale).dp, tween(200), label = "preview_corner")
    val lift by animateDpAsState(if (hover && !inline) (-6).dp else 0.dp, tween(200), label = "preview_lift")
    val hoveredWidth by animateDpAsState(if (hover && inline) cardWidth * 2.67f else cardWidth, tween(200), label = "preview_inline")
    val edgeAlpha by animateFloatAsState(if (depth) edge / 100f else 0f, tween(200), label = "preview_edge")
    val sheenAlpha by animateFloatAsState(if (depth) sheen / 40f else 0f, tween(200), label = "preview_sheen")
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("posters_live_preview")
            .semantics {
                stateDescription = "width=$widthDp corner=$cornerDp titles=$showTitles depth=$depth hover=$hover inline=$inline"
            },
    ) {
        Image(
            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(22.dp),
        )
        Box(Modifier.fillMaxSize().background(Color(0xFF08090B).copy(alpha = 0.55f)))
        Column(Modifier.fillMaxSize().padding(start = 16.dp), verticalArrangement = Arrangement.Center) {
            Text(rowTitle, style = redesignText(12.sp, FontWeight.Bold), modifier = Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                repeat(4) { index ->
                    val hovered = index == 1
                    val w = if (hovered) hoveredWidth else cardWidth
                    val cardShape = RoundedCornerShape(corner)
                    Column(Modifier.width(w).offset(y = if (hovered) lift else 0.dp)) {
                        Box(
                            Modifier.width(w).height(cardWidth * 1.5f)
                                .then(if (hovered && hover) Modifier.shadow(14.dp, cardShape) else Modifier)
                                .clip(cardShape).background(Color.White.copy(alpha = 0.08f))
                                .drawWithContent {
                                    drawContent()
                                    if (sheenAlpha > 0f) {
                                        drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = sheenAlpha), 0.35f to Color.Transparent))
                                    }
                                    if (edgeAlpha > 0f) {
                                        drawRect(Color.White.copy(alpha = edgeAlpha), size = size.copy(height = 1.5.dp.toPx()))
                                    }
                                },
                        ) {
                            // Inline expand widens the poster into a landscape card with the backdrop, as on Home.
                            val expanded = hovered && hover && inline
                            val url = if (expanded) posters.getOrNull(index)?.backdrop ?: posters.getOrNull(index)?.poster else posters.getOrNull(index)?.poster
                            androidx.compose.animation.Crossfade(url, animationSpec = tween(200), label = "preview_inline_art") { shown ->
                                shown?.let {
                                    NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                            if (hovered && hover && !inline) {
                                Row(
                                    Modifier.align(Alignment.BottomCenter).padding(6.dp).fillMaxWidth().height(26.dp)
                                        .clip(RoundedCornerShape(999.dp)).background(Color(0xFF141519).copy(alpha = 0.8f)),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    listOf(Icons.Rounded.PlayArrow, Icons.Rounded.Add, Icons.Rounded.FavoriteBorder).forEach {
                                        Icon(it, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                        if (showTitles) {
                            Text(
                                posters.getOrNull(index)?.title.orEmpty().ifBlank { " " },
                                style = redesignText(10.5.sp, color = RedesignColors.textSecondary),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private class PosterArt(val poster: String?, val backdrop: String?, val title: String)
