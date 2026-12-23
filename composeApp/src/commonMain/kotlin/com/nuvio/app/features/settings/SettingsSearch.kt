package com.nuvio.app.features.settings

import com.nuvio.app.features.trailer.YouTubeEmbed
import com.nuvio.app.core.build.TrailerPlaybackMode
import com.nuvio.app.core.build.AppFeaturePolicy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.core.ui.CardDepthStyleRepository
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.core.ui.PosterHoverStyle
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.player.PlayerPlatformFeatures
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.isDesktop
import com.nuvio.app.features.servers.ServerProviders
import com.nuvio.app.isIos
import com.nuvio.app.supportsPosterNavigationMotion
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

internal sealed class SettingsSearchTarget {
    data class Page(val page: SettingsPage) : SettingsSearchTarget()
    object Collections : SettingsSearchTarget()
    object SwitchProfile : SettingsSearchTarget()
    object CheckForUpdates : SettingsSearchTarget()
}

internal val SettingsSearchTarget.icon: ImageVector
    get() = when (this) {
        is SettingsSearchTarget.Page -> page.icon
        SettingsSearchTarget.Collections -> Icons.Default.CollectionsBookmark
        SettingsSearchTarget.SwitchProfile -> Icons.Default.People
        SettingsSearchTarget.CheckForUpdates -> Icons.Default.CloudDownload
    }

internal data class SettingsSearchEntry(
    val key: String,
    val title: String,
    val description: String,
    val page: String,
    val section: String,
    val category: String,
    val icon: ImageVector,
    val target: SettingsSearchTarget,
    /** The switch that shows this row, while it is off (the row is hidden on its page). */
    val needs: String? = null,
    /** With [needs]: the option of that choice that shows this row ("Set [needs] to [needsOption]"). */
    val needsOption: String? = null,
) {
    val searchableText: String = listOf(title, description, page, section, category)
        .joinToString(separator = " ")
        .lowercase()

    val contextLabel: String = listOf(page, section)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(separator = " - ")
}

@Composable
internal fun settingsSearchEntries(
    isTablet: Boolean,
    pluginsEnabled: Boolean,
    notificationsEnabled: Boolean,
    externalPlayerSupported: Boolean,
    supportersContributorsPageEnabled: Boolean,
    accountDeletionEnabled: Boolean,
    personalMediaAddonCopyEnabled: Boolean,
    liquidGlassNativeTabBarSupported: Boolean,
    switchProfileAvailable: Boolean,
    checkForUpdatesAvailable: Boolean,
): List<SettingsSearchEntry> {
    val accountCategory = stringResource(SettingsCategory.You.labelRes)
    val generalCategory = stringResource(SettingsCategory.Look.labelRes)
    val aboutCategory = stringResource(SettingsCategory.System.labelRes)
    val advancedCategory = stringResource(SettingsCategory.System.labelRes)

    val accountPage = stringResource(Res.string.compose_settings_page_account)
    val trackingPage = stringResource(Res.string.compose_settings_page_tracking)
    val appearancePage = stringResource(Res.string.settings_appearance_title)
    val layoutPage = stringResource(Res.string.compose_settings_page_layout)
    val advancedPage = stringResource(Res.string.compose_settings_page_advanced)
    val contentDiscoveryPage = stringResource(Res.string.compose_settings_page_content_discovery)
    val playbackPage = stringResource(Res.string.compose_settings_page_playback)
    val streamsPage = stringResource(Res.string.compose_settings_page_streams)
    val integrationsPage = stringResource(Res.string.compose_settings_page_integrations)
    val notificationsPage = stringResource(Res.string.compose_settings_page_notifications)
    val supportersPage = stringResource(Res.string.compose_settings_page_supporters_contributors)
    val licensesPage = stringResource(Res.string.compose_settings_page_licenses_attributions)
    val homeLayoutPage = stringResource(Res.string.compose_settings_page_homescreen)
    val detailPage = stringResource(Res.string.compose_settings_page_meta_screen)
    val continueWatchingPage = stringResource(Res.string.compose_settings_page_continue_watching)
    val posterStylePage = stringResource(Res.string.compose_settings_page_poster_customization)
    val hoverPreviewPage = stringResource(Res.string.compose_settings_page_hover_preview)
    val addonsPage = stringResource(Res.string.compose_settings_page_addons)
    val pluginsPage = stringResource(Res.string.compose_settings_page_plugins)
    val collectionsPage = stringResource(Res.string.collections_header)
    val tmdbPage = stringResource(Res.string.compose_settings_page_tmdb_enrichment)
    val mdbListPage = stringResource(Res.string.compose_settings_page_mdblist_ratings)

    val categories = SettingsCategory.entries.associateWith { stringResource(it.labelRes) }
    val pageTitles = SettingsPage.entries.associateWith { stringResource(it.titleRes) }
    val playerSettings by remember {
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val ratingsSettings by remember {
        MdbListSettingsRepository.ensureLoaded()
        MdbListSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val playbackSections = visiblePlaybackSections(isIos, playerSettings.androidPlaybackEngine, P2pSettingsRepository.isVisible)
    val entries = mutableListOf<SettingsSearchEntry>()
    // Desktop Watch pages redrawn in step 4 (design doc Pages → Watch): the same keys, so Overview cards
    // keep their ids, with the page's own labels and sections. A null value hides a row desktop lacks.
    val desktopWatch: Map<String, DesktopRegistryLabel?> = if (!isDesktop) emptyMap() else {
        val audio = stringResource(Res.string.settings_dest_audio)
        val video = stringResource(Res.string.settings_dest_video)
        val p2p = stringResource(Res.string.settings_dest_p2p)
        val catalogs = stringResource(Res.string.settings_dest_catalogs)
        val catalogCollections = stringResource(Res.string.settings_catalogs_section_collections)
        val catalogSearch = stringResource(Res.string.settings_catalogs_section_search)
        val tmdb = stringResource(Res.string.settings_dest_tmdb)
        val tmdbUseFor = stringResource(Res.string.settings_tmdb_use_for)
        val ratings = stringResource(Res.string.settings_dest_ratings)
        val ratingsSection = stringResource(Res.string.settings_ratings_section)
        val ratingsProviders = stringResource(Res.string.settings_ratings_section_providers)
        val language = stringResource(Res.string.settings_audio_section_language)
        val output = stringResource(Res.string.settings_audio_section_output)
        val decoding = stringResource(Res.string.settings_video_section_decoding)
        val torrents = stringResource(Res.string.settings_p2p_section)
        val streams = stringResource(Res.string.settings_dest_streams)
        val picking = stringResource(Res.string.settings_streams_section_picking)
        val results = stringResource(Res.string.settings_streams_section_results)
        val player = stringResource(Res.string.settings_dest_player)
        val controls = stringResource(Res.string.settings_player_section_controls)
        val end = stringResource(Res.string.settings_player_section_end)
        val upNext = stringResource(Res.string.settings_dest_up_next)
        val account = stringResource(Res.string.settings_dest_account)
        val accountSection = stringResource(Res.string.settings_account_section)
        val profiles = stringResource(Res.string.settings_dest_profiles)
        val next = stringResource(Res.string.settings_upnext_section_next)
        val skipping = stringResource(Res.string.settings_upnext_section_skipping)
        mapOf(
            "playback-preferred-audio" to DesktopRegistryLabel(stringResource(Res.string.settings_audio_preferred), audio, language, stringResource(Res.string.settings_audio_preferred_description)),
            "playback-secondary-audio" to DesktopRegistryLabel(stringResource(Res.string.settings_audio_second), audio, language, stringResource(Res.string.settings_audio_second_description)),
            "playback-remember-audio-delay" to DesktopRegistryLabel(stringResource(Res.string.settings_audio_remember_delay), audio, output, stringResource(Res.string.settings_audio_remember_delay_description)),
            // Downmix drives Android's FFmpeg decoder only.
            "playback-downmix" to null,
            "playback-decoder-priority" to DesktopRegistryLabel(stringResource(Res.string.settings_video_decoder_priority), video, decoding, stringResource(Res.string.settings_video_decoder_priority_description)),
            "playback-auto-play-next" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_auto_play), upNext, next),
            "playback-prefer-binge" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_prefer_group), upNext, next),
            "playback-threshold-mode" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_prompt), upNext, next, stringResource(Res.string.settings_upnext_prompt_description)),
            "playback-threshold-percent" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_percentage), upNext, next),
            "playback-threshold-minutes" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_minutes), upNext, next),
            "playback-skip-intro" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_skip), upNext, skipping),
            "playback-anime-skip" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_anime_skip), upNext, skipping),
            "playback-anime-skip-client" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_anime_skip_client_id), upNext, skipping),
            "playback-intro-submit" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_submit), upNext, skipping),
            "playback-introdb-key" to DesktopRegistryLabel(stringResource(Res.string.settings_upnext_introdb_key), upNext, skipping),
            "playback-loading-overlay" to DesktopRegistryLabel(stringResource(Res.string.settings_player_loading_screen), player, controls),
            "playback-pause-overlay" to DesktopRegistryLabel(stringResource(Res.string.settings_player_pause_overlay), player, controls),
            "playback-seek-preview" to DesktopRegistryLabel(stringResource(Res.string.settings_player_seek_thumbnails), player, controls),
            "playback-exo-chapters" to DesktopRegistryLabel(stringResource(Res.string.settings_player_chapters), player, controls),
            "playback-chapter-title" to DesktopRegistryLabel(stringResource(Res.string.settings_player_chapter_name), player, controls),
            "playback-movie-recommendations" to DesktopRegistryLabel(stringResource(Res.string.settings_player_recommendations), player, end),
            "playback-movie-recommendation-timing" to DesktopRegistryLabel(stringResource(Res.string.settings_player_recommendations_timing), player, end),
            "playback-stream-mode" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_when_play), streams, picking),
            "playback-regex-pattern" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_pattern), streams, picking),
            "playback-reuse-last-link" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_reuse), streams, picking),
            "playback-last-link-cache" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_keep_for), streams, picking),
            "playback-stream-timeout" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_wait), streams, picking),
            "playback-source-scope" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_sources), streams, picking),
            "playback-allowed-addons" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_allowed_addons), streams, picking),
            "playback-allowed-plugins" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_allowed_plugins), streams, picking),
            "stream-addon-logo" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_addon_logo), streams, results),
            "stream-size-badges" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_size_badges), streams, results),
            "stream-badge-position" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_badge_position), streams, results),
            "stream-badge-urls" to DesktopRegistryLabel(stringResource(Res.string.settings_streams_badge_packs), streams, results),
            "playback-p2p-enabled" to DesktopRegistryLabel(stringResource(Res.string.settings_p2p_allow), p2p, torrents),
            "playback-p2p-hide-stats" to DesktopRegistryLabel(stringResource(Res.string.settings_p2p_hide_stats), p2p, torrents),
            "playback-p2p-clear-cache" to DesktopRegistryLabel(stringResource(Res.string.settings_p2p_clear), p2p, torrents),
            // You group (step 4): Account & sync and Profiles keep today's keys with the pages' labels.
            "account-status" to DesktopRegistryLabel(stringResource(Res.string.settings_account_row_title), account, accountSection),
            "account-sign-out" to DesktopRegistryLabel(stringResource(Res.string.settings_account_sign_out_button), account, accountSection),
            "account-delete" to DesktopRegistryLabel(
                stringResource(Res.string.settings_account_delete_row), account, stringResource(Res.string.settings_account_section_danger),
                stringResource(Res.string.settings_account_delete_row_description),
            ),
            "remember-last-profile" to DesktopRegistryLabel(
                stringResource(Res.string.settings_profiles_open_last), profiles, stringResource(Res.string.settings_profiles_section_opens),
                stringResource(Res.string.settings_profiles_open_last_description),
            ),
            // Content group (step 4): Catalogs & discovery owns Collections and Search's rows.
            "content-discovery" to DesktopRegistryLabel(catalogs, catalogs, "", stringResource(Res.string.settings_dest_catalogs_description)),
            "collections" to DesktopRegistryLabel(
                stringResource(Res.string.settings_catalogs_your_collections), catalogs, catalogCollections,
                stringResource(Res.string.settings_catalogs_your_collections_description),
            ),
            "recent-searches" to DesktopRegistryLabel(
                stringResource(Res.string.settings_content_discovery_recent_searches), catalogs, catalogSearch,
                stringResource(Res.string.settings_content_discovery_recent_searches_description),
            ),
            "hide-unplayable-search-results" to DesktopRegistryLabel(
                stringResource(Res.string.settings_content_discovery_hide_unplayable), catalogs, catalogSearch,
                stringResource(Res.string.settings_content_discovery_hide_unplayable_description),
            ),
            "streaming-availability-country" to DesktopRegistryLabel(stringResource(Res.string.search_streaming_country), catalogs, catalogSearch),
            // Services group (step 4): TMDB and Ratings keep their keys with the pages' labels. Football
            // lineups moved from Player to Integrations (a new key, since the target page changed).
            "player-football-lineups" to null,
            "tmdb" to DesktopRegistryLabel(tmdb, tmdb, "", stringResource(Res.string.settings_dest_tmdb_description)),
            "tmdb-enable" to DesktopRegistryLabel(stringResource(Res.string.settings_tmdb_enrichment_row), tmdb, tmdb, stringResource(Res.string.settings_tmdb_enrichment_row_description)),
            "tmdb-language" to DesktopRegistryLabel(stringResource(Res.string.settings_tmdb_language_row), tmdb, tmdb, stringResource(Res.string.settings_tmdb_preferred_language_description)),
            "tmdb-api-key" to DesktopRegistryLabel(stringResource(Res.string.settings_tmdb_key_row), tmdb, tmdb, stringResource(Res.string.settings_tmdb_key_row_description)),
            "mdblist" to DesktopRegistryLabel(ratings, ratings, "", stringResource(Res.string.settings_dest_ratings_description)),
            "mdb-enable" to DesktopRegistryLabel(stringResource(Res.string.settings_ratings_enable), ratings, ratingsSection, stringResource(Res.string.settings_ratings_enable_description)),
            "mdb-show-on-hero" to DesktopRegistryLabel(stringResource(Res.string.settings_ratings_hero), ratings, ratingsSection, stringResource(Res.string.settings_ratings_hero_description)),
            // The page hides its key row while an account provides the ratings.
            "mdb-api-key" to if (!ratingsSettings.showsApiKeySetting) null else
                DesktopRegistryLabel(stringResource(Res.string.settings_mdb_api_key_title), ratings, stringResource(Res.string.settings_ratings_section_key), stringResource(Res.string.settings_mdb_ratings_key_override_description)),
        ) + listOf(
            "tmdb-trailers" to Res.string.settings_tmdb_module_trailers, "tmdb-artwork" to Res.string.settings_tmdb_module_artwork,
            "tmdb-basic-info" to Res.string.settings_tmdb_module_basic_info, "tmdb-details" to Res.string.settings_tmdb_module_details,
            "tmdb-credits" to Res.string.settings_tmdb_module_credits, "tmdb-companies" to Res.string.settings_tmdb_module_production_companies,
            "tmdb-networks" to Res.string.settings_tmdb_module_networks, "tmdb-episodes" to Res.string.settings_tmdb_module_episodes,
            "tmdb-season-posters" to Res.string.settings_tmdb_module_season_posters, "tmdb-more-like-this" to Res.string.settings_tmdb_module_more_like_this,
            "tmdb-collections" to Res.string.settings_tmdb_module_collections,
        ).associate { (key, title) -> key to DesktopRegistryLabel(stringResource(title), tmdb, tmdbUseFor) } + listOf(
            "mdb-imdb" to Res.string.source_imdb, "mdb-tmdb" to Res.string.source_tmdb, "mdb-tomatoes" to Res.string.source_rotten_tomatoes,
            "mdb-metacritic" to Res.string.source_metacritic, "mdb-trakt" to Res.string.source_trakt, "mdb-letterboxd" to Res.string.source_letterboxd,
            "mdb-audience" to Res.string.source_audience_score,
        ).associate { (key, title) -> key to DesktopRegistryLabel(stringResource(title), ratings, ratingsProviders) }
    }

    fun add(
        key: String,
        title: String,
        description: String = "",
        page: String = title,
        section: String = "",
        category: String = generalCategory,
        target: SettingsSearchTarget,
    ) {
        val desktop = desktopWatch[key]
        if (key in desktopWatch && desktop == null) return
        entries += SettingsSearchEntry(
            key = key,
            title = desktop?.title ?: title,
            description = desktop?.description ?: description,
            page = desktop?.page ?: page,
            section = desktop?.section ?: section,
            category = (target as? SettingsSearchTarget.Page)?.page?.category?.let(categories::getValue) ?: category,
            icon = target.icon,
            target = target,
        )
    }

    fun addPage(
        page: SettingsPage,
        key: String,
        title: String,
        description: String,
        category: String = generalCategory,
    ) {
        add(
            key = key,
            title = title,
            description = description,
            page = title,
            category = category,
            target = SettingsSearchTarget.Page(page),
        )
    }

    fun addRow(
        page: SettingsPage,
        key: String,
        title: String,
        description: String = "",
        pageLabel: String,
        section: String,
        category: String = generalCategory,
    ) {
        if (page.parentPage == SettingsPage.Playback && playbackSections.none { it.page == page }) return
        add(
            key = key,
            title = title,
            description = description,
            page = if (page.parentPage == SettingsPage.Playback) playbackPage else pageLabel,
            section = if (page.parentPage == SettingsPage.Playback) pageTitles.getValue(page) else section,
            category = category,
            target = SettingsSearchTarget.Page(page),
        )
    }

    if (switchProfileAvailable) {
        add(
            key = "switch-profile",
            title = stringResource(Res.string.compose_settings_root_switch_profile_title),
            description = stringResource(Res.string.compose_settings_root_switch_profile_description),
            page = accountPage,
            section = stringResource(Res.string.compose_settings_root_account_section),
            category = accountCategory,
            target = SettingsSearchTarget.SwitchProfile,
        )
    }
    addPage(
        page = SettingsPage.Account,
        key = "account",
        title = accountPage,
        description = stringResource(Res.string.compose_settings_root_account_description),
        category = accountCategory,
    )
    addPage(
        page = SettingsPage.TraktAuthentication,
        key = "tracking",
        title = trackingPage,
        description = stringResource(Res.string.compose_settings_root_tracking_description),
        category = accountCategory,
    )
    addPage(
        page = SettingsPage.Appearance,
        key = "appearance",
        title = appearancePage,
        description = stringResource(Res.string.settings_appearance_description),
    )
    addPage(
        page = SettingsPage.Layout,
        key = "layout",
        title = layoutPage,
        description = stringResource(Res.string.compose_settings_root_layout_description),
    )
    addPage(
        page = SettingsPage.About,
        key = "about",
        title = pageTitles.getValue(SettingsPage.About),
        description = stringResource(Res.string.compose_settings_root_about_description),
    )
    playbackSections.forEach { section ->
        addRow(
            page = section.page,
            key = "playback-page-${section.name}",
            title = pageTitles.getValue(section.page),
            description = stringResource(section.descriptionRes),
            pageLabel = playbackPage,
            section = pageTitles.getValue(section.page),
        )
    }
    addPage(
        page = SettingsPage.Advanced,
        key = "advanced",
        title = advancedPage,
        description = stringResource(Res.string.compose_settings_root_advanced_description),
        category = advancedCategory,
    )
    addPage(
        page = SettingsPage.ContentDiscovery,
        key = "content-discovery",
        title = contentDiscoveryPage,
        description = stringResource(Res.string.compose_settings_root_content_discovery_description),
    )
    addRow(
        page = SettingsPage.ContentDiscovery,
        key = "recent-searches",
        title = stringResource(Res.string.settings_content_discovery_recent_searches),
        description = stringResource(Res.string.settings_content_discovery_recent_searches_description),
        pageLabel = contentDiscoveryPage,
        section = stringResource(Res.string.settings_content_discovery_section_search),
    )
    addRow(
        page = SettingsPage.ContentDiscovery,
        key = "hide-unplayable-search-results",
        title = stringResource(Res.string.settings_content_discovery_hide_unplayable),
        description = stringResource(Res.string.settings_content_discovery_hide_unplayable_description),
        pageLabel = contentDiscoveryPage,
        section = stringResource(Res.string.settings_content_discovery_section_search),
    )
    addRow(
        page = SettingsPage.ContentDiscovery,
        key = "streaming-availability-country",
        title = stringResource(Res.string.search_streaming_country),
        pageLabel = contentDiscoveryPage,
        section = stringResource(Res.string.settings_content_discovery_section_search),
    )
    addPage(
        page = SettingsPage.Playback,
        key = "playback",
        title = playbackPage,
        description = stringResource(Res.string.settings_playback_subtitle),
    )
    addPage(
        page = SettingsPage.Streams,
        key = "streams",
        title = streamsPage,
        description = stringResource(Res.string.compose_settings_root_streams_description),
    )
    addPage(
        page = SettingsPage.Integrations,
        key = "integrations",
        title = integrationsPage,
        description = stringResource(Res.string.compose_settings_root_integrations_description),
    )
    if (notificationsEnabled) {
        addPage(
            page = SettingsPage.Notifications,
            key = "notifications",
            title = notificationsPage,
            description = stringResource(Res.string.compose_settings_root_notifications_description),
        )
    }
    if (supportersContributorsPageEnabled) {
        addPage(
            page = SettingsPage.SupportersContributors,
            key = "supporters",
            title = supportersPage,
            description = stringResource(Res.string.about_supporters_contributors_subtitle),
            category = aboutCategory,
        )
    }
    addPage(
        page = SettingsPage.LicensesAttributions,
        key = "licenses-attributions",
        title = licensesPage,
        description = stringResource(Res.string.about_licenses_attributions_subtitle),
        category = aboutCategory,
    )
    listOf(
        PlaybackSearchRow("nuvio-license", stringResource(Res.string.settings_licenses_attributions_nuvio_title), stringResource(Res.string.settings_licenses_attributions_nuvio_license)),
        PlaybackSearchRow("tmdb-attribution", stringResource(Res.string.settings_licenses_attributions_tmdb_title), stringResource(Res.string.settings_licenses_attributions_tmdb_body)),
        PlaybackSearchRow("trakt-attribution", stringResource(Res.string.settings_licenses_attributions_trakt_title), stringResource(Res.string.settings_licenses_attributions_trakt_body)),
        PlaybackSearchRow("simkl-attribution", stringResource(Res.string.settings_licenses_attributions_simkl_title), stringResource(Res.string.settings_licenses_attributions_simkl_body)),
        PlaybackSearchRow("premiumize-attribution", stringResource(Res.string.settings_licenses_attributions_premiumize_title), stringResource(Res.string.settings_licenses_attributions_premiumize_body)),
        PlaybackSearchRow("torbox-attribution", stringResource(Res.string.settings_licenses_attributions_torbox_title), stringResource(Res.string.settings_licenses_attributions_torbox_body)),
        PlaybackSearchRow("mdblist-attribution", stringResource(Res.string.settings_licenses_attributions_mdblist_title), stringResource(Res.string.settings_licenses_attributions_mdblist_body)),
        PlaybackSearchRow("introdb-attribution", stringResource(Res.string.settings_licenses_attributions_introdb_title), stringResource(Res.string.settings_licenses_attributions_introdb_body)),
        PlaybackSearchRow("imdb-datasets", stringResource(Res.string.settings_licenses_attributions_imdb_title), stringResource(Res.string.settings_licenses_attributions_imdb_body)),
        PlaybackSearchRow(
            if (isIos) "mpvkit-license" else "exoplayer-license",
            if (isIos) {
                stringResource(Res.string.settings_licenses_attributions_mpvkit_title)
            } else {
                stringResource(Res.string.settings_licenses_attributions_exoplayer_title)
            },
            if (isIos) {
                stringResource(Res.string.settings_licenses_attributions_mpvkit_license)
            } else {
                stringResource(Res.string.settings_licenses_attributions_exoplayer_license)
            },
        ),
    ).forEach { row ->
        addRow(
            page = SettingsPage.LicensesAttributions,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = licensesPage,
            section = stringResource(Res.string.compose_settings_root_about_section),
            category = aboutCategory,
        )
    }
    if (checkForUpdatesAvailable) {
        add(
            key = "check-updates",
            title = stringResource(Res.string.compose_settings_root_check_updates_title),
            description = stringResource(Res.string.compose_settings_root_check_updates_description),
            page = if (supportersContributorsPageEnabled) supportersPage else licensesPage,
            section = stringResource(Res.string.compose_settings_root_about_section),
            category = aboutCategory,
            target = SettingsSearchTarget.CheckForUpdates,
        )
    }

    addRow(
        page = SettingsPage.Account,
        key = "account-status",
        title = stringResource(Res.string.settings_account_status),
        pageLabel = accountPage,
        section = accountPage,
        category = accountCategory,
    )
    addRow(
        page = SettingsPage.Account,
        key = "account-sign-out",
        title = stringResource(Res.string.settings_account_sign_out),
        pageLabel = accountPage,
        section = accountPage,
        category = accountCategory,
    )
    if (accountDeletionEnabled) {
        addRow(
            page = SettingsPage.Account,
            key = "account-delete",
            title = stringResource(Res.string.settings_account_delete_account),
            description = stringResource(Res.string.settings_account_delete_account_description),
            pageLabel = accountPage,
            section = accountPage,
            category = accountCategory,
        )
    }
    if (isDesktop) {
        // Desktop You pages (design doc Pages → You): rows today's Settings had no search entry for.
        val account = stringResource(Res.string.settings_dest_account)
        val profiles = stringResource(Res.string.settings_dest_profiles)
        val party = stringResource(Res.string.settings_dest_watch_party)
        val together = stringResource(Res.string.settings_party_section_together)
        addRow(
            page = SettingsPage.Account,
            key = "account-sync-now",
            title = stringResource(Res.string.settings_account_sync_now),
            description = stringResource(Res.string.settings_account_sync),
            pageLabel = account,
            section = stringResource(Res.string.settings_account_section),
            category = accountCategory,
        )
        if (switchProfileAvailable) {
            val who = stringResource(Res.string.settings_profiles_section_who)
            addRow(page = SettingsPage.Profiles, key = "profiles-add", title = stringResource(Res.string.settings_profiles_add),
                pageLabel = profiles, section = who, category = accountCategory)
            addRow(page = SettingsPage.Profiles, key = "profiles-edit", title = stringResource(Res.string.settings_profiles_edit),
                description = stringResource(Res.string.settings_profiles_pin_hint), pageLabel = profiles, section = who, category = accountCategory)
        }
        addRow(page = SettingsPage.WatchParty, key = "party-join", title = stringResource(Res.string.settings_party_join),
            description = stringResource(Res.string.settings_party_join_line), pageLabel = party, section = together, category = accountCategory)
        addRow(page = SettingsPage.WatchParty, key = "party-start", title = stringResource(Res.string.settings_party_start),
            description = stringResource(Res.string.party_host_hint), pageLabel = party, section = together, category = accountCategory)
    }

    // Desktop's redesigned Appearance page (design doc Pages → Look) has its own labels and sections.
    val appearanceThemeSection = stringResource(if (isDesktop) Res.string.settings_appearance_theme_section else Res.string.settings_appearance_section_theme)
    val appearanceAppSection = stringResource(if (isDesktop) Res.string.settings_appearance_app_section else Res.string.settings_appearance_section_display)
    addRow(
        page = SettingsPage.Appearance,
        key = "theme",
        title = appearanceThemeSection,
        pageLabel = appearancePage,
        section = appearanceThemeSection,
    )
    addRow(
        page = SettingsPage.Appearance,
        key = "amoled",
        title = stringResource(if (isDesktop) Res.string.settings_appearance_pure_black else Res.string.settings_appearance_amoled_black),
        description = stringResource(if (isDesktop) Res.string.settings_appearance_pure_black_description else Res.string.settings_appearance_amoled_description),
        pageLabel = appearancePage,
        section = if (isDesktop) appearanceThemeSection else appearanceAppSection,
    )
    if (com.nuvio.app.isDesktop) {
        addRow(
            page = SettingsPage.Appearance,
            key = "controller-navigation",
            title = stringResource(Res.string.settings_appearance_controller_navigation),
            description = stringResource(Res.string.settings_appearance_controller_navigation_description),
            pageLabel = appearancePage,
            section = appearanceAppSection,
        )
    }
    if (liquidGlassNativeTabBarSupported) {
        addRow(
            page = SettingsPage.Layout,
            key = "liquid-glass",
            title = stringResource(Res.string.settings_appearance_liquid_glass),
            description = stringResource(Res.string.settings_appearance_liquid_glass_description),
            pageLabel = layoutPage,
            section = stringResource(Res.string.settings_appearance_nav_bar_style),
        )
    }
    addRow(
        page = SettingsPage.Appearance,
        key = "app-icon",
        title = stringResource(if (isDesktop) Res.string.settings_appearance_app_icon_row else Res.string.settings_appearance_app_icon),
        pageLabel = appearancePage,
        section = appearanceAppSection,
    )
    if (isDesktop) {
        // Desktop's Navigation & background page (design doc Pages → Look).
        val navigationPage = stringResource(Res.string.settings_dest_navigation)
        val navigationSection = stringResource(Res.string.settings_navigation_section_navigation)
        val backgroundSection = stringResource(Res.string.settings_navigation_section_background)
        listOf(
            PlaybackSearchRow("navigation-layout", stringResource(Res.string.settings_navigation_layout), stringResource(Res.string.settings_appearance_desktop_navigation), navigationSection),
            PlaybackSearchRow("navigation-bar", stringResource(Res.string.settings_navigation_top_bar_style), stringResource(Res.string.settings_navigation_sidebar_style), navigationSection),
            PlaybackSearchRow("navigation-top-bar-background", stringResource(Res.string.settings_navigation_top_bar_background), "", navigationSection),
            PlaybackSearchRow("navigation-backdrop", stringResource(Res.string.settings_navigation_backdrop), stringResource(Res.string.settings_navigation_backdrop_description), backgroundSection),
            PlaybackSearchRow("navigation-settings-background", stringResource(Res.string.settings_background_row), stringResource(Res.string.settings_background_row_description), backgroundSection),
            PlaybackSearchRow("navigation-page-transition",stringResource(Res.string.settings_navigation_page_transitions), "", backgroundSection),
        ).forEach { row ->
            addRow(
                page = SettingsPage.NavigationBackground,
                key = row.key,
                title = row.title,
                description = row.description,
                pageLabel = navigationPage,
                section = row.sectionOverride.orEmpty(),
            )
        }
    } else if (!isIos) {
        addRow(
            page = SettingsPage.Layout,
            key = "navigation-bar",
            title = stringResource(Res.string.settings_appearance_nav_bar_style),
            pageLabel = layoutPage,
            section = stringResource(Res.string.settings_appearance_nav_bar_style),
        )
    }
    addRow(
        page = SettingsPage.Appearance,
        key = "app-language",
        title = stringResource(if (isDesktop) Res.string.settings_appearance_language_row else Res.string.settings_appearance_app_language),
        pageLabel = appearancePage,
        section = appearanceAppSection,
    )
    addRow(
        // Desktop moved it to Profiles (design doc Pages → You → "Profiles").
        page = if (isDesktop) SettingsPage.Profiles else SettingsPage.Advanced,
        key = "remember-last-profile",
        title = stringResource(Res.string.settings_advanced_remember_last_profile),
        description = stringResource(Res.string.settings_advanced_remember_last_profile_description),
        pageLabel = advancedPage,
        section = stringResource(Res.string.settings_advanced_section_startup),
        category = advancedCategory,
    )
    if (DesktopRendererSettings.isSupported) {
        addRow(
            page = SettingsPage.Advanced,
            key = "desktop-opengl-renderer",
            title = stringResource(Res.string.settings_advanced_opengl_renderer),
            description = stringResource(Res.string.settings_advanced_opengl_renderer_description),
            pageLabel = advancedPage,
            section = stringResource(Res.string.settings_advanced_section_windows_graphics),
            category = advancedCategory,
        )
    }
    if (SentrySettingsRepository.isSupported) {
        addRow(
            page = SettingsPage.Advanced,
            key = "sentry-crash-reports",
            title = stringResource(Res.string.settings_advanced_sentry_reports),
            description = stringResource(Res.string.settings_advanced_sentry_reports_subtitle),
            pageLabel = advancedPage,
            section = stringResource(Res.string.settings_advanced_section_diagnostics),
            category = advancedCategory,
        )
    }
    addRow(
        page = SettingsPage.Advanced,
        key = "clear-cw-cache",
        title = stringResource(Res.string.settings_advanced_clear_cw_cache),
        description = stringResource(Res.string.settings_advanced_clear_cw_cache_subtitle),
        pageLabel = advancedPage,
        section = stringResource(Res.string.settings_advanced_section_cache),
        category = advancedCategory,
    )
    addPage(
        page = SettingsPage.ContinueWatching,
        key = "continue-watching",
        title = continueWatchingPage,
        description = stringResource(Res.string.settings_appearance_continue_watching_description),
    )
    addPage(
        page = SettingsPage.PosterCustomization,
        key = "poster-card-style",
        title = posterStylePage,
        description = stringResource(Res.string.settings_appearance_poster_customization_description),
    )
    if (isDesktop) {
        addPage(
            page = SettingsPage.HoverPreview,
            key = "hover-preview",
            title = hoverPreviewPage,
            description = stringResource(Res.string.settings_appearance_hover_preview_description),
        )
        val hoverSection = stringResource(Res.string.settings_posters_section_hover)
        val postersPageLabel = stringResource(Res.string.settings_dest_posters)
        listOf(
            PlaybackSearchRow("hover-preview-enabled", stringResource(Res.string.settings_posters_hover_preview), stringResource(Res.string.settings_hover_preview_enabled_description)),
            PlaybackSearchRow("poster-hover-mode", stringResource(Res.string.settings_posters_on_hover), stringResource(Res.string.settings_hover_style_description)),
            PlaybackSearchRow("hover-open-delay", stringResource(Res.string.settings_posters_open_delay), stringResource(Res.string.settings_hover_preview_delay_description)),
            PlaybackSearchRow("hover-trailers", stringResource(Res.string.settings_posters_hover_trailers), stringResource(Res.string.settings_hover_preview_trailer_enabled_description)),
            PlaybackSearchRow("hover-trailer-sound", stringResource(Res.string.settings_posters_hover_sound), stringResource(Res.string.settings_hover_preview_trailer_sound_enabled_description)),
            PlaybackSearchRow("hover-trailer-start", stringResource(Res.string.settings_posters_trailer_start), stringResource(Res.string.settings_hover_preview_trailer_start_time_description)),
        ).forEach { row ->
            addRow(
                page = SettingsPage.HoverPreview,
                key = row.key,
                title = row.title,
                description = row.description,
                pageLabel = postersPageLabel,
                section = hoverSection,
            )
        }
    }

    addPage(
        page = SettingsPage.Addons,
        key = "addons",
        title = addonsPage,
        description = stringResource(
            if (personalMediaAddonCopyEnabled) {
                Res.string.settings_content_discovery_addons_description_appstore
            } else {
                Res.string.settings_content_discovery_addons_description
            },
        ),
    )
    addPage(
        page = SettingsPage.MediaServers,
        key = "media-servers",
        title = stringResource(Res.string.compose_settings_page_media_servers),
        description = stringResource(Res.string.settings_content_discovery_media_servers_description),
    )
    if (pluginsEnabled) {
        addPage(
            page = SettingsPage.Plugins,
            key = "plugins",
            title = pluginsPage,
            description = stringResource(Res.string.settings_content_discovery_plugins_description),
        )
    }
    if (isDesktop) {
        // Content pages' own rows (design doc Pages → Content), so search and Overview's Add find them.
        val addonsLabel = stringResource(Res.string.settings_dest_addons)
        addRow(
            page = SettingsPage.Addons,
            key = "addons-install",
            title = stringResource(Res.string.settings_addons_url_row),
            pageLabel = addonsLabel,
            section = stringResource(Res.string.settings_addons_section_add),
        )
        addRow(
            page = SettingsPage.Addons,
            key = "addons-installed",
            title = stringResource(Res.string.settings_addons_section_installed),
            description = stringResource(Res.string.settings_addons_reorder_hint),
            pageLabel = addonsLabel,
            section = stringResource(Res.string.settings_addons_section_installed),
        )
        if (pluginsEnabled) {
            val pluginsLabel = stringResource(Res.string.settings_dest_plugins)
            val pluginsSection = stringResource(Res.string.settings_plugins_section_plugins)
            addRow(
                page = SettingsPage.Plugins,
                key = "plugins-enabled",
                title = stringResource(Res.string.plugins_enable_globally_title),
                description = stringResource(Res.string.plugins_enable_globally_desc),
                pageLabel = pluginsLabel,
                section = pluginsSection,
            )
            addRow(
                page = SettingsPage.Plugins,
                key = "plugins-group-by-repository",
                title = stringResource(Res.string.plugins_group_by_repo_title),
                description = stringResource(Res.string.plugins_group_by_repo_desc),
                pageLabel = pluginsLabel,
                section = pluginsSection,
            )
            addRow(
                page = SettingsPage.Plugins,
                key = "plugins-add-repository",
                title = stringResource(Res.string.settings_plugins_url_row),
                description = stringResource(Res.string.plugins_empty_repos_subtitle),
                pageLabel = pluginsLabel,
                section = stringResource(Res.string.settings_plugins_section_add),
            )
        }
        addRow(
            page = SettingsPage.ContentDiscovery,
            key = "collections-new",
            title = stringResource(Res.string.settings_catalogs_new_collection),
            pageLabel = stringResource(Res.string.settings_dest_catalogs),
            section = stringResource(Res.string.settings_catalogs_section_collections),
        )
        addRow(
            page = SettingsPage.MediaServers,
            key = "media-servers-add",
            title = stringResource(Res.string.settings_servers_section_add),
            description = ServerProviders.registered.joinToString(", ") { it.displayName },
            pageLabel = stringResource(Res.string.settings_dest_media_servers),
            section = stringResource(Res.string.settings_servers_section_add),
        )
    }
    addPage(
        page = SettingsPage.Homescreen,
        key = "home-layout",
        title = homeLayoutPage,
        description = stringResource(Res.string.settings_content_discovery_homescreen_description),
    )
    addPage(
        page = SettingsPage.MetaScreen,
        key = "detail-page",
        title = detailPage,
        description = stringResource(Res.string.settings_content_discovery_meta_screen_description),
    )
    add(
        key = "collections",
        title = collectionsPage,
        description = stringResource(Res.string.settings_content_discovery_collections_description),
        page = layoutPage,
        section = stringResource(Res.string.settings_appearance_section_home),
        category = generalCategory,
        target = SettingsSearchTarget.Collections,
    )

    val playbackPlayer = stringResource(Res.string.settings_playback_section_player)
    val playbackSubtitleAudio = stringResource(Res.string.settings_playback_section_subtitle_audio)
    val playbackStreamSelection = stringResource(Res.string.settings_playback_section_stream_selection)
    val playbackStreamAutoPlay = stringResource(Res.string.settings_playback_section_stream_auto_play)
    val playbackDecoder = stringResource(Res.string.settings_playback_section_decoder)
    val playbackSubtitleRendering = stringResource(Res.string.settings_playback_section_subtitle_rendering)
    val playbackSkipSegments = stringResource(Res.string.settings_playback_section_skip_segments)
    val playbackNextEpisode = stringResource(Res.string.settings_playback_section_next_episode)
    addRow(
        page = SettingsPage.Streams,
        key = "stream-addon-logo",
        title = stringResource(Res.string.settings_stream_addon_logo_title),
        description = stringResource(Res.string.settings_stream_addon_logo_description),
        pageLabel = streamsPage,
        section = stringResource(Res.string.settings_stream_display_section),
    )
    if (!isTablet) {
        addRow(
            page = SettingsPage.Streams,
            key = "stream-background",
            title = stringResource(Res.string.settings_stream_background_title),
            description = stringResource(Res.string.settings_stream_background_description),
            pageLabel = streamsPage,
            section = stringResource(Res.string.settings_stream_display_section),
        )
    }
    addRow(
        page = SettingsPage.Streams,
        key = "stream-size-badges",
        title = stringResource(Res.string.settings_stream_size_badges_title),
        description = stringResource(Res.string.settings_stream_size_badges_description),
        pageLabel = streamsPage,
        section = stringResource(Res.string.settings_stream_badges_section),
    )
    addRow(
        page = SettingsPage.Streams,
        key = "stream-badge-position",
        title = stringResource(Res.string.settings_stream_badge_position_title),
        description = stringResource(Res.string.settings_stream_badge_position_description),
        pageLabel = streamsPage,
        section = stringResource(Res.string.settings_stream_badges_section),
    )
    addRow(
        page = SettingsPage.Streams,
        key = "stream-badge-urls",
        title = stringResource(Res.string.settings_stream_badge_urls_title),
        description = stringResource(Res.string.settings_stream_badge_urls_search_description),
        pageLabel = streamsPage,
        section = stringResource(Res.string.settings_stream_badges_section),
    )
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackPlayer,
        page = SettingsPage.PlaybackInterface,
        rows = listOfNotNull(
            if (!isDesktop) PlaybackSearchRow(
                "legacy-player-layout",
                stringResource(Res.string.settings_playback_legacy_layout),
                stringResource(Res.string.settings_playback_legacy_layout_description),
            ) else null,
            PlaybackSearchRow(
                "loading-overlay",
                stringResource(Res.string.settings_playback_show_loading_overlay),
                stringResource(Res.string.settings_playback_show_loading_overlay_description),
            ),
            PlaybackSearchRow(
                "pause-overlay",
                stringResource(Res.string.settings_playback_pause_overlay),
                stringResource(Res.string.settings_playback_pause_overlay_description),
            ),
            if (PlayerPlatformFeatures.seekPreview) PlaybackSearchRow(
                "seek-preview",
                stringResource(Res.string.settings_playback_seek_preview),
                stringResource(Res.string.settings_playback_seek_preview_description),
            ) else null,
            if (PlayerPlatformFeatures.movieRecommendations) PlaybackSearchRow(
                "movie-recommendations",
                stringResource(Res.string.settings_playback_movie_recommendations),
                stringResource(Res.string.settings_playback_movie_recommendations_description),
            ) else null,
            if (PlayerPlatformFeatures.movieRecommendations) PlaybackSearchRow(
                "movie-recommendation-timing",
                stringResource(Res.string.settings_playback_movie_recommendation_timing),
                stringResource(Res.string.settings_playback_movie_recommendation_timing_description),
            ) else null,
            if (externalPlayerSupported) PlaybackSearchRow(
                "external-player",
                stringResource(Res.string.settings_playback_external_player),
                stringResource(Res.string.settings_playback_external_player_description_android),
                page = SettingsPage.PlaybackPlayer,
            ) else null,
            if (externalPlayerSupported && isIos) PlaybackSearchRow(
                "external-player-app",
                stringResource(Res.string.settings_playback_external_player_app),
                page = SettingsPage.PlaybackPlayer,
            ) else null,
            if (!isDesktop) PlaybackSearchRow(
                "hold-to-speed",
                stringResource(Res.string.settings_playback_hold_to_speed),
                stringResource(Res.string.settings_playback_hold_to_speed_description),
            ) else null,
            if (!isDesktop) PlaybackSearchRow(
                "touch-gestures",
                stringResource(Res.string.settings_playback_touch_gestures),
                stringResource(Res.string.settings_playback_touch_gestures_description),
            ) else null,
            if (!isDesktop) PlaybackSearchRow("hold-speed", stringResource(Res.string.settings_playback_hold_speed)) else null,
            PlaybackSearchRow("exo-chapters", stringResource(Res.string.settings_playback_exo_chapters), stringResource(if (isDesktop) Res.string.settings_playback_chapters_description else Res.string.settings_playback_exo_chapters_description)),
            PlaybackSearchRow("chapter-title", stringResource(Res.string.settings_playback_chapter_title), stringResource(Res.string.settings_playback_chapter_title_description)),
        ),
    )
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackSubtitleAudio,
        page = SettingsPage.PlaybackSubtitles,
        rows = listOf(
            PlaybackSearchRow("preferred-audio", stringResource(Res.string.settings_playback_preferred_audio_language), page = SettingsPage.PlaybackAudio),
            PlaybackSearchRow("secondary-audio", stringResource(Res.string.settings_playback_secondary_audio_language), page = SettingsPage.PlaybackAudio),
            PlaybackSearchRow("subtitle-font", stringResource(Res.string.subtitle_font), stringResource(Res.string.subtitle_font_import_hint)),
            PlaybackSearchRow("subtitle-background-opacity", stringResource(Res.string.subtitle_background_opacity)),
            PlaybackSearchRow("subtitle-background-roundness", stringResource(Res.string.subtitle_background_roundness)),
            PlaybackSearchRow("subtitle-shadow", stringResource(Res.string.subtitle_shadow), stringResource(Res.string.subtitle_shadow_description)),
            PlaybackSearchRow("preferred-subtitles", stringResource(Res.string.settings_playback_preferred_subtitle_language)),
            PlaybackSearchRow("secondary-subtitles", stringResource(Res.string.settings_playback_secondary_subtitle_language)),
        ),
    )
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackStreamSelection,
        page = SettingsPage.PlaybackStreamSelection,
        rows = listOf(
            PlaybackSearchRow(
                "reuse-last-link",
                stringResource(Res.string.settings_playback_reuse_last_link),
                stringResource(Res.string.settings_playback_reuse_last_link_description),
            ),
            PlaybackSearchRow("last-link-cache", stringResource(Res.string.settings_playback_last_link_cache_duration)),
        ),
    )
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackStreamAutoPlay,
        page = SettingsPage.PlaybackStreamSelection,
        rows = buildList {
            add(PlaybackSearchRow("stream-mode", stringResource(Res.string.settings_playback_stream_selection_mode)))
            add(PlaybackSearchRow("regex-pattern", stringResource(Res.string.settings_playback_regex_pattern)))
            add(PlaybackSearchRow("stream-timeout", stringResource(Res.string.settings_playback_stream_timeout), stringResource(Res.string.settings_playback_stream_timeout_description)))
            add(PlaybackSearchRow("source-scope", stringResource(Res.string.settings_playback_source_scope)))
            add(PlaybackSearchRow("allowed-addons", stringResource(Res.string.settings_playback_allowed_addons)))
            if (pluginsEnabled) add(PlaybackSearchRow("allowed-plugins", stringResource(Res.string.settings_playback_allowed_plugins)))
        },
    )
    if (!isIos) {
        addPlaybackRows(
            addRow = ::addRow,
            pageLabel = playbackPage,
            section = playbackDecoder,
            page = SettingsPage.PlaybackVideo,
            rows = buildList {
                if (!isDesktop) {
                    add(PlaybackSearchRow("auto-switch-engine", stringResource(Res.string.settings_playback_auto_switch_engine_on_error), stringResource(Res.string.settings_playback_auto_switch_engine_on_error_description), page = SettingsPage.PlaybackPlayer))
                }
                add(PlaybackSearchRow("decoder-priority", stringResource(Res.string.settings_playback_decoder_priority)))
                if (!isDesktop) {
                    add(PlaybackSearchRow("dv7-hevc", stringResource(Res.string.settings_playback_map_dv7_to_hevc), stringResource(Res.string.settings_playback_map_dv7_to_hevc_description)))
                    add(PlaybackSearchRow("tunneled-playback", stringResource(Res.string.settings_playback_tunneled_playback), stringResource(Res.string.settings_playback_tunneled_playback_description)))
                    add(PlaybackSearchRow("exo-native-memory", stringResource(Res.string.settings_playback_exo_native_memory), stringResource(Res.string.settings_playback_exo_native_memory_description), page = SettingsPage.PlaybackBuffer))
                    add(PlaybackSearchRow("custom-buffers", stringResource(Res.string.settings_playback_buffer_custom), stringResource(Res.string.settings_playback_buffer_custom_description), page = SettingsPage.PlaybackBuffer))
                    add(PlaybackSearchRow("vod-cache", stringResource(Res.string.settings_playback_vod_cache), stringResource(Res.string.settings_playback_vod_cache_description), page = SettingsPage.PlaybackBuffer))
                }
                add(PlaybackSearchRow("remember-audio-delay", stringResource(Res.string.settings_playback_remember_audio_delay), stringResource(Res.string.settings_playback_remember_audio_delay_description), page = SettingsPage.PlaybackAudio))
                add(PlaybackSearchRow("downmix", stringResource(Res.string.settings_playback_downmix), stringResource(Res.string.settings_playback_downmix_description), page = SettingsPage.PlaybackAudio))
            },
        )
        addPlaybackRows(
            addRow = ::addRow,
            pageLabel = playbackPage,
            section = playbackSubtitleRendering,
            page = SettingsPage.PlaybackSubtitles,
            rows = buildList {
                if (!isDesktop) {
                    add(PlaybackSearchRow("libass", stringResource(Res.string.settings_playback_enable_libass), stringResource(Res.string.settings_playback_enable_libass_description)))
                    add(PlaybackSearchRow("libass-render-mode", stringResource(Res.string.settings_playback_render_mode), stringResource(Res.string.settings_playback_render_mode_description)))
                    add(PlaybackSearchRow("libass-render", stringResource(Res.string.settings_playback_render_scale)))
                }
            },
        )
    }
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackSkipSegments,
        page = SettingsPage.PlaybackSkipSegments,
        rows = listOf(
            PlaybackSearchRow("skip-intro", stringResource(Res.string.settings_playback_skip_intro_outro_recap), stringResource(Res.string.settings_playback_skip_intro_outro_recap_description)),
            PlaybackSearchRow("anime-skip", stringResource(Res.string.settings_playback_anime_skip), stringResource(Res.string.settings_playback_anime_skip_description)),
            PlaybackSearchRow("anime-skip-client", stringResource(Res.string.settings_playback_anime_skip_client_id), stringResource(Res.string.settings_playback_anime_skip_client_id_description)),
            PlaybackSearchRow("intro-submit", stringResource(Res.string.settings_playback_intro_submit_enabled), stringResource(Res.string.settings_playback_intro_submit_enabled_description)),
            PlaybackSearchRow("introdb-key", stringResource(Res.string.settings_playback_introdb_api_key), stringResource(Res.string.settings_playback_introdb_api_key_description)),
        ),
    )
    if (isDesktop) {
        val video = stringResource(Res.string.settings_dest_video)
        if (com.nuvio.app.isWindows) {
            val rtx = stringResource(Res.string.settings_video_section_rtx)
            addRow(SettingsPage.PlaybackVideo, "video-rtx-super-resolution", stringResource(Res.string.settings_playback_nvidia_rtx_super_resolution),
                stringResource(Res.string.settings_playback_nvidia_rtx_super_resolution_desc), video, rtx, generalCategory)
            addRow(SettingsPage.PlaybackVideo, "video-rtx-hdr", stringResource(Res.string.settings_playback_nvidia_rtx_hdr),
                stringResource(Res.string.settings_playback_nvidia_rtx_hdr_desc), video, rtx, generalCategory)
        }
        // Streams & sources rows desktop's search lacked.
        val streamsPageLabel = stringResource(Res.string.settings_dest_streams)
        val failsSection = stringResource(Res.string.settings_streams_section_fails)
        val resultsSection = stringResource(Res.string.settings_streams_section_results)
        addRow(SettingsPage.PlaybackStreamSelection, "playback-fallback-next", stringResource(Res.string.settings_streams_try_next),
            stringResource(Res.string.settings_playback_fallback_next_source_description), streamsPageLabel, failsSection, generalCategory)
        addRow(SettingsPage.PlaybackStreamSelection, "playback-fallback-max-sources", stringResource(Res.string.settings_streams_sources_to_try),
            "", streamsPageLabel, failsSection, generalCategory)
        addRow(SettingsPage.PlaybackStreamSelection, "playback-fallback-startup-timeout", stringResource(Res.string.settings_streams_start_time),
            "", streamsPageLabel, failsSection, generalCategory)
        addRow(SettingsPage.Streams, "stream-badges-in-player", stringResource(Res.string.settings_streams_badges_in_player),
            stringResource(Res.string.settings_stream_badges_in_player_description), streamsPageLabel, resultsSection, generalCategory)
        addRow(SettingsPage.Streams, "stream-player-badge-pack", stringResource(Res.string.settings_streams_player_pack),
            "", streamsPageLabel, resultsSection, generalCategory)
        // Player rows desktop's search lacked (desktop shows them on the Player page).
        val playerPage = stringResource(Res.string.settings_dest_player)
        val controlsSection = stringResource(Res.string.settings_player_section_controls)
        addRow(SettingsPage.PlaybackInterface, "playback-loading-status", stringResource(Res.string.settings_player_loading_steps),
            stringResource(Res.string.playback_show_loading_status_sub), playerPage, controlsSection, generalCategory)
        addRow(SettingsPage.PlaybackInterface, "playback-parental-guide", stringResource(Res.string.settings_player_content_warnings),
            stringResource(Res.string.settings_playback_parental_guide_description), playerPage, controlsSection, generalCategory)
        addRow(SettingsPage.PlaybackInterface, "playback-hold-to-speed", stringResource(Res.string.settings_player_hold_to_speed),
            stringResource(Res.string.settings_player_hold_to_speed_description), playerPage, controlsSection, generalCategory)
        addRow(SettingsPage.PlaybackInterface, "playback-hold-speed", stringResource(Res.string.settings_player_hold_speed),
            "", playerPage, controlsSection, generalCategory)
        addRow(SettingsPage.PlaybackPlayer, "player-football-lineups", stringResource(Res.string.settings_player_section_lineups),
            stringResource(Res.string.football_lineups_pitchapi_key_description), playerPage, stringResource(Res.string.settings_player_section_lineups), generalCategory)
        val upNextPage = stringResource(Res.string.settings_dest_up_next)
        val nextSection = stringResource(Res.string.settings_upnext_section_next)
        addRow(SettingsPage.PlaybackUpNext, "playback-auto-play-fallback", stringResource(Res.string.settings_upnext_fallback),
            stringResource(Res.string.settings_playback_auto_play_next_episode_fallback_description), upNextPage, nextSection, generalCategory)
        addRow(SettingsPage.PlaybackUpNext, "playback-reuse-binge", stringResource(Res.string.settings_upnext_reuse_group),
            stringResource(Res.string.settings_playback_reuse_binge_group_description), upNextPage, nextSection, generalCategory)
        addRow(SettingsPage.PlaybackUpNext, "playback-preload-next", stringResource(Res.string.settings_upnext_preload),
            stringResource(Res.string.settings_playback_preload_next_episode_description), upNextPage, nextSection, generalCategory)
        if (PlayerPlatformFeatures.sleepTimer) {
            addRow(SettingsPage.PlaybackUpNext, "playback-still-watching", stringResource(Res.string.settings_upnext_still_watching),
                stringResource(Res.string.settings_upnext_still_watching_description), upNextPage, nextSection, generalCategory)
        }
        addRow(SettingsPage.PlaybackSkipSegments, "playback-auto-skip-segments", stringResource(Res.string.settings_upnext_auto_skip),
            stringResource(Res.string.settings_upnext_auto_skip_description), upNextPage, stringResource(Res.string.settings_upnext_section_skipping), generalCategory)
        val downloads = stringResource(Res.string.settings_dest_downloads)
        val storage = stringResource(Res.string.settings_downloads_section)
        addRow(SettingsPage.Downloads, "downloads-folder", stringResource(Res.string.settings_downloads_folder), "", downloads, storage, generalCategory)
        addRow(SettingsPage.Downloads, "downloads-space", stringResource(Res.string.settings_downloads_space), "", downloads, storage, generalCategory)
    }
    // P2P streaming's rows (missing from search until the Overview check, 29 Nov).
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = stringResource(Res.string.settings_playback_section_p2p),
        page = SettingsPage.PlaybackP2p,
        rows = listOf(
            PlaybackSearchRow("p2p-enabled", stringResource(Res.string.settings_p2p_title), stringResource(Res.string.settings_p2p_subtitle)),
            PlaybackSearchRow("p2p-hide-stats", stringResource(Res.string.settings_p2p_hide_stats_title), stringResource(Res.string.settings_p2p_hide_stats_subtitle)),
            PlaybackSearchRow("p2p-clear-cache", stringResource(Res.string.settings_p2p_clear_cache_title)),
        ),
    )
    addPlaybackRows(
        addRow = ::addRow,
        pageLabel = playbackPage,
        section = playbackNextEpisode,
        page = SettingsPage.PlaybackUpNext,
        rows = listOf(
            PlaybackSearchRow("auto-play-next", stringResource(Res.string.settings_playback_auto_play_next_episode), stringResource(Res.string.settings_playback_auto_play_next_episode_description)),
            PlaybackSearchRow("prefer-binge", stringResource(Res.string.settings_playback_prefer_binge_group), stringResource(Res.string.settings_playback_prefer_binge_group_description)),
            PlaybackSearchRow("threshold-mode", stringResource(Res.string.settings_playback_threshold_mode)),
            PlaybackSearchRow("threshold-percent", stringResource(Res.string.settings_playback_threshold_percentage), stringResource(Res.string.settings_playback_threshold_percentage_description)),
            PlaybackSearchRow("threshold-minutes", stringResource(Res.string.settings_playback_minutes_before_end), stringResource(Res.string.settings_playback_minutes_before_end_description)),
        ),
    )

    if (isDesktop) {
        // Desktop's Home page (design doc Pages → Look → Home) holds Continue Watching under its own labels.
        addContinueWatchingRows(
            addRow = ::addRow,
            pageLabel = stringResource(Res.string.settings_dest_home),
            section = stringResource(Res.string.settings_home_section_continue_watching),
            rows = listOf(
                PlaybackSearchRow("show-continue-watching", stringResource(Res.string.settings_home_show_continue_watching), stringResource(Res.string.settings_continue_watching_show_description)),
                PlaybackSearchRow("card-style", stringResource(Res.string.settings_home_cw_card_style), stringResource(Res.string.settings_continue_watching_section_card_style)),
                PlaybackSearchRow("click-action", stringResource(Res.string.settings_home_cw_on_select), stringResource(Res.string.settings_continue_watching_click_action_description)),
                PlaybackSearchRow("sort-mode", stringResource(Res.string.settings_home_cw_sort), stringResource(Res.string.settings_continue_watching_sort_mode_split_upcoming)),
                PlaybackSearchRow("unaired-next-up", stringResource(Res.string.settings_home_cw_unaired), stringResource(Res.string.settings_continue_watching_show_unaired_next_up_description)),
                PlaybackSearchRow("up-next", stringResource(Res.string.settings_home_cw_furthest), stringResource(Res.string.settings_continue_watching_up_next_description)),
                PlaybackSearchRow("episode-thumbnails", stringResource(Res.string.settings_home_cw_thumbnails), stringResource(Res.string.settings_continue_watching_use_episode_thumbnails_description)),
                PlaybackSearchRow("blur-next-up", stringResource(Res.string.settings_home_cw_blur), stringResource(Res.string.settings_continue_watching_blur_next_up_description)),
                PlaybackSearchRow("resume-prompt", stringResource(Res.string.settings_home_cw_resume_prompt), stringResource(Res.string.settings_continue_watching_resume_prompt_description)),
            ),
        )
    } else {
        addContinueWatchingRows(
            addRow = ::addRow,
            pageLabel = continueWatchingPage,
            section = stringResource(Res.string.settings_continue_watching_section_visibility),
            rows = listOf(
                PlaybackSearchRow(
                    "show-continue-watching",
                    stringResource(Res.string.settings_continue_watching_show_title),
                    stringResource(Res.string.settings_continue_watching_show_description),
                ),
            ),
        )
        addContinueWatchingRows(
            addRow = ::addRow,
            pageLabel = continueWatchingPage,
            section = stringResource(Res.string.settings_continue_watching_section_up_next_behavior),
            rows = listOf(
                PlaybackSearchRow("episode-thumbnails", stringResource(Res.string.settings_continue_watching_use_episode_thumbnails_title), stringResource(Res.string.settings_continue_watching_use_episode_thumbnails_description)),
                PlaybackSearchRow("up-next", stringResource(Res.string.settings_continue_watching_up_next_title), stringResource(Res.string.settings_continue_watching_up_next_description)),
                PlaybackSearchRow("unaired-next-up", stringResource(Res.string.settings_continue_watching_show_unaired_next_up_title), stringResource(Res.string.settings_continue_watching_show_unaired_next_up_description)),
                PlaybackSearchRow("blur-next-up", stringResource(Res.string.settings_continue_watching_blur_next_up_title), stringResource(Res.string.settings_continue_watching_blur_next_up_description)),
                PlaybackSearchRow("click-action", stringResource(Res.string.settings_continue_watching_click_action_title), stringResource(Res.string.settings_continue_watching_click_action_description)),
            ),
        )
        addContinueWatchingRows(
            addRow = ::addRow,
            pageLabel = continueWatchingPage,
            section = stringResource(Res.string.settings_continue_watching_section_on_launch),
            rows = listOf(
                PlaybackSearchRow("resume-prompt", stringResource(Res.string.settings_continue_watching_resume_prompt_title), stringResource(Res.string.settings_continue_watching_resume_prompt_description)),
            ),
        )

    }

    if (isDesktop) {
        // Desktop's Posters & hover page (design doc Pages → Look) keeps every poster, depth and custom poster row.
        val postersPage = stringResource(Res.string.settings_dest_posters)
        val postersSection = stringResource(Res.string.settings_posters_section_posters)
        val depthSection = stringResource(Res.string.settings_posters_section_depth)
        val customSection = stringResource(Res.string.settings_posters_section_custom)
        listOf(
            PlaybackSearchRow("poster-width", stringResource(Res.string.settings_posters_width), stringResource(Res.string.settings_poster_description), postersSection),
            PlaybackSearchRow("poster-radius", stringResource(Res.string.settings_posters_corners), stringResource(Res.string.settings_poster_description), postersSection),
            PlaybackSearchRow("poster-hide-labels", stringResource(Res.string.settings_posters_show_titles), stringResource(Res.string.settings_poster_hide_labels), postersSection),
            PlaybackSearchRow("poster-landscape", stringResource(Res.string.settings_posters_landscape), stringResource(Res.string.settings_posters_landscape_description), postersSection),
            PlaybackSearchRow("poster-landscape-logo", stringResource(Res.string.settings_posters_landscape_logo), stringResource(Res.string.settings_posters_landscape_logo_description), postersSection),
            PlaybackSearchRow("poster-animated-artwork", stringResource(Res.string.settings_posters_animated_artwork), "", postersSection),
            PlaybackSearchRow("poster-reset", stringResource(Res.string.settings_posters_reset), "", postersSection),
            PlaybackSearchRow("card-depth-effect", stringResource(Res.string.settings_posters_depth_effect), stringResource(Res.string.settings_card_depth_description), depthSection),
            PlaybackSearchRow("card-depth-edge", stringResource(Res.string.settings_card_depth_edge), "", depthSection),
            PlaybackSearchRow("card-depth-sheen", stringResource(Res.string.settings_card_depth_sheen), "", depthSection),
            PlaybackSearchRow("card-depth-coverage", stringResource(Res.string.settings_card_depth_edge_coverage), "", depthSection),
            PlaybackSearchRow("card-depth-apply-to", stringResource(Res.string.settings_card_depth_apply_to), "", depthSection),
            PlaybackSearchRow("card-depth-fine-tune", stringResource(Res.string.settings_card_depth_fine_tune), stringResource(Res.string.settings_posters_fine_tune_description), depthSection),
            PlaybackSearchRow("card-depth-reset", stringResource(Res.string.settings_posters_reset_depth), "", depthSection),
            PlaybackSearchRow("custom-source", stringResource(Res.string.settings_posters_custom_source), stringResource(Res.string.settings_custom_poster_description), customSection),
            PlaybackSearchRow("custom-screens", stringResource(Res.string.settings_posters_custom_use_on), "", customSection),
        ).forEach { row ->
            addRow(
                page = SettingsPage.PosterCustomization,
                key = "poster-${row.key}",
                title = row.title,
                description = row.description,
                pageLabel = postersPage,
                section = row.sectionOverride.orEmpty(),
            )
        }
    } else {
        val posterSection = stringResource(Res.string.settings_poster_card_style)
        listOf(
            PlaybackSearchRow("poster-width", stringResource(Res.string.settings_poster_card_width)),
            PlaybackSearchRow("poster-radius", stringResource(Res.string.settings_poster_card_radius)),
            PlaybackSearchRow("poster-landscape", stringResource(Res.string.settings_poster_landscape_mode)),
            PlaybackSearchRow("poster-hide-labels", stringResource(Res.string.settings_poster_hide_labels)),
        ).forEach { row ->
            addRow(
                page = SettingsPage.PosterCustomization,
                key = "poster-${row.key}",
                title = row.title,
                description = row.description,
                pageLabel = posterStylePage,
                section = posterSection,
            )
        }

        val cardDepthSection = stringResource(Res.string.settings_card_depth_title)
        listOf(
            PlaybackSearchRow("card-depth-effect", cardDepthSection, stringResource(Res.string.settings_card_depth_description)),
            PlaybackSearchRow("card-depth-edge", stringResource(Res.string.settings_card_depth_edge)),
            PlaybackSearchRow("card-depth-sheen", stringResource(Res.string.settings_card_depth_sheen)),
        ).forEach { row ->
            addRow(
                page = SettingsPage.PosterCustomization,
                key = "poster-${row.key}",
                title = row.title,
                description = row.description,
                pageLabel = posterStylePage,
                section = cardDepthSection,
            )
        }

    }

    val homeLayoutSection = stringResource(Res.string.settings_homescreen_section_hero)
    if (isDesktop) {
        val heroSection = stringResource(Res.string.settings_home_section_hero)
        val rowsSection = stringResource(Res.string.settings_home_section_rows)
        listOf(
            PlaybackSearchRow("home-hero", stringResource(Res.string.settings_home_show_hero), stringResource(Res.string.settings_homescreen_show_hero_description), heroSection),
            PlaybackSearchRow("home-hero-sources", stringResource(Res.string.settings_home_hero_catalogs), stringResource(Res.string.settings_home_hero_catalogs_description), heroSection),
            PlaybackSearchRow("home-catalogs", stringResource(Res.string.settings_home_catalogs), stringResource(Res.string.settings_homescreen_summary_hint), rowsSection),
            PlaybackSearchRow("home-catalog-type", stringResource(Res.string.settings_home_show_catalog_type), stringResource(Res.string.layout_catalog_type_sub), rowsSection),
            PlaybackSearchRow("home-hide-unreleased", stringResource(Res.string.settings_home_hide_unreleased), stringResource(Res.string.layout_hide_unreleased_sub), rowsSection),
            PlaybackSearchRow("home-reset", stringResource(Res.string.settings_home_reset), "", rowsSection),
        ).forEach { row ->
            addRow(
                page = SettingsPage.Homescreen,
                key = row.key,
                title = row.title,
                description = row.description,
                pageLabel = stringResource(Res.string.settings_dest_home),
                section = row.sectionOverride.orEmpty(),
            )
        }
    } else listOf(
        PlaybackSearchRow("home-hero", stringResource(Res.string.settings_homescreen_show_hero), stringResource(Res.string.settings_homescreen_show_hero_description)),
        PlaybackSearchRow("home-catalog-type", stringResource(Res.string.layout_catalog_type), stringResource(Res.string.layout_catalog_type_sub)),
        PlaybackSearchRow("home-hide-unreleased", stringResource(Res.string.layout_hide_unreleased), stringResource(Res.string.layout_hide_unreleased_sub)),
        PlaybackSearchRow("home-hero-sources", stringResource(Res.string.settings_homescreen_section_hero_sources)),
        PlaybackSearchRow("home-catalogs", stringResource(Res.string.settings_homescreen_section_catalogs)),
    ).forEach { row ->
        addRow(
            page = SettingsPage.Homescreen,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = homeLayoutPage,
            section = homeLayoutSection,
        )
    }

    if (isDesktop) {
        // Desktop's Details page (design doc Pages → Look → Details page) and its sections.
        val appearance = stringResource(Res.string.settings_details_section_appearance)
        val episodes = stringResource(Res.string.settings_details_section_episodes)
        val trailers = stringResource(Res.string.settings_details_section_trailers)
        val sections = stringResource(Res.string.settings_details_section_sections)
        val trailersInApp = AppFeaturePolicy.trailerPlaybackMode == TrailerPlaybackMode.IN_APP
        listOfNotNull(
            PlaybackSearchRow("meta-background-mode", stringResource(Res.string.settings_details_background), stringResource(Res.string.settings_meta_background_mode_description), appearance),
            if (supportsPosterNavigationMotion) PlaybackSearchRow("meta-poster-transition", stringResource(Res.string.settings_details_poster_transition), stringResource(Res.string.settings_meta_poster_transition_description), appearance) else null,
            PlaybackSearchRow("meta-tabs", stringResource(Res.string.settings_details_grouped_tabs), stringResource(Res.string.settings_meta_tab_layout_description), appearance),
            PlaybackSearchRow("meta-episode-cards", stringResource(Res.string.settings_details_episode_cards), stringResource(Res.string.settings_meta_episode_cards_description), episodes),
            PlaybackSearchRow("meta-blur-episodes", stringResource(Res.string.settings_details_blur_unwatched), stringResource(Res.string.settings_details_blur_unwatched_description), episodes),
            PlaybackSearchRow(
                "meta-episode-ratings", stringResource(Res.string.settings_details_episode_ratings),
                listOf(
                    stringResource(Res.string.layout_episode_ratings_sub),
                    stringResource(Res.string.layout_ratings_show),
                    stringResource(Res.string.layout_ratings_hide),
                    stringResource(Res.string.layout_ratings_hide_unwatched),
                ).joinToString(" "),
                episodes,
            ),
            PlaybackSearchRow("meta-shuffle", stringResource(Res.string.settings_details_shuffle), stringResource(Res.string.layout_random_episode_sub), episodes),
            if (trailersInApp && AppFeaturePolicy.heroTrailerPlaybackSupported) PlaybackSearchRow("meta-hero-trailer", stringResource(Res.string.settings_details_hero_trailer), stringResource(Res.string.settings_meta_hero_trailer_playback_description), trailers) else null,
            if (trailersInApp && YouTubeEmbed.supported) PlaybackSearchRow("meta-trailer-player", stringResource(Res.string.settings_details_trailer_player), stringResource(Res.string.settings_trailer_player_description), trailers) else null,
            PlaybackSearchRow("meta-tabs-order", stringResource(Res.string.settings_details_tabs_order), stringResource(Res.string.settings_details_tabs_order_description), sections),
            PlaybackSearchRow(
                "meta-overall-ratings", stringResource(Res.string.settings_details_overall_ratings),
                stringResource(Res.string.layout_overall_ratings_sub_on) + " " + stringResource(Res.string.layout_overall_ratings_sub_off),
                sections,
            ),
            PlaybackSearchRow("meta-reset-sections", stringResource(Res.string.settings_details_reset_sections), "", sections),
        ).forEach { row ->
            addRow(
                page = SettingsPage.MetaScreen,
                key = row.key,
                title = row.title,
                description = row.description,
                pageLabel = stringResource(Res.string.settings_dest_details),
                section = row.sectionOverride.orEmpty(),
            )
        }
    } else {
        val detailAppearanceSection = stringResource(Res.string.settings_meta_section_appearance)
        if (supportsPosterNavigationMotion) {
            addRow(
                page = SettingsPage.MetaScreen,
                key = "meta-poster-transition",
                title = stringResource(Res.string.settings_meta_poster_transition),
                description = stringResource(Res.string.settings_meta_poster_transition_description),
                pageLabel = detailPage,
                section = detailAppearanceSection,
            )
        }
        listOf(
            PlaybackSearchRow("meta-background-mode", stringResource(Res.string.settings_meta_background_mode), stringResource(Res.string.settings_meta_background_mode_description)),
            PlaybackSearchRow("meta-tabs", stringResource(Res.string.settings_meta_tab_layout), stringResource(Res.string.settings_meta_tab_layout_description)),
            PlaybackSearchRow(
                "meta-overall-ratings",
                stringResource(Res.string.layout_overall_ratings),
                stringResource(Res.string.layout_overall_ratings_sub_on) + " " +
                    stringResource(Res.string.layout_overall_ratings_sub_off),
            ),
            PlaybackSearchRow(
                "meta-episode-ratings",
                stringResource(Res.string.layout_episode_ratings),
                listOf(
                    stringResource(Res.string.layout_episode_ratings_sub),
                    stringResource(Res.string.layout_ratings_show),
                    stringResource(Res.string.layout_ratings_hide),
                    stringResource(Res.string.layout_ratings_hide_unwatched),
                ).joinToString(" "),
            ),
            PlaybackSearchRow("meta-episode-cards", stringResource(Res.string.settings_meta_episode_cards), stringResource(Res.string.settings_meta_episode_cards_description)),
            PlaybackSearchRow("meta-shuffle", stringResource(Res.string.random_episode_title), stringResource(Res.string.layout_random_episode_sub)),
            PlaybackSearchRow("meta-blur-episodes", stringResource(Res.string.settings_meta_blur_unwatched_episodes), stringResource(Res.string.settings_meta_blur_unwatched_episodes_description)),
        ).forEach { row ->
            addRow(
                page = SettingsPage.MetaScreen,
                key = row.key,
                title = row.title,
                description = row.description,
                pageLabel = detailPage,
                section = detailAppearanceSection,
            )
        }
    }
    val detailSectionsSection = stringResource(Res.string.settings_meta_section_sections)
    listOf(
        PlaybackSearchRow("meta-overview", stringResource(Res.string.settings_meta_overview), stringResource(Res.string.settings_meta_overview_description)),
        PlaybackSearchRow("meta-actions", stringResource(Res.string.settings_meta_actions), stringResource(Res.string.settings_meta_actions_description)),
        PlaybackSearchRow("meta-details", stringResource(Res.string.settings_meta_details), stringResource(Res.string.settings_meta_details_description)),
        PlaybackSearchRow("meta-trailers", stringResource(Res.string.settings_meta_trailers), stringResource(Res.string.settings_meta_trailers_description)),
        PlaybackSearchRow("meta-cast", stringResource(Res.string.settings_meta_cast), stringResource(Res.string.settings_meta_cast_description)),
        PlaybackSearchRow("meta-episodes", stringResource(Res.string.settings_meta_episodes), stringResource(Res.string.settings_meta_episodes_description)),
        PlaybackSearchRow("meta-production", stringResource(Res.string.settings_meta_production), stringResource(Res.string.settings_meta_production_description)),
        PlaybackSearchRow("meta-more-like-this", stringResource(Res.string.settings_meta_more_like_this), stringResource(Res.string.settings_meta_more_like_this_description)),
        PlaybackSearchRow("meta-collection", stringResource(Res.string.settings_meta_collection), stringResource(Res.string.settings_meta_collection_description)),
        PlaybackSearchRow("meta-comments", stringResource(Res.string.settings_meta_comments), stringResource(Res.string.settings_meta_comments_description)),
    ).forEach { row ->
        addRow(
            page = SettingsPage.MetaScreen,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = detailPage,
            section = detailSectionsSection,
        )
    }

    addPage(
        page = SettingsPage.TmdbEnrichment,
        key = "tmdb",
        title = tmdbPage,
        description = stringResource(Res.string.settings_integrations_tmdb_description),
    )
    addPage(
        page = SettingsPage.MdbListRatings,
        key = "mdblist",
        title = mdbListPage,
        description = stringResource(Res.string.settings_integrations_mdblist_description),
    )
    val tmdbModulesSection = stringResource(Res.string.settings_tmdb_section_modules)
    listOf(
        PlaybackSearchRow("tmdb-enable", stringResource(Res.string.settings_tmdb_enable_enrichment), stringResource(Res.string.settings_tmdb_enable_enrichment_description), stringResource(Res.string.settings_tmdb_section_title)),
        PlaybackSearchRow("tmdb-api-key", stringResource(Res.string.settings_tmdb_personal_api_key), stringResource(Res.string.settings_tmdb_api_key_override_description), stringResource(Res.string.settings_tmdb_section_title)),
        PlaybackSearchRow("tmdb-language", stringResource(Res.string.settings_tmdb_preferred_language), stringResource(Res.string.settings_tmdb_preferred_language_description), stringResource(Res.string.settings_tmdb_section_localization)),
        PlaybackSearchRow("tmdb-trailers", stringResource(Res.string.settings_tmdb_module_trailers), stringResource(Res.string.settings_tmdb_module_trailers_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-artwork", stringResource(Res.string.settings_tmdb_module_artwork), stringResource(Res.string.settings_tmdb_module_artwork_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-basic-info", stringResource(Res.string.settings_tmdb_module_basic_info), stringResource(Res.string.settings_tmdb_module_basic_info_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-details", stringResource(Res.string.settings_tmdb_module_details), stringResource(Res.string.settings_tmdb_module_details_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-credits", stringResource(Res.string.settings_tmdb_module_credits), stringResource(Res.string.settings_tmdb_module_credits_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-companies", stringResource(Res.string.settings_tmdb_module_production_companies), stringResource(Res.string.settings_tmdb_module_production_companies_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-networks", stringResource(Res.string.settings_tmdb_module_networks), stringResource(Res.string.settings_tmdb_module_networks_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-episodes", stringResource(Res.string.settings_tmdb_module_episodes), stringResource(Res.string.settings_tmdb_module_episodes_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-season-posters", stringResource(Res.string.settings_tmdb_module_season_posters), stringResource(Res.string.settings_tmdb_module_season_posters_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-more-like-this", stringResource(Res.string.settings_tmdb_module_more_like_this), stringResource(Res.string.settings_tmdb_module_more_like_this_description), tmdbModulesSection),
        PlaybackSearchRow("tmdb-collections", stringResource(Res.string.settings_tmdb_module_collections), stringResource(Res.string.settings_tmdb_module_collections_description), tmdbModulesSection),
    ).forEach { row ->
        addRow(
            page = SettingsPage.TmdbEnrichment,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = tmdbPage,
            section = row.sectionOverride ?: tmdbModulesSection,
        )
    }

    listOf(
        PlaybackSearchRow("mdb-enable", stringResource(Res.string.settings_mdb_enable_ratings), stringResource(Res.string.settings_mdb_enable_ratings_description), stringResource(Res.string.settings_mdb_section_title)),
        PlaybackSearchRow("mdb-show-on-hero", stringResource(Res.string.settings_mdb_show_on_hero), stringResource(Res.string.settings_mdb_show_on_hero_description), stringResource(Res.string.settings_mdb_section_title)),
        PlaybackSearchRow("mdb-api-key", stringResource(Res.string.settings_mdb_api_key_title), stringResource(Res.string.settings_mdb_api_key_description), stringResource(Res.string.settings_mdb_section_api_key)),
        PlaybackSearchRow("mdb-imdb", stringResource(Res.string.source_imdb), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-tmdb", stringResource(Res.string.source_tmdb), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-tomatoes", stringResource(Res.string.source_rotten_tomatoes), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-metacritic", stringResource(Res.string.source_metacritic), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-trakt", stringResource(Res.string.source_trakt), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-letterboxd", stringResource(Res.string.source_letterboxd), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
        PlaybackSearchRow("mdb-audience", stringResource(Res.string.source_audience_score), "", stringResource(Res.string.settings_mdb_section_rating_providers)),
    ).forEach { row ->
        addRow(
            page = SettingsPage.MdbListRatings,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = mdbListPage,
            section = row.sectionOverride ?: stringResource(Res.string.settings_mdb_section_title),
        )
    }

    if (isDesktop) {
        // Rows desktop's Services pages show that today's registry lacked.
        val ratingsLabel = stringResource(Res.string.settings_dest_ratings)
        addRow(SettingsPage.MdbListRatings, "mdb-mal", stringResource(Res.string.source_mal), "", ratingsLabel, stringResource(Res.string.settings_ratings_section_providers))
        val integrationsLabel = stringResource(Res.string.settings_dest_integrations)
        val otherSection = stringResource(Res.string.settings_integrations_section_other)
        if (DiscordRichPresenceRepository.isSupported) {
            addRow(SettingsPage.Integrations, "integrations-discord", stringResource(Res.string.settings_advanced_discord_rich_presence),
                stringResource(Res.string.settings_advanced_discord_rich_presence_description), integrationsLabel, otherSection)
        }
        addRow(SettingsPage.Integrations, "integrations-kinopoisk", stringResource(Res.string.settings_integrations_kinopoisk_key),
            stringResource(Res.string.settings_kinopoisk_description), integrationsLabel, otherSection)
        if (com.nuvio.app.features.go3.Go3Catalog.loader != null) {
            addRow(SettingsPage.Integrations, "integrations-go3", "Go3", stringResource(Res.string.settings_integrations_go3_reset), integrationsLabel, "Go3")
        }
        // Debrid (desktop redesign): Accounts, Links, Results, Filters and the Filters sub-page.
        val debridLabel = stringResource(Res.string.settings_dest_debrid)
        val debridLinks = stringResource(Res.string.settings_debrid_section_links)
        val debridResults = stringResource(Res.string.settings_debrid_section_results)
        val debridFilters = stringResource(Res.string.settings_debrid_section_filters)
        addRow(SettingsPage.Debrid, "debrid-accounts", stringResource(Res.string.settings_debrid_section_accounts),
            stringResource(Res.string.settings_debrid_section_providers), debridLabel, stringResource(Res.string.settings_debrid_section_accounts))
        addRow(SettingsPage.Debrid, "debrid-cloud-library", stringResource(Res.string.settings_debrid_cloud_library),
            stringResource(Res.string.settings_debrid_cloud_library_description), debridLabel, debridLinks)
        addRow(SettingsPage.Debrid, "debrid-resolve-links", stringResource(Res.string.settings_debrid_enable),
            stringResource(Res.string.settings_debrid_enable_description), debridLabel, debridLinks)
        addRow(SettingsPage.Debrid, "debrid-resolve-with", stringResource(Res.string.settings_debrid_resolve_with),
            stringResource(Res.string.settings_debrid_resolve_with_description), debridLabel, debridLinks)
        addRow(SettingsPage.Debrid, "debrid-prepare", stringResource(Res.string.settings_debrid_prepare_instant_playback),
            stringResource(Res.string.settings_debrid_prepare_instant_playback_description), debridLabel, debridLinks)
        addRow(SettingsPage.Debrid, "debrid-max-results", stringResource(Res.string.settings_debrid_max_results),
            stringResource(Res.string.settings_debrid_max_results_desc), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-sort", stringResource(Res.string.settings_debrid_sort_results),
            stringResource(Res.string.settings_debrid_sort_results_desc), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-per-resolution", stringResource(Res.string.settings_debrid_per_resolution_limit),
            stringResource(Res.string.settings_debrid_per_resolution_limit_desc), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-per-quality", stringResource(Res.string.settings_debrid_per_quality_limit),
            stringResource(Res.string.settings_debrid_per_quality_limit_desc), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-size", stringResource(Res.string.settings_debrid_size_range),
            stringResource(Res.string.settings_debrid_size_range_desc), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-name-template", stringResource(Res.string.settings_debrid_name_template),
            stringResource(Res.string.settings_debrid_name_template_description), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-description-template", stringResource(Res.string.settings_debrid_description_template),
            stringResource(Res.string.settings_debrid_description_template_description), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-reset-templates", stringResource(Res.string.settings_debrid_formatter_reset_title),
            stringResource(Res.string.settings_debrid_formatter_reset_subtitle), debridLabel, debridResults)
        addRow(SettingsPage.Debrid, "debrid-filters", stringResource(Res.string.settings_debrid_section_filters),
            stringResource(Res.string.settings_debrid_filters_description), debridLabel, debridFilters)
        addRow(SettingsPage.DebridFilters, "debrid-more-filters", stringResource(Res.string.settings_debrid_more_filters),
            stringResource(Res.string.settings_debrid_more_filters_description), debridLabel, debridFilters)
        if (FootballLineupsKey.isSupported) {
            val lineups = stringResource(Res.string.settings_integrations_section_lineups)
            addRow(SettingsPage.Integrations, "integrations-football-lineups", stringResource(Res.string.settings_integrations_lineups_key),
                stringResource(Res.string.settings_integrations_lineups_none), integrationsLabel, lineups)
        }
    }

    if (notificationsEnabled) {
        val notificationsAlerts = stringResource(Res.string.settings_notifications_section_alerts)
        addRow(
            page = SettingsPage.Notifications,
            key = "episode-release-alerts",
            title = stringResource(Res.string.settings_notifications_episode_release_alerts),
            description = stringResource(Res.string.settings_notifications_episode_release_alerts_description),
            pageLabel = notificationsPage,
            section = notificationsAlerts,
        )
        addRow(
            page = SettingsPage.Notifications,
            key = "notification-test",
            title = stringResource(Res.string.settings_notifications_test_title),
            pageLabel = notificationsPage,
            section = stringResource(Res.string.settings_notifications_section_test),
        )
    }

    addRow(
        page = SettingsPage.TraktAuthentication,
        key = "trakt-authentication",
        title = stringResource(Res.string.trakt_library_source_trakt),
        description = stringResource(Res.string.settings_trakt_intro_description),
        pageLabel = trackingPage,
        section = stringResource(Res.string.settings_tracking_services),
        category = accountCategory,
    )
    addRow(
        page = SettingsPage.TraktAuthentication,
        key = "simkl-authentication",
        title = stringResource(Res.string.tracking_source_simkl),
        description = stringResource(Res.string.settings_simkl_sign_in_description),
        pageLabel = trackingPage,
        section = stringResource(Res.string.settings_tracking_services),
        category = accountCategory,
    )
    addRow(
        page = SettingsPage.TraktAuthentication,
        key = "mdblist-authentication",
        title = stringResource(Res.string.tracking_source_mdblist),
        description = stringResource(Res.string.settings_mdblist_sign_in_description),
        pageLabel = trackingPage,
        section = stringResource(Res.string.settings_tracking_services),
        category = accountCategory,
    )
    addRow(
        page = SettingsPage.TraktAuthentication,
        key = "wetrakr-sync-now",
        title = stringResource(Res.string.tracking_source_wetrakr),
        description = stringResource(Res.string.settings_wetrakr_sync_now),
        pageLabel = trackingPage,
        section = stringResource(Res.string.settings_tracking_services),
        category = accountCategory,
    )
    listOf(
        PlaybackSearchRow("trakt-library-source", stringResource(Res.string.trakt_library_source_title), stringResource(Res.string.trakt_library_source_subtitle)),
        PlaybackSearchRow("trakt-watch-progress", stringResource(Res.string.trakt_watch_progress_title), stringResource(Res.string.trakt_watch_progress_subtitle)),
        PlaybackSearchRow("trakt-continue-watching-window", stringResource(Res.string.trakt_continue_watching_window), stringResource(Res.string.trakt_continue_watching_subtitle)),
        PlaybackSearchRow("trakt-comments", stringResource(Res.string.settings_trakt_comments), stringResource(Res.string.settings_trakt_comments_description)),
        PlaybackSearchRow("trakt-more-like-this-source", stringResource(Res.string.trakt_more_like_this_source_title), stringResource(Res.string.trakt_more_like_this_source_subtitle)),
        // Tracking's Favorites rows (the ⌘K palette and Settings search found nothing for "fav").
        PlaybackSearchRow("tracking-favorite-titles", stringResource(Res.string.settings_tracking_favorites_titles), stringResource(Res.string.settings_tracking_favorites_titles_description)),
        PlaybackSearchRow("tracking-favorite-people", stringResource(Res.string.settings_tracking_favorites_people), stringResource(Res.string.settings_tracking_favorites_people_description)),
    ).forEach { row ->
        addRow(
            page = SettingsPage.TraktAuthentication,
            key = row.key,
            title = row.title,
            description = row.description,
            pageLabel = trackingPage,
            section = stringResource(Res.string.settings_tracking_features),
            category = accountCategory,
        )
    }

    if (isDesktop) {
        val poster by remember { PosterCardStyleRepository.ensureLoaded(); PosterCardStyleRepository.uiState }.collectAsStateWithLifecycle()
        val depth by remember { CardDepthStyleRepository.ensureLoaded(); CardDepthStyleRepository.uiState }.collectAsStateWithLifecycle()
        val p2p by P2pSettingsRepository.uiState.collectAsStateWithLifecycle()
        val cw by remember { ContinueWatchingPreferencesRepository.ensureLoaded(); ContinueWatchingPreferencesRepository.uiState }.collectAsStateWithLifecycle()
        val marked = entries.markedHidden(
            desktopHiddenRows(
                depthEffect = depth.enabled,
                hoverPreview = poster.hoverPreviewEnabled,
                hoverTrailers = poster.hoverPreviewTrailerEnabled,
                animeSkip = playerSettings.animeSkipEnabled,
                introSubmit = playerSettings.introSubmitEnabled,
                p2p = p2p.p2pEnabled,
                continueWatching = cw.isVisible,
                cwThumbnails = cw.useEpisodeThumbnails,
                choices = DesktopHiddenChoices(
                    patternMode = ShownBy(
                        playerSettings.streamAutoPlayMode == StreamAutoPlayMode.REGEX_MATCH,
                        stringResource(StreamAutoPlayMode.REGEX_MATCH.labelRes),
                    ),
                    inlineHover = ShownBy(
                        poster.hoverStyle == PosterHoverStyle.InlineExpand,
                        stringResource(Res.string.settings_hover_style_inline),
                    ),
                    cwStill = ShownBy(
                        cw.style != ContinueWatchingSectionStyle.Poster,
                        stringResource(ContinueWatchingSectionStyle.Card.labelRes),
                    ),
                    addonSources = ShownBy(
                        playerSettings.streamAutoPlaySource != StreamAutoPlaySource.ENABLED_PLUGINS_ONLY,
                        stringResource(StreamAutoPlaySource.ALL_SOURCES.labelRes(pluginsEnabled)),
                    ),
                    pluginSources = ShownBy(
                        playerSettings.streamAutoPlaySource != StreamAutoPlaySource.INSTALLED_ADDONS_ONLY,
                        stringResource(StreamAutoPlaySource.ALL_SOURCES.labelRes(pluginsEnabled)),
                    ),
                ),
            ),
        )
        return marked
    }
    return entries
}

/**
 * Rows a desktop page shows only while [switchKey]'s switch is on (`SettingsDependentRows`). For a
 * choice, [option] is the label of the option that shows them and [on] says whether the current
 * choice does ("Set <choice> to <option> to see it").
 */
internal class HiddenRows(val switchKey: String, val on: Boolean, val rowKeys: List<String>, val option: String? = null)

/** Whether the current option of a choice shows its rows, and the option to name when it doesn't. */
internal class ShownBy(val shows: Boolean, val option: String)

/**
 * Desktop rows shown only for a certain option of a choice (`SettingsDependentRows` on a
 * non-boolean choice). Where several options show a row, [ShownBy.option] names one of them
 * (the default), so "Set <choice> to <option>" is always true. Null leaves the rows unmarked.
 */
internal class DesktopHiddenChoices(
    /** Streams › When you play: the pattern row needs Match a pattern. */
    val patternMode: ShownBy? = null,
    /** Posters & hover › On hover: the open delay paces Inline expand only. */
    val inlineHover: ShownBy? = null,
    /** Home › Card style: episode stills (and blurring them) need a style other than Poster. */
    val cwStill: ShownBy? = null,
    /** Streams › Sources: allowed addons hide while only plugins are used. */
    val addonSources: ShownBy? = null,
    /** Streams › Sources: allowed plugins hide while only installed addons are used. */
    val pluginSources: ShownBy? = null,
)

/**
 * Desktop rows behind an on/off switch, so search can say which switch shows them (a "Top sheen"
 * hit led to a page without that row, 4 Dec 2026). Outer switches first: the first one that is off
 * is the one named. Keep in step with the `SettingsDependentRows` blocks of the desktop pages.
 */
internal fun desktopHiddenRows(
    depthEffect: Boolean,
    hoverPreview: Boolean,
    hoverTrailers: Boolean,
    animeSkip: Boolean,
    introSubmit: Boolean,
    p2p: Boolean,
    continueWatching: Boolean = true,
    cwThumbnails: Boolean = true,
    choices: DesktopHiddenChoices = DesktopHiddenChoices(),
): List<HiddenRows> = listOfNotNull(
    HiddenRows(
        "poster-card-depth-effect", depthEffect,
        listOf("edge", "sheen", "coverage", "apply-to", "fine-tune", "reset").map { "poster-card-depth-$it" },
    ),
    HiddenRows(
        "hover-preview-enabled", hoverPreview,
        listOf("poster-hover-mode", "hover-open-delay", "hover-trailers", "hover-trailer-sound", "hover-trailer-start"),
    ),
    choices.inlineHover?.let { HiddenRows("poster-hover-mode", it.shows, listOf("hover-open-delay"), it.option) },
    HiddenRows("hover-trailers", hoverTrailers, listOf("hover-trailer-sound", "hover-trailer-start")),
    HiddenRows("playback-anime-skip", animeSkip, listOf("playback-anime-skip-client")),
    HiddenRows("playback-intro-submit", introSubmit, listOf("playback-introdb-key")),
    HiddenRows("playback-p2p-enabled", p2p, listOf("playback-p2p-hide-stats")),
    HiddenRows(
        "continue-watching-show-continue-watching", continueWatching,
        listOf("card-style", "click-action", "sort-mode", "unaired-next-up", "up-next", "episode-thumbnails", "blur-next-up", "resume-prompt")
            .map { "continue-watching-$it" },
    ),
    choices.cwStill?.let {
        HiddenRows("continue-watching-card-style", it.shows, listOf("continue-watching-episode-thumbnails", "continue-watching-blur-next-up"), it.option)
    },
    HiddenRows("continue-watching-episode-thumbnails", cwThumbnails, listOf("continue-watching-blur-next-up")),
    choices.patternMode?.let { HiddenRows("playback-stream-mode", it.shows, listOf("playback-regex-pattern"), it.option) },
    choices.addonSources?.let { HiddenRows("playback-source-scope", it.shows, listOf("playback-allowed-addons"), it.option) },
    choices.pluginSources?.let { HiddenRows("playback-source-scope", it.shows, listOf("playback-allowed-plugins"), it.option) },
)

/** Marks each row hidden behind a switch that is off (or a choice that hides it) with that setting's label. */
internal fun List<SettingsSearchEntry>.markedHidden(hidden: List<HiddenRows>): List<SettingsSearchEntry> {
    val titles = associate { it.key to it.title }
    return map { entry ->
        val switch = hidden.firstOrNull { !it.on && entry.key in it.rowKeys } ?: return@map entry
        entry.copy(needs = titles[switch.switchKey] ?: return@map entry, needsOption = switch.option)
    }
}

/**
 * What a hidden row says in Settings search and the ⌘K palette: "Turn on <switch> to see it" or
 * "Set <choice> to <option> to see it". [switchPattern] and [choicePattern] are the strings with
 * U+0000 (and U+0001 for the option) in place of their arguments. Null for a row that shows.
 */
internal fun SettingsSearchEntry.needsLine(switchPattern: String, choicePattern: String): String? {
    val needs = needs ?: return null
    return needsOption?.let { choicePattern.replace("\u0000", needs).replace("\u0001", it) }
        ?: switchPattern.replace("\u0000", needs)
}

private data class PlaybackSearchRow(
    val key: String,
    val title: String,
    val description: String = "",
    val sectionOverride: String? = null,
    val page: SettingsPage? = null,
)

private fun addPlaybackRows(
    addRow: (
        page: SettingsPage,
        key: String,
        title: String,
        description: String,
        pageLabel: String,
        section: String,
        category: String,
    ) -> Unit,
    page: SettingsPage,
    pageLabel: String,
    section: String,
    rows: List<PlaybackSearchRow>,
) {
    rows.forEach { row ->
        addRow(
            row.page ?: page,
            "playback-${row.key}",
            row.title,
            row.description,
            pageLabel,
            section,
            "",
        )
    }
}

private fun addContinueWatchingRows(
    addRow: (
        page: SettingsPage,
        key: String,
        title: String,
        description: String,
        pageLabel: String,
        section: String,
        category: String,
    ) -> Unit,
    pageLabel: String,
    section: String,
    rows: List<PlaybackSearchRow>,
) {
    rows.forEach { row ->
        addRow(
            SettingsPage.ContinueWatching,
            "continue-watching-${row.key}",
            row.title,
            row.description,
            pageLabel,
            section,
            "",
        )
    }
}

internal fun LazyListScope.settingsSearchRootContent(
    query: String,
    entries: @Composable () -> List<SettingsSearchEntry>,
    isTablet: Boolean,
    showSearchField: Boolean,
    animateSearchField: Boolean,
    onQueryChange: (String) -> Unit,
    onTargetClick: (SettingsSearchTarget) -> Unit,
) {
    if (showSearchField || query.isNotBlank()) {
        item(key = "settings-search-field") {
            SettingsSearchRevealItem(animate = animateSearchField) {
                SettingsSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                )
            }
        }
    }

    if (query.isBlank()) return

    item(key = "settings-search-results") {
        val results = settingsSearchResults(
            query = query,
            entries = entries(),
        )
        if (results.isEmpty()) {
            SettingsSearchEmptyState(isTablet = isTablet)
        } else {
            SettingsSection(
                title = stringResource(Res.string.settings_search_results_section),
                isTablet = isTablet,
            ) {
                SettingsGroup(isTablet = isTablet) {
                    results.forEachIndexed { index, entry ->
                        if (index > 0) {
                            SettingsGroupDivider(isTablet = isTablet)
                        }
                        SettingsNavigationRow(
                            title = entry.title,
                            description = entry.resultDescription(),
                            icon = entry.icon,
                            isTablet = isTablet,
                            onClick = { onTargetClick(entry.target) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSearchRevealItem(
    animate: Boolean,
    content: @Composable () -> Unit,
) {
    if (!animate) {
        content()
        return
    }

    val visibleState = remember {
        MutableTransitionState(false).apply {
            targetState = true
        }
    }
    AnimatedVisibility(
        visibleState = visibleState,
        enter = expandVertically(
            animationSpec = tween(durationMillis = NuvioTokens.Motion.normalMillis),
            expandFrom = Alignment.Top,
        ) + fadeIn(
            animationSpec = tween(durationMillis = NuvioTokens.Motion.fastMillis),
        ) + slideInVertically(
            animationSpec = tween(durationMillis = NuvioTokens.Motion.normalMillis),
            initialOffsetY = { -it / 4 },
        ),
    ) {
        content()
    }
}

@Composable
private fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(NuvioTokens.Radius.xl),
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = tokens.colors.textMuted,
            )
        },
        trailingIcon = if (query.isNotBlank()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.compose_search_clear),
                        tint = tokens.colors.textMuted,
                    )
                }
            }
        } else {
            null
        },
        placeholder = {
            Text(
                text = stringResource(Res.string.settings_search_placeholder),
                color = tokens.colors.textMuted,
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.colors.textPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = tokens.colors.borderFocus,
            unfocusedBorderColor = tokens.colors.borderDefault,
            focusedContainerColor = tokens.colors.surfaceCard,
            unfocusedContainerColor = tokens.colors.surfaceCard,
            cursorColor = tokens.colors.accent,
        ),
    )
}

@Composable
private fun SettingsSearchEmptyState(isTablet: Boolean) {
    val tokens = MaterialTheme.nuvio
    SettingsSection(
        title = stringResource(Res.string.settings_search_results_section),
        isTablet = isTablet,
    ) {
        SettingsGroup(isTablet = isTablet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 18.dp),
            ) {
                Text(
                    text = stringResource(Res.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private fun settingsSearchResults(
    query: String,
    entries: List<SettingsSearchEntry>,
): List<SettingsSearchEntry> {
    val terms = query
        .trim()
        .lowercase()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }

    if (terms.isEmpty()) return emptyList()

    return entries.filter { entry ->
        terms.all { term -> entry.searchableText.contains(term) }
    }
}

private fun SettingsSearchEntry.resultDescription(): String {
    return description.ifBlank { contextLabel }
}

/** A desktop page's own wording for a registry row (see `desktopWatch` in [settingsSearchEntries]). */
internal class DesktopRegistryLabel(val title: String, val page: String, val section: String, val description: String? = null)
