package com.nuvio.app.features.player

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.storage.desktopStoreSavedKeys

internal actual object PlayerTrackPreferenceStorage {
    private const val subtitleTypeKey = "subtitle_type"
    private const val subtitleLanguageKey = "subtitle_language"
    private const val subtitleNameKey = "subtitle_name"
    private const val subtitleTrackIdKey = "subtitle_track_id"
    private const val subtitleIsForcedKey = "subtitle_is_forced"
    private const val addonSubtitleIdKey = "addon_subtitle_id"
    private const val addonSubtitleUrlKey = "addon_subtitle_url"
    private const val addonSubtitleItemIdKey = "addon_subtitle_item_id"
    private const val addonSubtitleAddonNameKey = "addon_subtitle_addon_name"
    private const val audioLanguageKey = "audio_language"
    private const val audioNameKey = "audio_name"
    private const val audioTrackIdKey = "audio_track_id"
    private const val secondarySubtitleTypeKey = "secondary_subtitle_type"
    private const val secondarySubtitleLanguageKey = "secondary_subtitle_language"
    private const val secondarySubtitleNameKey = "secondary_subtitle_name"
    private const val secondarySubtitleTrackIdKey = "secondary_subtitle_track_id"
    private const val secondarySubtitleIsForcedKey = "secondary_subtitle_is_forced"
    private const val secondaryAddonSubtitleIdKey = "secondary_addon_subtitle_id"
    private const val secondaryAddonSubtitleUrlKey = "secondary_addon_subtitle_url"
    private const val secondaryAddonSubtitleItemIdKey = "secondary_addon_subtitle_item_id"
    private const val secondaryAddonSubtitleAddonNameKey = "secondary_addon_subtitle_addon_name"
    private const val subtitleDelayMsKey = "subtitle_delay_ms"
    private const val audioDelayMsKey = "audio_delay_ms"
    private const val storeName = "nuvio_player_track_preferences"
    private val store = DesktopStorage.store(storeName)

    actual fun load(contentId: String): PersistedPlayerTrackPreference? {
        val id = contentId.normalizedStorageId() ?: return null
        val preference = PersistedPlayerTrackPreference(
            subtitleType = loadString(subtitleTypeKey, id),
            subtitleLanguage = loadString(subtitleLanguageKey, id),
            subtitleName = loadString(subtitleNameKey, id),
            subtitleTrackId = loadString(subtitleTrackIdKey, id),
            subtitleIsForced = loadBoolean(subtitleIsForcedKey, id),
            addonSubtitleId = loadString(addonSubtitleIdKey, id),
            addonSubtitleUrl = loadString(addonSubtitleUrlKey, id),
            addonSubtitleItemId = loadString(addonSubtitleItemIdKey, id),
            addonSubtitleAddonName = loadString(addonSubtitleAddonNameKey, id),
            audioLanguage = loadString(audioLanguageKey, id),
            audioName = loadString(audioNameKey, id),
            audioTrackId = loadString(audioTrackIdKey, id),
            secondarySubtitleType = loadString(secondarySubtitleTypeKey, id),
            secondarySubtitleLanguage = loadString(secondarySubtitleLanguageKey, id),
            secondarySubtitleName = loadString(secondarySubtitleNameKey, id),
            secondarySubtitleTrackId = loadString(secondarySubtitleTrackIdKey, id),
            secondarySubtitleIsForced = loadBoolean(secondarySubtitleIsForcedKey, id),
            secondaryAddonSubtitleId = loadString(secondaryAddonSubtitleIdKey, id),
            secondaryAddonSubtitleUrl = loadString(secondaryAddonSubtitleUrlKey, id),
            secondaryAddonSubtitleItemId = loadString(secondaryAddonSubtitleItemIdKey, id),
            secondaryAddonSubtitleAddonName = loadString(secondaryAddonSubtitleAddonNameKey, id),
        )
        return preference.takeIf {
            listOf(
                it.subtitleType,
                it.subtitleLanguage,
                it.subtitleName,
                it.subtitleTrackId,
                it.addonSubtitleId,
                it.addonSubtitleUrl,
                it.addonSubtitleItemId,
                it.addonSubtitleAddonName,
                it.audioLanguage,
                it.audioName,
                it.audioTrackId,
                it.secondarySubtitleType,
            ).any { value -> !value.isNullOrBlank() }
        }
    }

    actual fun save(contentId: String, preference: PersistedPlayerTrackPreference) {
        val id = contentId.normalizedStorageId() ?: return
        putOptionalString(subtitleTypeKey, id, preference.subtitleType)
        putOptionalString(subtitleLanguageKey, id, preference.subtitleLanguage)
        putOptionalString(subtitleNameKey, id, preference.subtitleName)
        putOptionalString(subtitleTrackIdKey, id, preference.subtitleTrackId)
        putOptionalBoolean(subtitleIsForcedKey, id, preference.subtitleIsForced)
        putOptionalString(addonSubtitleIdKey, id, preference.addonSubtitleId)
        putOptionalString(addonSubtitleUrlKey, id, preference.addonSubtitleUrl)
        putOptionalString(addonSubtitleItemIdKey, id, preference.addonSubtitleItemId)
        putOptionalString(addonSubtitleAddonNameKey, id, preference.addonSubtitleAddonName)
        putOptionalString(audioLanguageKey, id, preference.audioLanguage)
        putOptionalString(audioNameKey, id, preference.audioName)
        putOptionalString(audioTrackIdKey, id, preference.audioTrackId)
        putOptionalString(secondarySubtitleTypeKey, id, preference.secondarySubtitleType)
        putOptionalString(secondarySubtitleLanguageKey, id, preference.secondarySubtitleLanguage)
        putOptionalString(secondarySubtitleNameKey, id, preference.secondarySubtitleName)
        putOptionalString(secondarySubtitleTrackIdKey, id, preference.secondarySubtitleTrackId)
        putOptionalBoolean(secondarySubtitleIsForcedKey, id, preference.secondarySubtitleIsForced)
        putOptionalString(secondaryAddonSubtitleIdKey, id, preference.secondaryAddonSubtitleId)
        putOptionalString(secondaryAddonSubtitleUrlKey, id, preference.secondaryAddonSubtitleUrl)
        putOptionalString(secondaryAddonSubtitleItemIdKey, id, preference.secondaryAddonSubtitleItemId)
        putOptionalString(secondaryAddonSubtitleAddonNameKey, id, preference.secondaryAddonSubtitleAddonName)
    }

    actual fun loadSubtitleDelayMs(videoId: String): Int? {
        val id = videoId.normalizedStorageId() ?: return null
        return store.getInt(scopedKey(subtitleDelayMsKey, id))
    }

    actual fun saveSubtitleDelayMs(videoId: String, delayMs: Int) {
        val id = videoId.normalizedStorageId() ?: return
        store.putInt(
            scopedKey(subtitleDelayMsKey, id),
            delayMs.coerceIn(SUBTITLE_DELAY_MIN_MS, SUBTITLE_DELAY_MAX_MS),
        )
    }

    actual fun loadAudioDelayMs(audioOutputKey: String): Int? {
        val id = audioOutputKey.normalizedStorageId() ?: return null
        return store.getInt(scopedKey(audioDelayMsKey, id))
    }

    actual fun saveAudioDelayMs(audioOutputKey: String, delayMs: Int) {
        val id = audioOutputKey.normalizedStorageId() ?: return
        store.putInt(
            scopedKey(audioDelayMsKey, id),
            delayMs.coerceIn(AUDIO_DELAY_MIN_MS, AUDIO_DELAY_MAX_MS),
        )
    }

    private fun loadString(field: String, contentId: String): String? =
        store.getString(scopedKey(field, contentId))?.takeIf { it.isNotBlank() }

    private fun loadBoolean(field: String, contentId: String): Boolean? =
        store.getBoolean(scopedKey(field, contentId))

    private fun putOptionalBoolean(field: String, contentId: String, value: Boolean?) {
        val key = scopedKey(field, contentId)
        if (value == null) {
            store.remove(key)
        } else {
            store.putBoolean(key, value)
        }
    }

    private fun putOptionalString(field: String, contentId: String, value: String?) {
        val key = scopedKey(field, contentId)
        if (value.isNullOrBlank()) {
            store.remove(key)
        } else {
            store.putString(key, value)
        }
    }

    private fun scopedKey(field: String, contentId: String): String =
        ProfileScopedKey.of("$field|$contentId")

    private fun String.normalizedStorageId(): String? =
        trim().takeIf { it.isNotBlank() }

    /** Profile delete: removes what is saved for [profileId] (every key ends in its index). */
    fun removeProfile(profileId: Int) {
        val suffix = ProfileScopedKey.of("", profileId)
        store.removeAll(desktopStoreSavedKeys(storeName).filter { it.endsWith(suffix) })
    }
}
