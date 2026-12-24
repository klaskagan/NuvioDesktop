package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.player.PlayerPlatformFeatures
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.STILL_WATCHING_EPISODE_OPTIONS
import com.nuvio.app.features.player.skip.AutoSkipSegmentType
import com.nuvio.app.features.player.skip.KeyCheckResult
import com.nuvio.app.features.player.skip.NextEpisodeThresholdMode
import com.nuvio.app.features.player.skip.SkipIntroApi
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.streams.StreamAutoPlayMode
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Up next & skipping in the desktop redesign (design doc Pages → Watch → "Up next &
 * skipping"). Today's Up Next and Skip Segments pages on one page with every row kept: auto-play
 * and its fallback (manual source picking only), the release group rows, preloading, when the
 * next-episode prompt shows (percentage or minutes, with its slider), skipping and which segments
 * skip by themselves, Anime Skip and its client ID, and submitting timestamps with the IntroDB key.
 * The two keys open an inline field with Save under their row instead of a dialog.
 */
@Composable
internal fun DesktopUpNextSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    /** Tests answer for the services. */
    checkIntroDbKey: suspend (String) -> KeyCheckResult = SkipIntroApi::checkIntroDbApiKey,
    checkAnimeSkipClientId: suspend (String) -> KeyCheckResult = SkipIntroApi::checkAnimeSkipClientId,
) {
    val settings by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val skipEnabled = !settings.externalPlayerEnabled
    var clientIdDraft by rememberSaveable(settings.animeSkipClientId) { mutableStateOf(settings.animeSkipClientId) }
    var apiKeyDraft by rememberSaveable(settings.introDbApiKey) { mutableStateOf(settings.introDbApiKey) }

    val clientIdSave = rememberKeySaveState()
    val apiKeySave = rememberKeySaveState()
    val clientIdError = clientIdSave.failureText("anime-skip.com")
    val apiKeyError = apiKeySave.failureText("introdb.app")

    val modeLabels = NextEpisodeThresholdMode.entries.associateWith { stringResource(it.labelRes) }
    val percentPattern = stringResource(Res.string.settings_playback_threshold_percentage_value, "\u0000")
    val minutesPattern = stringResource(Res.string.settings_playback_minutes_value, "\u0000")
    // Today's sliders move in half steps: values are kept in tenths here.
    fun step(tenths: Int): String = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    val segmentLabels = mapOf(
        AutoSkipSegmentType.INTRO to stringResource(Res.string.settings_playback_auto_skip_intro),
        AutoSkipSegmentType.RECAP to stringResource(Res.string.settings_playback_auto_skip_recap),
        AutoSkipSegmentType.OUTRO to stringResource(Res.string.settings_playback_auto_skip_outro),
        AutoSkipSegmentType.MOVIE_CREDITS to stringResource(Res.string.settings_playback_auto_skip_movie_credits),
    )
    val sNext = stringResource(Res.string.settings_upnext_section_next)
    val sAutoPlay = stringResource(Res.string.settings_upnext_auto_play)
    val sAutoPlayDescription = stringResource(Res.string.settings_playback_auto_play_next_episode_description)
    val sFallback = stringResource(Res.string.settings_upnext_fallback)
    val sFallbackDescription = stringResource(Res.string.settings_playback_auto_play_next_episode_fallback_description)
    val sPreferGroup = stringResource(Res.string.settings_upnext_prefer_group)
    val sPreferGroupDescription = stringResource(Res.string.settings_playback_prefer_binge_group_description)
    val sReuseGroup = stringResource(Res.string.settings_upnext_reuse_group)
    val sReuseGroupDescription = stringResource(Res.string.settings_playback_reuse_binge_group_description)
    val sPreload = stringResource(Res.string.settings_upnext_preload)
    val sPreloadDescription = stringResource(Res.string.settings_playback_preload_next_episode_description)
    val sStillWatching = stringResource(Res.string.settings_upnext_still_watching)
    val sStillWatchingDescription = stringResource(Res.string.settings_upnext_still_watching_description)
    val stillWatchingLabels = STILL_WATCHING_EPISODE_OPTIONS.associateWith { episodes ->
        if (episodes == 0) stringResource(Res.string.settings_upnext_still_watching_never)
        else stringResource(Res.string.settings_upnext_still_watching_after, episodes)
    }
    val sPrompt = stringResource(Res.string.settings_upnext_prompt)
    val sPromptDescription = stringResource(Res.string.settings_upnext_prompt_description)
    val sPercent = stringResource(Res.string.settings_upnext_percentage)
    val sPercentDescription = stringResource(Res.string.settings_playback_threshold_percentage_description)
    val sMinutes = stringResource(Res.string.settings_upnext_minutes)
    val sMinutesDescription = stringResource(Res.string.settings_playback_minutes_before_end_description)
    val sSkipping = stringResource(Res.string.settings_upnext_section_skipping)
    val sSkip = stringResource(Res.string.settings_upnext_skip)
    val sSkipDescription = stringResource(Res.string.settings_playback_skip_intro_outro_recap_description)
    val sAutoSkip = stringResource(Res.string.settings_upnext_auto_skip)
    val sAutoSkipDescription = stringResource(Res.string.settings_upnext_auto_skip_description)
    val sAnimeSkip = stringResource(Res.string.settings_upnext_anime_skip)
    val sAnimeSkipDescription = stringResource(Res.string.settings_playback_anime_skip_description)
    val sClientId = stringResource(Res.string.settings_upnext_anime_skip_client_id)
    val sClientIdDescription = stringResource(Res.string.settings_playback_anime_skip_client_id_description)
    val sSubmit = stringResource(Res.string.settings_upnext_submit)
    val sSubmitDescription = stringResource(Res.string.settings_playback_intro_submit_enabled_description)
    val sApiKey = stringResource(Res.string.settings_upnext_introdb_key)
    val sApiKeyDescription = stringResource(Res.string.settings_playback_introdb_api_key_description)
    val sSave = stringResource(Res.string.action_save)
    val sNotSet = stringResource(Res.string.settings_playback_not_set)

    val sections = listOf(
        DesktopSettingsSection("next_episode", sNext) {
            SettingsToggleRow(
                sAutoPlay, settings.streamAutoPlayNextEpisodeEnabled, PlayerSettingsRepository::setStreamAutoPlayNextEpisodeEnabled,
                description = sAutoPlayDescription, first = true, tag = "upnext_auto_play",
            )
            // The fallback only matters while sources are picked by hand.
            SettingsDependentRows(settings.streamAutoPlayNextEpisodeEnabled && settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL) {
                SettingsToggleRow(
                    sFallback, settings.streamAutoPlayNextEpisodeFallbackEnabled, PlayerSettingsRepository::setStreamAutoPlayNextEpisodeFallbackEnabled,
                    description = sFallbackDescription, tag = "upnext_fallback",
                )
            }
            // Player design · Moments → Still watching?: autoplay waits for the card after this many
            // episodes in a row with no input. Desktop only until another player draws the card.
            if (PlayerPlatformFeatures.sleepTimer) {
                SettingsDependentRows(settings.streamAutoPlayNextEpisodeEnabled) {
                    SettingsRow(sStillWatching, description = sStillWatchingDescription) {
                        SettingsSegmented(
                            options = STILL_WATCHING_EPISODE_OPTIONS, selected = settings.stillWatchingAfterEpisodes,
                            label = { stillWatchingLabels.getValue(it) },
                            onSelect = PlayerSettingsRepository::setStillWatchingAfterEpisodes,
                            tag = "upnext_still_watching",
                        )
                    }
                }
            }
            SettingsRow(sPrompt, description = sPromptDescription) {
                SettingsSegmented(
                    options = NextEpisodeThresholdMode.entries, selected = settings.nextEpisodeThresholdMode,
                    label = { modeLabels.getValue(it) }, onSelect = PlayerSettingsRepository::setNextEpisodeThresholdMode,
                    tag = "upnext_prompt_mode",
                )
            }
            if (settings.nextEpisodeThresholdMode == NextEpisodeThresholdMode.PERCENTAGE) {
                val tenths = (settings.nextEpisodeThresholdPercent * 10).toInt()
                SettingsRow(sPercent, description = sPercentDescription) {
                    SettingsSlider(
                        value = tenths, range = 970..1000, step = 5,
                        valueText = percentPattern.replace("\u0000", step(tenths)),
                        contentDescription = sPercent,
                        onValueChange = { PlayerSettingsRepository.setNextEpisodeThresholdPercent(it / 10f) },
                        tag = "upnext_percentage",
                    )
                }
            } else {
                val tenths = (settings.nextEpisodeThresholdMinutesBeforeEnd * 10).toInt()
                SettingsRow(sMinutes, description = sMinutesDescription) {
                    SettingsSlider(
                        value = tenths, range = 0..35, step = 5,
                        valueText = minutesPattern.replace("\u0000", step(tenths)),
                        contentDescription = sMinutes,
                        onValueChange = { PlayerSettingsRepository.setNextEpisodeThresholdMinutesBeforeEnd(it / 10f) },
                        tag = "upnext_minutes",
                    )
                }
            }
            SettingsToggleRow(
                sPreferGroup, settings.streamAutoPlayPreferBingeGroup, PlayerSettingsRepository::setStreamAutoPlayPreferBingeGroup,
                description = sPreferGroupDescription, tag = "upnext_prefer_group",
            )
            SettingsDependentRows(settings.streamAutoPlayPreferBingeGroup) {
                SettingsToggleRow(
                    sReuseGroup, settings.streamAutoPlayReuseBingeGroup, PlayerSettingsRepository::setStreamAutoPlayReuseBingeGroup,
                    description = sReuseGroupDescription,
                )
            }
            SettingsToggleRow(
                sPreload, settings.preloadNextEpisodeSources, PlayerSettingsRepository::setPreloadNextEpisodeSources,
                description = sPreloadDescription,
            )
        },
        DesktopSettingsSection("skipping", sSkipping) {
            SettingsToggleRow(
                sSkip, settings.skipIntroEnabled, PlayerSettingsRepository::setSkipIntroEnabled,
                description = sSkipDescription, first = true, enabled = skipEnabled, tag = "upnext_skip",
            )
            SettingsDependentRows(settings.skipIntroEnabled) {
                SettingsRow(sAutoSkip, description = sAutoSkipDescription, enabled = skipEnabled) {
                    SettingsToggleChips(
                        options = AutoSkipSegmentType.entries,
                        selected = settings.autoSkipSegmentTypes,
                        label = { segmentLabels.getValue(it) },
                        onToggle = PlayerSettingsRepository::setAutoSkipSegmentTypeEnabled,
                        tag = "upnext_auto_skip",
                    )
                }
            }
            SettingsToggleRow(
                sAnimeSkip, settings.animeSkipEnabled, PlayerSettingsRepository::setAnimeSkipEnabled,
                description = sAnimeSkipDescription, tag = "upnext_anime_skip",
            )
            SettingsDependentRows(settings.animeSkipEnabled) {
                SettingsKeyRow(sClientId, sClientIdDescription, clientIdError)
                InlineKeyField(
                    clientIdDraft, { clientIdDraft = it; clientIdSave.reset() }, settings.animeSkipClientId, sNotSet, sSave,
                    "upnext_anime_skip_client_id", saving = clientIdSave,
                ) {
                    clientIdSave.submit(clientIdDraft.trim(), checkAnimeSkipClientId, PlayerSettingsRepository::setAnimeSkipClientId)
                }
            }
            SettingsToggleRow(
                sSubmit, settings.introSubmitEnabled, PlayerSettingsRepository::setIntroSubmitEnabled,
                description = sSubmitDescription, tag = "upnext_submit",
            )
            SettingsDependentRows(settings.introSubmitEnabled) {
                SettingsKeyRow(sApiKey, sApiKeyDescription, apiKeyError)
                InlineKeyField(
                    apiKeyDraft, { apiKeyDraft = it; apiKeySave.reset() }, settings.introDbApiKey, sNotSet, sSave,
                    "upnext_introdb_key", saving = apiKeySave,
                ) {
                    apiKeySave.submit(apiKeyDraft.trim(), checkIntroDbKey, PlayerSettingsRepository::setIntroDbApiKey)
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_up_next),
        description = stringResource(Res.string.settings_dest_up_next_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

/**
 * A key's text field under its row, with Save while the text differs from what's stored. With
 * [saving] the key is checked first: Save turns into a white Checking… and a refused key outlines
 * the field.
 */
@Composable
internal fun InlineKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    stored: String,
    placeholder: String,
    saveLabel: String,
    tag: String,
    /** Keys and tokens show as dots (today's fields did). The TMDB language is plain text. */
    secret: Boolean = true,
    saving: KeySaveState? = null,
    canSave: Boolean = true,
    onSave: () -> Unit,
) {
    val checking = saving?.checking == true
    val checkingLabel = stringResource(Res.string.settings_state_key_checking)
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsTextField(value, onValueChange, placeholder, monospace = true, modifier = Modifier.weight(1f), tag = tag, secret = secret, isError = saving?.failure != null)
        if (value.trim() != stored && (canSave || checking)) SettingsButton(if (checking) checkingLabel else saveLabel, onSave, tag = "${tag}_save", busy = checking)
    }
}
