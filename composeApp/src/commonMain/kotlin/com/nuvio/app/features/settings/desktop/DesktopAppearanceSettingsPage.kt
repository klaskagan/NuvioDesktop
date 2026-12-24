package com.nuvio.app.features.settings.desktop

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.widthIn
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.CustomThemeColors
import com.nuvio.app.core.ui.DesktopNavigationPreference
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.ThemeColorPalette
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.labelRes
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.membership.MemberAccessRepository
import com.nuvio.app.features.membership.availableAppThemes
import com.nuvio.app.features.settings.AppIconOption
import com.nuvio.app.features.settings.AppIconPlatform
import com.nuvio.app.features.settings.AppIconRepository
import com.nuvio.app.features.settings.AppLanguage
import com.nuvio.app.features.settings.labelResource
import com.nuvio.app.core.ui.NuvioStatusModal
import androidx.compose.animation.core.MutableTransitionState
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.settings_app_icon_confirm_action
import nuvio.composeapp.generated.resources.settings_app_icon_confirm_message
import nuvio.composeapp.generated.resources.settings_app_icon_confirm_title
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.settings.labelResource
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Appearance in the desktop redesign (design doc Pages → Look → "Appearance"). Every row
 * of today's page ([com.nuvio.app.features.settings.appearanceSettingsContent]): the theme colours
 * (Custom opens its editor), Pure black (today's AMOLED Black), the app icon, the app language and
 * arrow-key and controller navigation, beside a Home preview painted in the chosen accent.
 */
@Composable
internal fun DesktopAppearanceSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
) {
    val memberAccess by remember {
        MemberAccessRepository.ensureStarted()
        MemberAccessRepository.access
    }.collectAsStateWithLifecycle()
    val selectedTheme by remember {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.selectedTheme
    }.collectAsStateWithLifecycle()
    val customColors by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()
    val amoled by ThemeSettingsRepository.amoledEnabled.collectAsStateWithLifecycle()
    val language by ThemeSettingsRepository.selectedAppLanguage.collectAsStateWithLifecycle()
    val controllerNavigation by DesktopNavigationPreference.enabled.collectAsStateWithLifecycle()
    val appIcon by remember {
        AppIconRepository.ensureLoaded()
        AppIconRepository.state
    }.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showCustomEditor by remember { mutableStateOf(false) }
    // The Custom theme dialog's colours while it's open, so the live preview repaints behind it.
    var customDraft by remember { mutableStateOf<CustomThemeColors?>(null) }
    val iconPopover = remember { MutableTransitionState(false) }
    var confirmIcon by remember { mutableStateOf<AppIconOption?>(null) }

    val themes = availableAppThemes(memberAccess.entitlements)
    // Every string is resolved here, in the page's own composition (lazy items compose inside scroll handling).
    val themeChoices = themes.map { theme ->
        ThemeChoice(theme, ThemeColors.getColorPalette(theme, customColors), stringResource(theme.labelRes))
    }
    val editCustom = stringResource(Res.string.custom_theme_edit)
    val sTheme = stringResource(Res.string.settings_appearance_theme_section)
    val sApp = stringResource(Res.string.settings_appearance_app_section)
    val sPureBlack = stringResource(Res.string.settings_appearance_pure_black)
    val sPureBlackDescription = stringResource(Res.string.settings_appearance_pure_black_description)
    val sAppIcon = stringResource(Res.string.settings_appearance_app_icon_row)
    val sLanguage = stringResource(Res.string.settings_appearance_language_row)
    val sControllerNavigation = stringResource(Res.string.settings_appearance_controller_navigation)
    val sControllerNavigationDescription = stringResource(Res.string.settings_appearance_controller_navigation_description)
    val appIconLabel = stringResource(appIcon.selected.labelResource)
    val iconFailed = stringResource(Res.string.settings_appearance_app_icon_change_failed)
    val languageOptions = AppLanguage.entries.map { RedesignMenuOption(it, stringResource(it.labelRes)) }
    val languageLabel = languageOptions.firstOrNull { it.value == language }?.label.orEmpty()
    val previewRow = stringResource(Res.string.settings_appearance_preview_row)
    val previewButton = stringResource(Res.string.settings_appearance_preview_button)

    val sections = listOf(
        DesktopSettingsSection("theme", sTheme) {
            ThemeSwatchRow(
                choices = themeChoices,
                selected = selectedTheme,
                editCustomLabel = editCustom,
                onSelect = { theme ->
                    if (theme == AppTheme.CUSTOM) showCustomEditor = true else ThemeSettingsRepository.setTheme(theme)
                },
            )
            SettingsToggleRow(
                sPureBlack, amoled, ThemeSettingsRepository::setAmoled,
                description = sPureBlackDescription, tag = "appearance_pure_black",
            )
        },
        DesktopSettingsSection("app", sApp) {
            if (AppIconPlatform.isSupported) {
                SettingsRow(
                    sAppIcon, first = true, enabled = appIcon.pending == null,
                    description = iconFailed.takeIf { appIcon.changeFailed },
                ) {
                    Box {
                        SettingsValueButton(appIconLabel, {
                            AppIconRepository.clearFailure()
                            iconPopover.targetState = !iconPopover.targetState
                        }, tag = "appearance_app_icon")
                        DesktopAppIconPopover(iconPopover, appIcon) { icon ->
                            iconPopover.targetState = false
                            if (AppIconPlatform.requiresCloseConfirmation) confirmIcon = icon
                            else scope.launch { AppIconRepository.select(icon) }
                        }
                    }
                }
            }
            SettingsRow(sLanguage, first = !AppIconPlatform.isSupported) {
                SettingsDropdown(
                    label = languageLabel,
                    options = languageOptions,
                    selected = language,
                    onSelect = ThemeSettingsRepository::setAppLanguage,
                    tag = "appearance_language",
                )
            }
            SettingsToggleRow(
                sControllerNavigation, controllerNavigation, DesktopNavigationPreference::setEnabled,
                description = sControllerNavigationDescription, tag = "appearance_controller_navigation",
            )
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_appearance),
        description = stringResource(Res.string.settings_dest_appearance_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = { height ->
            HomeLivePreview(
                palette = customDraft?.let { ThemeColors.getColorPalette(AppTheme.CUSTOM, it) }
                    ?: ThemeColors.getColorPalette(selectedTheme, customColors),
                pureBlack = amoled,
                height = height,
                rowTitle = previewRow,
                buttonLabel = previewButton,
            )
        },
    )

    if (showCustomEditor) {
        DesktopCustomThemeDialog(
            initialColors = customColors,
            allowGradient = memberAccess.tier != null,
            onDraft = { customDraft = it },
            onSave = ThemeSettingsRepository::setCustomTheme,
            onDismiss = { showCustomEditor = false },
        )
    }
    NuvioStatusModal(
        title = stringResource(Res.string.settings_app_icon_confirm_title),
        message = confirmIcon?.let { stringResource(Res.string.settings_app_icon_confirm_message, stringResource(it.labelResource)) }.orEmpty(),
        isVisible = confirmIcon != null,
        confirmText = stringResource(Res.string.settings_app_icon_confirm_action),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            val icon = confirmIcon
            confirmIcon = null
            if (icon != null) scope.launch { AppIconRepository.select(icon) }
        },
        onDismiss = { confirmIcon = null },
    )
}

private class ThemeChoice(val theme: AppTheme, val palette: ThemeColorPalette, val label: String)

/**
 * The theme colours as the design draws them: 34 dp circles in the theme's accent (gradients
 * included) with their name below, the selected one ringed and checked. Custom shows a pencil and
 * opens its editor. Wraps onto a second line when the column is narrow.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSwatchRow(
    choices: List<ThemeChoice>,
    selected: AppTheme,
    editCustomLabel: String,
    onSelect: (AppTheme) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { choice ->
            val isSelected = choice.theme == selected
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val focused by interaction.collectIsFocusedAsState()
            val ring by animateColorAsState(
                when {
                    isSelected -> RedesignColors.textPrimary
                    hovered -> Color.White.copy(alpha = 0.35f)
                    else -> Color.Transparent
                },
                tween(160), label = "theme_ring",
            )
            // At least the swatch's usual width, wider when a translated name needs it, so
            // "Smaragdinė" or "Фиолетовый" isn't cut short; the flow row wraps (NUVIO-BUG-98).
            Column(
                Modifier.widthIn(min = 62.dp)
                    .settingsFocusRing(focused, 12.dp)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton) { onSelect(choice.theme) }
                    .semantics {
                        contentDescription = choice.label
                        this.selected = isSelected
                    }
                    .testTag("appearance_theme_${choice.theme.name}")
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(40.dp).border(2.dp, ring, CircleShape).padding(3.dp).clip(CircleShape)
                        .background(choice.palette.accentBrush())
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected || choice.theme == AppTheme.CUSTOM) {
                        Icon(
                            if (isSelected) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = if (isSelected) null else editCustomLabel,
                            tint = choice.palette.onSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    choice.label,
                    style = redesignText(
                        11.5.sp,
                        if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) RedesignColors.textPrimary else RedesignColors.textMuted,
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp).padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/**
 * Home in miniature, painted in the chosen accent: a hero with the newest Continue Watching
 * title's backdrop and logo and a View Details button in the accent, then a row of posters with
 * the focused one ringed in the accent. Pure black swaps the blurred backdrop for black. Each
 * change crossfades in 160 ms.
 */
@Composable
internal fun HomeLivePreview(
    palette: ThemeColorPalette,
    pureBlack: Boolean,
    height: Dp,
    rowTitle: String,
    buttonLabel: String,
    showHero: Boolean = true,
    /** Continue Watching's card look, or null for a plain poster row (Appearance). */
    cw: ContinueWatchingPreviewStyle? = null,
    /** The next shelf's title under the first row (Home page), so Show catalog type shows here too. */
    nextRowTitle: String? = null,
    /** The row's catalog didn't load: error tiles instead of posters (Home page). */
    rowFailed: Boolean = false,
    nextRowFailed: Boolean = false,
) {
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    var art by remember { mutableStateOf<PreviewArt?>(null) }
    if (art == null) {
        val entries = progress.entries.sortedByDescending { it.lastUpdatedEpochMs }
        val hero = entries.firstOrNull { !it.background.isNullOrBlank() }
        art = PreviewArt(
            backdrop = hero?.background,
            logo = hero?.logo?.takeIf { it.isNotBlank() },
            posters = entries.mapNotNull { it.poster?.takeIf { p -> p.isNotBlank() } }.distinct().take(5),
            cards = entries.distinctBy { it.parentMetaId }.take(5).map { entry ->
                PreviewCard(
                    title = entry.title,
                    episode = localizedSeasonEpisodeCode(entry.seasonNumber, entry.episodeNumber).takeIf { entry.seasonNumber != null },
                    poster = entry.poster?.takeIf { it.isNotBlank() },
                    backdrop = entry.background?.takeIf { it.isNotBlank() },
                    still = entry.episodeThumbnail?.takeIf { it.isNotBlank() },
                    progress = entry.progressPercent?.div(100f)
                        ?: if (entry.durationMs > 0) (entry.lastPositionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0.4f,
                )
            },
        )
    }
    val shown = art ?: PreviewArt(null, null, emptyList(), emptyList())
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("appearance_live_preview")
            .semantics {
                stateDescription = "accent=${palette.secondary.value} pureBlack=$pureBlack hero=$showHero row=$rowTitle " +
                    "cw=${cw?.style} thumbnails=${cw?.thumbnails} blur=${cw?.blur} next=$nextRowTitle failed=$rowFailed,$nextRowFailed"
            },
    ) {
        Crossfade(pureBlack, animationSpec = tween(160), label = "preview_backdrop") { black ->
            if (black) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else {
                Box(Modifier.fillMaxSize()) {
                    PreviewBackdrop(shown.backdrop, Modifier.fillMaxSize().blur(22.dp))
                    Box(Modifier.fillMaxSize().background(Color(0xFF08090B).copy(alpha = 0.55f)))
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            AnimatedVisibility(showHero, enter = expandVertically(tween(200)) + fadeIn(tween(200)), exit = shrinkVertically(tween(200)) + fadeOut(tween(160))) {
            Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(height * 0.45f).clip(RoundedCornerShape(12.dp))) {
                PreviewBackdrop(shown.backdrop, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.7f to Color.Transparent)))
                shown.logo?.let { logo ->
                    NuvioAsyncImage(
                        model = logo, contentDescription = null, contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp, bottom = 18.dp).width(120.dp).height(36.dp),
                    )
                }
                Crossfade(palette, animationSpec = tween(160), label = "preview_button", modifier = Modifier.align(Alignment.BottomStart)) { p ->
                    Box(
                        Modifier.padding(12.dp).clip(RoundedCornerShape(999.dp)).background(p.accentBrush())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(buttonLabel, style = redesignText(10.5.sp, FontWeight.SemiBold, color = p.onSecondary))
                    }
                }
            }
            }
            Crossfade(rowTitle, animationSpec = tween(160), label = "preview_row_title") { title ->
                Text(title, style = redesignText(11.5.sp, FontWeight.Bold), modifier = Modifier.padding(bottom = 8.dp))
            }
            Crossfade(cw to rowFailed, animationSpec = tween(200), label = "preview_cw_style") { (look, failed) ->
                if (failed) {
                    FailedPosterRow()
                } else if (look == null || look.style == ContinueWatchingSectionStyle.Poster) {
                    PosterRow(shown, palette, progress = look != null)
                } else {
                    CardRow(shown.cards, look, palette)
                }
            }
            if (nextRowTitle != null) {
                Crossfade(nextRowTitle, animationSpec = tween(160), label = "preview_next_row") { title ->
                    Text(title, maxLines = 1, style = redesignText(11.5.sp, FontWeight.Bold), modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                }
                // The row runs past the preview's edge: keep it hanging from its title, not centred on what fits.
                Crossfade(
                    nextRowFailed, animationSpec = tween(200), label = "preview_next_row_state",
                    modifier = Modifier.wrapContentHeight(Alignment.Top, unbounded = true),
                ) { failed ->
                    if (failed) {
                        FailedPosterRow()
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            repeat(5) { Box(Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f))) }
                        }
                    }
                }
            }
        }
    }
}

/** A row whose catalog didn't load: dashed tiles in the notice color (design "Error: Home catalogs"). */
@Composable
private fun FailedPosterRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(5) {
            Box(
                Modifier.weight(1f).aspectRatio(2f / 3f).drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawRoundRect(
                        color = SettingsNoticeColor.copy(alpha = 0.5f),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                    )
                },
                contentAlignment = Alignment.Center,
            ) {
                Text("!", style = redesignText(15.sp, FontWeight.Medium, SettingsNoticeColor))
            }
        }
    }
}

/** What the Home preview's Continue Watching row draws (Home page): style, episode stills and blur. */
internal data class ContinueWatchingPreviewStyle(
    val style: ContinueWatchingSectionStyle,
    val thumbnails: Boolean,
    val blur: Boolean,
)

@Composable
private fun PosterRow(shown: PreviewArt, palette: ThemeColorPalette, progress: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(5) { index ->
            val poster = shown.posters.getOrNull(index)
            val focused = index == 1
            val ring by animateColorAsState(if (focused) palette.focusRing else Color.Transparent, tween(160), label = "preview_ring")
            Box(
                Modifier.weight(1f).aspectRatio(2f / 3f).border(2.dp, ring, RoundedCornerShape(10.dp)).padding(3.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
            ) {
                poster?.let {
                    NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                if (progress) {
                    PreviewProgress(shown.cards.getOrNull(index)?.progress ?: 0.4f, Modifier.align(Alignment.BottomCenter).padding(5.dp))
                }
            }
        }
    }
}

/**
 * Continue Watching as landscape cards: Card is the still with the title over it, Wide is the
 * still beside the title, episode and progress. The still is the episode thumbnail when episode
 * thumbnails are on (else the backdrop), and the second card's is blurred when Blur unwatched is on.
 */
@Composable
private fun CardRow(cards: List<PreviewCard>, look: ContinueWatchingPreviewStyle, palette: ThemeColorPalette) {
    val wide = look.style == ContinueWatchingSectionStyle.Wide
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        repeat(if (wide) 2 else 3) { index ->
            val card = cards.getOrNull(index)
            val image = if (look.thumbnails) card?.still ?: card?.backdrop else card?.backdrop
            val blurred = look.blur && look.thumbnails && index == 1
            val focused = index == 0
            val ring by animateColorAsState(if (focused) palette.focusRing else Color.Transparent, tween(160), label = "preview_card_ring")
            val shape = RoundedCornerShape(8.dp)
            Box(
                Modifier.weight(1f).border(2.dp, ring, RoundedCornerShape(10.dp)).padding(3.dp)
                    .clip(shape).background(Color.White.copy(alpha = 0.08f)),
            ) {
                if (wide) {
                    Row(Modifier.fillMaxWidth().height(58.dp)) {
                        Box(Modifier.width(78.dp).fillMaxSize()) { PreviewStill(image, blurred) }
                        Column(Modifier.weight(1f).padding(horizontal = 7.dp, vertical = 6.dp)) {
                            Text(card?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = redesignText(10.sp, FontWeight.SemiBold))
                            card?.episode?.let { Text(it, maxLines = 1, style = redesignText(9.sp, color = RedesignColors.textMuted)) }
                            Box(Modifier.weight(1f))
                            PreviewProgress(card?.progress ?: 0.4f, Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        PreviewStill(image, blurred)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                        Column(Modifier.align(Alignment.BottomStart).padding(start = 6.dp, end = 6.dp, bottom = 7.dp)) {
                            card?.episode?.let { Text(it, maxLines = 1, style = redesignText(8.5.sp, color = Color.White.copy(alpha = 0.7f))) }
                            Text(card?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = redesignText(9.5.sp, FontWeight.SemiBold))
                        }
                        PreviewProgress(card?.progress ?: 0.4f, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 5.dp, vertical = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewStill(url: String?, blurred: Boolean) {
    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f))) {
        url?.let {
            NuvioAsyncImage(
                model = it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (blurred) Modifier.blur(6.dp) else Modifier),
            )
        }
    }
}

@Composable
private fun PreviewProgress(progress: Float, modifier: Modifier) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0.05f, 1f)).height(3.dp).background(Color.White))
    }
}

private class PreviewCard(
    val title: String,
    val episode: String?,
    val poster: String?,
    val backdrop: String?,
    val still: String?,
    val progress: Float,
)

private class PreviewArt(val backdrop: String?, val logo: String?, val posters: List<String>, val cards: List<PreviewCard>)

@Composable
private fun PreviewBackdrop(url: String?, modifier: Modifier) {
    Box(modifier) {
        Image(
            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
        url?.let {
            NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
