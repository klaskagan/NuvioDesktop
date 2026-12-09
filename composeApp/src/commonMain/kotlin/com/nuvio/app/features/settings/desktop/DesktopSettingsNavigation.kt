package com.nuvio.app.features.settings.desktop

import com.nuvio.app.features.settings.SettingsPage
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource

/** The rail's six groups (design doc "Pages"). Overview sits above them, pinned under search. */
internal enum class DesktopSettingsGroup(val labelRes: StringResource) {
    You(Res.string.settings_rail_group_you),
    Look(Res.string.settings_rail_group_look),
    Watch(Res.string.settings_redesign_group_watch),
    Content(Res.string.settings_rail_group_content),
    Services(Res.string.settings_rail_group_services),
    System(Res.string.settings_rail_group_system),
}

/**
 * One rail page. [page] is the `SettingsPage` name desktop history stores for it, and [hosts] are
 * today's pages whose content it shows until the page is redrawn (in that order).
 */
internal enum class DesktopSettingsDestination(
    val group: DesktopSettingsGroup?,
    val page: SettingsPage,
    val titleRes: StringResource,
    val descriptionRes: StringResource,
    val hosts: List<SettingsPage> = listOf(page),
) {
    Overview(null, SettingsPage.Root, Res.string.settings_rail_overview, Res.string.settings_overview_description, emptyList()),

    AccountSync(DesktopSettingsGroup.You, SettingsPage.Account, Res.string.settings_dest_account, Res.string.settings_dest_account_description),
    Profiles(DesktopSettingsGroup.You, SettingsPage.Profiles, Res.string.settings_dest_profiles, Res.string.settings_dest_profiles_description),
    WatchParty(DesktopSettingsGroup.You, SettingsPage.WatchParty, Res.string.settings_dest_watch_party, Res.string.settings_dest_watch_party_description),

    Appearance(DesktopSettingsGroup.Look, SettingsPage.Appearance, Res.string.settings_dest_appearance, Res.string.settings_dest_appearance_description),
    Home(
        DesktopSettingsGroup.Look, SettingsPage.Homescreen, Res.string.settings_dest_home, Res.string.settings_dest_home_description,
        listOf(SettingsPage.Homescreen, SettingsPage.ContinueWatching),
    ),
    PostersHover(
        DesktopSettingsGroup.Look, SettingsPage.PosterCustomization, Res.string.settings_dest_posters, Res.string.settings_dest_posters_description,
        listOf(SettingsPage.PosterCustomization, SettingsPage.HoverPreview),
    ),
    DetailsPage(DesktopSettingsGroup.Look, SettingsPage.MetaScreen, Res.string.settings_dest_details, Res.string.settings_dest_details_description),
    NavigationBackground(
        DesktopSettingsGroup.Look, SettingsPage.NavigationBackground, Res.string.settings_dest_navigation, Res.string.settings_dest_navigation_description,
    ),

    Player(
        DesktopSettingsGroup.Watch, SettingsPage.PlaybackPlayer, Res.string.settings_dest_player, Res.string.settings_dest_player_description,
        listOf(SettingsPage.PlaybackPlayer, SettingsPage.PlaybackInterface),
    ),
    StreamsSources(
        DesktopSettingsGroup.Watch, SettingsPage.PlaybackStreamSelection, Res.string.settings_dest_streams, Res.string.settings_dest_streams_description,
        listOf(SettingsPage.PlaybackStreamSelection, SettingsPage.Streams),
    ),
    UpNextSkipping(
        DesktopSettingsGroup.Watch, SettingsPage.PlaybackUpNext, Res.string.settings_dest_up_next, Res.string.settings_dest_up_next_description,
        listOf(SettingsPage.PlaybackUpNext, SettingsPage.PlaybackSkipSegments),
    ),
    Audio(DesktopSettingsGroup.Watch, SettingsPage.PlaybackAudio, Res.string.settings_dest_audio, Res.string.settings_dest_audio_description),
    Subtitles(DesktopSettingsGroup.Watch, SettingsPage.PlaybackSubtitles, Res.string.settings_dest_subtitles, Res.string.settings_subtitles_page_description),
    Video(DesktopSettingsGroup.Watch, SettingsPage.PlaybackVideo, Res.string.settings_dest_video, Res.string.settings_dest_video_description),
    Downloads(DesktopSettingsGroup.Watch, SettingsPage.Downloads, Res.string.settings_dest_downloads, Res.string.settings_dest_downloads_description),
    P2p(DesktopSettingsGroup.Watch, SettingsPage.PlaybackP2p, Res.string.settings_dest_p2p, Res.string.settings_dest_p2p_description),

    Addons(DesktopSettingsGroup.Content, SettingsPage.Addons, Res.string.settings_dest_addons, Res.string.settings_dest_addons_description),
    Plugins(DesktopSettingsGroup.Content, SettingsPage.Plugins, Res.string.settings_dest_plugins, Res.string.settings_dest_plugins_description),
    CatalogsDiscovery(
        DesktopSettingsGroup.Content, SettingsPage.ContentDiscovery, Res.string.settings_dest_catalogs, Res.string.settings_dest_catalogs_description,
    ),
    MediaServers(
        DesktopSettingsGroup.Content, SettingsPage.MediaServers, Res.string.settings_dest_media_servers, Res.string.settings_dest_media_servers_description,
    ),

    Tracking(
        DesktopSettingsGroup.Services, SettingsPage.TraktAuthentication, Res.string.settings_dest_tracking, Res.string.settings_dest_tracking_description,
    ),
    Ratings(DesktopSettingsGroup.Services, SettingsPage.MdbListRatings, Res.string.settings_dest_ratings, Res.string.settings_dest_ratings_description),
    Tmdb(DesktopSettingsGroup.Services, SettingsPage.TmdbEnrichment, Res.string.settings_dest_tmdb, Res.string.settings_dest_tmdb_description),
    Debrid(DesktopSettingsGroup.Services, SettingsPage.Debrid, Res.string.settings_dest_debrid, Res.string.settings_dest_debrid_description),
    Integrations(
        DesktopSettingsGroup.Services, SettingsPage.Integrations, Res.string.settings_dest_integrations, Res.string.settings_dest_integrations_description,
        listOf(SettingsPage.Integrations, SettingsPage.Go3),
    ),

    Notifications(
        DesktopSettingsGroup.System, SettingsPage.Notifications, Res.string.settings_dest_notifications, Res.string.settings_dest_notifications_description,
    ),
    PairedTvs(DesktopSettingsGroup.System, SettingsPage.PairedTvs, Res.string.settings_dest_paired_tvs, Res.string.settings_dest_paired_tvs_description),
    Advanced(DesktopSettingsGroup.System, SettingsPage.Advanced, Res.string.settings_dest_advanced, advancedDestinationDescriptionRes()),
    About(DesktopSettingsGroup.System, SettingsPage.About, Res.string.settings_dest_about, Res.string.settings_dest_about_description),
}

/**
 * The rail page an old `SettingsPage` name opens (design doc "Decisions and motion", old page name
 * map). Desktop history, deep links and requests still store today's names.
 */
internal val SettingsPage.desktopDestination: DesktopSettingsDestination
    get() = when (this) {
        SettingsPage.Root -> DesktopSettingsDestination.Overview
        SettingsPage.Account -> DesktopSettingsDestination.AccountSync
        SettingsPage.Profiles -> DesktopSettingsDestination.Profiles
        SettingsPage.WatchParty -> DesktopSettingsDestination.WatchParty
        SettingsPage.Appearance -> DesktopSettingsDestination.Appearance
        SettingsPage.Layout, SettingsPage.Homescreen, SettingsPage.ContinueWatching -> DesktopSettingsDestination.Home
        SettingsPage.PosterCustomization, SettingsPage.HoverPreview -> DesktopSettingsDestination.PostersHover
        SettingsPage.MetaScreen -> DesktopSettingsDestination.DetailsPage
        SettingsPage.NavigationBackground -> DesktopSettingsDestination.NavigationBackground
        SettingsPage.Playback, SettingsPage.PlaybackPlayer, SettingsPage.PlaybackInterface -> DesktopSettingsDestination.Player
        SettingsPage.PlaybackStreamSelection, SettingsPage.Streams -> DesktopSettingsDestination.StreamsSources
        SettingsPage.PlaybackUpNext, SettingsPage.PlaybackSkipSegments -> DesktopSettingsDestination.UpNextSkipping
        SettingsPage.PlaybackAudio -> DesktopSettingsDestination.Audio
        SettingsPage.PlaybackSubtitles -> DesktopSettingsDestination.Subtitles
        SettingsPage.PlaybackVideo, SettingsPage.PlaybackBuffer -> DesktopSettingsDestination.Video
        SettingsPage.Downloads -> DesktopSettingsDestination.Downloads
        SettingsPage.PlaybackP2p -> DesktopSettingsDestination.P2p
        SettingsPage.Addons -> DesktopSettingsDestination.Addons
        SettingsPage.Plugins -> DesktopSettingsDestination.Plugins
        SettingsPage.ContentDiscovery -> DesktopSettingsDestination.CatalogsDiscovery
        SettingsPage.MediaServers, SettingsPage.MediaServer -> DesktopSettingsDestination.MediaServers
        SettingsPage.TraktAuthentication -> DesktopSettingsDestination.Tracking
        SettingsPage.MdbListRatings -> DesktopSettingsDestination.Ratings
        SettingsPage.TmdbEnrichment -> DesktopSettingsDestination.Tmdb
        SettingsPage.Debrid, SettingsPage.DebridFilters -> DesktopSettingsDestination.Debrid
        SettingsPage.Integrations, SettingsPage.Go3 -> DesktopSettingsDestination.Integrations
        SettingsPage.Notifications -> DesktopSettingsDestination.Notifications
        SettingsPage.PairedTvs -> DesktopSettingsDestination.PairedTvs
        SettingsPage.Advanced -> DesktopSettingsDestination.Advanced
        SettingsPage.About, SettingsPage.SupportersContributors, SettingsPage.LicensesAttributions -> DesktopSettingsDestination.About
    }

/** Desktop sub-pages: they open in the content column with Back, and the rail keeps their parent lit. */
internal val SettingsPage.desktopParentPage: SettingsPage?
    get() = when (this) {
        SettingsPage.MediaServer -> SettingsPage.MediaServers
        SettingsPage.DebridFilters -> SettingsPage.Debrid
        SettingsPage.SupportersContributors, SettingsPage.LicensesAttributions -> SettingsPage.About
        else -> null
    }

/** The page desktop Settings shows for [this] name: a sub-page stays itself, any other opens its rail page. */
internal fun SettingsPage.desktopCanonicalPage(): SettingsPage =
    if (desktopParentPage != null) this else desktopDestination.page

/**
 * The Advanced page only lists what this platform supports: crash reports (Sentry), the graphics
 * renderer switch and the Continue Watching cache. Its description names only those, so it no
 * longer promises graphics where there is no renderer row (NUVIO-BUG-89).
 */
internal fun advancedDestinationDescriptionRes(
    crashReports: Boolean = com.nuvio.app.features.settings.SentrySettingsRepository.isSupported,
    renderer: Boolean = com.nuvio.app.features.settings.DesktopRendererSettings.isSupported,
): org.jetbrains.compose.resources.StringResource = when {
    renderer -> Res.string.settings_dest_advanced_description
    crashReports -> Res.string.settings_dest_advanced_description_no_graphics
    else -> Res.string.settings_dest_advanced_description_cache_only
}
