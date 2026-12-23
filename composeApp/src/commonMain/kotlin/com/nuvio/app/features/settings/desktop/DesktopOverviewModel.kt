package com.nuvio.app.features.settings.desktop

import org.jetbrains.compose.resources.pluralStringResource
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.settings.DiscordRichPresenceRepository
import com.nuvio.app.features.search.SearchHistoryRepository
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import com.nuvio.app.features.streams.StreamBadgePlacement
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.player.skip.NextEpisodeThresholdMode
import com.nuvio.app.core.ui.TopBarBackground
import com.nuvio.app.features.settings.NavBarStyle
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.trailer.TrailerPlayerBackend
import com.nuvio.app.features.shuffle.EpisodeShuffleRepository
import com.nuvio.app.features.details.EpisodeRatingsVisibility
import com.nuvio.app.features.details.MetaEpisodeCardStyle
import com.nuvio.app.features.details.MetaScreenBackgroundMode
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.core.ui.AnimatedArtworkMode
import com.nuvio.app.core.ui.CardDepthStyleRepository
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.watchprogress.ContinueWatchingSortMode
import com.nuvio.app.features.watchprogress.ContinueWatchingClickAction
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.AppLanguage
import com.nuvio.app.core.ui.DesktopNavigationPreference
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.build.AppVersionPolicy
import com.nuvio.app.core.format.formatLocalDateTime
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.labelRes
import com.nuvio.app.core.ui.NavTransitionStyle
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.core.ui.PosterHoverStyle
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.downloads.rememberDownloadsFolderControls
import com.nuvio.app.features.downloads.sizeOnDiskBytes
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.membership.MemberAccessRepository
import com.nuvio.app.features.membership.availableAppThemes
import com.nuvio.app.features.p2p.P2pConsentDialog
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.player.AudioLanguageOption
import com.nuvio.app.features.player.AvailableLanguageOptions
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.skip.AutoSkipSegmentType
import com.nuvio.app.features.profiles.AvatarCatalogItem
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.settings.TrackingBrand
import com.nuvio.app.features.settings.cardBrush
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklConnectionMode
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCommentsSettings
import com.nuvio.app.features.trakt.TraktConnectionMode
import com.nuvio.app.features.updater.AppUpdaterUiState
import com.nuvio.app.features.wetrakr.WeTrakrTracker
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** What a section tile shows. The five starting tiles have their own content, the rest are generic. */
internal sealed interface OverviewTileContent {
    data class Profile(
        val profile: NuvioProfile?,
        val avatars: List<AvatarCatalogItem>,
        val name: String,
        val account: String,
        val chips: List<Pair<String, Boolean>>,
        val actions: List<OverviewControl.Action>,
    ) : OverviewTileContent

    data class Look(val swatches: List<SettingsSwatch>, val selected: Color, val onSwatch: (Color) -> Unit, val rows: List<OverviewTileRow>) : OverviewTileContent
    data class Summary(val line: String, val action: OverviewControl.Action?) : OverviewTileContent
    data class Services(val rows: List<OverviewServiceRow>) : OverviewTileContent
    data class Generic(val status: String, val rows: List<OverviewTileRow>) : OverviewTileContent
}

internal data class OverviewTileSpec(
    val id: String,
    val destination: DesktopSettingsDestination,
    val title: String,
    val icon: ImageVector?,
    /** Spans every lane (Services and other tiles with a list). */
    val fullLine: Boolean,
    /** Registry keys this tile already shows, so Add says "In … tile" instead of adding a duplicate card. */
    val heldKeys: Set<String>,
    val content: OverviewTileContent,
    val onOpen: () -> Unit,
)

/** Everything Overview can show: a tile for every shown section and a card for every registry row. */
internal class OverviewModel(
    val tiles: Map<String, OverviewTileSpec>,
    val cards: Map<String, OverviewCardSpec>,
    val sectionEntries: List<SettingsSearchEntry>,
) {
    /** The tile on [layout] that already shows registry [key], if any. */
    fun tileHolding(key: String, layout: DesktopOverviewLayout): OverviewTileSpec? =
        layout.tiles.firstNotNullOfOrNull { id -> tiles[id]?.takeIf { key in it.heldKeys } }
}

/** A registry row that stands for a whole page (addPage), rather than one setting on it. */
internal val SettingsSearchEntry.isPageEntry: Boolean
    get() = (section.isBlank() && title == page) || key.startsWith("playback-page-")

private val TmdbBrand = Brush.linearGradient(listOf(Color(0xFF0D7D9C), Color(0xFF0A5A72)))
private val DebridBrand = Brush.linearGradient(listOf(Color(0xFF3A7D44), Color(0xFF285A30)))

@Composable
internal fun rememberOverviewModel(
    destinations: List<DesktopSettingsDestination>,
    entries: List<SettingsSearchEntry>,
    onOpenPage: (SettingsPage) -> Unit,
    onSwitchProfile: (() -> Unit)?,
    updater: AppUpdaterUiState?,
    onCheckForUpdates: (() -> Unit)?,
): OverviewModel {
    val railTitles = destinations.associateWith { stringResource(it.titleRes) }
    val railDescriptions = destinations.associateWith { stringResource(it.descriptionRes) }
    val groupLabels = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) }
    val crumbOf: (DesktopSettingsDestination) -> String = { d ->
        listOfNotNull(d.group?.let(groupLabels::getValue), railTitles[d]).joinToString(" › ")
    }
    val open: (DesktopSettingsDestination) -> () -> Unit = { d -> { onOpenPage(d.page) } }

    val controls = rememberOverviewControls(onOpenTracking = open(DesktopSettingsDestination.Tracking))

    // Cards: every registry row except whole-page entries, each with its live control where there is one.
    val cards = LinkedHashMap<String, OverviewCardSpec>()
    for (entry in entries) {
        if (entry.isPageEntry || entry.desktopDestination !in destinations) continue
        val id = cardId(entry.key)
        if (id in cards) continue
        val control = controls[entry.key]
        cards[id] = OverviewCardSpec(
            id = id,
            crumb = crumbOf(entry.desktopDestination),
            label = entry.title,
            sub = control?.sub,
            control = control?.control,
            onOpen = {
                when (val target = entry.target) {
                    is SettingsSearchTarget.Page -> onOpenPage(target.page)
                    else -> onOpenPage(entry.desktopDestination.page)
                }
            },
        )
    }
    val tiles = LinkedHashMap<String, OverviewTileSpec>()
    val profileTile = profileTile(railTitles, onSwitchProfile, open)
    val lookTile = lookTile()
    val downloadsTile = downloadsTile()
    val updateTile = updateTile(updater, onCheckForUpdates)
    val servicesTile = servicesTile(open)
    for (destination in destinations) {
        if (destination == DesktopSettingsDestination.Overview) continue
        val id = tileId(destination)
        val rows = entries.filter { it.desktopDestination == destination && it.key in controls && cardId(it.key) in cards }
            .take(3)
        val generic = OverviewTileContent.Generic(
            status = railDescriptions[destination].orEmpty(),
            rows = rows.map { OverviewTileRow(it.title, controls.getValue(it.key).control) },
        )
        val (title, icon, content, full, held) = when (destination) {
            DesktopSettingsDestination.Profiles -> TileParts(railTitles.getValue(destination), null, profileTile, false, setOf("switch-profile"))
            DesktopSettingsDestination.Appearance -> TileParts(groupLabels.getValue(DesktopSettingsGroup.Look), Icons.Rounded.Palette, lookTile, false, setOf("theme"))
            DesktopSettingsDestination.Downloads -> TileParts(railTitles.getValue(destination), Icons.Rounded.Download, downloadsTile, false, emptySet())
            DesktopSettingsDestination.About -> TileParts(stringResource(Res.string.settings_overview_version, AppVersionPolicy.displayVersionName), Icons.Rounded.Info, updateTile, false, setOf("check-updates"))
            DesktopSettingsDestination.Tracking -> TileParts(groupLabels.getValue(DesktopSettingsGroup.Services), Icons.Rounded.Link, servicesTile, true, emptySet())
            else -> TileParts(railTitles.getValue(destination), destination.group?.overviewIcon, generic, false, rows.map { it.key }.toSet())
        }
        tiles[id] = OverviewTileSpec(id, destination, title, icon, full, held, content, open(destination))
    }
    return OverviewModel(tiles, cards, entries.filter { it.isPageEntry })
}

private data class TileParts(
    val title: String,
    val icon: ImageVector?,
    val content: OverviewTileContent,
    val fullLine: Boolean,
    val held: Set<String>,
)

/**
 * A live control and its muted line, by registry key. [asksFirst]: a change that asks for consent
 * first (turning P2P on), so the ⌘K palette shows its value but leaves the change to the page or card.
 */
internal data class OverviewKeyedControl(val control: OverviewControl, val sub: String? = null, val asksFirst: Boolean = false)

/**
 * The settings that work in place on Overview so far (build step 3: the default cards and the
 * common ones). Every other setting's card opens its page until its page is redrawn (step 4).
 * The ⌘K palette reads the same map for the values and changes on its setting rows.
 */
@Composable
internal fun rememberOverviewControls(onOpenTracking: () -> Unit): Map<String, OverviewKeyedControl> {
    val player by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val poster by remember { PosterCardStyleRepository.ensureLoaded(); PosterCardStyleRepository.uiState }.collectAsStateWithLifecycle()
    val weTrakr by remember { WeTrakrTracker.ensureLoaded(); WeTrakrTracker.authState }.collectAsStateWithLifecycle()
    val weTrakrSync by WeTrakrTracker.sync.state.collectAsStateWithLifecycle()
    val traktComments by remember { TraktCommentsSettings.ensureLoaded(); TraktCommentsSettings.enabled }.collectAsStateWithLifecycle()
    val p2p by remember { P2pSettingsRepository.ensureLoaded(); P2pSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val amoled by remember { ThemeSettingsRepository.ensureLoaded(); ThemeSettingsRepository.amoledEnabled }.collectAsStateWithLifecycle()
    val appLanguage by ThemeSettingsRepository.selectedAppLanguage.collectAsStateWithLifecycle()
    val controllerNavigation by DesktopNavigationPreference.enabled.collectAsStateWithLifecycle()
    val recentSearches by remember { SearchHistoryRepository.ensureLoaded(); SearchHistoryRepository.enabled }.collectAsStateWithLifecycle()
    val hideUnplayable by remember { SearchRepository.ensurePreferencesLoaded(); SearchRepository.hideUnplayable }.collectAsStateWithLifecycle()
    val plugins by PluginRepository.uiState.collectAsStateWithLifecycle()
    val tmdb by remember { TmdbSettingsRepository.ensureLoaded(); TmdbSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val mdb by remember { MdbListSettingsRepository.ensureLoaded(); MdbListSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val discord by remember { DiscordRichPresenceRepository.ensureLoaded(); DiscordRichPresenceRepository.enabled }.collectAsStateWithLifecycle()
    val languageOptions = AppLanguage.entries.map { RedesignMenuOption(it.name, stringResource(it.labelRes)) }
    val home by remember { HomeCatalogSettingsRepository.snapshot(); HomeCatalogSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val cw by remember { ContinueWatchingPreferencesRepository.ensureLoaded(); ContinueWatchingPreferencesRepository.uiState }.collectAsStateWithLifecycle()
    val cwStyles = ContinueWatchingSectionStyle.entries.associate { it.name to stringResource(it.labelRes) }
    val cwClickOptions = ContinueWatchingClickAction.entries.map { RedesignMenuOption(it.name, stringResource(it.labelRes)) }
    val cwSortOptions = listOf(
        RedesignMenuOption(ContinueWatchingSortMode.DEFAULT.name, stringResource(Res.string.settings_continue_watching_sort_mode_default)),
        RedesignMenuOption(ContinueWatchingSortMode.STREAMING_STYLE.name, stringResource(Res.string.settings_continue_watching_sort_mode_streaming)),
        RedesignMenuOption(ContinueWatchingSortMode.SPLIT_UPCOMING.name, stringResource(Res.string.settings_continue_watching_sort_mode_split_upcoming)),
    )
    val depth by remember { CardDepthStyleRepository.ensureLoaded(); CardDepthStyleRepository.uiState }.collectAsStateWithLifecycle()
    val widthOptions = listOf(
        RedesignMenuOption("104", stringResource(Res.string.settings_poster_width_compact)),
        RedesignMenuOption("112", stringResource(Res.string.settings_poster_width_dense)),
        RedesignMenuOption("120", stringResource(Res.string.settings_poster_width_standard)),
        RedesignMenuOption("126", stringResource(Res.string.settings_poster_width_balanced)),
        RedesignMenuOption("134", stringResource(Res.string.settings_poster_width_comfort)),
        RedesignMenuOption("140", stringResource(Res.string.settings_poster_width_large)),
    )
    val radiusOptions = listOf(
        RedesignMenuOption("0", stringResource(Res.string.settings_poster_radius_sharp)),
        RedesignMenuOption("4", stringResource(Res.string.settings_poster_radius_subtle)),
        RedesignMenuOption("8", stringResource(Res.string.settings_poster_radius_classic)),
        RedesignMenuOption("12", stringResource(Res.string.settings_poster_radius_rounded)),
        RedesignMenuOption("16", stringResource(Res.string.settings_poster_radius_pill)),
    )
    val artworkLabels = mapOf(
        AnimatedArtworkMode.Always.name to stringResource(Res.string.settings_poster_animated_artwork_always),
        AnimatedArtworkMode.OnHover.name to stringResource(Res.string.settings_poster_animated_artwork_on_hover),
        AnimatedArtworkMode.Off.name to stringResource(Res.string.settings_poster_animated_artwork_off),
    )
    val edgeLabels = mapOf(
        "28" to stringResource(Res.string.settings_card_depth_edge_subtle),
        "42" to stringResource(Res.string.settings_card_depth_edge_balanced),
        "56" to stringResource(Res.string.settings_card_depth_edge_bold),
    )
    val sheenLabels = mapOf(
        "0" to stringResource(Res.string.settings_card_depth_sheen_off),
        "10" to stringResource(Res.string.settings_card_depth_sheen_soft),
        "16" to stringResource(Res.string.settings_card_depth_sheen_bright),
    )
    val coverageLabels = mapOf(
        "0" to stringResource(Res.string.settings_card_depth_coverage_top),
        "50" to stringResource(Res.string.settings_card_depth_coverage_half),
        "100" to stringResource(Res.string.settings_card_depth_coverage_full),
    )
    val meta by remember { MetaScreenSettingsRepository.ensureLoaded(); MetaScreenSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val shuffle by remember { EpisodeShuffleRepository.ensureLoaded(); EpisodeShuffleRepository.uiState }.collectAsStateWithLifecycle()
    val navLayout by ThemeSettingsRepository.desktopNavigationLayout.collectAsStateWithLifecycle()
    val navStyle by ThemeSettingsRepository.navBarStyle.collectAsStateWithLifecycle()
    val topBar by ThemeSettingsRepository.topBarBackground.collectAsStateWithLifecycle()
    val shellBackdrop by ThemeSettingsRepository.shellBackdrop.collectAsStateWithLifecycle()
    val pageTransition by ThemeSettingsRepository.pageTransition.collectAsStateWithLifecycle()
    val metaBackgrounds = MetaScreenBackgroundMode.entries.associate { it.name to stringResource(it.labelRes) }
    val metaCards = MetaEpisodeCardStyle.entries.associate { it.name to stringResource(it.labelRes) }
    val metaRatings = mapOf(
        EpisodeRatingsVisibility.SHOW_ALL.name to stringResource(Res.string.layout_ratings_show),
        EpisodeRatingsVisibility.HIDE_EPISODES.name to stringResource(Res.string.layout_ratings_hide),
        EpisodeRatingsVisibility.HIDE_UNWATCHED_EPISODES.name to stringResource(Res.string.layout_ratings_hide_unwatched),
    )
    val trailerPlayers = mapOf(
        TrailerPlayerBackend.YouTube.name to stringResource(Res.string.settings_trailer_player_youtube),
        TrailerPlayerBackend.Native.name to stringResource(Res.string.settings_trailer_player_native),
    )
    val navLayouts = DesktopNavigationLayout.entries.associate { it.name to stringResource(it.labelRes) }
    val navStyles = listOf(NavBarStyle.ADAPTIVE, NavBarStyle.EXPANDED, NavBarStyle.COMPACT).associate { it.name to stringResource(it.labelRes) }
    val topBarOptions = TopBarBackground.entries.map { RedesignMenuOption(it.name, stringResource(it.labelRes)) }
    val backdrops = ShellBackdropMode.entries.associate { it.name to stringResource(it.labelRes) }
    val settingsBackground by ThemeSettingsRepository.settingsBackground.collectAsStateWithLifecycle()
    val settingsBackgrounds = com.nuvio.app.features.settings.SettingsBackground.entries.associate { it.name to stringResource(it.labelRes) }
    val transitions = NavTransitionStyle.entries.associate { it.name to stringResource(it.labelRes) }
    val decoderOptions = listOf(
        RedesignMenuOption("0", stringResource(Res.string.settings_playback_decoder_device_only)),
        RedesignMenuOption("1", stringResource(Res.string.settings_playback_decoder_prefer_device)),
        RedesignMenuOption("2", stringResource(Res.string.settings_playback_decoder_prefer_app)),
    )
    val thresholdModes = NextEpisodeThresholdMode.entries.associate { it.name to stringResource(it.labelRes) }
    val streamBadges by remember { StreamBadgeSettingsRepository.ensureLoaded(); StreamBadgeSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val streamModes = StreamAutoPlayMode.entries.map { RedesignMenuOption(it.name, stringResource(it.labelRes)) }
    val badgePlacements = mapOf(
        StreamBadgePlacement.TOP.name to stringResource(Res.string.settings_stream_badge_position_top),
        StreamBadgePlacement.BOTTOM.name to stringResource(Res.string.settings_stream_badge_position_bottom),
    )
    var p2pConsent by remember { mutableStateOf(false) }
    if (p2pConsent) {
        P2pConsentDialog(
            onEnableP2p = {
                P2pSettingsRepository.setP2pEnabled(true)
                p2pConsent = false
            },
            onDismiss = { p2pConsent = false },
        )
    }

    val none = stringResource(Res.string.settings_playback_option_none)
    val device = stringResource(Res.string.settings_playback_option_device_language)
    val forced = stringResource(Res.string.settings_playback_option_forced)
    val default = stringResource(Res.string.settings_playback_option_default)
    val original = stringResource(Res.string.settings_playback_option_original)
    val languages = AvailableLanguageOptions.map { RedesignMenuOption(it.code, stringResource(it.labelRes)) }
    fun menu(options: List<RedesignMenuOption<String>>, selected: String, onSelect: (String) -> Unit) =
        OverviewControl.Menu(options.firstOrNull { it.value.equals(selected, ignoreCase = true) }?.label ?: selected, options, selected, onSelect)

    val preferredSubtitles = listOf(
        RedesignMenuOption(SubtitleLanguageOption.NONE, none),
        RedesignMenuOption(SubtitleLanguageOption.DEVICE, device),
        RedesignMenuOption(SubtitleLanguageOption.FORCED, forced),
    ) + languages
    val secondSubtitles = listOf(RedesignMenuOption("", none), RedesignMenuOption(SubtitleLanguageOption.FORCED, forced)) + languages
    val preferredAudio = listOf(
        RedesignMenuOption(AudioLanguageOption.DEFAULT, default),
        RedesignMenuOption(AudioLanguageOption.DEVICE, device),
        RedesignMenuOption(AudioLanguageOption.ORIGINAL, original),
    ) + languages
    val secondAudio = listOf(RedesignMenuOption("", none)) + languages

    val off = stringResource(Res.string.settings_overview_off)
    val ask = stringResource(Res.string.settings_overview_skip_ask)
    val auto = stringResource(Res.string.settings_overview_skip_auto)
    val skipMode = when {
        !player.skipIntroEnabled -> "off"
        player.autoSkipSegmentTypes.isEmpty() -> "ask"
        else -> "auto"
    }
    // A card is half as wide as the Appearance page's row, so it has its own short names (NUVIO-BUG-89).
    val hoverActions = stringResource(Res.string.settings_overview_hover_actions)
    val hoverInline = stringResource(Res.string.settings_overview_hover_inline)
    val syncNow = stringResource(Res.string.settings_wetrakr_sync_now)
    val connect = stringResource(Res.string.settings_wetrakr_connect)
    val notConnected = stringResource(Res.string.settings_overview_not_connected)
    val syncing = stringResource(Res.string.settings_wetrakr_syncing)
    val weTrakrStatus = weTrakrSync.takeIf { it.scope == weTrakr.scope }
    val lastSyncedAt = weTrakrStatus?.snapshot?.checkedAtEpochMs
    val lastSynced = lastSyncedAt?.let { stringResource(Res.string.settings_wetrakr_last_synced, formatLocalDateTime(it)) }

    return buildMap {
        put(OverviewCardKeys.PreferredSubtitles, OverviewKeyedControl(menu(preferredSubtitles, player.preferredSubtitleLanguage, PlayerSettingsRepository::setPreferredSubtitleLanguage)))
        put("playback-secondary-subtitles", OverviewKeyedControl(menu(secondSubtitles, player.secondaryPreferredSubtitleLanguage.orEmpty()) {
            PlayerSettingsRepository.setSecondaryPreferredSubtitleLanguage(it.ifBlank { null })
        }))
        put(OverviewCardKeys.PreferredAudio, OverviewKeyedControl(menu(preferredAudio, player.preferredAudioLanguage, PlayerSettingsRepository::setPreferredAudioLanguage)))
        put("playback-secondary-audio", OverviewKeyedControl(menu(secondAudio, player.secondaryPreferredAudioLanguage.orEmpty()) {
            PlayerSettingsRepository.setSecondaryPreferredAudioLanguage(it.ifBlank { null })
        }))
        put(OverviewCardKeys.AutoPlayNext, OverviewKeyedControl(OverviewControl.Toggle(player.streamAutoPlayNextEpisodeEnabled, PlayerSettingsRepository::setStreamAutoPlayNextEpisodeEnabled)))
        put(OverviewCardKeys.SkipIntro, OverviewKeyedControl(OverviewControl.Choice(listOf("off", "ask", "auto"), skipMode, mapOf("off" to off, "ask" to ask, "auto" to auto)) { mode ->
            when (mode) {
                "off" -> PlayerSettingsRepository.setSkipIntroEnabled(false)
                else -> {
                    PlayerSettingsRepository.setSkipIntroEnabled(true)
                    val skip = mode == "auto"
                    // Auto skips intros and recaps, as the card's label says. Ask shows the skip button only.
                    AutoSkipSegmentType.entries.forEach { type ->
                        val on = skip && (type == AutoSkipSegmentType.INTRO || type == AutoSkipSegmentType.RECAP)
                        if ((type in PlayerSettingsRepository.uiState.value.autoSkipSegmentTypes) != on) {
                            PlayerSettingsRepository.setAutoSkipSegmentTypeEnabled(type, on)
                        }
                    }
                }
            }
        }))
        put(OverviewCardKeys.PosterHover, OverviewKeyedControl(OverviewControl.Choice(
            PosterHoverStyle.entries.map { it.name },
            poster.hoverStyle.name,
            mapOf(PosterHoverStyle.ActionsQuickLook.name to hoverActions, PosterHoverStyle.InlineExpand.name to hoverInline),
        ) { name -> PosterHoverStyle.entries.firstOrNull { it.name == name }?.let(PosterCardStyleRepository::setHoverStyle) }))
        put(
            OverviewCardKeys.WeTrakrSync,
            if (weTrakr.isAuthenticated) {
                OverviewKeyedControl(
                    OverviewControl.Action(syncNow, WeTrakrTracker::syncNow, busy = weTrakrStatus?.isLoading == true, icon = Icons.Rounded.Sync),
                    sub = if (weTrakrStatus?.isLoading == true) syncing else lastSynced,
                )
            } else {
                OverviewKeyedControl(OverviewControl.Action(connect, onOpenTracking), sub = notConnected)
            },
        )
        // Content (redrawn in step 4). Install fields, lists and the country picker open their page.
        put("recent-searches", OverviewKeyedControl(OverviewControl.Toggle(recentSearches, SearchHistoryRepository::setEnabled)))
        put("hide-unplayable-search-results", OverviewKeyedControl(OverviewControl.Toggle(hideUnplayable, SearchRepository::setHideUnplayable)))
        put("plugins-enabled", OverviewKeyedControl(OverviewControl.Toggle(plugins.pluginsEnabled, PluginRepository::setPluginsEnabled)))
        put("plugins-group-by-repository", OverviewKeyedControl(OverviewControl.Toggle(plugins.groupStreamsByRepository, PluginRepository::setGroupStreamsByRepository)))
        // Services (redrawn in step 4). Keys and the Go3 actions open their page.
        put("tmdb-enable", OverviewKeyedControl(OverviewControl.Toggle(tmdb.enabled, TmdbSettingsRepository::setEnabled)))
        put("mdb-enable", OverviewKeyedControl(OverviewControl.Toggle(mdb.enabled, MdbListSettingsRepository::setEnabled)))
        put("mdb-show-on-hero", OverviewKeyedControl(OverviewControl.Toggle(mdb.showOnHero, MdbListSettingsRepository::setShowOnHero)))
        if (DiscordRichPresenceRepository.isSupported) {
            put("integrations-discord", OverviewKeyedControl(OverviewControl.Toggle(discord, DiscordRichPresenceRepository::setEnabled)))
        }
        // Appearance (redrawn in step 4). App icon opens its picker on the page, so its card shows Open ›.
        put("amoled", OverviewKeyedControl(OverviewControl.Toggle(amoled, ThemeSettingsRepository::setAmoled)))
        put("controller-navigation", OverviewKeyedControl(OverviewControl.Toggle(controllerNavigation, DesktopNavigationPreference::setEnabled)))
        put("app-language", OverviewKeyedControl(menu(languageOptions, appLanguage.name) { name ->
            AppLanguage.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setAppLanguage)
        }))
        // Home (redrawn in step 4). Hero catalogs and Catalogs and collections open their editors on the page.
        put("home-hero", OverviewKeyedControl(OverviewControl.Toggle(home.heroEnabled, HomeCatalogSettingsRepository::setHeroEnabled)))
        put("home-catalog-type", OverviewKeyedControl(OverviewControl.Toggle(home.showCatalogType, HomeCatalogSettingsRepository::setShowCatalogType)))
        put("home-hide-unreleased", OverviewKeyedControl(OverviewControl.Toggle(home.hideUnreleasedContent, HomeCatalogSettingsRepository::setHideUnreleasedContent)))
        put("continue-watching-show-continue-watching", OverviewKeyedControl(OverviewControl.Toggle(cw.isVisible, ContinueWatchingPreferencesRepository::setVisible)))
        put("continue-watching-card-style", OverviewKeyedControl(OverviewControl.Choice(cwStyles.keys.toList(), cw.style.name, cwStyles) { name ->
            ContinueWatchingSectionStyle.entries.firstOrNull { it.name == name }?.let(ContinueWatchingPreferencesRepository::setStyle)
        }))
        put("continue-watching-click-action", OverviewKeyedControl(menu(cwClickOptions, cw.clickAction.name) { name ->
            ContinueWatchingClickAction.entries.firstOrNull { it.name == name }?.let(ContinueWatchingPreferencesRepository::setClickAction)
        }))
        put("continue-watching-sort-mode", OverviewKeyedControl(menu(cwSortOptions, cw.sortMode.name) { name ->
            ContinueWatchingSortMode.entries.firstOrNull { it.name == name }?.let(ContinueWatchingPreferencesRepository::setSortMode)
        }))
        put("continue-watching-unaired-next-up", OverviewKeyedControl(OverviewControl.Toggle(cw.showUnairedNextUp, ContinueWatchingPreferencesRepository::setShowUnairedNextUp)))
        put("continue-watching-up-next", OverviewKeyedControl(OverviewControl.Toggle(cw.upNextFromFurthestEpisode, ContinueWatchingPreferencesRepository::setUpNextFromFurthestEpisode)))
        put("continue-watching-episode-thumbnails", OverviewKeyedControl(OverviewControl.Toggle(cw.useEpisodeThumbnails, ContinueWatchingPreferencesRepository::setUseEpisodeThumbnails)))
        put("continue-watching-blur-next-up", OverviewKeyedControl(OverviewControl.Toggle(cw.blurNextUp, ContinueWatchingPreferencesRepository::setBlurNextUp)))
        put("continue-watching-resume-prompt", OverviewKeyedControl(OverviewControl.Toggle(cw.showResumePromptOnLaunch, ContinueWatchingPreferencesRepository::setShowResumePromptOnLaunch)))
        // Posters & hover (redrawn in step 4). Fine-tune, Apply to and the custom source open the page.
        put("poster-poster-width", OverviewKeyedControl(menu(widthOptions, poster.widthDp.toString()) { it.toIntOrNull()?.let(PosterCardStyleRepository::setWidthDp) }))
        put("poster-poster-radius", OverviewKeyedControl(menu(radiusOptions, poster.cornerRadiusDp.toString()) { it.toIntOrNull()?.let(PosterCardStyleRepository::setCornerRadiusDp) }))
        put("poster-poster-hide-labels", OverviewKeyedControl(OverviewControl.Toggle(!poster.hideLabelsEnabled) { PosterCardStyleRepository.setHideLabelsEnabled(!it) }))
        put("poster-poster-landscape", OverviewKeyedControl(OverviewControl.Toggle(poster.catalogLandscapeModeEnabled, PosterCardStyleRepository::setCatalogLandscapeModeEnabled)))
        put("poster-poster-landscape-logo", OverviewKeyedControl(OverviewControl.Toggle(poster.alwaysShowLandscapeClearlogo, PosterCardStyleRepository::setAlwaysShowLandscapeClearlogo)))
        put("poster-poster-animated-artwork", OverviewKeyedControl(OverviewControl.Choice(artworkLabels.keys.toList(), poster.animatedArtworkMode.name, artworkLabels) { name ->
            AnimatedArtworkMode.entries.firstOrNull { it.name == name }?.let(PosterCardStyleRepository::setAnimatedArtworkMode)
        }))
        put("poster-card-depth-effect", OverviewKeyedControl(OverviewControl.Toggle(depth.enabled, CardDepthStyleRepository::setEnabled)))
        put("poster-card-depth-edge", OverviewKeyedControl(OverviewControl.Choice(edgeLabels.keys.toList(), depth.edgeStrength.toString(), edgeLabels) { it.toIntOrNull()?.let(CardDepthStyleRepository::setEdgeStrength) }))
        put("poster-card-depth-sheen", OverviewKeyedControl(OverviewControl.Choice(sheenLabels.keys.toList(), depth.sheenStrength.toString(), sheenLabels) { it.toIntOrNull()?.let(CardDepthStyleRepository::setSheenStrength) }))
        put("poster-card-depth-coverage", OverviewKeyedControl(OverviewControl.Choice(coverageLabels.keys.toList(), depth.edgeCoverage.toString(), coverageLabels) { it.toIntOrNull()?.let(CardDepthStyleRepository::setEdgeCoverage) }))
        put("hover-preview-enabled", OverviewKeyedControl(OverviewControl.Toggle(poster.hoverPreviewEnabled, PosterCardStyleRepository::setHoverPreviewEnabled)))
        put("hover-trailers", OverviewKeyedControl(OverviewControl.Toggle(poster.hoverPreviewTrailerEnabled, PosterCardStyleRepository::setHoverPreviewTrailerEnabled)))
        put("hover-trailer-sound", OverviewKeyedControl(OverviewControl.Toggle(poster.hoverPreviewTrailerSoundEnabled, PosterCardStyleRepository::setHoverPreviewTrailerSoundEnabled)))
        // Details page (redrawn in step 4). Tabs and order opens its editor on the page.
        put("meta-background-mode", OverviewKeyedControl(OverviewControl.Choice(metaBackgrounds.keys.toList(), meta.backgroundMode.name, metaBackgrounds) { name ->
            MetaScreenBackgroundMode.entries.firstOrNull { it.name == name }?.let(MetaScreenSettingsRepository::setBackgroundMode)
        }))
        put("meta-poster-transition", OverviewKeyedControl(OverviewControl.Toggle(meta.posterTransitionEnabled, MetaScreenSettingsRepository::setPosterTransitionEnabled)))
        put("meta-tabs", OverviewKeyedControl(OverviewControl.Toggle(meta.tabLayout) { MetaScreenSettingsRepository.setTabLayout(it) }))
        put("meta-episode-cards", OverviewKeyedControl(OverviewControl.Choice(metaCards.keys.toList(), meta.episodeCardStyle.name, metaCards) { name ->
            MetaEpisodeCardStyle.entries.firstOrNull { it.name == name }?.let(MetaScreenSettingsRepository::setEpisodeCardStyle)
        }))
        put("meta-blur-episodes", OverviewKeyedControl(OverviewControl.Toggle(meta.blurUnwatchedEpisodes) { MetaScreenSettingsRepository.setBlurUnwatchedEpisodes(it) }))
        put("meta-episode-ratings", OverviewKeyedControl(OverviewControl.Choice(metaRatings.keys.toList(), meta.episodeRatingsVisibility.name, metaRatings) { name ->
            EpisodeRatingsVisibility.entries.firstOrNull { it.name == name }?.let(MetaScreenSettingsRepository::setEpisodeRatingsVisibility)
        }))
        put("meta-shuffle", OverviewKeyedControl(OverviewControl.Toggle(shuffle.available) { EpisodeShuffleRepository.setAvailable(it) }))
        put("meta-hero-trailer", OverviewKeyedControl(OverviewControl.Toggle(meta.heroTrailerPlayback) { MetaScreenSettingsRepository.setHeroTrailerPlayback(it) }))
        put("meta-trailer-player", OverviewKeyedControl(OverviewControl.Choice(trailerPlayers.keys.toList(), meta.trailerPlayerBackend.name, trailerPlayers) { name ->
            TrailerPlayerBackend.entries.firstOrNull { it.name == name }?.let(MetaScreenSettingsRepository::setTrailerPlayerBackend)
        }))
        put("meta-overall-ratings", OverviewKeyedControl(OverviewControl.Toggle(meta.showOverallRatings, MetaScreenSettingsRepository::setShowOverallRatings)))
        // Navigation & background (redrawn in step 4).
        put("navigation-layout", OverviewKeyedControl(OverviewControl.Choice(navLayouts.keys.toList(), navLayout.name, navLayouts) { name ->
            DesktopNavigationLayout.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setDesktopNavigationLayout)
        }))
        put("navigation-bar", OverviewKeyedControl(OverviewControl.Choice(navStyles.keys.toList(), navStyle.name, navStyles) { name ->
            NavBarStyle.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setNavBarStyle)
        }))
        put("navigation-top-bar-background", OverviewKeyedControl(menu(topBarOptions, topBar.name) { name ->
            TopBarBackground.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setTopBarBackground)
        }))
        put("navigation-backdrop", OverviewKeyedControl(OverviewControl.Choice(backdrops.keys.toList(), shellBackdrop.name, backdrops) { name ->
            ShellBackdropMode.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setShellBackdrop)
        }))
        put("navigation-settings-background", OverviewKeyedControl(OverviewControl.Choice(settingsBackgrounds.keys.toList(), settingsBackground.name, settingsBackgrounds) { name ->
            com.nuvio.app.features.settings.SettingsBackground.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setSettingsBackground)
        }))
        put("navigation-page-transition", OverviewKeyedControl(OverviewControl.Choice(transitions.keys.toList(), pageTransition.name, transitions) { name ->
            NavTransitionStyle.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setPageTransition)
        }))
        // Watch: Audio and Video (redrawn in step 4).
        put("playback-remember-audio-delay", OverviewKeyedControl(OverviewControl.Toggle(player.rememberAudioDelayPerDevice, PlayerSettingsRepository::setRememberAudioDelayPerDevice)))
        put("playback-decoder-priority", OverviewKeyedControl(menu(decoderOptions, player.decoderPriority.toString()) { it.toIntOrNull()?.let(PlayerSettingsRepository::setDecoderPriority) }))
        put("video-rtx-super-resolution", OverviewKeyedControl(OverviewControl.Toggle(player.nvidiaRtxSuperResolutionEnabled, PlayerSettingsRepository::setNvidiaRtxSuperResolutionEnabled)))
        put("video-rtx-hdr", OverviewKeyedControl(OverviewControl.Toggle(player.nvidiaRtxHdrEnabled, PlayerSettingsRepository::setNvidiaRtxHdrEnabled)))
        // Watch: Up next & skipping. The two keys open their field on the page.
        put("playback-auto-play-fallback", OverviewKeyedControl(OverviewControl.Toggle(player.streamAutoPlayNextEpisodeFallbackEnabled, PlayerSettingsRepository::setStreamAutoPlayNextEpisodeFallbackEnabled)))
        put("playback-prefer-binge", OverviewKeyedControl(OverviewControl.Toggle(player.streamAutoPlayPreferBingeGroup, PlayerSettingsRepository::setStreamAutoPlayPreferBingeGroup)))
        put("playback-reuse-binge", OverviewKeyedControl(OverviewControl.Toggle(player.streamAutoPlayReuseBingeGroup, PlayerSettingsRepository::setStreamAutoPlayReuseBingeGroup)))
        put("playback-preload-next", OverviewKeyedControl(OverviewControl.Toggle(player.preloadNextEpisodeSources, PlayerSettingsRepository::setPreloadNextEpisodeSources)))
        put("playback-threshold-mode", OverviewKeyedControl(OverviewControl.Choice(thresholdModes.keys.toList(), player.nextEpisodeThresholdMode.name, thresholdModes) { name ->
            NextEpisodeThresholdMode.entries.firstOrNull { it.name == name }?.let(PlayerSettingsRepository::setNextEpisodeThresholdMode)
        }))
        put("playback-anime-skip", OverviewKeyedControl(OverviewControl.Toggle(player.animeSkipEnabled, PlayerSettingsRepository::setAnimeSkipEnabled)))
        put("playback-intro-submit", OverviewKeyedControl(OverviewControl.Toggle(player.introSubmitEnabled, PlayerSettingsRepository::setIntroSubmitEnabled)))
        // Watch: Player.
        put("playback-loading-overlay", OverviewKeyedControl(OverviewControl.Toggle(player.showLoadingOverlay, PlayerSettingsRepository::setShowLoadingOverlay)))
        put("playback-loading-status", OverviewKeyedControl(OverviewControl.Toggle(player.showPlayerLoadingStatus, PlayerSettingsRepository::setShowPlayerLoadingStatus)))
        put("playback-pause-overlay", OverviewKeyedControl(OverviewControl.Toggle(player.pauseOverlayEnabled, PlayerSettingsRepository::setPauseOverlayEnabled)))
        put("playback-seek-preview", OverviewKeyedControl(OverviewControl.Toggle(player.seekPreviewEnabled, PlayerSettingsRepository::setSeekPreviewEnabled)))
        put("playback-exo-chapters", OverviewKeyedControl(OverviewControl.Toggle(player.androidExoChaptersEnabled, PlayerSettingsRepository::setAndroidExoChaptersEnabled)))
        put("playback-chapter-title", OverviewKeyedControl(OverviewControl.Toggle(player.chapterTitleEnabled, PlayerSettingsRepository::setChapterTitleEnabled)))
        put("playback-parental-guide", OverviewKeyedControl(OverviewControl.Toggle(player.showParentalGuide, PlayerSettingsRepository::setShowParentalGuide)))
        put("playback-hold-to-speed", OverviewKeyedControl(OverviewControl.Toggle(player.holdToSpeedEnabled, PlayerSettingsRepository::setHoldToSpeedEnabled)))
        put("playback-movie-recommendations", OverviewKeyedControl(OverviewControl.Toggle(player.movieRecommendationsEnabled, PlayerSettingsRepository::setMovieRecommendationsEnabled)))
        // Watch: Streams & sources. Pattern, allowed addons and plugins and badge packs open their editors on the page.
        put("playback-stream-mode", OverviewKeyedControl(menu(streamModes, player.streamAutoPlayMode.name) { name ->
            StreamAutoPlayMode.entries.firstOrNull { it.name == name }?.let(PlayerSettingsRepository::setStreamAutoPlayMode)
        }))
        put("playback-reuse-last-link", OverviewKeyedControl(OverviewControl.Toggle(player.streamReuseLastLinkEnabled, PlayerSettingsRepository::setStreamReuseLastLinkEnabled)))
        put("playback-fallback-next", OverviewKeyedControl(OverviewControl.Toggle(player.streamAutoPlayFallbackOnFailure, PlayerSettingsRepository::setStreamAutoPlayFallbackOnFailure)))
        put("stream-addon-logo", OverviewKeyedControl(OverviewControl.Toggle(streamBadges.showAddonLogo, StreamBadgeSettingsRepository::setShowAddonLogo)))
        put("stream-size-badges", OverviewKeyedControl(OverviewControl.Toggle(streamBadges.showFileSizeBadges, StreamBadgeSettingsRepository::setShowFileSizeBadges)))
        put("stream-badge-position", OverviewKeyedControl(OverviewControl.Choice(badgePlacements.keys.toList(), streamBadges.badgePlacement.name, badgePlacements) { name ->
            StreamBadgePlacement.entries.firstOrNull { it.name == name }?.let(StreamBadgeSettingsRepository::setBadgePlacement)
        }))
        put("remember-last-profile", OverviewKeyedControl(OverviewControl.Toggle(profileState.rememberLastProfileEnabled, ProfileRepository::setRememberLastProfileEnabled)))
        put("trakt-comments", OverviewKeyedControl(OverviewControl.Toggle(traktComments, TraktCommentsSettings::setEnabled)))
        // Turning P2P streaming on asks for the same consent as on its page. Off applies at once.
        put("playback-p2p-enabled", OverviewKeyedControl(OverviewControl.Toggle(p2p.p2pEnabled) { on ->
            if (on) p2pConsent = true else P2pSettingsRepository.setP2pEnabled(false)
        }, asksFirst = true))
        put("playback-p2p-hide-stats", OverviewKeyedControl(OverviewControl.Toggle(p2p.hideTorrentStats, P2pSettingsRepository::setHideTorrentStats)))
    }
}

@Composable
private fun profileTile(
    railTitles: Map<DesktopSettingsDestination, String>,
    onSwitchProfile: (() -> Unit)?,
    open: (DesktopSettingsDestination) -> () -> Unit,
): OverviewTileContent.Profile {
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    val auth by AuthRepository.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { AvatarRepository.fetchAvatars() } }
    val count = profiles.profiles.size
    val countLabel = pluralStringResource(Res.plurals.plural_overview_profiles, count, count)
    val signedIn = (auth as? AuthState.Authenticated)?.isAnonymous == false
    val account = if (signedIn) stringResource(Res.string.settings_overview_profile_signed_in, countLabel)
        else stringResource(Res.string.settings_overview_profile_signed_out, countLabel)
    val active = profiles.activeProfile
    val chips = buildList {
        if (active?.pinEnabled == true) add(stringResource(Res.string.settings_overview_pin_on) to false)
    }
    val switchLabel = stringResource(Res.string.compose_settings_root_switch_profile_title)
    val accountLabel = railTitles[DesktopSettingsDestination.AccountSync] ?: stringResource(Res.string.settings_dest_account)
    val actions = buildList {
        if (onSwitchProfile != null) add(OverviewControl.Action(switchLabel, onSwitchProfile))
        add(OverviewControl.Action(accountLabel, open(DesktopSettingsDestination.AccountSync)))
    }
    return OverviewTileContent.Profile(active, avatars, active?.name.orEmpty(), account, chips, actions)
}

@Composable
private fun lookTile(): OverviewTileContent.Look {
    val memberAccess by remember { MemberAccessRepository.ensureStarted(); MemberAccessRepository.access }.collectAsStateWithLifecycle()
    val selected by remember { ThemeSettingsRepository.ensureLoaded(); ThemeSettingsRepository.selectedTheme }.collectAsStateWithLifecycle()
    val custom by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()
    val backdrop by ThemeSettingsRepository.shellBackdrop.collectAsStateWithLifecycle()
    val transition by ThemeSettingsRepository.pageTransition.collectAsStateWithLifecycle()
    // The custom theme opens its editor on the Appearance page, so the tile offers the named ones.
    val themes = availableAppThemes(memberAccess.entitlements).filter { it != AppTheme.CUSTOM }.take(8)
    val swatches = themes.map { SettingsSwatch(ThemeColors.getColorPalette(it, custom).secondary, stringResource(it.labelRes)) }
    val colorOf = themes.zip(swatches).associate { (theme, swatch) -> theme to swatch.color }
    val backdropLabels = ShellBackdropMode.entries.associate { it.name to stringResource(it.labelRes) }
    val transitionLabels = NavTransitionStyle.entries.associate { it.name to stringResource(it.labelRes) }
    val rows = listOf(
        OverviewTileRow(
            stringResource(Res.string.settings_shell_backdrop),
            OverviewControl.Menu(
                backdropLabels.getValue(backdrop.name),
                ShellBackdropMode.entries.map { RedesignMenuOption(it.name, backdropLabels.getValue(it.name)) },
                backdrop.name,
            ) { name -> ShellBackdropMode.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setShellBackdrop) },
        ),
        OverviewTileRow(
            stringResource(Res.string.settings_page_transition),
            OverviewControl.Menu(
                transitionLabels.getValue(transition.name),
                NavTransitionStyle.entries.map { RedesignMenuOption(it.name, transitionLabels.getValue(it.name)) },
                transition.name,
            ) { name -> NavTransitionStyle.entries.firstOrNull { it.name == name }?.let(ThemeSettingsRepository::setPageTransition) },
        ),
    )
    return OverviewTileContent.Look(
        swatches = swatches,
        selected = colorOf[selected] ?: ThemeColors.getColorPalette(selected, custom).secondary,
        onSwatch = { color -> colorOf.entries.firstOrNull { it.value.sameRgb(color) }?.key?.let(ThemeSettingsRepository::setTheme) },
        rows = rows,
    )
}

@Composable
private fun downloadsTile(): OverviewTileContent.Summary {
    val downloads by remember { DownloadsRepository.ensureLoaded(); DownloadsRepository.uiState }.collectAsStateWithLifecycle()
    val folder = rememberDownloadsFolderControls()
    val done = downloads.completedItems
    val line = if (done.isEmpty()) {
        stringResource(Res.string.settings_overview_downloads_none, folder.displayPath)
    } else {
        val count = pluralStringResource(Res.plurals.plural_overview_downloads, done.size, done.size)
        stringResource(Res.string.settings_overview_downloads_summary, folder.displayPath, count, formatBytes(done.sumOf { it.sizeOnDiskBytes }))
    }
    return OverviewTileContent.Summary(line, OverviewControl.Action(stringResource(Res.string.settings_overview_change), folder.change))
}

@Composable
private fun updateTile(updater: AppUpdaterUiState?, onCheckForUpdates: (() -> Unit)?): OverviewTileContent.Summary {
    val update = updater?.update?.takeIf { updater.isUpdateAvailable }
    val line = when {
        // A build without the in-app updater (fork builds, NUVIO-BUG-150) never checked, so it
        // can't say "Up to date".
        onCheckForUpdates == null -> stringResource(Res.string.updates_not_available)
        updater?.isChecking == true -> stringResource(Res.string.settings_overview_update_checking)
        update != null -> update.assetSizeBytes?.let { stringResource(Res.string.settings_overview_update_ready_size, update.tag, formatBytes(it)) }
            ?: stringResource(Res.string.settings_overview_update_ready, update.tag)
        else -> stringResource(Res.string.settings_overview_update_current)
    }
    val action = onCheckForUpdates?.let {
        OverviewControl.Action(
            stringResource(if (update != null) Res.string.settings_overview_update else Res.string.settings_overview_check_now),
            it,
            busy = updater?.isChecking == true || updater?.isDownloading == true,
            primary = update != null,
        )
    }
    return OverviewTileContent.Summary(line, action)
}

@Composable
private fun servicesTile(open: (DesktopSettingsDestination) -> () -> Unit): OverviewTileContent.Services {
    val trakt by remember { TraktAuthRepository.ensureLoaded(); TraktAuthRepository.uiState }.collectAsStateWithLifecycle()
    val simkl by remember { SimklAuthRepository.ensureLoaded(); SimklAuthRepository.uiState }.collectAsStateWithLifecycle()
    val weTrakr by remember { WeTrakrTracker.ensureLoaded(); WeTrakrTracker.authState }.collectAsStateWithLifecycle()
    val weTrakrSync by WeTrakrTracker.sync.state.collectAsStateWithLifecycle()
    val mdbList by remember { MdbListTracker.ensureLoaded(); MdbListTracker.isAuthenticated }.collectAsStateWithLifecycle()
    val debrid by remember { DebridSettingsRepository.ensureLoaded(); DebridSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val tmdb by remember { TmdbSettingsRepository.ensureLoaded(); TmdbSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val connected = stringResource(Res.string.settings_overview_connected)
    val notConnected = stringResource(Res.string.settings_overview_not_connected)
    val weTrakrAt = weTrakrSync.takeIf { it.scope == weTrakr.scope }?.snapshot?.checkedAtEpochMs
    val weTrakrStatus = when {
        !weTrakr.isAuthenticated -> notConnected
        weTrakrAt != null -> stringResource(Res.string.settings_overview_synced, formatLocalDateTime(weTrakrAt))
        else -> connected
    }
    val debridService = DebridProviders.configuredServices(debrid).firstOrNull()
    val debridOn = debrid.enabled && debridService != null
    val tracking = open(DesktopSettingsDestination.Tracking)
    return OverviewTileContent.Services(
        listOf(
            OverviewServiceRow(TrackingBrand.TRAKT.displayName, if (trakt.mode == TraktConnectionMode.CONNECTED) connected else notConnected, trakt.mode == TraktConnectionMode.CONNECTED, TrackingBrand.TRAKT.cardBrush(), tracking),
            OverviewServiceRow(TrackingBrand.WETRAKR.displayName, weTrakrStatus, weTrakr.isAuthenticated, TrackingBrand.WETRAKR.cardBrush(), tracking),
            OverviewServiceRow(
                debridService?.provider?.displayName ?: stringResource(Res.string.settings_dest_debrid),
                if (debridOn) connected else notConnected,
                debridOn,
                DebridBrand,
                open(DesktopSettingsDestination.Debrid),
            ),
            OverviewServiceRow(TrackingBrand.MDBLIST.displayName, if (mdbList) connected else notConnected, mdbList, TrackingBrand.MDBLIST.cardBrush(), tracking),
            OverviewServiceRow(
                TrackingBrand.TMDB.displayName,
                stringResource(if (tmdb.enabled) Res.string.settings_overview_enrichment_on else Res.string.settings_overview_off),
                tmdb.enabled,
                TmdbBrand,
                open(DesktopSettingsDestination.Tmdb),
            ),
            OverviewServiceRow(TrackingBrand.SIMKL.displayName, if (simkl.mode == SimklConnectionMode.CONNECTED) connected else notConnected, simkl.mode == SimklConnectionMode.CONNECTED, TrackingBrand.SIMKL.cardBrush(), tracking),
        ),
    )
}

/** The rail group's icon, for generic tiles. */
internal val DesktopSettingsGroup.overviewIcon: ImageVector
    get() = when (this) {
        DesktopSettingsGroup.You -> Icons.Rounded.Person
        DesktopSettingsGroup.Look -> Icons.Rounded.Palette
        DesktopSettingsGroup.Watch -> Icons.Rounded.PlayArrow
        DesktopSettingsGroup.Content -> Icons.Rounded.Extension
        DesktopSettingsGroup.Services -> Icons.Rounded.Link
        DesktopSettingsGroup.System -> Icons.Rounded.Settings
    }
