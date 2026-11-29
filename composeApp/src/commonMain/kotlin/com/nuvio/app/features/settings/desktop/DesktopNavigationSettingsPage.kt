package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
import com.nuvio.app.core.ui.NavTransitionStyle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.core.ui.TopBarBackground
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.NavBarStyle
import com.nuvio.app.features.settings.ThemeSettingsRepository
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Navigation & background in the desktop redesign (design doc Pages → Look →
 * "Navigation & background"). Every desktop row of today's Layout page: where navigation sits,
 * its style, the top bar background, the backdrop behind pages and the page transition. The style
 * row is named after the bar in use (Sidebar style or Top bar style), as today.
 */
@Composable
internal fun DesktopNavigationSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
) {
    val layout by remember { ThemeSettingsRepository.ensureLoaded(); ThemeSettingsRepository.desktopNavigationLayout }.collectAsStateWithLifecycle()
    val style by ThemeSettingsRepository.navBarStyle.collectAsStateWithLifecycle()
    val topBar by ThemeSettingsRepository.topBarBackground.collectAsStateWithLifecycle()
    val backdrop by ThemeSettingsRepository.shellBackdrop.collectAsStateWithLifecycle()
    val transition by ThemeSettingsRepository.pageTransition.collectAsStateWithLifecycle()
    val theme by ThemeSettingsRepository.selectedTheme.collectAsStateWithLifecycle()
    val customColors by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()

    val layoutLabels = DesktopNavigationLayout.entries.associateWith { stringResource(it.labelRes) }
    // Desktop offers three bar styles (Classic is a phone tab bar).
    val styleLabels = listOf(NavBarStyle.ADAPTIVE, NavBarStyle.EXPANDED, NavBarStyle.COMPACT).associateWith { stringResource(it.labelRes) }
    val topBarOptions = TopBarBackground.entries.map { RedesignMenuOption(it, stringResource(it.labelRes)) }
    val backdropLabels = ShellBackdropMode.entries.associateWith { stringResource(it.labelRes) }
    val transitionLabels = NavTransitionStyle.entries.associateWith { stringResource(it.labelRes) }
    val sNavigation = stringResource(Res.string.settings_navigation_section_navigation)
    val sLayout = stringResource(Res.string.settings_navigation_layout)
    val sStyle = stringResource(
        if (layout == DesktopNavigationLayout.Sidebar) Res.string.settings_navigation_sidebar_style else Res.string.settings_navigation_top_bar_style,
    )
    val sTopBar = stringResource(Res.string.settings_navigation_top_bar_background)
    val sBackground = stringResource(Res.string.settings_navigation_section_background)
    val sBackdrop = stringResource(Res.string.settings_navigation_backdrop)
    val sBackdropDescription = stringResource(Res.string.settings_navigation_backdrop_description)
    val sTransition = stringResource(Res.string.settings_navigation_page_transitions)

    val sections = listOf(
        DesktopSettingsSection("navigation", sNavigation) {
            SettingsRow(sLayout, first = true) {
                SettingsSegmented(layoutLabels.keys.toList(), layout, { layoutLabels.getValue(it) }, ThemeSettingsRepository::setDesktopNavigationLayout, tag = "navigation_layout")
            }
            SettingsRow(sStyle) {
                SettingsSegmented(styleLabels.keys.toList(), style, { styleLabels.getValue(it) }, ThemeSettingsRepository::setNavBarStyle, tag = "navigation_style")
            }
            SettingsRow(sTopBar) {
                SettingsDropdown(
                    label = topBarOptions.first { it.value == topBar }.label,
                    options = topBarOptions, selected = topBar,
                    onSelect = ThemeSettingsRepository::setTopBarBackground, tag = "navigation_top_bar_background",
                )
            }
        },
        DesktopSettingsSection("background", sBackground) {
            SettingsRow(sBackdrop, description = sBackdropDescription, first = true) {
                SettingsSegmented(backdropLabels.keys.toList(), backdrop, { backdropLabels.getValue(it) }, ThemeSettingsRepository::setShellBackdrop, tag = "navigation_backdrop")
            }
            SettingsRow(sTransition) {
                SettingsSegmented(transitionLabels.keys.toList(), transition, { transitionLabels.getValue(it) }, ThemeSettingsRepository::setPageTransition, tag = "navigation_transition")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_navigation),
        description = stringResource(Res.string.settings_dest_navigation_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = { height ->
            NavigationLivePreview(
                sidebar = layout == DesktopNavigationLayout.Sidebar,
                frosted = topBar == TopBarBackground.Frosted || topBar == TopBarBackground.Translucent,
                backdrop = backdrop,
                accent = ThemeColors.getColorPalette(theme, customColors).secondary,
                tabs = listOf(stringResource(Res.string.home_tab_for_you), stringResource(Res.string.home_tab_movies), stringResource(Res.string.home_tab_shows)),
                height = height,
            )
        },
    )
}

/**
 * Home's chrome in miniature: the top bar (frosted or solid) or the sidebar, over the backdrop the
 * page would have (blurred artwork, the theme mesh, or plain), with a hero and a poster row.
 */
@Composable
private fun NavigationLivePreview(
    sidebar: Boolean,
    frosted: Boolean,
    backdrop: ShellBackdropMode,
    accent: Color,
    tabs: List<String>,
    height: Dp,
) {
    val shape = RoundedCornerShape(16.dp)
    val barFill by animateColorAsState(
        if (frosted) Color(0xFF141519).copy(alpha = 0.6f) else Color(0xFF0B0C0E),
        tween(200), label = "nav_preview_bar",
    )
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("navigation_live_preview")
            .semantics { stateDescription = "sidebar=$sidebar frosted=$frosted backdrop=$backdrop" },
    ) {
        Crossfade(backdrop, animationSpec = tween(200), label = "nav_preview_backdrop") { mode ->
            when (mode) {
                ShellBackdropMode.Ambient -> Box(Modifier.fillMaxSize()) {
                    Image(
                        painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(22.dp),
                    )
                    Box(Modifier.fillMaxSize().background(Color(0xFF08090B).copy(alpha = 0.4f)))
                }
                ShellBackdropMode.Mesh -> Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color(0xFF0B0C0E)), radius = 600f),
                    ),
                )
                ShellBackdropMode.Solid -> Box(Modifier.fillMaxSize().background(Color(0xFF0D0D0D)))
            }
        }
        Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnimatedVisibility(sidebar, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                Column(
                    Modifier.width(64.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(barFill).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    tabs.forEachIndexed { index, tab -> NavLabel(tab, index == 0) }
                }
            }
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimatedVisibility(!sidebar, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                    Row(
                        Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(999.dp)).background(barFill).padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        tabs.forEachIndexed { index, tab -> NavLabel(tab, index == 0) }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(height * 0.38f).clip(RoundedCornerShape(12.dp)),
                ) {
                    Image(
                        painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(6) {
                        Box(Modifier.width(34.dp).height(51.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.10f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun NavLabel(text: String, selected: Boolean) {
    Text(
        text, maxLines = 1,
        style = redesignText(10.5.sp, if (selected) FontWeight.Bold else FontWeight.Medium, if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary),
    )
}
