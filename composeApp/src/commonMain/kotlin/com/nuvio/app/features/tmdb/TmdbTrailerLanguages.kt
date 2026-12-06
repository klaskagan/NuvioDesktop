package com.nuvio.app.features.tmdb

import com.nuvio.app.features.player.AudioLanguageOption
import com.nuvio.app.features.player.DeviceLanguagePreferences
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.normalizeLanguageCode

/**
 * The languages trailers should be spoken in, best first, as TMDB's two-letter codes: the
 * Settings → Audio preferred language (or the device's), then the second language. Default and
 * Original name no language, so they add none. Independent of the TMDB language, which only
 * sets the language of titles and descriptions.
 */
internal fun trailerAudioLanguages(
    preferredAudioLanguage: String,
    secondaryPreferredAudioLanguage: String?,
    deviceLanguages: List<String>,
): List<String> {
    fun code(language: String?): String? {
        val raw = language?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        if (raw in NoTrailerLanguage) return null
        return normalizeLanguageCode(raw)?.substringBefore('-')?.takeIf { it.length in 2..3 }
    }

    val primary = when (preferredAudioLanguage.trim().lowercase().ifBlank { AudioLanguageOption.DEVICE }) {
        AudioLanguageOption.DEVICE -> deviceLanguages.mapNotNull(::code)
        else -> listOfNotNull(code(preferredAudioLanguage))
    }
    return (primary + listOfNotNull(code(secondaryPreferredAudioLanguage))).distinct()
}

/** [trailerAudioLanguages] for the current profile's Audio settings. */
internal fun currentTrailerAudioLanguages(): List<String> {
    PlayerSettingsRepository.ensureLoaded()
    val settings = PlayerSettingsRepository.uiState.value
    return trailerAudioLanguages(
        preferredAudioLanguage = settings.preferredAudioLanguage,
        secondaryPreferredAudioLanguage = settings.secondaryPreferredAudioLanguage,
        deviceLanguages = DeviceLanguagePreferences.preferredLanguageCodes(),
    )
}

/**
 * TMDB's `include_video_language` for a videos request. TMDB returns only videos in the request's
 * `language` unless this lists more, so a Russian-audio trailer never arrived with English
 * metadata. Null when the audio languages add nothing to [tmdbLanguage].
 */
internal fun trailerVideoLanguages(audioLanguages: List<String>, tmdbLanguage: String): String? {
    val metadataLanguage = tmdbLanguage.substringBefore('-').lowercase()
    val languages = (audioLanguages + metadataLanguage).filter { it.isNotBlank() }.distinct()
    return languages.takeIf { it.size > 1 }?.joinToString(",")
}

/** Where a video's language stands in [audioLanguages] (0 is the preferred one), null when it is not one of them. */
internal fun trailerAudioLanguageRank(videoLanguage: String?, audioLanguages: List<String>): Int? =
    audioLanguages.indexOf(videoLanguage?.trim()?.lowercase()).takeIf { it >= 0 }

private val NoTrailerLanguage = setOf(
    AudioLanguageOption.DEFAULT,
    AudioLanguageOption.DEVICE,
    AudioLanguageOption.ORIGINAL,
    SubtitleLanguageOption.NONE,
    SubtitleLanguageOption.FORCED,
)
