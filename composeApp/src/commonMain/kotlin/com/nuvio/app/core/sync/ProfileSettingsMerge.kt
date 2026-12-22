package com.nuvio.app.core.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Features the user can empty in Settings, so an empty value is a change and not a lost store. */
private val clearableFeatures = setOf(
    "custom_poster_url_pattern",
    "custom_poster_enabled_screens",
    "collection_mobile_settings_payload",
)

internal class ProfileSettingsMerge(
    /** The account's settings with this device's unsent changes on top. */
    val merged: JsonObject,
    /** True when [merged] holds a change the account does not have yet. */
    val hasUnsentChanges: Boolean,
    private val base: JsonObject,
    private val local: JsonObject,
) {
    /**
     * What to remember as last synced while the unsent changes are not on the account: [current]
     * with the old values of the unsent settings, so the next pull still finds them changed here.
     */
    fun baseUntilSent(current: JsonObject): JsonObject = carryChanges(from = base, relativeTo = local, onto = current)
}

/**
 * Merges the account's settings ([remote]) with this device's ([local]), both as the blob's
 * "features" object. [base] is what this device and the account last agreed on. A setting that
 * differs from it was changed here and never sent (the app quit, crashed or was offline first), so
 * it is kept, also when another device changed the same setting. Every other setting takes the
 * account's value, and so does one the base does not know (an update added it) once the account has
 * it. Without a base nothing is known to be unsent and the account's copy wins.
 */
internal fun mergeProfileSettings(base: JsonObject?, local: JsonObject, remote: JsonObject): ProfileSettingsMerge {
    val knownBase = base?.withoutLostFeatures(local) ?: local
    val merged = carryChanges(from = local, relativeTo = knownBase, onto = remote)
    return ProfileSettingsMerge(
        merged = merged,
        hasUnsentChanges = merged != remote,
        base = knownBase,
        local = local,
    )
}

/** A store that lost its file exports an empty feature. That is no change: the account's copy restores it. */
private fun JsonObject.withoutLostFeatures(local: JsonObject): JsonObject = JsonObject(
    mapValues { (feature, value) ->
        val localValue = local[feature]
        if (feature !in clearableFeatures && localValue.isEmptyFeature()) localValue ?: JsonNull else value
    },
)

private fun JsonElement?.isEmptyFeature(): Boolean = when (this) {
    null, JsonNull -> true
    is JsonObject -> isEmpty()
    is JsonPrimitive -> isString && content.isBlank()
    is JsonArray -> false
}

/** [onto] with every setting that differs between [relativeTo] and [from] set to its value in [from]. */
private fun carryChanges(from: JsonObject, relativeTo: JsonObject, onto: JsonObject): JsonObject =
    carryKeys(from, relativeTo, onto) { fromFeature, relativeToFeature, ontoFeature ->
        carryFeature(fromFeature, relativeToFeature, ontoFeature)
    }

private fun carryFeature(from: JsonElement?, relativeTo: JsonElement?, onto: JsonElement?): JsonElement? {
    val fromSettings = from.asSettings() ?: return from
    val relativeToSettings = relativeTo.asSettings()
        ?: if (relativeTo.isEmptyFeature()) JsonObject(emptyMap()) else return from
    val ontoSettings = onto.asSettings() ?: return from
    val carried = carryKeys(fromSettings, relativeToSettings, ontoSettings) { value, _, _ -> value }
    return when {
        carried == ontoSettings -> onto
        onto is JsonObject -> carried
        else -> JsonPrimitive(carried.toString())
    }
}

private inline fun carryKeys(
    from: JsonObject,
    relativeTo: JsonObject,
    onto: JsonObject,
    carry: (JsonElement?, JsonElement?, JsonElement?) -> JsonElement?,
): JsonObject {
    val result = onto.toMutableMap()
    (from.keys + relativeTo.keys).forEach { key ->
        if (from[key] == relativeTo[key]) return@forEach
        if (key !in relativeTo && key in onto) return@forEach
        val value = carry(from[key], relativeTo[key], onto[key])
        if (value == null) result.remove(key) else result[key] = value
    }
    return JsonObject(result)
}

/** A feature's settings by key: an object, or a stored payload that is an object written as text. */
private fun JsonElement?.asSettings(): JsonObject? = when {
    this is JsonObject -> this
    this is JsonPrimitive && isString -> runCatching { Json.parseToJsonElement(content) as? JsonObject }.getOrNull()
    else -> null
}
