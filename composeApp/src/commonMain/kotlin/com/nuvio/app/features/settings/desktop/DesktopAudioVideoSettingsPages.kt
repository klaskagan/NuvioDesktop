package com.nuvio.app.features.settings.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.features.player.AudioLanguageOption
import com.nuvio.app.features.player.AvailableLanguageOptions
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.isWindows
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Audio in the desktop redesign (design doc Pages → Watch → "Audio"). Today's desktop
 * rows: preferred and second audio language and the per-device audio delay. The downmix rows
 * drive Android's FFmpeg decoder only (the desktop player never reads them), and iOS audio output
 * is iOS only, so both stay off desktop as they were (greyed or hidden) before.
 */
@Composable
internal fun DesktopAudioSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    // An external player owns the audio while it's on (as today). Desktop has none, but keep the rule.
    val enabled = !settings.externalPlayerEnabled

    val default = stringResource(Res.string.settings_playback_option_default)
    val device = stringResource(Res.string.settings_playback_option_device_language)
    val original = stringResource(Res.string.settings_playback_option_original)
    val none = stringResource(Res.string.settings_playback_option_none)
    val languages = AvailableLanguageOptions.map { RedesignMenuOption(it.code, stringResource(it.labelRes)) }
    val preferredOptions = listOf(
        RedesignMenuOption(AudioLanguageOption.DEFAULT, default),
        RedesignMenuOption(AudioLanguageOption.DEVICE, device),
        RedesignMenuOption(AudioLanguageOption.ORIGINAL, original),
    ) + languages
    // The second language may be unset: "" stands for None in the menu.
    val secondOptions = listOf(RedesignMenuOption("", none), RedesignMenuOption(AudioLanguageOption.ORIGINAL, original)) + languages
    val sLanguage = stringResource(Res.string.settings_audio_section_language)
    val sPreferred = stringResource(Res.string.settings_audio_preferred)
    val sPreferredDescription = stringResource(Res.string.settings_audio_preferred_description)
    val sSecond = stringResource(Res.string.settings_audio_second)
    val sSecondDescription = stringResource(Res.string.settings_audio_second_description)
    val sOutput = stringResource(Res.string.settings_audio_section_output)
    val sDelay = stringResource(Res.string.settings_audio_remember_delay)
    val sDelayDescription = stringResource(Res.string.settings_audio_remember_delay_description)

    val sections = listOf(
        DesktopSettingsSection("language", sLanguage) {
            SettingsRow(sPreferred, description = sPreferredDescription, first = true, enabled = enabled) {
                SettingsDropdown(
                    label = preferredOptions.firstOrNull { it.value.equals(settings.preferredAudioLanguage, ignoreCase = true) }?.label
                        ?: settings.preferredAudioLanguage,
                    options = preferredOptions,
                    selected = settings.preferredAudioLanguage,
                    onSelect = PlayerSettingsRepository::setPreferredAudioLanguage,
                    tag = "audio_preferred_language",
                )
            }
            SettingsRow(sSecond, description = sSecondDescription, enabled = enabled) {
                val current = settings.secondaryPreferredAudioLanguage.orEmpty()
                SettingsDropdown(
                    label = secondOptions.firstOrNull { it.value.equals(current, ignoreCase = true) }?.label ?: none,
                    options = secondOptions,
                    selected = current,
                    onSelect = { PlayerSettingsRepository.setSecondaryPreferredAudioLanguage(it.ifEmpty { null }) },
                    tag = "audio_second_language",
                )
            }
        },
        DesktopSettingsSection("output", sOutput) {
            SettingsToggleRow(
                sDelay, settings.rememberAudioDelayPerDevice, PlayerSettingsRepository::setRememberAudioDelayPerDevice,
                description = sDelayDescription, first = true, enabled = enabled, tag = "audio_remember_delay",
            )
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_audio),
        description = stringResource(Res.string.settings_dest_audio_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

/**
 * Settings → Video in the desktop redesign (design doc Pages → Watch → "Video"). Today's desktop
 * rows: decoder priority, which the desktop player passes to mpv, and NVIDIA RTX Video on Windows.
 * The design's other rows (hardware decoding, compatibility output, colour targets, disk cache)
 * are Android libmpv or iOS settings, and the app renderer stays under Advanced.
 */
@Composable
internal fun DesktopVideoSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val settings by remember { PlayerSettingsRepository.ensureLoaded(); PlayerSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val enabled = !settings.externalPlayerEnabled

    val priorityOptions = listOf(
        RedesignMenuOption(0, stringResource(Res.string.settings_playback_decoder_device_only)),
        RedesignMenuOption(1, stringResource(Res.string.settings_playback_decoder_prefer_device)),
        RedesignMenuOption(2, stringResource(Res.string.settings_playback_decoder_prefer_app)),
    )
    val sDecoding = stringResource(Res.string.settings_video_section_decoding)
    val sPriority = stringResource(Res.string.settings_video_decoder_priority)
    val sPriorityDescription = stringResource(Res.string.settings_video_decoder_priority_description)
    val sRtx = stringResource(Res.string.settings_video_section_rtx)
    val sSuperResolution = stringResource(Res.string.settings_playback_nvidia_rtx_super_resolution)
    val sSuperResolutionDescription = stringResource(Res.string.settings_playback_nvidia_rtx_super_resolution_desc)
    val sHdr = stringResource(Res.string.settings_playback_nvidia_rtx_hdr)
    val sHdrDescription = stringResource(Res.string.settings_playback_nvidia_rtx_hdr_desc)

    val sections = buildList {
        add(DesktopSettingsSection("decoding", sDecoding) {
            SettingsRow(sPriority, description = sPriorityDescription, first = true, enabled = enabled) {
                SettingsDropdown(
                    label = priorityOptions.firstOrNull { it.value == settings.decoderPriority }?.label.orEmpty(),
                    options = priorityOptions,
                    selected = settings.decoderPriority,
                    onSelect = PlayerSettingsRepository::setDecoderPriority,
                    tag = "video_decoder_priority",
                )
            }
        })
        if (isWindows) {
            add(DesktopSettingsSection("rtx", sRtx) {
                SettingsToggleRow(
                    sSuperResolution, settings.nvidiaRtxSuperResolutionEnabled, PlayerSettingsRepository::setNvidiaRtxSuperResolutionEnabled,
                    description = sSuperResolutionDescription, first = true, enabled = enabled,
                )
                SettingsToggleRow(
                    sHdr, settings.nvidiaRtxHdrEnabled, PlayerSettingsRepository::setNvidiaRtxHdrEnabled,
                    description = sHdrDescription, enabled = enabled,
                )
            })
        }
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_video),
        description = stringResource(Res.string.settings_dest_video_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}
