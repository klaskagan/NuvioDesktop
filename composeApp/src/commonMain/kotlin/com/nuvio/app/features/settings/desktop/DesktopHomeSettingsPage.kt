package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.nameOrHost
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.HomeHeroSourceCandidate
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.heroSourceId
import com.nuvio.app.features.home.homeMediaTab
import com.nuvio.app.features.home.resolveTabHeroSourceKeys
import com.nuvio.app.features.settings.HomescreenCatalogList
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.settings.descriptionRes
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.watchprogress.ContinueWatchingClickAction
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.ContinueWatchingSortMode
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Home in the desktop redesign (design doc Pages → Look → "Home"). One page replaces
 * today's Home Layout and Continue Watching pages and keeps every row of both: the hero and its
 * per-tab catalogs (expanding in place), every Continue Watching option, and the rows. Catalogs
 * and collections opens today's list (drag to reorder, rename, row style, show or hide) as a
 * sub-page with Back, so the rail and the live preview stay.
 */
@Composable
internal fun DesktopHomeSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    catalogsLoading: Boolean,
    catalogsError: String?,
    onCollectionsClick: () -> Unit,
) {
    val addons by AddonRepository.uiState.collectAsStateWithLifecycle()
    val home by remember { HomeCatalogSettingsRepository.snapshot(); HomeCatalogSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val cw by remember { ContinueWatchingPreferencesRepository.ensureLoaded(); ContinueWatchingPreferencesRepository.uiState }.collectAsStateWithLifecycle()
    val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
    val theme by remember { ThemeSettingsRepository.ensureLoaded(); ThemeSettingsRepository.selectedTheme }.collectAsStateWithLifecycle()
    val customColors by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()
    val amoled by ThemeSettingsRepository.amoledEnabled.collectAsStateWithLifecycle()
    var editingCatalogs by rememberSaveable { mutableStateOf(false) }

    val items = home.items
    val visibleCount = items.count { it.enabled }
    val cwTitle = stringResource(Res.string.settings_home_section_continue_watching)
    // A catalog row's title as Home draws it: its own name, or the name with " - Movie" when Show catalog type is on.
    fun HomeCatalogSettingsItem.homeTitle(): String = customTitle.ifBlank {
        if (home.showCatalogType || mediaType.isBlank() || " - " !in defaultTitle) defaultTitle else defaultTitle.substringBeforeLast(" - ")
    }
    // An asked again addon keeps its place in the error row until it answers.
    val rows by HomeRepository.uiState.collectAsStateWithLifecycle()
    val asked = addons.addons
    var silentUrls by remember { mutableStateOf(emptySet<String>()) }
    val silentNow = remember(asked, silentUrls) {
        asked.filter { it.enabled && it.manifest == null && (!it.errorMessage.isNullOrBlank() || it.isRefreshing && it.manifestUrl in silentUrls) }
            .mapTo(mutableSetOf()) { it.manifestUrl }
    }
    SideEffect { if (silentUrls != silentNow) silentUrls = silentNow }
    val silent = asked.filter { it.manifestUrl in silentNow }
    val failure = homeCatalogsFailure(silent, rows.failedCatalogKeys, items, rowsLoading = rows.isLoading)

    val catalogRows = items.filter { it.enabled }
    // The preview's rows: Home's order, with a row that failed always in view.
    val previewRows = catalogRows.map { PreviewRow(it.homeTitle(), it.key in failure?.failedKeys.orEmpty()) } +
        silent.map { PreviewRow(it.nameOrHost, failed = true) }
    val shownRows = previewRowsShown(previewRows, count = if (cw.isVisible) 1 else 2)
    val firstRow = shownRows.firstOrNull()?.title.orEmpty()
    val preview: @Composable (Dp) -> Unit = { height ->
        HomeLivePreview(
            palette = ThemeColors.getColorPalette(theme, customColors),
            pureBlack = amoled,
            height = height,
            rowTitle = if (cw.isVisible || firstRow.isBlank()) cwTitle else firstRow,
            buttonLabel = stringResource(Res.string.settings_appearance_preview_button),
            showHero = home.heroEnabled,
            cw = if (cw.isVisible) ContinueWatchingPreviewStyle(cw.style, cw.useEpisodeThumbnails, cw.blurNextUp) else null,
            nextRowTitle = (if (cw.isVisible) shownRows.firstOrNull() else shownRows.getOrNull(1))?.title,
            rowFailed = !cw.isVisible && shownRows.firstOrNull()?.failed == true,
            nextRowFailed = (if (cw.isVisible) shownRows.firstOrNull() else shownRows.getOrNull(1))?.failed == true,
        )
    }

    AnimatedContent(
        targetState = editingCatalogs,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "home_settings_editor",
    ) { editing ->
        if (editing) {
            HomeCatalogsEditor(
                items = items,
                visibleCount = visibleCount,
                topInset = topInset,
                onBack = { editingCatalogs = false },
                preview = preview,
            )
        } else {
            HomeSettingsBody(
                eyebrow = eyebrow,
                topInset = topInset,
                scrollToTopRequests = scrollToTopRequests,
                heroEnabled = home.heroEnabled,
                showCatalogType = home.showCatalogType,
                hideUnreleased = home.hideUnreleasedContent,
                heroTabSources = home.heroTabSources,
                items = items,
                visibleCount = visibleCount,
                collectionCount = collections.size,
                catalogsLoading = catalogsLoading,
                catalogsError = catalogsError,
                failure = failure,
                cwVisible = cw.isVisible,
                cwStyle = cw.style,
                cwClickAction = cw.clickAction,
                cwSortMode = cw.sortMode,
                cwThumbnails = cw.useEpisodeThumbnails,
                cwUnaired = cw.showUnairedNextUp,
                cwFurthest = cw.upNextFromFurthestEpisode,
                cwBlur = cw.blurNextUp,
                cwResumePrompt = cw.showResumePromptOnLaunch,
                onEditCatalogs = { editingCatalogs = true },
                onCollectionsClick = onCollectionsClick,
                preview = preview,
            )
        }
    }
}

@Composable
private fun HomeSettingsBody(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    heroEnabled: Boolean,
    showCatalogType: Boolean,
    hideUnreleased: Boolean,
    heroTabSources: Map<String, Set<String>>,
    items: List<HomeCatalogSettingsItem>,
    visibleCount: Int,
    collectionCount: Int,
    catalogsLoading: Boolean,
    catalogsError: String?,
    failure: HomeCatalogsFailure?,
    cwVisible: Boolean,
    cwStyle: ContinueWatchingSectionStyle,
    cwClickAction: ContinueWatchingClickAction,
    cwSortMode: ContinueWatchingSortMode,
    cwThumbnails: Boolean,
    cwUnaired: Boolean,
    cwFurthest: Boolean,
    cwBlur: Boolean,
    cwResumePrompt: Boolean,
    onEditCatalogs: () -> Unit,
    onCollectionsClick: () -> Unit,
    preview: @Composable (Dp) -> Unit,
) {
    var heroCatalogsOpen by rememberSaveable { mutableStateOf(false) }
    var heroTab by rememberSaveable { mutableStateOf(HomeTab.ForYou) }
    val limit = HomeCatalogSettingsRepository.HERO_SOURCE_SELECTION_LIMIT
    val heroCandidates = items.filter { !it.isCollection && it.supportsHero }
    val forYouCount = heroCandidates.count { it.heroSourceEnabled }

    // Every string is resolved here, in the page's own composition (lazy items compose inside scroll handling).
    val sHero = stringResource(Res.string.settings_home_section_hero)
    val sShowHero = stringResource(Res.string.settings_home_show_hero)
    val sShowHeroDescription = stringResource(Res.string.settings_homescreen_show_hero_description)
    val sHeroCatalogs = stringResource(Res.string.settings_home_hero_catalogs)
    val sHeroCatalogsDescription = stringResource(Res.string.settings_home_hero_catalogs_description)
    val sHeroCount = stringResource(Res.string.settings_homescreen_selected_count, forYouCount, limit)
    val tabLabels = listOf(HomeTab.ForYou, HomeTab.Movies, HomeTab.Shows).associateWith { stringResource(it.labelRes) }
    val limitPattern = stringResource(Res.string.settings_homescreen_limit_reached, "\u0000", limit)
    val automaticPattern = stringResource(Res.string.settings_homescreen_hero_automatic, "\u0000")
    val noSources = stringResource(Res.string.settings_homescreen_no_sources_selected)

    val sCw = stringResource(Res.string.settings_home_section_continue_watching)
    val sShowCw = stringResource(Res.string.settings_home_show_continue_watching)
    val sShowCwDescription = stringResource(Res.string.settings_continue_watching_show_description)
    val sCardStyle = stringResource(Res.string.settings_home_cw_card_style)
    val styleLabels = ContinueWatchingSectionStyle.entries.associateWith { stringResource(it.labelRes) }
    val sStyleDescription = stringResource(cwStyle.descriptionRes)
    val sOnSelect = stringResource(Res.string.settings_home_cw_on_select)
    val clickOptions = ContinueWatchingClickAction.entries.map { RedesignMenuOption(it, stringResource(it.labelRes)) }
    val sClickDescription = stringResource(cwClickAction.descriptionRes)
    val sSort = stringResource(Res.string.settings_home_cw_sort)
    val sortOptions = listOf(
        RedesignMenuOption(ContinueWatchingSortMode.DEFAULT, stringResource(Res.string.settings_continue_watching_sort_mode_default)),
        RedesignMenuOption(ContinueWatchingSortMode.STREAMING_STYLE, stringResource(Res.string.settings_continue_watching_sort_mode_streaming)),
        RedesignMenuOption(ContinueWatchingSortMode.SPLIT_UPCOMING, stringResource(Res.string.settings_continue_watching_sort_mode_split_upcoming)),
    )
    val sSortDescription = stringResource(
        when (cwSortMode) {
            ContinueWatchingSortMode.DEFAULT -> Res.string.settings_continue_watching_sort_mode_default_desc
            ContinueWatchingSortMode.STREAMING_STYLE -> Res.string.settings_continue_watching_sort_mode_streaming_desc
            ContinueWatchingSortMode.SPLIT_UPCOMING -> Res.string.settings_continue_watching_sort_mode_split_upcoming_desc
        },
    )
    val sThumbnails = stringResource(Res.string.settings_home_cw_thumbnails)
    val sThumbnailsDescription = stringResource(Res.string.settings_continue_watching_use_episode_thumbnails_description)
    val sUnaired = stringResource(Res.string.settings_home_cw_unaired)
    val sUnairedDescription = stringResource(Res.string.settings_continue_watching_show_unaired_next_up_description)
    val sFurthest = stringResource(Res.string.settings_home_cw_furthest)
    val sFurthestDescription = stringResource(Res.string.settings_continue_watching_up_next_description)
    val sBlur = stringResource(Res.string.settings_home_cw_blur)
    val sBlurDescription = stringResource(Res.string.settings_continue_watching_blur_next_up_description)
    val sResume = stringResource(Res.string.settings_home_cw_resume_prompt)
    val sResumeDescription = stringResource(Res.string.settings_continue_watching_resume_prompt_description)

    val sRows = stringResource(Res.string.settings_home_section_rows)
    val sCatalogs = stringResource(Res.string.settings_home_catalogs)
    val sCatalogsDescription = stringResource(Res.string.settings_home_catalogs_description, visibleCount, items.size)
    val sEdit = stringResource(Res.string.settings_home_edit)
    val sLoadFailed = stringResource(Res.string.settings_homescreen_load_failed_title)
    val sRetry = stringResource(Res.string.action_retry)
    val sEmpty = stringResource(Res.string.settings_homescreen_empty_message)
    // The row keeps its words while it closes after a retry that worked.
    var lastFailure by remember { mutableStateOf(failure) }
    if (failure != null) lastFailure = failure
    val sFailedTitle = lastFailure?.count?.let { pluralStringResource(Res.plurals.settings_state_catalogs_failed, it, it) }
        ?: stringResource(Res.string.settings_state_catalogs_failed_some)
    val sFailedMessage = stringResource(Res.string.settings_state_catalogs_failed_message, lastFailure?.names?.joinToString(", ").orEmpty())
    val sCatalogType = stringResource(Res.string.settings_home_show_catalog_type)
    val sCatalogTypeDescription = stringResource(Res.string.layout_catalog_type_sub)
    val sHideUnreleased = stringResource(Res.string.settings_home_hide_unreleased)
    val sHideUnreleasedDescription = stringResource(Res.string.layout_hide_unreleased_sub)
    val sCollections = stringResource(Res.string.collections_header)
    val sCollectionsDescription = stringResource(Res.string.settings_content_discovery_collections_description)
    val sReset = stringResource(Res.string.settings_home_reset)
    val sResetButton = stringResource(Res.string.settings_redesign_reset)

    val sections = listOf(
        DesktopSettingsSection("hero", sHero) {
            SettingsToggleRow(
                sShowHero, heroEnabled, HomeCatalogSettingsRepository::setHeroEnabled,
                description = sShowHeroDescription, first = true, tag = "home_show_hero",
            )
            SettingsDependentRows(heroEnabled && heroCandidates.isNotEmpty()) {
                SettingsRow(
                    sHeroCatalogs, description = sHeroCatalogsDescription,
                    onClick = { heroCatalogsOpen = !heroCatalogsOpen }, tag = "home_hero_catalogs",
                ) {
                    Text(sHeroCount, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
                    Icon(
                        if (heroCatalogsOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp),
                    )
                }
                SettingsDependentRows(heroCatalogsOpen) {
                    Box(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 10.dp)) {
                        SettingsSegmented(
                            options = tabLabels.keys.toList(),
                            selected = heroTab,
                            label = { tabLabels.getValue(it) },
                            onSelect = { heroTab = it },
                            tag = "home_hero_tab",
                        )
                    }
                    HeroSourceRows(
                        tab = heroTab,
                        candidates = heroCandidates,
                        chosen = heroTabSources[heroTab.heroSourceId].orEmpty(),
                        limit = limit,
                        limitText = { addon -> limitPattern.replace("\u0000", addon) },
                        automaticText = { titles -> automaticPattern.replace("\u0000", titles) },
                        noSources = noSources,
                    )
                }
            }
        },
        DesktopSettingsSection("continue_watching", sCw) {
            SettingsToggleRow(
                sShowCw, cwVisible, ContinueWatchingPreferencesRepository::setVisible,
                description = sShowCwDescription, first = true, tag = "home_show_continue_watching",
            )
            SettingsDependentRows(cwVisible) {
                SettingsRow(sCardStyle, description = sStyleDescription) {
                    SettingsSegmented(
                        options = ContinueWatchingSectionStyle.entries,
                        selected = cwStyle,
                        label = { styleLabels.getValue(it) },
                        onSelect = ContinueWatchingPreferencesRepository::setStyle,
                        tag = "home_cw_style",
                    )
                }
                SettingsRow(sOnSelect, description = sClickDescription) {
                    SettingsDropdown(
                        label = clickOptions.first { it.value == cwClickAction }.label,
                        options = clickOptions, selected = cwClickAction,
                        onSelect = ContinueWatchingPreferencesRepository::setClickAction, tag = "home_cw_on_select",
                    )
                }
                SettingsRow(sSort, description = sSortDescription) {
                    SettingsDropdown(
                        label = sortOptions.first { it.value == cwSortMode }.label,
                        options = sortOptions, selected = cwSortMode,
                        onSelect = ContinueWatchingPreferencesRepository::setSortMode, tag = "home_cw_sort",
                    )
                }
                SettingsToggleRow(sUnaired, cwUnaired, ContinueWatchingPreferencesRepository::setShowUnairedNextUp, description = sUnairedDescription)
                SettingsToggleRow(sFurthest, cwFurthest, ContinueWatchingPreferencesRepository::setUpNextFromFurthestEpisode, description = sFurthestDescription)
                // Poster cards have no episode still, so thumbnails (and blurring them) only apply to the other styles.
                SettingsDependentRows(cwStyle != ContinueWatchingSectionStyle.Poster) {
                    SettingsToggleRow(
                        sThumbnails, cwThumbnails, ContinueWatchingPreferencesRepository::setUseEpisodeThumbnails,
                        description = sThumbnailsDescription, tag = "home_cw_thumbnails",
                    )
                    SettingsDependentRows(cwThumbnails) {
                        SettingsToggleRow(sBlur, cwBlur, ContinueWatchingPreferencesRepository::setBlurNextUp, description = sBlurDescription)
                    }
                }
                SettingsToggleRow(sResume, cwResumePrompt, ContinueWatchingPreferencesRepository::setShowResumePromptOnLaunch, description = sResumeDescription)
            }
        },
        DesktopSettingsSection("rows", sRows) {
            // The error is the section's first row. The rows under it dim but keep working: one
            // addon that never answers must not lock the list of all the others.
            AnimatedVisibility(
                visible = failure != null,
                enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(260)),
                exit = shrinkVertically(tween(260, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
            ) {
                SettingsNoticeRow(
                    title = sFailedTitle, message = sFailedMessage, tag = "home_catalogs_failed",
                    actionLabel = sRetry, actionLoading = failure?.retrying == true,
                    onAction = {
                        failure?.silentUrls?.forEach { AddonRepository.refreshAddon(it, forceRefresh = true) }
                        if (failure?.failedKeys?.isNotEmpty() == true) HomeRepository.retryFailedRows()
                    },
                )
            }
            val dimmed = failure != null
            when {
                catalogsLoading && items.isEmpty() -> SettingsRow(sCatalogs, first = true) {
                    NuvioLoadingIndicator(Modifier.size(20.dp))
                }
                failure != null && items.isEmpty() -> SettingsRow(sCatalogs, first = true, description = sCatalogsDescription, enabled = false, tag = "home_catalogs")
                catalogsError != null && items.isEmpty() -> SettingsRow(sCatalogs, first = true, description = "$sLoadFailed. $catalogsError") {
                    SettingsButton(sRetry, AddonRepository::refreshAll, tag = "home_catalogs_retry")
                }
                items.isEmpty() -> SettingsRow(sCatalogs, first = true, description = sEmpty)
                else -> SettingsRow(sCatalogs, first = true, description = sCatalogsDescription, onClick = onEditCatalogs, tag = "home_catalogs", dimmed = dimmed) {
                    Text(sEdit, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
                }
            }
            SettingsToggleRow(sCatalogType, showCatalogType, HomeCatalogSettingsRepository::setShowCatalogType, description = sCatalogTypeDescription, tag = "home_catalog_type", dimmed = dimmed)
            SettingsToggleRow(sHideUnreleased, hideUnreleased, HomeCatalogSettingsRepository::setHideUnreleasedContent, description = sHideUnreleasedDescription)
            SettingsRow(sCollections, description = sCollectionsDescription, onClick = onCollectionsClick, tag = "home_collections") {
                Text(collectionCount.toString(), style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
            }
            SettingsRow(sReset) {
                SettingsButton(sResetButton, HomeCatalogSettingsRepository::resetToDefaults, tag = "home_reset")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_home),
        description = stringResource(Res.string.settings_dest_home_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        preview = preview,
    )
}

/** The Home catalogs that didn't load, for the Rows section's error row and the live preview. */
internal class HomeCatalogsFailure(
    val names: List<String>,
    /** Addons that never answered: asked again for their manifest, the others for their rows. */
    val silentUrls: List<String>,
    /** How many catalogs, or null when an addon never answered and nobody knows what it has. */
    val count: Int?,
    val failedKeys: Set<String>,
    val retrying: Boolean,
)

/** What is missing from Home, or null: [silent] addons, and the catalogs Home shows whose request failed. */
internal fun homeCatalogsFailure(
    silent: List<ManagedAddon>,
    failedCatalogKeys: Set<String>,
    items: List<HomeCatalogSettingsItem>,
    rowsLoading: Boolean,
): HomeCatalogsFailure? {
    val failed = items.filter { it.enabled && !it.isCollection && it.key in failedCatalogKeys }
    if (silent.isEmpty() && failed.isEmpty()) return null
    return HomeCatalogsFailure(
        names = (failed.map { it.addonName } + silent.map { it.nameOrHost }).distinct(),
        silentUrls = silent.map { it.manifestUrl }.distinct(),
        count = failed.size.takeIf { silent.isEmpty() },
        failedKeys = failed.mapTo(mutableSetOf()) { it.key },
        retrying = silent.any { it.isRefreshing } || (failed.isNotEmpty() && rowsLoading),
    )
}

internal data class PreviewRow(val title: String, val failed: Boolean)

/** The first [count] rows in Home's order, the last one giving way to the first failed row further down. */
internal fun previewRowsShown(rows: List<PreviewRow>, count: Int): List<PreviewRow> {
    val first = rows.take(count)
    if (first.any { it.failed }) return first
    val failed = rows.firstOrNull { it.failed } ?: return first
    return first.dropLast(1) + failed
}

/**
 * One Home tab's hero catalogs: For you picks up to [limit] sources, Movies and Shows pick their
 * own or fall back to the automatic choice, named in the line above the list (as today).
 */
@Composable
private fun HeroSourceRows(
    tab: HomeTab,
    candidates: List<HomeCatalogSettingsItem>,
    chosen: Set<String>,
    limit: Int,
    limitText: (String) -> String,
    automaticText: (String) -> String,
    noSources: String,
) {
    val tabItems = if (tab == HomeTab.ForYou) candidates else candidates.filter { it.mediaType.homeMediaTab() == tab }
    val isChecked: (HomeCatalogSettingsItem) -> Boolean =
        if (tab == HomeTab.ForYou) { item -> item.heroSourceEnabled } else { item -> item.key in chosen }
    val selected = tabItems.count(isChecked)
    val summary = if (tab == HomeTab.ForYou) {
        tabItems.filter(isChecked).joinToString(", ") { it.displayTitle }.ifBlank { noSources }
    } else if (chosen.isEmpty()) {
        val keys = resolveTabHeroSourceKeys(
            tab = tab,
            orderedCatalogs = candidates.map { HomeHeroSourceCandidate(it.key, it.mediaType, it.enabled, it.heroSourceEnabled) },
            chosen = emptySet(),
        )
        automaticText(candidates.filter { it.key in keys }.joinToString(", ") { it.displayTitle })
    } else null
    Column(Modifier.fillMaxWidth()) {
        if (summary != null) {
            Text(
                summary,
                style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp),
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp),
            )
        }
        tabItems.forEach { item ->
            val checked = isChecked(item)
            val atLimit = !checked && selected >= limit
            SettingsToggleRow(
                title = item.displayTitle,
                checked = checked,
                onCheckedChange = { on ->
                    if (tab == HomeTab.ForYou) HomeCatalogSettingsRepository.setHeroSourceEnabled(item.key, on)
                    else HomeCatalogSettingsRepository.setHeroTabSourceEnabled(tab, item.key, on)
                },
                description = if (atLimit) limitText(item.addonName) else item.addonName,
                enabled = !atLimit,
                tag = "home_hero_source_${item.key}",
            )
        }
    }
}

/** Catalogs and collections: today's list on a sub-page of Home with Back (design doc Editors). */
@Composable
private fun HomeCatalogsEditor(
    items: List<HomeCatalogSettingsItem>,
    visibleCount: Int,
    topInset: Dp,
    onBack: () -> Unit,
    preview: @Composable (Dp) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val pinToMove = stringResource(Res.string.settings_homescreen_pin_to_move_toast)
    val catalogCount = items.count { !it.isCollection }
    val collectionCount = items.count { it.isCollection }
    val listTitle = stringResource(
        when {
            collectionCount > 0 && catalogCount > 0 -> Res.string.settings_homescreen_section_catalogs_collections
            collectionCount > 0 -> Res.string.settings_homescreen_section_collections
            else -> Res.string.settings_homescreen_section_catalogs
        },
    )
    DesktopSettingsPageLayout(
        eyebrow = stringResource(Res.string.settings_dest_home),
        title = stringResource(Res.string.settings_home_catalogs),
        description = stringResource(Res.string.settings_home_catalogs_editor_description, visibleCount, items.size),
        sections = listOf(
            DesktopSettingsSection("catalogs", listTitle, grouped = false) {
                HomescreenCatalogList(
                    isTablet = true,
                    items = items,
                    onPinnedDragAttempt = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        NuvioToastController.show(pinToMove)
                    },
                )
            },
        ),
        topInset = topInset,
        onBack = onBack,
        preview = preview,
    )
}
