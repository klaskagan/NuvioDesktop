package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.features.gallery.KinopoiskSettingsRepository
import com.nuvio.app.features.go3.Go3Catalog
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.settings.DiscordRichPresenceRepository
import com.nuvio.app.features.settings.FootballLineupsKey
import com.nuvio.app.features.settings.debridSettingsContent
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.settings.AnimeIdPreferenceSection
import com.nuvio.app.features.settings.LocalSettingsRedesignRows
import com.nuvio.app.features.settings.MdbListLibraryListsSection
import com.nuvio.app.features.settings.TrackingDataSources
import com.nuvio.app.features.settings.TrackingProviderCards
import com.nuvio.app.features.settings.TrackingViewingAndDiscovery
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklConnectionMode
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCommentsSettings
import com.nuvio.app.features.trakt.TraktConnectionMode
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.tmdb.normalizeLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → TMDB in the desktop redesign (design doc Pages → Services → "TMDB"): the enrichment
 * switch, the metadata language and a personal API key (inline fields with Save, as today), then
 * every module under Use TMDB for, which collapses while enrichment is off.
 */
@Composable
internal fun DesktopTmdbSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { TmdbSettingsRepository.ensureLoaded(); TmdbSettingsRepository.uiState }.collectAsStateWithLifecycle()
    var languageDraft by rememberSaveable(settings.language) { mutableStateOf(settings.language) }
    var keyDraft by rememberSaveable(settings.apiKey) { mutableStateOf(settings.apiKey) }

    val sTmdb = stringResource(Res.string.settings_dest_tmdb)
    val sEnrichment = stringResource(Res.string.settings_tmdb_enrichment_row)
    val sEnrichmentDescription = stringResource(Res.string.settings_tmdb_enrichment_row_description)
    val sLanguage = stringResource(Res.string.settings_tmdb_language_row)
    val sLanguageDescription = stringResource(Res.string.settings_tmdb_preferred_language_description)
    val sLanguagePlaceholder = stringResource(Res.string.settings_tmdb_language_code_label)
    val sKey = stringResource(Res.string.settings_tmdb_key_row)
    val sKeyDescription = stringResource(Res.string.settings_tmdb_key_row_description)
    val sKeyPlaceholder = stringResource(Res.string.settings_tmdb_api_key_label)
    val sSave = stringResource(Res.string.action_save)
    val sUseFor = stringResource(Res.string.settings_tmdb_use_for)
    val sModulesOff = stringResource(Res.string.settings_tmdb_modules_off)
    val modules = listOf(
        TmdbModule("trailers", stringResource(Res.string.settings_tmdb_module_trailers), stringResource(Res.string.settings_tmdb_module_trailers_description), settings.useTrailers, TmdbSettingsRepository::setUseTrailers),
        TmdbModule("artwork", stringResource(Res.string.settings_tmdb_module_artwork), stringResource(Res.string.settings_tmdb_module_artwork_description), settings.useArtwork, TmdbSettingsRepository::setUseArtwork),
        TmdbModule("basic", stringResource(Res.string.settings_tmdb_module_basic_info), stringResource(Res.string.settings_tmdb_module_basic_info_description), settings.useBasicInfo, TmdbSettingsRepository::setUseBasicInfo),
        TmdbModule("details", stringResource(Res.string.settings_tmdb_module_details), stringResource(Res.string.settings_tmdb_module_details_description), settings.useDetails, TmdbSettingsRepository::setUseDetails),
        TmdbModule("credits", stringResource(Res.string.settings_tmdb_module_credits), stringResource(Res.string.settings_tmdb_module_credits_description), settings.useCredits, TmdbSettingsRepository::setUseCredits),
        TmdbModule("productions", stringResource(Res.string.settings_tmdb_module_production_companies), stringResource(Res.string.settings_tmdb_module_production_companies_description), settings.useProductions, TmdbSettingsRepository::setUseProductions),
        TmdbModule("networks", stringResource(Res.string.settings_tmdb_module_networks), stringResource(Res.string.settings_tmdb_module_networks_description), settings.useNetworks, TmdbSettingsRepository::setUseNetworks),
        TmdbModule("episodes", stringResource(Res.string.settings_tmdb_module_episodes), stringResource(Res.string.settings_tmdb_module_episodes_description), settings.useEpisodes, TmdbSettingsRepository::setUseEpisodes),
        TmdbModule("season_posters", stringResource(Res.string.settings_tmdb_module_season_posters), stringResource(Res.string.settings_tmdb_module_season_posters_description), settings.useSeasonPosters, TmdbSettingsRepository::setUseSeasonPosters),
        TmdbModule("more_like_this", stringResource(Res.string.settings_tmdb_module_more_like_this), stringResource(Res.string.settings_tmdb_module_more_like_this_description), settings.useMoreLikeThis, TmdbSettingsRepository::setUseMoreLikeThis),
        TmdbModule("collections", stringResource(Res.string.settings_tmdb_module_collections), stringResource(Res.string.settings_tmdb_module_collections_description), settings.useCollections, TmdbSettingsRepository::setUseCollections),
    )

    val sections = listOf(
        DesktopSettingsSection("tmdb", sTmdb) {
            SettingsToggleRow(sEnrichment, settings.enabled, TmdbSettingsRepository::setEnabled, description = sEnrichmentDescription, first = true, tag = "tmdb_enabled")
            SettingsRow(sLanguage, description = sLanguageDescription)
            InlineKeyField(
                value = languageDraft, onValueChange = { languageDraft = it }, stored = settings.language,
                placeholder = sLanguagePlaceholder, saveLabel = sSave, tag = "tmdb_language",
                onSave = {
                    languageDraft = normalizeLanguage(languageDraft)
                    TmdbSettingsRepository.setLanguage(languageDraft)
                },
            )
            SettingsRow(sKey, description = sKeyDescription)
            InlineKeyField(
                value = keyDraft, onValueChange = { keyDraft = it }, stored = settings.apiKey,
                placeholder = sKeyPlaceholder, saveLabel = sSave, tag = "tmdb_api_key",
                onSave = {
                    keyDraft = keyDraft.trim()
                    TmdbSettingsRepository.setApiKey(keyDraft)
                },
            )
        },
        DesktopSettingsSection("modules", sUseFor) {
            SettingsDependentRows(!settings.enabled) { SettingsRow(sModulesOff, first = true, tag = "tmdb_modules_off") }
            SettingsDependentRows(settings.enabled) {
                modules.forEachIndexed { index, module ->
                    SettingsToggleRow(module.title, module.checked, module.onChange, description = module.description, first = index == 0, tag = "tmdb_module_${module.key}")
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = sTmdb,
        description = stringResource(Res.string.settings_dest_tmdb_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

private class TmdbModule(val key: String, val title: String, val description: String, val checked: Boolean, val onChange: (Boolean) -> Unit)

/**
 * Settings → Ratings in the desktop redesign (design doc Pages → Services → "Ratings"): MDBList
 * ratings on title pages and on the hero, the connected account (owned by Tracking, a link here),
 * the API key that overrides it, and every rating provider. Without an account or key a line says
 * ratings need one, as today. Provider switches collapse while ratings are off.
 */
@Composable
internal fun DesktopRatingsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>, onOpenTracking: () -> Unit) {
    val settings by remember { MdbListSettingsRepository.ensureLoaded(); MdbListSettingsRepository.uiState }.collectAsStateWithLifecycle()
    var keyDraft by rememberSaveable(settings.apiKey) { mutableStateOf(settings.apiKey) }

    val sSection = stringResource(Res.string.settings_ratings_section)
    val sEnable = stringResource(Res.string.settings_ratings_enable)
    val sEnableDescription = stringResource(Res.string.settings_ratings_enable_description)
    val sHero = stringResource(Res.string.settings_ratings_hero)
    val sHeroDescription = stringResource(Res.string.settings_ratings_hero_description)
    val sNeedsCredentials = stringResource(Res.string.settings_mdb_ratings_credentials_required)
    val sAccount = stringResource(Res.string.settings_ratings_account)
    val sAccountConnected = stringResource(Res.string.settings_ratings_account_connected)
    val sAccountOpen = stringResource(Res.string.settings_ratings_account_open)
    val sKeySection = stringResource(Res.string.settings_ratings_section_key)
    val sKeyTitle = stringResource(Res.string.settings_ratings_section_key)
    val sKeyDescription = stringResource(Res.string.settings_mdb_ratings_key_override_description)
    val sUsingAccount = stringResource(Res.string.settings_mdb_ratings_connected_account)
    val sKeyPlaceholder = stringResource(Res.string.settings_mdb_api_key_label)
    val sSave = stringResource(Res.string.action_save)
    val sProviders = stringResource(Res.string.settings_ratings_section_providers)
    val providers = listOf(
        MdbListMetadataService.PROVIDER_IMDB to stringResource(Res.string.source_imdb),
        MdbListMetadataService.PROVIDER_TMDB to stringResource(Res.string.source_tmdb),
        MdbListMetadataService.PROVIDER_TOMATOES to stringResource(Res.string.source_rotten_tomatoes),
        MdbListMetadataService.PROVIDER_METACRITIC to stringResource(Res.string.source_metacritic),
        MdbListMetadataService.PROVIDER_TRAKT to stringResource(Res.string.source_trakt),
        MdbListMetadataService.PROVIDER_LETTERBOXD to stringResource(Res.string.source_letterboxd),
        MdbListMetadataService.PROVIDER_AUDIENCE to stringResource(Res.string.source_audience_score),
        MdbListMetadataService.PROVIDER_MAL to stringResource(Res.string.source_mal),
    )
    val usingAccount = settings.accountScope != null && !settings.hasApiKey

    val sections = listOf(
        DesktopSettingsSection("ratings", sSection) {
            SettingsToggleRow(sEnable, settings.enabled, MdbListSettingsRepository::setEnabled, description = sEnableDescription, first = true, tag = "ratings_enabled")
            SettingsDependentRows(settings.enabled) {
                SettingsToggleRow(sHero, settings.showOnHero, MdbListSettingsRepository::setShowOnHero, description = sHeroDescription, tag = "ratings_hero")
            }
            if (settings.accountScope != null) {
                SettingsRow(sAccount, description = sAccountConnected, onClick = onOpenTracking, tag = "ratings_account") { ChevronValue(sAccountOpen) }
            }
            if (!settings.hasCredentials) {
                Box(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp).testTag("ratings_needs_credentials")) {
                    ContentDetailText(sNeedsCredentials, muted = true)
                }
            }
        },
        DesktopSettingsSection("key", sKeySection) {
            SettingsRow(sKeyTitle, description = if (usingAccount) "$sUsingAccount. $sKeyDescription" else sKeyDescription, first = true)
            InlineKeyField(
                value = keyDraft, onValueChange = { keyDraft = it }, stored = settings.apiKey,
                placeholder = sKeyPlaceholder, saveLabel = sSave, tag = "ratings_api_key",
                onSave = {
                    keyDraft = keyDraft.trim()
                    MdbListSettingsRepository.setApiKey(keyDraft)
                },
            )
        },
        DesktopSettingsSection("providers", sProviders) {
            providers.forEachIndexed { index, (id, label) ->
                SettingsToggleRow(
                    label, settings.isProviderEnabled(id), { MdbListSettingsRepository.setProviderEnabled(id, it) },
                    first = index == 0, enabled = settings.enabled, tag = "ratings_provider_$id",
                )
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_ratings),
        description = stringResource(Res.string.settings_dest_ratings_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

/**
 * Settings → Integrations in the desktop redesign (design doc Pages → Services → "Integrations"):
 * services with their own sign-in or key that have no page. Discord Rich Presence (moved from
 * Advanced), the Kinopoisk key, Go3 (open or sign in, and Reset with today's confirmation) where
 * this build has it, and the PitchAPI key for the player's football lineups (moved from Player),
 * validated before it is saved. TMDB, Ratings and Debrid are their own rail pages now.
 */
@Composable
internal fun DesktopIntegrationsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val discordSupported = DiscordRichPresenceRepository.isSupported
    val discord by remember { DiscordRichPresenceRepository.ensureLoaded(); DiscordRichPresenceRepository.enabled }.collectAsStateWithLifecycle()
    val kinopoisk by remember { KinopoiskSettingsRepository.ensureLoaded(); KinopoiskSettingsRepository.apiKey }.collectAsStateWithLifecycle()
    var kinopoiskDraft by remember(kinopoisk) { mutableStateOf(kinopoisk.orEmpty()) }
    val go3Available = Go3Catalog.loader != null
    val go3Status by Go3Catalog.status.collectAsStateWithLifecycle()
    var confirmGo3Reset by remember { mutableStateOf(false) }
    val lineupsSupported = FootballLineupsKey.isSupported
    var lineupsStored by remember { mutableStateOf(if (lineupsSupported) FootballLineupsKey.read() else "") }
    var lineupsDraft by remember { mutableStateOf(lineupsStored) }
    var lineupsMessage by remember { mutableStateOf<String?>(null) }
    var lineupsBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val sOther = stringResource(Res.string.settings_integrations_section_other)
    val sDiscord = stringResource(Res.string.settings_advanced_discord_rich_presence)
    val sDiscordDescription = stringResource(Res.string.settings_advanced_discord_rich_presence_description)
    val sKinopoisk = stringResource(Res.string.settings_integrations_kinopoisk_key)
    val sKinopoiskDescription = stringResource(Res.string.settings_kinopoisk_description)
    val sKeyPlaceholder = stringResource(Res.string.settings_tmdb_api_key_label)
    val sSave = stringResource(Res.string.action_save)
    val sGo3Open = stringResource(Res.string.settings_integrations_go3_open)
    val sGo3Reset = stringResource(Res.string.settings_integrations_go3_reset)
    val sGo3ResetDescription = stringResource(Res.string.settings_integrations_go3_reset_description)
    val sGo3ResetButton = stringResource(Res.string.settings_integrations_go3_reset_button)
    val sLineups = stringResource(Res.string.settings_integrations_section_lineups)
    val sLineupsKey = stringResource(Res.string.settings_integrations_lineups_key)
    val sLineupsNone = stringResource(Res.string.settings_integrations_lineups_none)
    val sLineupsSaved = stringResource(Res.string.settings_integrations_lineups_saved)
    val sLineupsChecking = stringResource(Res.string.settings_integrations_lineups_validating)
    val sLineupsFailed = stringResource(Res.string.football_lineups_unable_to_validate_check_your_key)
    val sLineupsRemoved = stringResource(Res.string.football_lineups_key_removed)
    val sLineupsValidate = stringResource(Res.string.settings_integrations_lineups_validate)
    val sLineupsRemove = stringResource(Res.string.settings_integrations_lineups_remove)
    val sRemove = stringResource(Res.string.football_lineups_remove)

    val sections = buildList {
        add(DesktopSettingsSection("other", sOther) {
            if (discordSupported) {
                SettingsToggleRow(sDiscord, discord, DiscordRichPresenceRepository::setEnabled, description = sDiscordDescription, first = true, tag = "integrations_discord")
            }
            SettingsRow(sKinopoisk, description = sKinopoiskDescription, first = !discordSupported)
            InlineKeyField(
                value = kinopoiskDraft, onValueChange = { kinopoiskDraft = it }, stored = kinopoisk.orEmpty(),
                placeholder = sKeyPlaceholder, saveLabel = sSave, tag = "integrations_kinopoisk",
                onSave = { KinopoiskSettingsRepository.setApiKey(kinopoiskDraft) },
            )
        })
        if (go3Available) add(DesktopSettingsSection("go3", "Go3") {
            SettingsRow("Go3", description = go3Status, first = true) {
                SettingsButton(sGo3Open, { Go3Catalog.action("signin") }, tag = "integrations_go3_open")
            }
            SettingsRow(sGo3Reset, description = sGo3ResetDescription) {
                SettingsButton(sGo3ResetButton, { confirmGo3Reset = true }, tag = "integrations_go3_reset")
            }
        })
        if (lineupsSupported) add(DesktopSettingsSection("lineups", sLineups) {
            SettingsRow(
                sLineupsKey,
                description = when {
                    lineupsBusy -> sLineupsChecking
                    lineupsMessage != null -> lineupsMessage
                    lineupsStored.isNotBlank() -> sLineupsSaved
                    else -> sLineupsNone
                },
                first = true,
                tag = "integrations_lineups_row",
            )
            InlineKeyField(
                value = lineupsDraft, onValueChange = { lineupsDraft = it; lineupsMessage = null }, stored = lineupsStored,
                placeholder = sKeyPlaceholder, saveLabel = sLineupsValidate, tag = "integrations_lineups",
                onSave = {
                    if (lineupsBusy || lineupsDraft.isBlank()) return@InlineKeyField
                    lineupsBusy = true
                    scope.launch {
                        val key = lineupsDraft.trim()
                        if (FootballLineupsKey.validate(key)) {
                            FootballLineupsKey.save(key)
                            lineupsStored = key
                            lineupsDraft = key
                            lineupsMessage = null
                        } else {
                            lineupsMessage = sLineupsFailed
                        }
                        lineupsBusy = false
                    }
                },
            )
            if (lineupsStored.isNotBlank()) {
                SettingsRow(sLineupsRemove) {
                    SettingsButton(sRemove, {
                        FootballLineupsKey.save("")
                        lineupsStored = ""
                        lineupsDraft = ""
                        lineupsMessage = sLineupsRemoved
                    }, tag = "integrations_lineups_remove")
                }
            }
        })
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_integrations),
        description = stringResource(Res.string.settings_dest_integrations_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    NuvioStatusModal(
        title = stringResource(Res.string.settings_integrations_go3_reset_title),
        message = stringResource(Res.string.settings_integrations_go3_reset_message),
        isVisible = confirmGo3Reset,
        destructive = true,
        confirmText = sGo3ResetButton,
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            confirmGo3Reset = false
            Go3Catalog.action("signout")
        },
        onDismiss = { confirmGo3Reset = false },
    )
}

/**
 * Settings → Tracking in the desktop redesign (design doc Pages → Services → "Tracking"): today's
 * colored provider cards under Accounts, then what each feature uses (Used for), and the Trakt,
 * Simkl and MDBList sections that appear once each is connected. The rows are today's
 * (`TrackingDataSources` and siblings) drawn with the redesign's controls through
 * [LocalSettingsRedesignRows], so their fallbacks, availability rules and pickers stay as they are.
 * The value pill opens today's picker.
 */
@Composable
internal fun DesktopTrackingSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val trakt by remember { TraktAuthRepository.ensureLoaded(); TraktAuthRepository.uiState }.collectAsStateWithLifecycle()
    val simkl by remember { SimklAuthRepository.ensureLoaded(); SimklAuthRepository.uiState }.collectAsStateWithLifecycle()
    val comments by remember { TraktCommentsSettings.ensureLoaded(); TraktCommentsSettings.enabled }.collectAsStateWithLifecycle()
    val mdbListConnected by remember { MdbListTracker.ensureLoaded(); MdbListTracker.isAuthenticated }.collectAsStateWithLifecycle()
    val settings by remember { TrackingSettingsRepository.ensureLoaded(); TrackingSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val traktConnected = trakt.mode == TraktConnectionMode.CONNECTED
    val simklConnected = simkl.mode == SimklConnectionMode.CONNECTED

    // Today's rows below resolve their own strings inside the page's lazy list, where a first load
    // blocks (DesktopServicesPagesTest's wheel scroll hung on it). Load them here first.
    PreloadSettingsStrings("settings_tracking_", "tracking_", "trakt_", "settings_trakt_", "settings_mdblist_", "simkl_", "wetrakr_", "mdblist_")
    val sAccounts = stringResource(Res.string.settings_tracking_services)
    val sUsedFor = stringResource(Res.string.settings_tracking_used_for)
    val sTrakt = stringResource(Res.string.settings_tracking_viewing_discovery)
    val sSimkl = stringResource(Res.string.settings_tracking_anime_section)
    val sMdbList = stringResource(Res.string.settings_tracking_mdblist_section)

    val bridged: (@Composable ColumnScope.() -> Unit) -> (@Composable ColumnScope.() -> Unit) = { body ->
        { CompositionLocalProvider(LocalSettingsRedesignRows provides true) { Column { body() } } }
    }
    val sections = buildList {
        add(DesktopSettingsSection("accounts", sAccounts, grouped = false, content = bridged {
            TrackingProviderCards(isTablet = true, traktUiState = trakt, simklUiState = simkl)
        }))
        add(DesktopSettingsSection("used_for", sUsedFor, grouped = false, content = bridged {
            TrackingDataSources(isTablet = true, settingsUiState = settings, traktConnected = traktConnected, simklConnected = simklConnected)
        }))
        if (traktConnected) add(DesktopSettingsSection("trakt", sTrakt, grouped = false, content = bridged {
            TrackingViewingAndDiscovery(
                isTablet = true, settingsUiState = settings, traktConnected = true,
                commentsEnabled = comments, onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
            )
        }))
        if (simklConnected) add(DesktopSettingsSection("simkl", sSimkl, grouped = false, content = bridged {
            AnimeIdPreferenceSection(isTablet = true, settingsUiState = settings)
        }))
        if (mdbListConnected) add(DesktopSettingsSection("mdblist", sMdbList, grouped = false, content = bridged {
            MdbListLibraryListsSection(isTablet = true)
        }))
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_tracking),
        description = stringResource(Res.string.settings_dest_tracking_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

/**
 * Loads every string whose key starts with one of [prefixes] in the page's own composition, so a
 * hosted legacy body that resolves its strings inside the page's lazy list only hits the cache.
 * A first load there blocks on the resource reader inside scroll handling and never finished.
 */
@Composable
internal fun PreloadSettingsStrings(vararg prefixes: String) {
    val keys = prefixes.toList()
    remember(keys) {
        val resources = Res.allStringResources.filterKeys { key -> keys.any { key.startsWith(it) } }.values
        // A key missing from the default language (settings_debrid_provider_torbox_description) throws: skip it.
        kotlinx.coroutines.runBlocking { resources.forEach { runCatching { org.jetbrains.compose.resources.getString(it) } } }
    }
}

/**
 * Settings → Debrid in the desktop redesign (design doc Pages → Services → "Debrid"): today's page
 * body, every account, link, result and filter row with its dialogs, drawn with the redesign's rows
 * in the settings column. Not split into the design's sections yet (no On this page), and the
 * filter editors are still today's dialogs, not the Filters sub-page.
 */
@Composable
internal fun DesktopDebridSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { DebridSettingsRepository.ensureLoaded(); DebridSettingsRepository.uiState }.collectAsStateWithLifecycle()
    // Today's rows resolve strings inside the lazy list: load them here first (see PreloadSettingsStrings).
    PreloadSettingsStrings("settings_debrid_", "debrid_")
    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_debrid),
        description = stringResource(Res.string.settings_dest_debrid_description),
        sections = emptyList(),
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        legacyItems = { debridSettingsContent(isTablet = true, settings = settings) },
    )
}
