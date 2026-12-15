package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.streams.isExternalWebLink
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMessageTile
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.features.addons.AddAddonResult
import com.nuvio.app.features.addons.AddonLinkInstallHost
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.TrackingAddonConsentDialog
import com.nuvio.app.features.addons.toOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableColumn

/**
 * Settings → Addons in the desktop redesign (design doc Pages → Content → "Addons", Editors →
 * "Installing an addon"). Everything today's Addons screen does stays: the three Overview counts,
 * the URL field with Install and its Checking / Installed / Failed dialog (an empty URL says so
 * under the field instead), tracking-addon consent, the empty state, and per addon the logo, name,
 * version, status badge, resource and catalog counts, Configurable and id-rule badges, the enable
 * toggle, Refresh, Configure (the addon's configure page) and Remove (with confirmation). A click
 * expands a row to its full description, types and resources. Reordering is drag and drop (the
 * whole row is the handle) or Option+↑/↓ on a focused row, replacing today's arrow buttons.
 * An addon link opens this page with its confirmation (AddonLinkInstallHost, NUVIO-BUG-147).
 */
@Composable
internal fun DesktopAddonsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    LaunchedEffect(Unit) { AddonRepository.initialize() }
    val uiState by AddonRepository.uiState.collectAsStateWithLifecycle()
    val pendingTrackingConsent by AddonRepository.pendingTrackingConsent.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var addonUrl by rememberSaveable { mutableStateOf("") }
    var formMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var installState by remember { mutableStateOf<AddonInstallState?>(null) }
    var pendingRemoval by rememberSaveable { mutableStateOf<String?>(null) }
    val expanded = remember { mutableStateListOf<String>() }
    val personalCopy = AppFeaturePolicy.personalMediaAddonCopyEnabled
    val addons = uiState.addons
    val overview = remember(addons) { addons.toOverview() }

    // Every string the rows need, resolved here: rows compose inside the page's lazy list.
    val sOverview = stringResource(Res.string.settings_content_section_overview)
    val sAddonsCount = stringResource(Res.string.addons_overview_addons)
    val sActiveCount = stringResource(Res.string.addons_overview_active)
    val sCatalogsCount = stringResource(Res.string.addons_overview_catalogs)
    val sAddSection = stringResource(Res.string.settings_addons_section_add)
    val sUrlRow = stringResource(Res.string.settings_addons_url_row)
    val sUrlPlaceholder = stringResource(if (personalCopy) Res.string.addons_appstore_input_placeholder else Res.string.addons_input_placeholder)
    val sInstall = stringResource(if (personalCopy) Res.string.addons_appstore_install_button else Res.string.settings_addons_install)
    val sAddDescription = if (personalCopy) stringResource(Res.string.addons_appstore_add_description) else null
    val sEnterUrl = stringResource(Res.string.addons_error_enter_url)
    val sInstalled = stringResource(Res.string.settings_addons_section_installed)
    val sReorderHint = stringResource(Res.string.settings_addons_reorder_hint)
    val sEmptyTitle = stringResource(if (personalCopy) Res.string.addons_appstore_empty_title else Res.string.addons_empty_title)
    val sEmptyLine = stringResource(if (personalCopy) Res.string.addons_appstore_empty_subtitle else Res.string.addons_empty_subtitle)
    val sActive = stringResource(Res.string.addons_badge_active)
    val sDisabled = stringResource(Res.string.addons_badge_disabled)
    val sRefreshing = stringResource(Res.string.addons_badge_refreshing)
    val sUnavailable = stringResource(Res.string.addons_badge_unavailable)
    val sConfigurable = stringResource(Res.string.addons_badge_configurable)
    val resourcesPattern = stringResource(Res.string.addons_badge_resources, "\u0000")
    val catalogsPattern = stringResource(Res.string.addons_badge_catalogs, "\u0000")
    val idRulesPattern = stringResource(Res.string.settings_addons_id_rules_badge, "\u0000")
    val versionPattern = stringResource(Res.string.settings_addons_version, "\u0000")
    val sLoadingManifest = stringResource(Res.string.addons_loading_manifest_details)
    val sRefresh = stringResource(Res.string.addons_refresh)
    val sConfigure = stringResource(Res.string.addons_configure)
    val sRemove = stringResource(Res.string.addons_delete)
    val movePattern = stringResource(Res.string.settings_addons_move, "\u0000")
    val expandPattern = stringResource(Res.string.settings_addons_expand, "\u0000")
    fun fill(pattern: String, value: Any) = pattern.replace("\u0000", value.toString())

    fun install() {
        val requested = addonUrl.trim()
        if (requested.isBlank()) {
            formMessage = sEnterUrl
            return
        }
        formMessage = null
        installState = AddonInstallState.Checking
        scope.launch {
            installState = when (val result = AddonRepository.addAddon(requested)) {
                is AddAddonResult.Success -> {
                    addonUrl = ""
                    AddonInstallState.Success(result.manifest.name)
                }
                is AddAddonResult.TrackingConsentRequired -> {
                    AddonRepository.requestTrackingConsent(result.manifest)
                    null
                }
                is AddAddonResult.Error -> AddonInstallState.Error(result.message)
            }
        }
    }

    /** An addon link's Install ends in the same Installed / Failed dialog and tracking consent. */
    fun showLinkInstallResult(result: AddAddonResult) {
        installState = when (result) {
            is AddAddonResult.Success -> AddonInstallState.Success(result.manifest.name)
            is AddAddonResult.TrackingConsentRequired -> {
                AddonRepository.requestTrackingConsent(result.manifest)
                null
            }
            is AddAddonResult.Error -> AddonInstallState.Error(result.message)
        }
    }

    val rowFocus = remember(addons.size) { List(addons.size) { FocusRequester() } }
    var focusAfterMove by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(focusAfterMove, addons) {
        val target = focusAfterMove ?: return@LaunchedEffect
        rowFocus.getOrNull(target)?.let { runCatching { it.requestFocus() } }
        focusAfterMove = null
    }

    val sections = listOf(
        DesktopSettingsSection("overview", sOverview) {
            ContentStats(
                listOf(
                    overview.totalAddons.toString() to sAddonsCount,
                    overview.activeAddons.toString() to sActiveCount,
                    overview.totalCatalogs.toString() to sCatalogsCount,
                ),
                tag = "addons_overview",
            )
        },
        DesktopSettingsSection("add", sAddSection) {
            SettingsRow(sUrlRow, description = sAddDescription, first = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsTextField(
                        value = addonUrl,
                        onValueChange = {
                            addonUrl = it
                            formMessage = null
                        },
                        placeholder = sUrlPlaceholder,
                        modifier = Modifier.width(230.dp),
                        tag = "addons_url_field",
                    )
                    RedesignPillButton(sInstall, ::install, primary = true, modifier = Modifier.testTag("addons_install"))
                }
            }
            formMessage?.let { message ->
                Box(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp).testTag("addons_form_message")) {
                    ContentDetailText(message, error = true)
                }
            }
        },
        DesktopSettingsSection(
            "installed",
            sInstalled,
            description = if (addons.size > 1) sReorderHint else null,
            grouped = addons.isNotEmpty(),
        ) {
            if (addons.isEmpty()) {
                RedesignMessageTile(sEmptyTitle, sEmptyLine, icon = Icons.Rounded.Extension, tag = "addons_empty")
            } else {
                ReorderableColumn(
                    list = addons,
                    onSettle = { from, to -> AddonRepository.moveAddon(from, to) },
                    modifier = Modifier.fillMaxWidth(),
                ) { index, addon, isDragging ->
                    ReorderableItem {
                        val manifest = addon.manifest
                        val hints = manifest?.behaviorHints
                        val configureUrl = addon.manifestUrl.toConfigureUrl()
                        val configurable = hints?.configurable == true || hints?.configurationRequired == true
                        val status = when {
                            !addon.enabled -> ContentBadge(sDisabled, ContentBadgeKind.Off)
                            addon.isRefreshing -> ContentBadge(sRefreshing)
                            manifest != null -> ContentBadge(sActive, ContentBadgeKind.Ok)
                            else -> ContentBadge(sUnavailable, ContentBadgeKind.Warn)
                        }
                        val badges = buildList {
                            add(status)
                            if (manifest != null) {
                                add(ContentBadge(fill(resourcesPattern, manifest.resources.size)))
                                add(ContentBadge(fill(catalogsPattern, manifest.catalogs.size)))
                                if (manifest.behaviorHints.configurable) add(ContentBadge(sConfigurable))
                                if (manifest.idPrefixes.isNotEmpty()) add(ContentBadge(fill(idRulesPattern, manifest.idPrefixes.size)))
                            }
                        }
                        val isExpanded = addon.manifestUrl in expanded
                        ContentListRow(
                            title = addon.displayTitle,
                            first = index == 0,
                            expanded = isExpanded,
                            onToggleExpanded = {
                                if (isExpanded) expanded.remove(addon.manifestUrl) else expanded.add(addon.manifestUrl)
                            },
                            version = manifest?.version?.let { fill(versionPattern, it) },
                            badges = badges,
                            summary = when {
                                addon.isRefreshing -> sLoadingManifest
                                manifest == null -> addon.errorMessage
                                else -> manifest.description.takeIf { it.isNotBlank() } ?: manifestSummary(manifest)
                            },
                            lifted = isDragging,
                            expandLabel = fill(expandPattern, addon.displayTitle),
                            tag = "addon_row_$index",
                            modifier = Modifier
                                .focusRequester(rowFocus.getOrElse(index) { FocusRequester() })
                                .draggableHandle()
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown || !event.isAltPressed) return@onPreviewKeyEvent false
                                    val target = when (event.key) {
                                        Key.DirectionUp -> index - 1
                                        Key.DirectionDown -> index + 1
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    if (target in addons.indices) {
                                        AddonRepository.moveAddon(index, target)
                                        focusAfterMove = target
                                    }
                                    true
                                },
                            leading = {
                                Icon(
                                    Icons.Rounded.DragIndicator,
                                    contentDescription = fill(movePattern, addon.displayTitle),
                                    tint = RedesignColors.textMuted,
                                    modifier = Modifier.padding(top = 14.dp).testTag("addon_grip_$index"),
                                )
                                ContentLogo(manifest?.logoUrl, Icons.Rounded.Extension, if (manifest != null) Color(0xFF71BDE8) else RedesignColors.textMuted)
                            },
                            tools = {
                                ContentRowTool(Icons.Rounded.Refresh, sRefresh, {
                                    AddonRepository.refreshAddon(manifestUrl = addon.manifestUrl, forceRefresh = true)
                                }, tag = "addon_refresh_$index")
                                if (configurable && isExternalWebLink(configureUrl)) {
                                    ContentRowTool(Icons.Rounded.Settings, sConfigure, {
                                        runCatching { uriHandler.openUri(configureUrl) }
                                    }, tag = "addon_configure_$index")
                                }
                                ContentRowTool(Icons.Rounded.Delete, sRemove, { pendingRemoval = addon.manifestUrl }, danger = true, tag = "addon_remove_$index")
                                Spacer(Modifier.width(6.dp))
                                ContentRowSwitch(
                                    addon.enabled,
                                    { AddonRepository.setAddonEnabled(addon.manifestUrl, it) },
                                    label = addon.displayTitle,
                                    tag = "addon_toggle_$index",
                                )
                            },
                        ) {
                            when {
                                addon.isRefreshing -> ContentDetailText(sLoadingManifest)
                                manifest == null -> addon.errorMessage?.let { ContentDetailText(it, error = true) }
                                else -> {
                                    manifest.description.takeIf { it.isNotBlank() }?.let { ContentDetailText(it) }
                                    ContentDetailText(manifestSummary(manifest), muted = true, topPadding = 8.dp)
                                    addon.errorMessage?.let { ContentDetailText(it, error = true, topPadding = 8.dp) }
                                }
                            }
                        }
                    }
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_addons),
        description = stringResource(Res.string.settings_dest_addons_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    pendingRemoval?.let { url ->
        NuvioStatusModal(
            title = stringResource(Res.string.addons_delete_confirm_title),
            message = stringResource(Res.string.action_delete_confirm_message),
            isVisible = true,
            destructive = true,
            confirmText = stringResource(Res.string.action_yes),
            dismissText = stringResource(Res.string.action_no),
            onConfirm = {
                AddonRepository.removeAddon(url)
                expanded.remove(url)
                pendingRemoval = null
            },
            onDismiss = { pendingRemoval = null },
        )
    }

    pendingTrackingConsent?.let { manifest ->
        TrackingAddonConsentDialog(
            manifest = manifest,
            onInstall = {
                installState = AddonInstallState.Checking
                scope.launch {
                    installState = when (val result = AddonRepository.installWithTrackingConsent(manifest)) {
                        is AddAddonResult.Success -> {
                            addonUrl = ""
                            AddonInstallState.Success(result.manifest.name)
                        }
                        is AddAddonResult.TrackingConsentRequired -> null
                        is AddAddonResult.Error -> AddonInstallState.Error(result.message)
                    }
                }
            },
            onDismiss = AddonRepository::dismissTrackingConsent,
        )
    }

    AddonLinkInstallHost(onResult = ::showLinkInstallResult)

    installState?.let { state ->
        NuvioStatusModal(
            title = when (state) {
                AddonInstallState.Checking -> stringResource(Res.string.addons_modal_checking_title)
                is AddonInstallState.Success -> stringResource(Res.string.addons_modal_success_title)
                is AddonInstallState.Error -> stringResource(Res.string.addons_modal_failure_title)
            },
            message = when (state) {
                AddonInstallState.Checking -> stringResource(Res.string.addons_modal_checking_message)
                is AddonInstallState.Success -> stringResource(Res.string.addons_modal_success_message, state.addonName)
                is AddonInstallState.Error -> state.reason
            },
            isVisible = true,
            isBusy = state == AddonInstallState.Checking,
            confirmText = when (state) {
                AddonInstallState.Checking -> stringResource(Res.string.addon_installing)
                is AddonInstallState.Success -> stringResource(Res.string.action_done)
                is AddonInstallState.Error -> stringResource(Res.string.action_close)
            },
            onConfirm = { if (state != AddonInstallState.Checking) installState = null },
        )
    }
}

private sealed interface AddonInstallState {
    data object Checking : AddonInstallState
    data class Success(val addonName: String) : AddonInstallState
    data class Error(val reason: String) : AddonInstallState
}

/** Types / resources / id rules / P2P, as today's card footer. */
private fun manifestSummary(manifest: AddonManifest): String = buildList {
    add(manifest.types.joinToString(" / ") { it.replaceFirstChar(Char::uppercase) })
    add(manifest.resources.joinToString(", ") { it.name })
    if (manifest.behaviorHints.p2p) add("P2P")
}.filter { it.isNotBlank() }.joinToString(" · ")

/** An addon's configure page, next to its manifest (today's rule). */
internal fun String.toConfigureUrl(): String {
    val base = substringBefore("?").trimEnd('/')
    return if (base.endsWith("/manifest.json")) base.removeSuffix("/manifest.json") + "/configure" else "$base/configure"
}
