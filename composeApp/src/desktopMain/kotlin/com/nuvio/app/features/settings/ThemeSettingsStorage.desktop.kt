package com.nuvio.app.features.settings

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.sync.decodeSyncBoolean
import com.nuvio.app.core.sync.decodeSyncString
import com.nuvio.app.core.sync.encodeSyncBoolean
import com.nuvio.app.core.sync.encodeSyncString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale

internal fun resolveDesktopAppLocale(
    languageCode: String,
    deviceLocale: Locale,
): Locale = if (languageCode.equals(AppLanguage.DEVICE.code, ignoreCase = true)) {
    deviceLocale
} else {
    val locale = Locale.forLanguageTag(languageCode)
    val region = appLanguageFormatRegion(locale.language, deviceLocale)
    if (locale.country.isNotEmpty() || region == null) {
        locale
    } else {
        // A language-only tag ("ru", "lt") has no region, and the JDK then starts weeks on Sunday
        // (NUVIO-BUG-76). The "rg" extension sets the region for formats only, so string
        // resources still match by language alone.
        Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("rg", region.lowercase() + "zzzz").build()
    }
}

/**
 * The region whose formats (first day of the week) a language-only app language follows: the
 * device's own region when the device speaks that language, else the language's main region,
 * else (English) the device's region.
 */
internal fun appLanguageFormatRegion(language: String, deviceLocale: Locale): String? = when {
    deviceLocale.language == language && deviceLocale.country.isNotEmpty() -> deviceLocale.country
    else -> AppLanguageMainRegion[language] ?: deviceLocale.country.takeIf { it.isNotEmpty() }
}

private val AppLanguageMainRegion = mapOf(
    "ar" to "SA", "bn" to "BD", "bg" to "BG", "hr" to "HR", "cs" to "CZ", "nl" to "NL", "fr" to "FR",
    "de" to "DE", "el" to "GR", "he" to "IL", "hu" to "HU", "id" to "ID", "it" to "IT", "lt" to "LT",
    "pl" to "PL", "pt" to "PT", "ro" to "RO", "ru" to "RU", "sk" to "SK", "es" to "ES", "ta" to "IN",
    "tr" to "TR", "uk" to "UA", "ur" to "PK", "nb" to "NO", "ja" to "JP", "vi" to "VN", "zh" to "CN",
)

internal actual object ThemeSettingsStorage {
    private const val selectedThemeKey = "selected_theme"
    private const val customThemeColorsKey = "custom_theme_colors"
    private const val amoledEnabledKey = "amoled_enabled"
    private const val liquidGlassNativeTabBarEnabledKey = "liquid_glass_native_tab_bar_enabled"
    private const val desktopNavigationLayoutKey = "desktop_navigation_layout"
    private const val pageTransitionKey = "page_transition"
    private const val shellBackdropKey = "shell_backdrop"
    private const val settingsBackgroundKey = "settings_background"
    private const val topBarBackgroundKey = "top_bar_background"
    private const val selectedAppLanguageKey = "selected_app_language"
    private const val navBarStyleKey = "nav_bar_style"
    private const val navBarGlowEnabledKey = "nav_bar_glow_enabled"
    private val profileScopedSyncKeys = listOf(
        selectedThemeKey,
        customThemeColorsKey,
        amoledEnabledKey,
        liquidGlassNativeTabBarEnabledKey,
        desktopNavigationLayoutKey,
        pageTransitionKey,
        shellBackdropKey,
        topBarBackgroundKey,
        navBarStyleKey,
        navBarGlowEnabledKey,
    )
    internal val deviceLocale = Locale.getDefault()
    private val store = DesktopStorage.store("nuvio_theme_settings")

    actual fun loadSelectedTheme(): String? =
        store.getString(ProfileScopedKey.of(selectedThemeKey))

    actual fun saveSelectedTheme(themeName: String) {
        store.putString(ProfileScopedKey.of(selectedThemeKey), themeName)
    }

    actual fun loadCustomThemeColors(): String? =
        store.getString(ProfileScopedKey.of(customThemeColorsKey))

    actual fun saveCustomThemeColors(colors: String) {
        store.putString(ProfileScopedKey.of(customThemeColorsKey), colors)
    }

    actual fun loadAmoledEnabled(): Boolean? =
        store.getBoolean(ProfileScopedKey.of(amoledEnabledKey))

    actual fun saveAmoledEnabled(enabled: Boolean) {
        store.putBoolean(ProfileScopedKey.of(amoledEnabledKey), enabled)
    }

    actual fun loadLiquidGlassNativeTabBarEnabled(): Boolean? =
        store.getBoolean(ProfileScopedKey.of(liquidGlassNativeTabBarEnabledKey))

    actual fun saveLiquidGlassNativeTabBarEnabled(enabled: Boolean) {
        store.putBoolean(ProfileScopedKey.of(liquidGlassNativeTabBarEnabledKey), enabled)
    }

    actual fun loadDesktopNavigationLayout(): String? =
        store.getString(ProfileScopedKey.of(desktopNavigationLayoutKey))

    actual fun saveDesktopNavigationLayout(layoutName: String) {
        store.putString(ProfileScopedKey.of(desktopNavigationLayoutKey), layoutName)
    }

    actual fun loadPageTransition(): String? =
        store.getString(ProfileScopedKey.of(pageTransitionKey))

    actual fun savePageTransition(styleName: String) {
        store.putString(ProfileScopedKey.of(pageTransitionKey), styleName)
    }

    actual fun loadShellBackdrop(): String? =
        store.getString(ProfileScopedKey.of(shellBackdropKey))

    actual fun loadTopBarBackground(): String? =
        store.getString(ProfileScopedKey.of(topBarBackgroundKey))

    actual fun saveShellBackdrop(modeName: String) {
        store.putString(ProfileScopedKey.of(shellBackdropKey), modeName)
    }

    actual fun loadSettingsBackground(): String? =
        store.getString(ProfileScopedKey.of(settingsBackgroundKey))

    actual fun saveSettingsBackground(name: String) {
        store.putString(ProfileScopedKey.of(settingsBackgroundKey), name)
    }

    actual fun saveTopBarBackground(modeName: String) {
        store.putString(ProfileScopedKey.of(topBarBackgroundKey), modeName)
    }

    // -Pnuvio.desktop.language=ru opens a development run in that language without saving it.
    actual fun loadSelectedAppLanguage(): String? =
        System.getProperty("nuvio.desktop.language")?.trim()?.takeIf { it.isNotEmpty() }
            ?: store.getString(selectedAppLanguageKey)
            ?: deviceLocale.toLanguageTag().takeIf { it.isNotBlank() }

    actual fun saveSelectedAppLanguage(languageCode: String) {
        store.putString(selectedAppLanguageKey, languageCode)
    }

    actual fun applySelectedAppLanguage(languageCode: String) {
        Locale.setDefault(resolveDesktopAppLocale(languageCode, deviceLocale))
    }

    actual fun loadNavBarStyle(): String? =
        store.getString(ProfileScopedKey.of(navBarStyleKey))

    actual fun saveNavBarStyle(styleKey: String) {
        store.putString(ProfileScopedKey.of(navBarStyleKey), styleKey)
    }

    actual fun loadNavBarGlowEnabled(): Boolean? =
        store.getBoolean(ProfileScopedKey.of(navBarGlowEnabledKey))

    actual fun saveNavBarGlowEnabled(enabled: Boolean) {
        store.putBoolean(ProfileScopedKey.of(navBarGlowEnabledKey), enabled)
    }

    actual fun exportToSyncPayload(): JsonObject = buildJsonObject {
        loadSelectedTheme()?.let { put(selectedThemeKey, encodeSyncString(it)) }
        loadCustomThemeColors()?.let { put(customThemeColorsKey, encodeSyncString(it)) }
        loadAmoledEnabled()?.let { put(amoledEnabledKey, encodeSyncBoolean(it)) }
        loadLiquidGlassNativeTabBarEnabled()?.let { put(liquidGlassNativeTabBarEnabledKey, encodeSyncBoolean(it)) }
        loadDesktopNavigationLayout()?.let { put(desktopNavigationLayoutKey, encodeSyncString(it)) }
        loadPageTransition()?.let { put(pageTransitionKey, encodeSyncString(it)) }
        loadShellBackdrop()?.let { put(shellBackdropKey, encodeSyncString(it)) }
        loadTopBarBackground()?.let { put(topBarBackgroundKey, encodeSyncString(it)) }
        loadNavBarStyle()?.let { put(navBarStyleKey, encodeSyncString(it)) }
        loadNavBarGlowEnabled()?.let { put(navBarGlowEnabledKey, encodeSyncBoolean(it)) }
    }

    actual fun replaceFromSyncPayload(payload: JsonObject) {
        store.removeAll(profileScopedSyncKeys.map(ProfileScopedKey::of))
        payload.decodeSyncString(selectedThemeKey)?.let(::saveSelectedTheme)
        payload.decodeSyncString(customThemeColorsKey)?.let(::saveCustomThemeColors)
        payload.decodeSyncBoolean(amoledEnabledKey)?.let(::saveAmoledEnabled)
        payload.decodeSyncBoolean(liquidGlassNativeTabBarEnabledKey)?.let(::saveLiquidGlassNativeTabBarEnabled)
        payload.decodeSyncString(desktopNavigationLayoutKey)?.let(::saveDesktopNavigationLayout)
        payload.decodeSyncString(pageTransitionKey)?.let(::savePageTransition)
        payload.decodeSyncString(shellBackdropKey)?.let(::saveShellBackdrop)
        payload.decodeSyncString(topBarBackgroundKey)?.let(::saveTopBarBackground)
        payload.decodeSyncString(navBarStyleKey)?.let(::saveNavBarStyle)
        payload.decodeSyncBoolean(navBarGlowEnabledKey)?.let(::saveNavBarGlowEnabled)
        applySelectedAppLanguage(loadSelectedAppLanguage() ?: AppLanguage.ENGLISH.code)
    }

    /** Profile delete: removes [profileId]'s keys. The app language is shared by every profile and stays. */
    fun removeProfile(profileId: Int) {
        store.removeAll((profileScopedSyncKeys + settingsBackgroundKey).map { ProfileScopedKey.of(it, profileId) })
    }
}
