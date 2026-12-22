package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import com.nuvio.app.core.format.formatReleaseDate
import com.nuvio.app.features.autosync.AutoSyncSyncedSubtitle
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridStreamResolution
import com.nuvio.app.features.simkl.SimklAnimeWatchedFallback
import com.nuvio.app.features.simkl.SimklSyncRepository
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import com.nuvio.app.features.streams.StreamRowInfo
import com.nuvio.app.features.streams.formatStreamSize
import com.nuvio.app.features.streams.isSelectableForPlayback
import com.nuvio.app.features.streams.streamQualityLabel
import com.nuvio.app.features.streams.streamRowInfo
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import kotlin.math.abs
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The source, episode and subtitle lists the native player controls show.
 *
 * The player screen recomposes on every position tick, four times a second, so each list is
 * remembered by all of its inputs and keeps its identity until one changes (NUVIO-BUG-161). A builder
 * that starts to read something new must add it to its remember keys. Words come in as strings or
 * templates, which also makes a language change rebuild the list.
 */
internal data class PlayerControlLists(
    val sourceFilters: List<PlayerControlFilterItem>,
    val sourceItems: List<PlayerControlSourceItem>,
    val episodeItems: List<PlayerControlEpisodeItem>,
    val episodeSeasons: List<PlayerControlSeasonItem>,
    val episodeStreamFilters: List<PlayerControlFilterItem>,
    val episodeStreamItems: List<PlayerControlSourceItem>,
    val addonSubtitles: List<PlayerControlAddonSubtitleItem>,
    val subtitles: PlayerControlSubtitleSelection,
    val autoSyncCues: List<PlayerControlSubtitleCueItem>,
)

internal data class PlayerControlSubtitleSelection(
    val languages: List<PlayerControlSubtitleLanguageItem>,
    val options: List<PlayerControlSubtitleOptionItem>,
    val selectedLanguageKey: String,
    val selectedOptionId: String,
)

@Composable
internal fun PlayerScreenRuntime.rememberPlayerControlLists(allLabel: String): PlayerControlLists {
    val episodeItems = rememberEpisodeItems()
    val visibleSubtitles = rememberVisibleAddonSubtitles()
    return PlayerControlLists(
        sourceFilters = rememberFilters(sourceStreamsState.groups, allLabel),
        sourceItems = rememberStreamItems(sourceStreamsState.groups, marksCurrent = true),
        episodeItems = episodeItems,
        episodeSeasons = rememberSeasonItems(episodeItems, activeSeasonNumber),
        episodeStreamFilters = rememberFilters(episodeStreamsRepoState.groups, allLabel),
        episodeStreamItems = rememberStreamItems(episodeStreamsRepoState.groups, marksCurrent = false),
        addonSubtitles = rememberAddonSubtitleItems(visibleSubtitles),
        subtitles = rememberSubtitleSelection(visibleSubtitles),
        autoSyncCues = remember(subtitleAutoSyncState.cues, subtitleAutoSyncState.capturedPositionMs) {
            buildSubtitleCueItems(playerControlsNearestSubtitleCues())
        },
    )
}

@Composable
internal fun PlayerScreenRuntime.rememberVisibleAddonSubtitles(): List<AddonSubtitle> {
    // "Device language" is one of the languages the list can be limited to.
    val deviceLanguages = DeviceLanguagePreferences.preferredLanguageCodes()
    return remember(addonSubtitles, playerSettingsUiState, selectedAddonSubtitleId, deviceLanguages) { visibleAddonSubtitles }
}

@Composable
private fun rememberFilters(groups: List<AddonStreamGroup>, allLabel: String): List<PlayerControlFilterItem> =
    remember(groups, allLabel) {
        if (groups.size <= 1) return@remember emptyList()
        buildList {
            add(PlayerControlFilterItem(id = "", label = allLabel, isSelected = true))
            groups.distinctBy { it.addonId }.forEach { group ->
                add(
                    PlayerControlFilterItem(
                        id = group.addonId,
                        label = group.addonName,
                        isSelected = false,
                        isLoading = group.isLoading,
                        hasError = group.error != null,
                    ),
                )
            }
        }
    }

/** [marksCurrent] is false for another episode's sources, where none is playing. */
@Composable
private fun PlayerScreenRuntime.rememberStreamItems(
    groups: List<AddonStreamGroup>,
    marksCurrent: Boolean,
): List<PlayerControlSourceItem> {
    // Decodes each release once per stream list, also when only the playing source changes.
    val rows = remember(groups) { groups.flatMap { group -> group.streams.map(::streamRowInfo) } }
    val canResolveDebrid = DebridSettingsRepository.uiState.value.canResolvePlayableLinks
    val badgeSettings = StreamBadgeSettingsRepository.uiState.value
    val unknownQuality = streamQualityLabel(DebridStreamResolution.UNKNOWN)
    val sizeTemplate = stringResource(Res.string.streams_size, "{size}")
    val gigabytes = stringResource(Res.string.unit_bytes_gb)
    val megabytes = stringResource(Res.string.unit_bytes_mb)
    // Everything isCurrentPlayerControlStream reads.
    val currentSource = if (marksCurrent) Triple(activeSourceIdentityKey, activeSourceUrl, activeTorrentInfoHash) else null
    return remember(
        groups, canResolveDebrid, badgeSettings.showFileSizeBadges, badgeSettings.showAddonLogo, badgeSettings.badgePlacement,
        currentSource, unknownQuality, sizeTemplate, gigabytes, megabytes,
    ) {
        groups.flatMap { group -> group.streams.map { stream -> group.addonId to stream } }.mapIndexed { index, (filterId, stream) ->
            val row = rows[index]
            PlayerControlSourceItem(
                index = index,
                filterId = filterId,
                label = stream.streamLabel,
                subtitle = stream.streamSubtitle.orEmpty(),
                addonName = stream.addonName,
                addonLogo = stream.addonLogo.orEmpty(),
                showAddonLogo = badgeSettings.showAddonLogo,
                isCurrent = marksCurrent && isCurrentPlayerControlStream(stream),
                isEnabled = stream.isSelectableForPlayback(canResolveDebrid),
                badges = stream.badges.map {
                    PlayerControlSourceBadgeItem(
                        name = it.name,
                        imageURL = it.imageURL,
                        tagColor = it.tagColor,
                        tagStyle = it.tagStyle,
                        borderColor = it.borderColor,
                    )
                },
                formattedSize = stream.behaviorHints.videoSize
                    ?.takeIf { badgeSettings.showFileSizeBadges && it > 0L }
                    ?.let { sizeTemplate.replace("{size}", formatVideoSize(it, gigabytes, megabytes)) }
                    .orEmpty(),
                badgePlacement = badgeSettings.badgePlacement.name,
            ).withSheetRow(row, sheetQualityLabel(row.resolution, unknownQuality))
        }
    }
}

private fun sheetQualityLabel(resolution: DebridStreamResolution, unknown: String): String = when (resolution) {
    DebridStreamResolution.P2160 -> "4K"
    DebridStreamResolution.UNKNOWN -> unknown
    else -> resolution.label
}

/** Adds the Details Sources sheet's plain labels, so the player's Sources panel reads the same. */
private fun PlayerControlSourceItem.withSheetRow(row: StreamRowInfo, qualityLabel: String): PlayerControlSourceItem =
    copy(
        quality = qualityLabel,
        qualityRank = row.resolution.value,
        headline = (listOf(qualityLabel) + row.labels).filter { it.isNotBlank() }.distinct().joinToString(" · "),
        details = listOfNotNull(
            row.sizeBytes?.let(::formatStreamSize),
            row.seeds?.let { "$it seeds" },
            row.service ?: row.stream.sourceName?.takeIf { it.isNotBlank() },
            row.stream.addonName.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" · "),
        releaseName = row.rawName,
        languages = row.languages,
        audioTags = row.audioTags,
    )

private fun formatVideoSize(bytes: Long, gigabytes: String, megabytes: String): String {
    val gib = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    if (gib >= 1.0) return "${kotlin.math.round(gib * 10.0) / 10.0} $gigabytes"
    return "${kotlin.math.round(bytes.toDouble() / (1024.0 * 1024.0)).toInt()} $megabytes"
}

@Composable
private fun PlayerScreenRuntime.rememberEpisodeItems(): List<PlayerControlEpisodeItem> {
    val fullCode = stringResource(Res.string.compose_player_episode_code_full, "{season}", "{episode}")
    val episodeCode = stringResource(Res.string.compose_player_episode_code_episode_only, "{episode}")
    val localeTag = Locale.current.toLanguageTag()
    // WatchingState.isEpisodeWatched also looks anime episodes up in Simkl's own state.
    val simklSnapshot = SimklSyncRepository.state.value.snapshot
    val simklRevision = SimklAnimeWatchedFallback.revision
    return remember(
        playerMetaVideos, watchProgressUiState, watchedUiState.watchedKeys, simklSnapshot, simklRevision,
        activeSeasonNumber, activeEpisodeNumber, parentMetaId, parentMetaType, fullCode, episodeCode, localeTag,
    ) {
        playerMetaVideos.mapIndexedNotNull { index, video ->
            if (video.season == null && video.episode == null) return@mapIndexedNotNull null
            val progress = watchProgressUiState.byVideoId[
                buildPlaybackVideoId(
                    parentMetaId = parentMetaId,
                    seasonNumber = video.season,
                    episodeNumber = video.episode,
                    fallbackVideoId = video.id,
                ),
            ]
            PlayerControlEpisodeItem(
                index = index,
                id = video.id,
                title = video.title,
                code = when {
                    video.episode == null -> ""
                    video.season == null -> episodeCode.replace("{episode}", video.episode.toString())
                    else -> fullCode.replace("{season}", video.season.toString()).replace("{episode}", video.episode.toString())
                },
                overview = video.overview.orEmpty(),
                thumbnail = video.thumbnail.orEmpty(),
                released = video.released
                    ?.takeIf { it.isNotBlank() }
                    ?.let { formatReleaseDate(it, includeYear = true, localeTag = localeTag) }
                    .orEmpty(),
                season = video.season?.coerceAtLeast(0) ?: 0,
                episode = video.episode ?: 0,
                isCurrent = video.season == activeSeasonNumber && video.episode == activeEpisodeNumber,
                isWatched = progress?.isEffectivelyCompleted == true ||
                    WatchingState.isEpisodeWatched(
                        watchedKeys = watchedUiState.watchedKeys,
                        metaType = parentMetaType,
                        metaId = parentMetaId,
                        episode = video,
                    ),
                runtime = video.runtime?.takeIf { it > 0 }?.let { "$it min" }.orEmpty(),
                progress = progress?.progressFraction ?: 0f,
            )
        }
    }
}

@Composable
private fun rememberSeasonItems(
    episodes: List<PlayerControlEpisodeItem>,
    activeSeason: Int?,
): List<PlayerControlSeasonItem> {
    val specials = stringResource(Res.string.episodes_specials)
    val seasonTemplate = stringResource(Res.string.episodes_season, "{season}")
    return remember(episodes, activeSeason, specials, seasonTemplate) {
        val seasons = episodes.map { it.season }.distinct()
        (seasons.filter { it > 0 }.sorted() + seasons.filter { it == 0 }).map { season ->
            PlayerControlSeasonItem(
                season = season,
                label = if (season == 0) specials else seasonTemplate.replace("{season}", season.toString()),
                isSelected = activeSeason == season,
            )
        }
    }
}

/** The label of each language code. Only the few distinct codes are looked up on a recomposition. */
@Composable
private fun languageLabels(codes: Set<String>): Map<String, String> {
    val labels = LinkedHashMap<String, String>(codes.size)
    for (code in codes) labels[code] = languageLabelForCode(code)
    return labels
}

@Composable
private fun PlayerScreenRuntime.rememberAddonSubtitleItems(
    subtitles: List<AddonSubtitle>,
): List<PlayerControlAddonSubtitleItem> {
    val labels = languageLabels(remember(subtitles) { subtitles.mapTo(linkedSetOf()) { it.language } })
    val selectedId = selectedAddonSubtitleId
    return remember(subtitles, selectedId, labels) {
        subtitles.mapIndexed { index, subtitle ->
            PlayerControlAddonSubtitleItem(
                index = index,
                id = subtitle.id,
                display = subtitle.display,
                language = subtitle.language,
                languageLabel = labels.getValue(subtitle.language),
                addonName = subtitle.addonName.orEmpty(),
                isSelected = subtitle.id == selectedId || subtitle.url == selectedId,
            )
        }
    }
}

@Composable
private fun PlayerScreenRuntime.rememberSubtitleSelection(
    visibleSubtitles: List<AddonSubtitle>,
): PlayerControlSubtitleSelection {
    val autoSyncedUrl by AutoSyncSyncedSubtitle.url.collectAsState()
    val tracks = subtitleTracks
    val selectedAddon = selectedAddonSubtitle
    val displayedIndex = if (rewindSubtitles.isActive) {
        tracks.firstOrNull { it.isSelected }?.index ?: -1
    } else {
        selectedSubtitleIndex
    }
    val isOff = selectedAddon == null && displayedIndex == -1
    val selectedLanguageKey = remember(tracks, displayedIndex, selectedAddon) {
        if (isOff) SubtitleOffLanguageKey else selectedSubtitleLanguageKey(tracks, displayedIndex, selectedAddon)
    }
    val preferredLanguage = playerSettingsUiState.preferredSubtitleLanguage
    val secondaryPreferredLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage
    val showOnlyPreferred = subtitleStyle.showOnlyPreferredLanguages
    val languageItems = remember(
        tracks, visibleSubtitles, preferredLanguage, secondaryPreferredLanguage, showOnlyPreferred, selectedLanguageKey,
    ) {
        buildSubtitleLanguageItems(
            subtitleTracks = tracks,
            addonSubtitles = visibleSubtitles,
            preferredLanguage = preferredLanguage,
            secondaryPreferredLanguage = secondaryPreferredLanguage,
            showOnlyPreferredLanguages = showOnlyPreferred,
            selectedLanguageKey = selectedLanguageKey,
        )
    }
    val labels = languageLabels(
        remember(languageItems, tracks, visibleSubtitles) {
            buildSet {
                languageItems.forEach { add(it.key) }
                tracks.forEach { track -> track.language?.let(::add) }
                visibleSubtitles.forEach { add(it.language) }
            }
        },
    )
    val noneLabel = stringResource(Res.string.compose_player_none)
    val unknownLabel = stringResource(Res.string.subtitle_language_unknown)
    val builtInLabel = stringResource(Res.string.compose_player_built_in)
    val addonLabel = stringResource(Res.string.addon_title)
    val forcedLabel = stringResource(Res.string.settings_playback_option_forced)
    val trackTemplate = stringResource(Res.string.compose_player_track_number, "{number}")
    return remember(
        languageItems, tracks, visibleSubtitles, displayedIndex, selectedAddon, autoSyncedUrl, labels,
        noneLabel, unknownLabel, builtInLabel, addonLabel, forcedLabel, trackTemplate,
    ) {
        val selectedOptionId = if (isOff) "" else selectedSubtitleOptionId(tracks, displayedIndex, selectedAddon).orEmpty()
        PlayerControlSubtitleSelection(
            languages = languageItems.map { item ->
                PlayerControlSubtitleLanguageItem(
                    key = item.key,
                    label = when (item.key) {
                        SubtitleOffLanguageKey -> noneLabel
                        SubtitleUnknownLanguageKey -> unknownLabel
                        else -> labels.getValue(item.key)
                    },
                    count = item.count,
                    isSelected = item.key == selectedLanguageKey,
                )
            },
            options = languageItems.flatMap { language ->
                buildSubtitleSelectionOptions(
                    languageKey = language.key,
                    subtitleTracks = tracks,
                    addonSubtitles = visibleSubtitles,
                ).map { option ->
                    when (option) {
                        is SubtitleSelectionOption.BuiltIn -> PlayerControlSubtitleOptionItem(
                            id = option.id,
                            languageKey = language.key,
                            kind = "builtIn",
                            index = option.track.index,
                            sourceLabel = builtInLabel,
                            // As localizedTrackDisplayName names it.
                            title = option.track.label.takeIf { it.isNotBlank() }
                                ?: option.track.language?.takeIf { it.isNotBlank() }?.let(labels::getValue)
                                ?: trackTemplate.replace("{number}", (option.track.index + 1).toString()),
                            metadata = forcedLabel.takeIf { option.track.isForced }.orEmpty(),
                            isSelected = option.id == selectedOptionId,
                        )

                        is SubtitleSelectionOption.Addon -> {
                            val title = labels.getValue(option.subtitle.language)
                            PlayerControlSubtitleOptionItem(
                                id = option.id,
                                languageKey = language.key,
                                kind = "addon",
                                index = visibleSubtitles.indexOf(option.subtitle).coerceAtLeast(0),
                                sourceLabel = option.subtitle.addonName ?: addonLabel,
                                title = title,
                                metadata = option.subtitle.display.takeIf {
                                    it.isNotBlank() && it != title
                                }.orEmpty(),
                                isSelected = option.id == selectedOptionId,
                                isAutoSynced = option.id == selectedOptionId && option.subtitle.url == autoSyncedUrl,
                            )
                        }
                    }
                }
            },
            selectedLanguageKey = selectedLanguageKey,
            selectedOptionId = selectedOptionId,
        )
    }
}

internal fun PlayerScreenRuntime.playerControlsNearestSubtitleCues(): List<SubtitleSyncCue> {
    val capturedPositionMs = subtitleAutoSyncState.capturedPositionMs ?: return emptyList()
    return subtitleAutoSyncState.cues
        .sortedBy { abs(it.startTimeMs - capturedPositionMs) }
        .take(5)
}

private fun buildSubtitleCueItems(cues: List<SubtitleSyncCue>): List<PlayerControlSubtitleCueItem> =
    cues.mapIndexed { index, cue ->
        PlayerControlSubtitleCueItem(
            index = index,
            timeMs = cue.startTimeMs,
            timeLabel = formatPlayerControlsCueTimestamp(cue.startTimeMs),
            text = cue.text,
        )
    }

private fun formatPlayerControlsCueTimestamp(timeMs: Long): String {
    val totalSeconds = (timeMs / 1000L).coerceAtLeast(0L)
    return "${totalSeconds / 60L}:${(totalSeconds % 60L).toString().padStart(2, '0')}"
}
