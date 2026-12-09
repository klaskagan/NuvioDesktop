package com.nuvio.app.features.settings.desktop

import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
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
import com.nuvio.app.features.settings.SettingsBackground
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
    val showFavorites = com.nuvio.app.features.favorites.LocalFavoritesAvailable.current
    val showHistory = com.nuvio.app.features.history.LocalHistorySource.current != null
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
    val settingsBackground by ThemeSettingsRepository.settingsBackground.collectAsStateWithLifecycle()
    val settingsBackgroundLabels = SettingsBackground.entries.associateWith { stringResource(it.labelRes) }
    val sSettingsBackground = stringResource(Res.string.settings_background_row)
    val sSettingsBackgroundDescription = stringResource(Res.string.settings_background_row_description)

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
            SettingsRow(sSettingsBackground, description = sSettingsBackgroundDescription) {
                SettingsSegmented(
                    settingsBackgroundLabels.keys.toList(), settingsBackground, { settingsBackgroundLabels.getValue(it) },
                    ThemeSettingsRepository::setSettingsBackground, tag = "navigation_settings_background",
                )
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
                bar = when (topBar) {
                    TopBarBackground.Frosted, TopBarBackground.Translucent -> PreviewBar.Frosted
                    TopBarBackground.Tinted -> PreviewBar.Tinted
                    TopBarBackground.AlwaysSolid -> PreviewBar.Solid
                    // Solid when scrolled: clear at the top of a page, where the preview sits.
                    TopBarBackground.Solid -> PreviewBar.Clear
                },
                backdrop = backdrop,
                accent = ThemeColors.getColorPalette(theme, customColors).secondary,
                compact = style == NavBarStyle.COMPACT,
                tabs = listOf(
                    stringResource(Res.string.home_tab_for_you), stringResource(Res.string.home_tab_movies),
                    stringResource(Res.string.home_tab_shows), stringResource(Res.string.home_tab_my_lists),
                ),
                // As the shell draws them: Home and Settings only in the sidebar (the top bar has Home's tabs and the avatar).
                // Favorites and History show only when the real sidebar has them (NUVIO-BUG-84).
                sidebarItems = buildList {
                    add(Icons.Rounded.Home to stringResource(Res.string.settings_navigation_preview_home))
                    add(Icons.Rounded.Search to stringResource(Res.string.settings_navigation_preview_search))
                    add(Icons.Rounded.VideoLibrary to stringResource(Res.string.settings_navigation_preview_library))
                    if (showFavorites) add(Icons.Rounded.FavoriteBorder to stringResource(Res.string.settings_navigation_preview_favorites))
                    add(Icons.Rounded.CalendarMonth to stringResource(Res.string.settings_navigation_preview_calendar))
                    if (showHistory) add(Icons.Rounded.History to stringResource(Res.string.settings_navigation_preview_history))
                    add(Icons.Rounded.Settings to stringResource(Res.string.settings_navigation_preview_settings))
                },
                height = height,
            )
        },
    )
}

internal enum class PreviewBar { Clear, Frosted, Tinted, Solid }

/**
 * Home's chrome in miniature, laid out like the shell: with the top bar, Home's tabs sit at its
 * left and Search, Library, Favorites, Calendar and History at its right. With the sidebar, the
 * sidebar lists every section and the tabs sit on the page. Labels show unless the style is
 * Always compact. The bar is clear, frosted, tinted or solid as set, over the backdrop the page
 * would have (blurred artwork, the theme glow, or plain), above a hero and two shelves.
 */
@Composable
private fun NavigationLivePreview(
    sidebar: Boolean,
    bar: PreviewBar,
    backdrop: ShellBackdropMode,
    accent: Color,
    compact: Boolean,
    tabs: List<String>,
    sidebarItems: List<Pair<ImageVector, String>>,
    height: Dp,
) {
    val shape = RoundedCornerShape(16.dp)
    val barFill by animateColorAsState(
        when (bar) {
            PreviewBar.Clear -> Color.Transparent
            PreviewBar.Frosted -> Color(0xFF141519).copy(alpha = 0.6f)
            PreviewBar.Tinted -> Color(0xFF3A2E24)
            PreviewBar.Solid -> Color(0xFF0B0C0E)
        },
        tween(200), label = "nav_preview_bar",
    )
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("navigation_live_preview")
            .semantics { stateDescription = "sidebar=$sidebar compact=$compact bar=$bar backdrop=$backdrop" },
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
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(!sidebar, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                Row(
                    Modifier.fillMaxWidth().height(30.dp).background(barFill).padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab -> NavLabel(tab, index == 0) }
                    Box(Modifier.weight(1f))
                    // Search … History, then the profile avatar that opens Settings.
                    // Labels are drawn as short bars here: real text would not fit a miniature this wide.
                    sidebarItems.drop(1).dropLast(1).forEach { (icon, _) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(icon, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(11.dp))
                            AnimatedVisibility(!compact, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                                Box(Modifier.width(16.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(RedesignColors.textSecondary.copy(alpha = 0.6f)))
                            }
                        }
                    }
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(999.dp)).background(accent.copy(alpha = 0.8f)))
                }
            }
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimatedVisibility(sidebar, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                    Column(
                        Modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(barFill).padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    ) {
                        sidebarItems.forEachIndexed { index, (icon, label) -> NavDestination(icon, label, index == 0, showLabel = !compact) }
                    }
                }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sidebar) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            tabs.forEachIndexed { index, tab -> NavLabel(tab, index == 0) }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(height * 0.38f).clip(RoundedCornerShape(12.dp))) {
                        Image(
                            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // Two poster rows fill the rest, as Home's shelves would.
                    repeat(2) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.width(70.dp).height(6.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.45f)))
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                repeat(7) {
                                    Box(Modifier.width(34.dp).height(51.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.10f)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavDestination(icon: ImageVector, label: String, selected: Boolean, showLabel: Boolean) {
    val tint = if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
        if (showLabel) NavLabel(label, selected, small = true)
    }
}

@Composable
private fun NavLabel(text: String, selected: Boolean, small: Boolean = false) {
    Text(
        text, maxLines = 1, softWrap = false,
        style = redesignText(if (small) 8.5.sp else 10.5.sp, if (selected) FontWeight.Bold else FontWeight.Medium, if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary),
    )
}
