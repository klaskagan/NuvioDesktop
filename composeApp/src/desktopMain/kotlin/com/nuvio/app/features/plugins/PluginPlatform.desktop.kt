package com.nuvio.app.features.plugins

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.desktopStoreSavedKeys
import java.util.Locale

internal object PluginStorage {
    private const val pluginsStateKey = "plugins_state"
    private const val storeName = "nuvio_plugins"
    private val store = DesktopStorage.store(storeName)

    fun loadState(profileId: Int): String? =
        store.getString("${pluginsStateKey}_$profileId")

    fun saveState(profileId: Int, payload: String) {
        store.putString("${pluginsStateKey}_$profileId", payload)
    }

    fun hasScraperCode(profileId: Int, scraperId: String): Boolean =
        store.contains(scraperCodeKey(profileId, scraperId))

    fun loadScraperCode(profileId: Int, scraperId: String): String? =
        store.getString(scraperCodeKey(profileId, scraperId))

    fun saveScraperCode(
        profileId: Int,
        scraperId: String,
        code: String,
        overwrite: Boolean,
    ): Boolean {
        val key = scraperCodeKey(profileId, scraperId)
        if (!overwrite && store.contains(key)) return true
        return runCatching { store.putString(key, code) }.isSuccess
    }

    /** Profile delete: removes [profileId]'s plugin list and scraper code; scraper settings are shared. */
    fun removeProfile(profileId: Int) {
        val codePrefix = "scraper_code_${profileId}_"
        store.removeAll(desktopStoreSavedKeys(storeName).filter { it.startsWith(codePrefix) } + "${pluginsStateKey}_$profileId")
    }

    fun loadScraperSettings(scraperId: String): String? =
        store.getString("settings_${scraperId}")

    fun saveScraperSettings(scraperId: String, payload: String) {
        store.putString("settings_${scraperId}", payload)
    }

    private fun scraperCodeKey(profileId: Int, scraperId: String): String =
        "scraper_code_${profileId}_${pluginDigestHex("SHA256", scraperId)}"
}

internal fun currentPluginPlatform(): String = "desktop"

internal fun currentPluginPlatformTags(): Set<String> {
    val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
    val osTag = when {
        osName.contains("mac") || osName.contains("darwin") -> "macos"
        osName.contains("win") -> "windows"
        osName.contains("linux") -> "linux"
        else -> null
    }
    return buildSet {
        add(currentPluginPlatform())
        add("jvm")
        osTag?.let(::add)
    }
}

internal fun currentEpochMillis(): Long = System.currentTimeMillis()
