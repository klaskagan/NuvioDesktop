package com.nuvio.app.features.player

import com.nuvio.app.core.i18n.localizedString
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_second_subtitle_unavailable

/*
 * Two subtitles: a second track shown above the main subtitle (Player design, "Two subtitles").
 * Delay and style stay with the main track. The second track is off by default and remembered per
 * title like the main one. Only engines with PlayerPlatformFeatures.secondSubtitle show it.
 */

/** The second subtitle the user picked, kept by identity so it survives track list changes. */
internal sealed interface SecondarySubtitleChoice {
    data class BuiltIn(
        val trackId: String,
        val language: String?,
        val label: String,
        val isForced: Boolean,
    ) : SecondarySubtitleChoice

    data class Addon(val subtitle: AddonSubtitle) : SecondarySubtitleChoice
}

private fun SubtitleTrack.toSecondaryChoice() = SecondarySubtitleChoice.BuiltIn(
    trackId = id,
    language = language,
    label = label,
    isForced = isForced,
)

/** The built-in track the choice points at in the current list, or null when it is gone. */
internal fun SecondarySubtitleChoice.BuiltIn.resolve(tracks: List<SubtitleTrack>): SubtitleTrack? {
    if (tracks.isEmpty()) return null
    val index = findPersistedSubtitleTrackIndex(
        tracks,
        PersistedPlayerTrackPreference(
            subtitleLanguage = language,
            subtitleName = label,
            subtitleTrackId = trackId,
            subtitleIsForced = isForced,
        ),
    )
    return tracks.firstOrNull { it.index == index }
}

/** The subtitleOptionItems id the controls mark as the second subtitle, empty when off. */
internal fun PlayerScreenRuntime.secondarySubtitleOptionId(): String =
    when (val choice = secondarySubtitle) {
        null -> ""
        is SecondarySubtitleChoice.BuiltIn ->
            choice.resolve(subtitleTracks)?.let { SubtitleSelectionOption.BuiltIn(it).id }.orEmpty()
        is SecondarySubtitleChoice.Addon -> {
            val listed = visibleAddonSubtitles.firstOrNull { it.selectionKey == choice.subtitle.selectionKey }
            SubtitleSelectionOption.Addon(listed ?: choice.subtitle).id
        }
    }

/** True when [choice] is the track already playing as the main subtitle. */
private fun PlayerScreenRuntime.isMainSubtitle(choice: SecondarySubtitleChoice): Boolean =
    when (choice) {
        is SecondarySubtitleChoice.BuiltIn -> !useCustomSubtitles && selectedSubtitleIndex >= 0 &&
            choice.resolve(subtitleTracks)?.index == selectedSubtitleIndex
        is SecondarySubtitleChoice.Addon -> useCustomSubtitles &&
            selectedAddonSubtitle?.url?.takeIf { it.isNotBlank() } == choice.subtitle.url
    }

internal fun PlayerScreenRuntime.selectSecondaryBuiltInSubtitle(index: Int) {
    val track = subtitleTracks.firstOrNull { it.index == index } ?: return
    setSecondarySubtitleChoice(track.toSecondaryChoice())
}

internal fun PlayerScreenRuntime.selectSecondaryAddonSubtitle(index: Int) {
    val subtitle = visibleAddonSubtitles.getOrNull(index) ?: return
    setSecondarySubtitleChoice(SecondarySubtitleChoice.Addon(subtitle))
}

internal fun PlayerScreenRuntime.setSecondarySubtitleChoice(choice: SecondarySubtitleChoice?) {
    // The main track cannot also be the second one; picking it turns the second subtitle off.
    val accepted = choice?.takeUnless { isMainSubtitle(it) }
    secondarySubtitle = accepted
    secondarySubtitleRestoreApplied = true
    persistSecondarySubtitlePreference(accepted)
    applySecondarySubtitle()
}

/** After the main subtitle changes: a second subtitle equal to the new main one turns off. */
internal fun PlayerScreenRuntime.onMainSubtitleChanged() {
    val choice = secondarySubtitle ?: return
    if (isMainSubtitle(choice)) setSecondarySubtitleChoice(null) else applySecondarySubtitle()
}

/** Tells the engine which track to show as the second subtitle, when that changed. */
internal fun PlayerScreenRuntime.applySecondarySubtitle() {
    if (!PlayerPlatformFeatures.secondSubtitle) return
    val controller = playerController ?: return
    val source = when (val choice = secondarySubtitle) {
        null -> null
        is SecondarySubtitleChoice.BuiltIn ->
            choice.resolve(subtitleTracks)?.let { SecondarySubtitleSource.BuiltIn(it.index) }
        is SecondarySubtitleChoice.Addon ->
            choice.subtitle.url.takeIf { it.isNotBlank() }?.let(SecondarySubtitleSource::External)
    }
    if (source == appliedSecondarySubtitleSource) return
    appliedSecondarySubtitleSource = source
    controller.setSecondarySubtitle(source) {
        if (playerController === controller && appliedSecondarySubtitleSource == source) turnOffUnavailableSecondarySubtitle()
    }
}

/** The second subtitle's file can't be loaded: the menu shows it off, and the title keeps the stored choice. */
private fun PlayerScreenRuntime.turnOffUnavailableSecondarySubtitle() {
    secondarySubtitle = null
    appliedSecondarySubtitleSource = null
    playerNotificationMessage = localizedString(Res.string.compose_player_second_subtitle_unavailable)
    playerNotificationToken += 1L
}

/** A new video or episode starts with the stored second subtitle, not the previous one. */
internal fun PlayerScreenRuntime.resetSecondarySubtitle() {
    secondarySubtitle = null
    secondarySubtitleRestoreApplied = false
    if (appliedSecondarySubtitleSource != null) {
        appliedSecondarySubtitleSource = null
        playerController?.setSecondarySubtitle(null)
    }
}

internal fun PlayerScreenRuntime.persistSecondarySubtitlePreference(choice: SecondarySubtitleChoice?) {
    updateTrackPreference { current ->
        when (choice) {
            null -> current.copy(
                secondarySubtitleType = null,
                secondarySubtitleLanguage = null,
                secondarySubtitleName = null,
                secondarySubtitleTrackId = null,
                secondarySubtitleIsForced = null,
                secondaryAddonSubtitleId = null,
                secondaryAddonSubtitleUrl = null,
                secondaryAddonSubtitleItemId = null,
                secondaryAddonSubtitleAddonName = null,
            )
            is SecondarySubtitleChoice.BuiltIn -> current.copy(
                secondarySubtitleType = PersistedSubtitleSelectionType.INTERNAL,
                secondarySubtitleLanguage = choice.language,
                secondarySubtitleName = choice.label,
                secondarySubtitleTrackId = choice.trackId,
                secondarySubtitleIsForced = choice.isForced,
                secondaryAddonSubtitleId = null,
                secondaryAddonSubtitleUrl = null,
                secondaryAddonSubtitleItemId = null,
                secondaryAddonSubtitleAddonName = null,
            )
            is SecondarySubtitleChoice.Addon -> current.copy(
                secondarySubtitleType = PersistedSubtitleSelectionType.ADDON,
                secondarySubtitleLanguage = choice.subtitle.language,
                secondarySubtitleName = choice.subtitle.display,
                secondarySubtitleTrackId = null,
                secondarySubtitleIsForced = null,
                secondaryAddonSubtitleId = choice.subtitle.id,
                secondaryAddonSubtitleUrl = choice.subtitle.url,
                secondaryAddonSubtitleItemId = subtitlePreferenceItemId,
                secondaryAddonSubtitleAddonName = choice.subtitle.addonName,
            )
        }
    }
}

/** Brings back the title's stored second subtitle once its track list is known. */
internal fun PlayerScreenRuntime.restoreSecondarySubtitleIfNeeded() {
    if (!PlayerPlatformFeatures.secondSubtitle || secondarySubtitleRestoreApplied) return
    if (parentMetaId.isBlank()) return
    val preference = PlayerTrackPreferenceStorage.load(parentMetaId)
    when (preference?.secondarySubtitleType) {
        PersistedSubtitleSelectionType.INTERNAL -> {
            if (subtitleTracks.isEmpty()) return
            val choice = SecondarySubtitleChoice.BuiltIn(
                trackId = preference.secondarySubtitleTrackId.orEmpty(),
                language = preference.secondarySubtitleLanguage,
                label = preference.secondarySubtitleName.orEmpty(),
                isForced = preference.secondarySubtitleIsForced ?: false,
            )
            // The stored choice is kept as it is: a later source may have the track again.
            choice.resolve(subtitleTracks)?.let { secondarySubtitle = it.toSecondaryChoice() }
        }
        PersistedSubtitleSelectionType.ADDON -> {
            val url = preference.secondaryAddonSubtitleUrl?.takeIf { it.isNotBlank() }
            val storedItemId = preference.secondaryAddonSubtitleItemId?.trim()
            val belongsToCurrentItem = storedItemId.isNullOrBlank() || storedItemId == subtitlePreferenceItemId
            if (url != null && belongsToCurrentItem) {
                secondarySubtitle = SecondarySubtitleChoice.Addon(
                    AddonSubtitle(
                        id = preference.secondaryAddonSubtitleId ?: url,
                        url = url,
                        language = preference.secondarySubtitleLanguage.orEmpty(),
                        display = preference.secondarySubtitleName.orEmpty(),
                        addonName = preference.secondaryAddonSubtitleAddonName,
                    ),
                )
            }
        }
    }
    secondarySubtitleRestoreApplied = true
}
