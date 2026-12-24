package com.nuvio.app.features.settings.desktop

import com.nuvio.app.features.debrid.debridOptionLabel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.redesignText
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.features.debrid.DebridProviderAuthMethod
import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridStreamAudioChannel
import com.nuvio.app.features.debrid.DebridStreamAudioTag
import com.nuvio.app.features.debrid.DebridStreamEncode
import com.nuvio.app.features.debrid.DebridStreamFormatterDefaults
import com.nuvio.app.features.debrid.DebridStreamLanguage
import com.nuvio.app.features.debrid.DebridStreamPreferences
import com.nuvio.app.features.debrid.DebridStreamQuality
import com.nuvio.app.features.debrid.DebridStreamResolution
import com.nuvio.app.features.debrid.DebridStreamVisualTag
import com.nuvio.app.features.player.AvailableLanguageOptions
import com.nuvio.app.features.settings.CLOUD_SERVICES_FAQ_URL
import com.nuvio.app.features.settings.DebridApiKeyDialog
import com.nuvio.app.features.settings.DebridDeviceAuthDialog
import com.nuvio.app.features.settings.DebridSortProfile
import com.nuvio.app.features.settings.DebridTemplateDialog
import com.nuvio.app.features.settings.DebridTextListDialog
import com.nuvio.app.features.settings.prepareCountLabel
import com.nuvio.app.features.settings.providerCredentialStatus
import com.nuvio.app.features.settings.sizeRangeLabel
import com.nuvio.app.features.settings.sortCriteriaForProfile
import com.nuvio.app.features.settings.sortProfileFor
import com.nuvio.app.features.settings.sortProfileLabel
import com.nuvio.app.features.settings.streamMaxResultsLabel
import com.nuvio.app.features.settings.templatePreview
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Debrid in the desktop redesign (design doc Pages → Services → "Debrid"): Accounts as
 * plain account rows (each opens today's key or device sign-in dialog), Links (cloud library, link
 * resolving, which account resolves, preparing links before Play), Results (limits, sort, size,
 * name and description templates, reset formatting) and Filters (the preferred chips most people
 * change, and More filters, which opens the Filters sub-page). Results and Filters appear while
 * links can be resolved, as today. Every row and dialog of today's page keeps a place.
 */
@Composable
internal fun DesktopDebridSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onOpenFilters: () -> Unit,
) {
    val offline = rememberServicesOffline()
    val settings by remember { DebridSettingsRepository.ensureLoaded(); DebridSettingsRepository.uiState }.collectAsStateWithLifecycle()
    // Labels below use composable helpers inside the lazy list: load the strings here first.
    PreloadSettingsStrings("settings_debrid_", "debrid_")
    val uriHandler = LocalUriHandler.current
    var apiKeyProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var deviceProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var templateField by rememberSaveable { mutableStateOf<String?>(null) }

    val providers = remember { DebridProviders.visible() }
    val preferences = settings.streamPreferences
    fun update(next: DebridStreamPreferences) = DebridSettingsRepository.setStreamPreferences(next)

    val sAccounts = stringResource(Res.string.settings_debrid_section_accounts)
    val sNotice = stringResource(Res.string.settings_debrid_experimental_notice)
    val sNotSet = stringResource(Res.string.settings_debrid_not_set)
    val sConnected = stringResource(Res.string.settings_debrid_connected)
    val sConnect = stringResource(Res.string.settings_debrid_account_connect)
    val sAddKey = stringResource(Res.string.settings_debrid_account_add_key)
    val sManage = stringResource(Res.string.settings_debrid_account_manage)
    val providerDescriptions = providers.associate { provider ->
        provider.id to if (provider.authMethod == DebridProviderAuthMethod.DeviceCode) {
            stringResource(Res.string.settings_debrid_provider_device_description, provider.displayName)
        } else {
            stringResource(Res.string.settings_debrid_provider_description, provider.displayName)
        }
    }
    val sLinks = stringResource(Res.string.settings_debrid_section_links)
    val sAddKeyFirst = stringResource(Res.string.settings_debrid_add_key_first)
    val sCloud = stringResource(Res.string.settings_debrid_cloud_library)
    val sCloudDescription = stringResource(Res.string.settings_debrid_cloud_library_description)
    val sEnable = stringResource(Res.string.settings_debrid_enable)
    val sEnableDescription = stringResource(Res.string.settings_debrid_enable_description)
    val sResolveWith = stringResource(Res.string.settings_debrid_resolve_with)
    val sResolveWithDescription = stringResource(Res.string.settings_debrid_resolve_with_description)
    val sPrepare = stringResource(Res.string.settings_debrid_prepare_instant_playback)
    val sPrepareDescription = stringResource(Res.string.settings_debrid_prepare_instant_playback_description)
    val sPrepareWarning = stringResource(Res.string.settings_debrid_prepare_stream_count_warning)
    val sPrepareOff = stringResource(Res.string.settings_debrid_prepare_off)
    val prepareOptions = listOf(0, 1, 2, 3, 5).map { limit ->
        RedesignMenuOption(limit, if (limit == 0) sPrepareOff else prepareCountLabel(limit))
    }
    val sLearnMore = stringResource(Res.string.settings_debrid_learn_more_row)
    val sLearnMoreOpen = stringResource(Res.string.settings_debrid_learn_more_open)

    val sResults = stringResource(Res.string.settings_debrid_section_results)
    val sMaxResults = stringResource(Res.string.settings_debrid_max_results)
    val sMaxResultsDescription = stringResource(Res.string.settings_debrid_max_results_desc)
    val sSort = stringResource(Res.string.settings_debrid_sort_results)
    val sSortDescription = stringResource(Res.string.settings_debrid_sort_results_desc)
    val sPerResolution = stringResource(Res.string.settings_debrid_per_resolution_limit)
    val sPerResolutionDescription = stringResource(Res.string.settings_debrid_per_resolution_limit_desc)
    val sPerQuality = stringResource(Res.string.settings_debrid_per_quality_limit)
    val sPerQualityDescription = stringResource(Res.string.settings_debrid_per_quality_limit_desc)
    val sSize = stringResource(Res.string.settings_debrid_size_range)
    val sSizeDescription = stringResource(Res.string.settings_debrid_size_range_desc)
    val sNameTemplate = stringResource(Res.string.settings_debrid_name_template)
    val sNameTemplateDescription = stringResource(Res.string.settings_debrid_name_template_description)
    val sDescriptionTemplate = stringResource(Res.string.settings_debrid_description_template)
    val sDescriptionTemplateDescription = stringResource(Res.string.settings_debrid_description_template_description)
    val sReset = stringResource(Res.string.settings_debrid_formatter_reset_title)
    val sResetDescription = stringResource(Res.string.settings_debrid_formatter_reset_subtitle)
    val sResetButton = stringResource(Res.string.action_reset)
    val maxResultsOptions = listOf(0, 5, 10, 20, 50).map { RedesignMenuOption(it, streamMaxResultsLabel(it)) }
    val perGroupOptions = listOf(0, 1, 2, 3, 5).map { RedesignMenuOption(it, streamMaxResultsLabel(it)) }
    val sortOptions = DebridSortProfile.entries.map { RedesignMenuOption(it, sortProfileLabel(it)) }
    val sizeOptions = listOf(0 to 0, 0 to 5, 0 to 10, 5 to 20, 10 to 50, 20 to 100).map { RedesignMenuOption(it, sizeRangeLabel(it.first, it.second)) }
    val namePreview = templatePreview(settings.streamNameTemplate, DebridStreamFormatterDefaults.NAME_TEMPLATE)
    val descriptionPreview = templatePreview(settings.streamDescriptionTemplate, DebridStreamFormatterDefaults.DESCRIPTION_TEMPLATE)

    val sFilters = stringResource(Res.string.settings_debrid_section_filters)
    val sPreferredHint = stringResource(Res.string.settings_debrid_filter_preferred_hint)
    val sMoreFilters = stringResource(Res.string.settings_debrid_more_filters)
    val sMoreFiltersDescription = stringResource(Res.string.settings_debrid_more_filters_description)
    val categories = rememberDebridFilterCategories()
    val filterTexts = rememberDebridFilterTexts()
    val rulesSet = categories.sumOf { it.count(preferences, DebridFilterMode.Required) + it.count(preferences, DebridFilterMode.Excluded) } +
        preferences.requiredReleaseGroups.size + preferences.excludedReleaseGroups.size
    val sRulesValue = if (rulesSet == 0) stringResource(Res.string.settings_debrid_filters_none) else stringResource(Res.string.settings_debrid_filters_count, rulesSet)

    val resolverProviders = settings.resolverServices.map { it.provider }
    val activeResolver = settings.activeResolverCredential?.provider
    val canResolve = settings.canResolvePlayableLinks

    val sections = buildList {
        add(DesktopSettingsSection("accounts", sAccounts, description = sNotice) {
            providers.forEachIndexed { index, provider ->
                val credential = settings.apiKeyFor(provider.id)
                val connected = credential.isNotBlank()
                SettingsRow(
                    provider.displayName,
                    description = listOf(
                        providerCredentialStatus(provider, credential, sNotSet, sConnected),
                        providerDescriptions[provider.id].orEmpty(),
                    ).filter(String::isNotBlank).joinToString(" · "),
                    first = index == 0,
                    tag = "debrid_account_${provider.id}",
                    leading = { ContentLogo(null, Icons.Rounded.Cloud, if (connected) RedesignColors.textPrimary else RedesignColors.textMuted, size = 36.dp) },
                ) {
                    val label = when {
                        connected -> sManage
                        provider.authMethod == DebridProviderAuthMethod.DeviceCode -> sConnect
                        else -> sAddKey
                    }
                    // Connecting needs the network. Manage stays: it also removes the account from here.
                    if (!offline || connected) SettingsButton(label, {
                        when (provider.authMethod) {
                            DebridProviderAuthMethod.DeviceCode -> deviceProviderId = provider.id
                            DebridProviderAuthMethod.ApiKey -> apiKeyProviderId = provider.id
                        }
                    }, tag = "debrid_account_button_${provider.id}")
                }
            }
        })
        add(DesktopSettingsSection("links", sLinks, description = sAddKeyFirst.takeUnless { settings.hasResolverProvider }) {
            SettingsToggleRow(
                sCloud, settings.canUseCloudLibrary, DebridSettingsRepository::setCloudLibraryEnabled,
                description = sCloudDescription, first = true, enabled = settings.hasCloudLibraryProvider, tag = "debrid_cloud_library",
            )
            SettingsToggleRow(
                sEnable, canResolve, DebridSettingsRepository::setLinkResolvingEnabled,
                description = sEnableDescription, enabled = settings.hasResolverProvider, tag = "debrid_resolve_links",
            )
            SettingsDependentRows(canResolve) {
                if (resolverProviders.size > 1 && activeResolver != null) {
                    SettingsRow(sResolveWith, description = sResolveWithDescription) {
                        SettingsDropdown(
                            label = activeResolver.displayName,
                            options = resolverProviders.map { RedesignMenuOption(it.id, it.displayName) },
                            selected = activeResolver.id,
                            onSelect = DebridSettingsRepository::setPreferredResolverProviderId,
                            tag = "debrid_resolve_with",
                        )
                    }
                }
                val limit = settings.instantPlaybackPreparationLimit
                SettingsRow(sPrepare, description = if (limit > 0) "$sPrepareDescription $sPrepareWarning" else sPrepareDescription) {
                    SettingsDropdown(
                        label = prepareOptions.firstOrNull { it.value == limit }?.label ?: prepareCountLabel(limit),
                        options = prepareOptions,
                        selected = limit,
                        onSelect = DebridSettingsRepository::setInstantPlaybackPreparationLimit,
                        tag = "debrid_prepare",
                    )
                }
            }
            SettingsRow(sLearnMore, onClick = { runCatching { uriHandler.openUri(CLOUD_SERVICES_FAQ_URL) } }, tag = "debrid_learn_more") {
                ChevronValue(sLearnMoreOpen)
            }
        })
        if (canResolve) {
            add(DesktopSettingsSection("results", sResults) {
                SettingsRow(sMaxResults, description = sMaxResultsDescription, first = true) {
                    SettingsDropdown(streamMaxResultsLabel(preferences.maxResults), maxResultsOptions, preferences.maxResults,
                        { update(preferences.copy(maxResults = it)) }, tag = "debrid_max_results")
                }
                SettingsRow(sSort, description = sSortDescription) {
                    val profile = sortProfileFor(preferences.sortCriteria)
                    SettingsDropdown(sortProfileLabel(profile), sortOptions, profile,
                        { update(preferences.copy(sortCriteria = sortCriteriaForProfile(it))) }, tag = "debrid_sort")
                }
                SettingsRow(sPerResolution, description = sPerResolutionDescription) {
                    SettingsDropdown(streamMaxResultsLabel(preferences.maxPerResolution), perGroupOptions, preferences.maxPerResolution,
                        { update(preferences.copy(maxPerResolution = it)) }, tag = "debrid_per_resolution")
                }
                SettingsRow(sPerQuality, description = sPerQualityDescription) {
                    SettingsDropdown(streamMaxResultsLabel(preferences.maxPerQuality), perGroupOptions, preferences.maxPerQuality,
                        { update(preferences.copy(maxPerQuality = it)) }, tag = "debrid_per_quality")
                }
                SettingsRow(sSize, description = sSizeDescription) {
                    val range = preferences.sizeMinGb to preferences.sizeMaxGb
                    SettingsDropdown(sizeRangeLabel(range.first, range.second), sizeOptions, range,
                        { update(preferences.copy(sizeMinGb = it.first, sizeMaxGb = it.second)) }, tag = "debrid_size")
                }
                SettingsRow(sNameTemplate, description = sNameTemplateDescription, onClick = { templateField = "name" }, tag = "debrid_name_template") {
                    ChevronValue(namePreview)
                }
                SettingsRow(sDescriptionTemplate, description = sDescriptionTemplateDescription, onClick = { templateField = "description" }, tag = "debrid_description_template") {
                    ChevronValue(descriptionPreview)
                }
                SettingsRow(sReset, description = sResetDescription) {
                    SettingsButton(sResetButton, DebridSettingsRepository::resetStreamTemplates, tag = "debrid_reset_templates")
                }
            })
            add(DesktopSettingsSection("filters", sFilters) {
                categories.filter { it.onMainPage }.forEachIndexed { index, category ->
                    DebridFilterChipsRow(category, preferences, DebridFilterMode.Preferred, ::update, first = index == 0, texts = filterTexts, description = sPreferredHint)
                }
                SettingsRow(sMoreFilters, description = sMoreFiltersDescription, onClick = onOpenFilters, tag = "debrid_more_filters") {
                    ChevronValue(sRulesValue)
                }
            })
        }
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_debrid),
        description = stringResource(Res.string.settings_dest_debrid_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        belowDescription = { ServicesOfflineBanner(offline) },
    )

    deviceProviderId?.let(DebridProviders::byId)?.let { provider ->
        DebridDeviceAuthDialog(
            provider = provider,
            currentValue = settings.apiKeyFor(provider.id),
            onConnected = { token -> DebridSettingsRepository.setProviderApiKey(provider.id, token) },
            onDisconnect = { DebridSettingsRepository.setProviderApiKey(provider.id, "") },
            onDismiss = { deviceProviderId = null },
        )
    }
    apiKeyProviderId?.let(DebridProviders::byId)?.let { provider ->
        DebridApiKeyDialog(
            providerId = provider.id,
            title = stringResource(Res.string.settings_debrid_dialog_title, provider.displayName),
            subtitle = stringResource(Res.string.settings_debrid_dialog_subtitle, provider.displayName),
            placeholder = stringResource(Res.string.settings_debrid_dialog_placeholder, provider.displayName),
            currentValue = settings.apiKeyFor(provider.id),
            onSave = { apiKey -> DebridSettingsRepository.setProviderApiKey(provider.id, apiKey) },
            onDismiss = { apiKeyProviderId = null },
        )
    }
    when (templateField) {
        "name" -> DebridTemplateDialog(
            title = sNameTemplate,
            description = sNameTemplateDescription,
            currentValue = settings.streamNameTemplate,
            defaultValue = DebridStreamFormatterDefaults.NAME_TEMPLATE,
            onSave = DebridSettingsRepository::setStreamNameTemplate,
            onDismiss = { templateField = null },
        )
        "description" -> DebridTemplateDialog(
            title = sDescriptionTemplate,
            description = sDescriptionTemplateDescription,
            currentValue = settings.streamDescriptionTemplate,
            defaultValue = DebridStreamFormatterDefaults.DESCRIPTION_TEMPLATE,
            onSave = DebridSettingsRepository::setStreamDescriptionTemplate,
            onDismiss = { templateField = null },
        )
    }
}

/**
 * Debrid → Filters (design doc Editors → "Debrid: more filters"): a sub-page with Back that
 * replaces today's 23 nested filter dialogs. Preferred, Required and Excluded switch the view, every
 * category is a row of toggle chips, release groups open today's one-per-line editor, and changes
 * apply as you go. Clear all empties the shown kind (Preferred returns to every option).
 */
@Composable
internal fun DesktopDebridFiltersSettingsPage(
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onBack: () -> Unit,
) {
    val settings by remember { DebridSettingsRepository.ensureLoaded(); DebridSettingsRepository.uiState }.collectAsStateWithLifecycle()
    PreloadSettingsStrings("settings_debrid_", "debrid_")
    val preferences = settings.streamPreferences
    fun update(next: DebridStreamPreferences) = DebridSettingsRepository.setStreamPreferences(next)
    var modeName by rememberSaveable { mutableStateOf(DebridFilterMode.Preferred.name) }
    val mode = DebridFilterMode.valueOf(modeName)
    var editingGroups by rememberSaveable { mutableStateOf(false) }

    val categories = rememberDebridFilterCategories()
    val filterTexts = rememberDebridFilterTexts()
    val sFilters = stringResource(Res.string.settings_debrid_filters_title)
    val sModes = mapOf(
        DebridFilterMode.Preferred to stringResource(Res.string.settings_debrid_filter_mode_preferred),
        DebridFilterMode.Required to stringResource(Res.string.settings_debrid_filter_mode_required),
        DebridFilterMode.Excluded to stringResource(Res.string.settings_debrid_filter_mode_excluded),
    )
    val sReleaseGroups = stringResource(Res.string.settings_debrid_filter_release_groups)
    val sReleaseGroupsDescription = stringResource(Res.string.settings_debrid_filter_release_groups_description)
    val sClearAll = stringResource(Res.string.settings_debrid_filters_clear_all)
    val groups = when (mode) {
        DebridFilterMode.Required -> preferences.requiredReleaseGroups
        DebridFilterMode.Excluded -> preferences.excludedReleaseGroups
        DebridFilterMode.Preferred -> emptyList()
    }
    val sGroupsValue = if (groups.isEmpty()) stringResource(Res.string.settings_debrid_selection_any) else stringResource(Res.string.settings_debrid_selection_count, groups.size)
    val sGroupsTitle = when (mode) {
        DebridFilterMode.Required -> stringResource(Res.string.settings_debrid_rule_required_release_groups)
        else -> stringResource(Res.string.settings_debrid_rule_excluded_release_groups)
    }

    val sections = listOf(
        DesktopSettingsSection("filters", sFilters, grouped = false) {
            Box(Modifier.padding(bottom = 12.dp)) {
                SettingsSegmented(
                    options = DebridFilterMode.entries,
                    selected = mode,
                    label = { sModes.getValue(it) },
                    onSelect = { modeName = it.name },
                    tag = "debrid_filter_mode",
                )
            }
            SettingsRowGroup {
                categories.forEachIndexed { index, category ->
                    DebridFilterChipsRow(category, preferences, mode, ::update, first = index == 0, texts = filterTexts)
                }
                if (mode != DebridFilterMode.Preferred) {
                    SettingsRow(sReleaseGroups, description = sReleaseGroupsDescription, onClick = { editingGroups = true }, tag = "debrid_filter_release_groups") {
                        ChevronValue(sGroupsValue)
                    }
                }
            }
            Box(Modifier.padding(top = 14.dp)) {
                SettingsButton(sClearAll, {
                    var next = categories.fold(preferences) { acc, category -> category.clear(acc, mode) }
                    next = when (mode) {
                        DebridFilterMode.Required -> next.copy(requiredReleaseGroups = emptyList())
                        DebridFilterMode.Excluded -> next.copy(excludedReleaseGroups = emptyList())
                        DebridFilterMode.Preferred -> next
                    }
                    update(next)
                }, tag = "debrid_filters_clear_all")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = stringResource(Res.string.settings_dest_debrid),
        title = sFilters,
        description = stringResource(Res.string.settings_debrid_filters_description),
        sections = sections,
        topInset = topInset,
        onBack = onBack,
        scrollToTopRequests = scrollToTopRequests,
    )

    if (editingGroups && mode != DebridFilterMode.Preferred) {
        DebridTextListDialog(
            title = sGroupsTitle,
            selectedValues = groups,
            onSelected = { value ->
                update(
                    if (mode == DebridFilterMode.Required) preferences.copy(requiredReleaseGroups = value)
                    else preferences.copy(excludedReleaseGroups = value),
                )
            },
            onDismiss = { editingGroups = false },
        )
    }
}

/** DebridStreamLanguage lists the common languages first (English to Chinese). */
private const val COMMON_LANGUAGE_COUNT = 13

internal enum class DebridFilterMode { Preferred, Required, Excluded }

/**
 * One filter category over its three lists in [DebridStreamPreferences]. A preferred list that
 * has a default order falls back to every option when emptied, as today's dialogs save it.
 */
internal class DebridFilterCategory<T>(
    val key: String,
    val title: String,
    val options: List<T>,
    val label: (T) -> String,
    val onMainPage: Boolean,
    private val preferredDefault: List<T>?,
    private val get: (DebridStreamPreferences, DebridFilterMode) -> List<T>,
    private val set: (DebridStreamPreferences, DebridFilterMode, List<T>) -> DebridStreamPreferences,
    /** Long lists (languages) show their first options and any selected ones until Show all. */
    val collapsedCount: Int? = null,
) {
    fun selected(preferences: DebridStreamPreferences, mode: DebridFilterMode): List<T> = get(preferences, mode)
    fun count(preferences: DebridStreamPreferences, mode: DebridFilterMode): Int = get(preferences, mode).size

    fun toggle(preferences: DebridStreamPreferences, mode: DebridFilterMode, option: T, on: Boolean): DebridStreamPreferences {
        val current = get(preferences, mode)
        val next = if (on) (current - option) + option else current - option
        return set(preferences, mode, normalized(mode, next))
    }

    fun clear(preferences: DebridStreamPreferences, mode: DebridFilterMode): DebridStreamPreferences =
        set(preferences, mode, normalized(mode, emptyList()))

    private fun normalized(mode: DebridFilterMode, values: List<T>): List<T> =
        if (mode == DebridFilterMode.Preferred && values.isEmpty() && preferredDefault != null) preferredDefault else values
}

@Composable
private fun DebridFilterChipsRow(
    category: DebridFilterCategory<*>,
    preferences: DebridStreamPreferences,
    mode: DebridFilterMode,
    onChange: (DebridStreamPreferences) -> Unit,
    first: Boolean,
    texts: DebridFilterTexts,
    description: String? = null,
) {
    @Suppress("UNCHECKED_CAST")
    val typed = category as DebridFilterCategory<Any?>
    val selected = typed.selected(preferences, mode).toSet()
    var expanded by rememberSaveable(typed.key) { mutableStateOf(false) }
    val collapsed = typed.collapsedCount?.takeIf { !expanded && it < typed.options.size }
    val shown = if (collapsed == null) typed.options else typed.options.filterIndexed { index, option -> index < collapsed || option in selected }
    SettingsRow(typed.title, description = description, first = first, tag = "debrid_filter_${typed.key}") {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsToggleChips(
                options = shown,
                selected = selected,
                label = typed.label,
                onToggle = { option, on -> onChange(typed.toggle(preferences, mode, option, on)) },
                tag = "debrid_chip_${typed.key}_${mode.name.lowercase()}",
            )
            if (typed.collapsedCount != null && typed.collapsedCount < typed.options.size) {
                Text(
                    if (expanded) texts.showFewer else texts.showAllLanguages,
                    style = redesignText(12.5.sp, FontWeight.SemiBold, RedesignColors.textSecondary),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .testTag("debrid_filter_${typed.key}_more")
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** Show all / Show fewer, resolved in the page's composition (rows compose inside its lazy list). Only languages collapse. */
internal class DebridFilterTexts(val showFewer: String, val showAllLanguages: String)

@Composable
private fun rememberDebridFilterTexts() = DebridFilterTexts(
    showFewer = stringResource(Res.string.settings_debrid_filter_show_fewer),
    showAllLanguages = stringResource(Res.string.settings_debrid_filter_show_all, DebridStreamLanguage.entries.size),
)

@Composable
private fun rememberDebridFilterCategories(): List<DebridFilterCategory<*>> {
    val sResolutions = stringResource(Res.string.settings_debrid_filter_resolutions)
    val sQualities = stringResource(Res.string.settings_debrid_filter_qualities)
    val sVisual = stringResource(Res.string.settings_debrid_filter_visual_tags)
    val sAudio = stringResource(Res.string.settings_debrid_filter_audio)
    val sChannels = stringResource(Res.string.settings_debrid_filter_channels)
    val sEncodes = stringResource(Res.string.settings_debrid_filter_encodes)
    val sLanguages = stringResource(Res.string.settings_debrid_filter_languages)
    val languageLabels = DebridStreamLanguage.entries.associateWith { language ->
        AvailableLanguageOptions.firstOrNull { it.code == language.code }?.let { stringResource(it.labelRes) } ?: debridOptionLabel(language, language.label)
    }
    val sUnknownOption = stringResource(Res.string.generic_unknown)
    return remember(sResolutions, languageLabels, sUnknownOption) {
        fun <T> pick(mode: DebridFilterMode, preferred: T, required: T, excluded: T) = when (mode) {
            DebridFilterMode.Preferred -> preferred
            DebridFilterMode.Required -> required
            DebridFilterMode.Excluded -> excluded
        }
        listOf(
            DebridFilterCategory(
                "resolutions", sResolutions, DebridStreamResolution.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, true, DebridStreamResolution.defaultOrder,
                { p, m -> pick(m, p.preferredResolutions, p.requiredResolutions, p.excludedResolutions) },
                { p, m, v -> pick(m, p.copy(preferredResolutions = v), p.copy(requiredResolutions = v), p.copy(excludedResolutions = v)) },
            ),
            DebridFilterCategory(
                "qualities", sQualities, DebridStreamQuality.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, false, DebridStreamQuality.defaultOrder,
                { p, m -> pick(m, p.preferredQualities, p.requiredQualities, p.excludedQualities) },
                { p, m, v -> pick(m, p.copy(preferredQualities = v), p.copy(requiredQualities = v), p.copy(excludedQualities = v)) },
            ),
            DebridFilterCategory(
                "visual_tags", sVisual, DebridStreamVisualTag.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, true, DebridStreamVisualTag.defaultOrder,
                { p, m -> pick(m, p.preferredVisualTags, p.requiredVisualTags, p.excludedVisualTags) },
                { p, m, v -> pick(m, p.copy(preferredVisualTags = v), p.copy(requiredVisualTags = v), p.copy(excludedVisualTags = v)) },
            ),
            DebridFilterCategory(
                "audio", sAudio, DebridStreamAudioTag.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, true, DebridStreamAudioTag.defaultOrder,
                { p, m -> pick(m, p.preferredAudioTags, p.requiredAudioTags, p.excludedAudioTags) },
                { p, m, v -> pick(m, p.copy(preferredAudioTags = v), p.copy(requiredAudioTags = v), p.copy(excludedAudioTags = v)) },
            ),
            DebridFilterCategory(
                "channels", sChannels, DebridStreamAudioChannel.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, false, DebridStreamAudioChannel.defaultOrder,
                { p, m -> pick(m, p.preferredAudioChannels, p.requiredAudioChannels, p.excludedAudioChannels) },
                { p, m, v -> pick(m, p.copy(preferredAudioChannels = v), p.copy(requiredAudioChannels = v), p.copy(excludedAudioChannels = v)) },
            ),
            DebridFilterCategory(
                "encodes", sEncodes, DebridStreamEncode.defaultOrder, { debridOptionLabel(it, it.label, sUnknownOption) }, false, DebridStreamEncode.defaultOrder,
                { p, m -> pick(m, p.preferredEncodes, p.requiredEncodes, p.excludedEncodes) },
                { p, m, v -> pick(m, p.copy(preferredEncodes = v), p.copy(requiredEncodes = v), p.copy(excludedEncodes = v)) },
            ),
            DebridFilterCategory(
                "languages", sLanguages, DebridStreamLanguage.entries.toList(), { languageLabels[it] ?: debridOptionLabel(it, it.label, sUnknownOption) }, true, null,
                { p, m -> pick(m, p.preferredLanguages, p.requiredLanguages, p.excludedLanguages) },
                { p, m, v -> pick(m, p.copy(preferredLanguages = v), p.copy(requiredLanguages = v), p.copy(excludedLanguages = v)) },
                collapsedCount = COMMON_LANGUAGE_COUNT,
            ),
        )
    }
}
