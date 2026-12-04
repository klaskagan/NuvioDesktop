package com.nuvio.app.features.settings

import com.nuvio.app.core.i18n.userMessage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMessageTile
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.plugins.AddPluginRepositoryResult
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginScraper
import com.nuvio.app.features.plugins.PluginSettingsDialog
import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.nuvio.app.features.settings.desktop.ContentBadge
import com.nuvio.app.features.settings.desktop.ContentBadgeKind
import com.nuvio.app.features.settings.desktop.ContentDetailText
import com.nuvio.app.features.settings.desktop.ContentListRow
import com.nuvio.app.features.settings.desktop.ContentLogo
import com.nuvio.app.features.settings.desktop.ContentRowSwitch
import com.nuvio.app.features.settings.desktop.ContentRowTool
import com.nuvio.app.features.settings.desktop.ContentStats
import com.nuvio.app.features.settings.desktop.DesktopSettingsPageLayout
import com.nuvio.app.features.settings.desktop.DesktopSettingsSection
import com.nuvio.app.features.settings.desktop.SettingsRow
import com.nuvio.app.features.settings.desktop.SettingsTextField
import com.nuvio.app.features.settings.desktop.SettingsToggleRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Plugins in the desktop redesign (design doc Pages → Content → "Plugins"), following
 * the Addons layout: counts, the global switches, Add a repository, the repositories, then their
 * providers. Everything today's Plugins screen does stays: the repos / providers / enabled counts,
 * Enable plugin providers globally, Group by repository, the URL field with Install and its result
 * line, per repository its version, URL, provider count, Refreshing, error, Refresh and Remove, and
 * per provider its repository, description, types, version, Disabled by repo, the toggle (locked
 * while its repository disables it), Provider settings and Test with its results. A click expands a
 * row to its full description, URL or test results.
 */
@Composable
internal actual fun DesktopPluginsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    LaunchedEffect(Unit) { PluginRepository.initialize() }
    val uiState by PluginRepository.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var repositoryUrl by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var messageIsError by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf<String?>(null) }
    val testResults = remember { mutableStateMapOf<String, List<PluginRuntimeResult>>() }
    var configuring by remember { mutableStateOf<Pair<PluginScraper, String>?>(null) }
    val expanded = remember { mutableStateListOf<String>() }

    val repos = remember(uiState.repositories) { uiState.repositories.sortedBy { it.name.lowercase() } }
    val repoNames = remember(repos) { repos.associate { it.manifestUrl to it.name } }
    val scrapers = remember(uiState.scrapers, repoNames) {
        uiState.scrapers.sortedWith(
            compareBy<PluginScraper>({ repoNames[it.repositoryUrl]?.lowercase() ?: it.repositoryUrl.lowercase() }, { it.name.lowercase() }),
        )
    }

    // Strings for the rows, resolved here: rows compose inside the page's lazy list.
    val sOverview = stringResource(Res.string.settings_content_section_overview)
    val sRepositories = stringResource(Res.string.settings_plugins_section_repositories)
    val sProviders = stringResource(Res.string.settings_plugins_section_providers)
    val sActive = stringResource(Res.string.addons_overview_active)
    val sPlugins = stringResource(Res.string.settings_plugins_section_plugins)
    val sEnable = stringResource(Res.string.plugins_enable_globally_title)
    val sEnableDescription = stringResource(Res.string.plugins_enable_globally_desc)
    val sGroup = stringResource(Res.string.plugins_group_by_repo_title)
    val sGroupDescription = stringResource(Res.string.plugins_group_by_repo_desc)
    val sAdd = stringResource(Res.string.settings_plugins_section_add)
    val sUrlRow = stringResource(Res.string.settings_plugins_url_row)
    val sUrlPlaceholder = stringResource(Res.string.plugins_input_manifest_placeholder)
    val sInstall = stringResource(Res.string.settings_plugins_install)
    val sInstalling = stringResource(Res.string.plugins_button_installing)
    val sEnterUrl = stringResource(Res.string.plugins_error_enter_repo_url)
    val installedPattern = stringResource(Res.string.plugins_message_installed, "\u0000")
    val sReposEmptyTitle = stringResource(Res.string.plugins_empty_repos_title)
    val sReposEmptyLine = stringResource(Res.string.plugins_empty_repos_subtitle)
    val sProvidersEmpty = stringResource(Res.string.plugins_empty_providers)
    val providersPattern = stringResource(Res.string.plugins_badge_providers, "\u0000")
    val versionPattern = stringResource(Res.string.settings_addons_version, "\u0000")
    val sRefreshing = stringResource(Res.string.plugins_badge_refreshing)
    val sRefreshRepo = stringResource(Res.string.plugins_cd_refresh_repo)
    val sDeleteRepo = stringResource(Res.string.plugins_cd_delete_repo)
    val sRepoFallback = stringResource(Res.string.plugins_repo_fallback_label)
    val sNoDescription = stringResource(Res.string.plugins_provider_no_description)
    val sDisabledByRepo = stringResource(Res.string.plugins_provider_disabled_by_repo)
    val sSettings = stringResource(Res.string.settings_plugins_settings)
    val sTest = stringResource(Res.string.settings_plugins_test)
    val sTesting = stringResource(Res.string.plugins_button_testing)
    val sTestErrorTitle = stringResource(Res.string.plugins_test_error_title)
    val sTestFailed = stringResource(Res.string.plugins_test_failed)
    val resultsPattern = stringResource(Res.string.plugins_test_results_count, "\u0000")
    val expandPattern = stringResource(Res.string.settings_addons_expand, "\u0000")
    fun fill(pattern: String, value: Any) = pattern.replace("\u0000", value.toString())
    fun toggleExpanded(key: String) { if (key in expanded) expanded.remove(key) else expanded.add(key) }

    fun install() {
        val requested = repositoryUrl.trim()
        if (requested.isBlank()) {
            message = sEnterUrl
            messageIsError = true
            return
        }
        adding = true
        message = null
        scope.launch {
            when (val result = PluginRepository.addRepository(requested)) {
                is AddPluginRepositoryResult.Success -> {
                    repositoryUrl = ""
                    message = fill(installedPattern, result.repository.name)
                    messageIsError = false
                }
                is AddPluginRepositoryResult.Error -> {
                    message = result.message
                    messageIsError = true
                }
            }
            adding = false
        }
    }

    fun test(scraper: PluginScraper) {
        testing = scraper.id
        scope.launch {
            PluginRepository.testScraper(scraper.id)
                .onSuccess { testResults[scraper.id] = it }
                .onFailure { error ->
                    testResults[scraper.id] = listOf(
                        PluginRuntimeResult(title = sTestErrorTitle, name = error.userMessage() ?: sTestFailed, url = "about:error"),
                    )
                }
            testing = null
            if (scraper.id !in expanded) expanded.add(scraper.id)
        }
    }

    val sections = listOf(
        DesktopSettingsSection("overview", sOverview) {
            ContentStats(
                listOf(
                    repos.size.toString() to sRepositories,
                    scrapers.size.toString() to sProviders,
                    scrapers.count { it.enabled && it.manifestEnabled }.toString() to sActive,
                ),
                tag = "plugins_overview",
            )
        },
        DesktopSettingsSection("plugins", sPlugins) {
            SettingsToggleRow(sEnable, uiState.pluginsEnabled, PluginRepository::setPluginsEnabled, description = sEnableDescription, first = true, tag = "plugins_enabled")
            SettingsToggleRow(sGroup, uiState.groupStreamsByRepository, PluginRepository::setGroupStreamsByRepository, description = sGroupDescription, tag = "plugins_group_by_repo")
        },
        DesktopSettingsSection("add", sAdd) {
            SettingsRow(sUrlRow, first = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsTextField(
                        value = repositoryUrl,
                        onValueChange = {
                            repositoryUrl = it
                            message = null
                        },
                        placeholder = sUrlPlaceholder,
                        modifier = Modifier.width(230.dp),
                        tag = "plugins_url_field",
                    )
                    RedesignPillButton(if (adding) sInstalling else sInstall, { if (!adding) install() }, primary = true, modifier = Modifier.testTag("plugins_install"))
                }
            }
            message?.let {
                Box(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp).testTag("plugins_form_message")) {
                    ContentDetailText(it, error = messageIsError)
                }
            }
        },
        DesktopSettingsSection("repositories", sRepositories, grouped = repos.isNotEmpty()) {
            if (repos.isEmpty()) {
                RedesignMessageTile(sReposEmptyTitle, sReposEmptyLine, icon = Icons.Rounded.Source, tag = "plugins_repos_empty")
            }
            repos.forEachIndexed { index, repo ->
                val key = "repo:${repo.manifestUrl}"
                val isExpanded = key in expanded
                ContentListRow(
                    title = repo.name,
                    first = index == 0,
                    expanded = isExpanded,
                    onToggleExpanded = { toggleExpanded(key) },
                    version = repo.version?.let { fill(versionPattern, it) },
                    badges = buildList {
                        add(ContentBadge(fill(providersPattern, repo.scraperCount)))
                        if (repo.isRefreshing) add(ContentBadge(sRefreshing))
                    },
                    summary = repo.errorMessage ?: repo.description?.takeIf { it.isNotBlank() } ?: repo.manifestUrl,
                    expandLabel = fill(expandPattern, repo.name),
                    tag = "plugin_repo_$index",
                    leading = { ContentLogo(null, Icons.Rounded.Source, Color(0xFF71BDE8)) },
                    tools = {
                        ContentRowTool(Icons.Rounded.Refresh, sRefreshRepo, {
                            PluginRepository.refreshRepository(repo.manifestUrl, pushAfterRefresh = true)
                        }, tag = "plugin_repo_refresh_$index")
                        ContentRowTool(Icons.Rounded.Delete, sDeleteRepo, {
                            PluginRepository.removeRepository(repo.manifestUrl)
                            expanded.remove(key)
                        }, danger = true, tag = "plugin_repo_remove_$index")
                    },
                ) {
                    repo.description?.takeIf { it.isNotBlank() }?.let { ContentDetailText(it) }
                    ContentDetailText(repo.manifestUrl, muted = true, topPadding = 6.dp)
                    repo.errorMessage?.let { ContentDetailText(it, error = true, topPadding = 8.dp) }
                }
            }
        },
        DesktopSettingsSection("providers", sProviders) {
            if (scrapers.isEmpty()) {
                SettingsRow(sProvidersEmpty, first = true)
            }
            scrapers.forEachIndexed { index, scraper ->
                val isExpanded = scraper.id in expanded
                val results = testResults[scraper.id]
                val isTesting = testing == scraper.id
                ContentListRow(
                    title = scraper.name,
                    first = index == 0,
                    expanded = isExpanded,
                    onToggleExpanded = { toggleExpanded(scraper.id) },
                    overline = repoNames[scraper.repositoryUrl] ?: scraper.repositoryUrl.fallbackRepositoryLabel(sRepoFallback),
                    version = fill(versionPattern, scraper.version),
                    badges = buildList {
                        if (scraper.supportedTypes.isNotEmpty()) add(ContentBadge(scraper.supportedTypes.joinToString(" | ")))
                        if (!scraper.manifestEnabled) add(ContentBadge(sDisabledByRepo, ContentBadgeKind.Off))
                    },
                    summary = scraper.description.ifBlank { sNoDescription },
                    expandLabel = fill(expandPattern, scraper.name),
                    tag = "plugin_provider_$index",
                    leading = { ContentLogo(scraper.logo, Icons.Rounded.Extension, if (scraper.enabled) Color(0xFF68B76A) else RedesignColors.textMuted) },
                    tools = {
                        if (scraper.hasSettings) {
                            ContentRowTool(Icons.Rounded.Settings, sSettings, {
                                scope.launch {
                                    PluginRuntime.getPluginSettingsLayout(scraper.code, scraper.id)?.let { configuring = scraper to it }
                                }
                            }, tag = "plugin_provider_settings_$index")
                        }
                        RedesignPillButton(if (isTesting) sTesting else sTest, { if (!isTesting) test(scraper) }, modifier = Modifier.testTag("plugin_provider_test_$index"))
                        Spacer(Modifier.width(6.dp))
                        ContentRowSwitch(
                            scraper.enabled,
                            { PluginRepository.toggleScraper(scraper.id, it) },
                            label = scraper.name,
                            enabled = scraper.manifestEnabled,
                            tag = "plugin_provider_toggle_$index",
                        )
                    },
                ) {
                    ContentDetailText(scraper.description.ifBlank { sNoDescription })
                    if (!results.isNullOrEmpty()) {
                        Text(
                            fill(resultsPattern, results.size),
                            style = redesignText(13.sp, FontWeight.SemiBold),
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        )
                        results.take(8).forEach { result -> TestResultLine(result) }
                    }
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_plugins),
        description = stringResource(Res.string.settings_dest_plugins_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    configuring?.let { (scraper, layout) ->
        PluginSettingsDialog(
            scraperId = scraper.id,
            scraperName = scraper.name,
            layoutJson = layout,
            onDismiss = { configuring = null },
        )
    }
}

@Composable
private fun TestResultLine(result: PluginRuntimeResult) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Column(Modifier.weight(1f)) {
            Text(result.title, style = redesignText(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(result.url, style = redesignText(12.sp, color = RedesignColors.textMuted), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun String.fallbackRepositoryLabel(fallback: String): String {
    val withoutManifest = substringBefore("?").removeSuffix("/manifest.json")
    val host = withoutManifest.substringAfter("://", withoutManifest).substringBefore('/')
    return host.ifBlank { withoutManifest.substringAfterLast('/').ifBlank { fallback } }
}
