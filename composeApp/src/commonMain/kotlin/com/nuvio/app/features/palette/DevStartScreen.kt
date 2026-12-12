package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.core.deeplink.buildMetaDeepLinkUrl
import com.nuvio.app.features.collection.StreamingCollection
import com.nuvio.app.features.search.streamingProviderSpecs
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.settings.SettingsPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Development only: the screen a review launch opens on, so checking a change does not start with
 * clicking through Home. Set with `-Pnuvio.desktop.start=<screen>` on `:composeApp:run`, for example
 * `settings/subtitles`, `home/movies`, `search/the bear`, `details/movie/tt0111161` or `service/netflix`
 * (a streaming collection service page, by its FlixPatrol slug).
 * Unset in packaged builds.
 */
internal sealed interface DevStartScreen {
    /** Run like the command palette's Go to and Settings rows. */
    data class Palette(val target: PaletteTarget) : DevStartScreen

    /** Search, with this text typed in. */
    data class Search(val query: String) : DevStartScreen

    /** An app link (`nuvio://…`), handled like one opened from outside: Details, Downloads, Party. */
    data class AppUrl(val url: String) : DevStartScreen

    /** The ⌘K palette itself, open over Home. */
    data object OpenPalette : DevStartScreen
}

/** What a start screen spec may say, for the message shown when it matches nothing. */
internal const val DevStartScreenHelp =
    "home, home/<for-you|movies|shows|my-lists>, search, search/<text>, library, calendar, history, " +
        "favorites, downloads, reels, settings, settings/<page>, details/<movie|series>/<id>, service/<slug> (netflix, hbo-max…), " +
        "palette, or a nuvio:// link"

/**
 * Reads a start screen spec. Words are matched without case, spaces, dashes or underscores, and a
 * Settings page may be named by the end of its name (`subtitles` is PlaybackSubtitles).
 * Returns null for a spec that names nothing.
 */
internal fun parseDevStartScreen(spec: String): DevStartScreen? {
    val trimmed = spec.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("nuvio://", ignoreCase = true)) return DevStartScreen.AppUrl(trimmed)
    val parts = trimmed.split('/').map(String::trim)
    val head = parts.first().squash()
    val rest = parts.drop(1).filter(String::isNotEmpty)
    fun palette(target: PaletteTarget) = DevStartScreen.Palette(target)
    return when (head) {
        "home" -> when (rest.size) {
            0 -> palette(PaletteTarget.Tab(AppScreenTab.Home))
            1 -> HomeTab.entries.firstOrNull { it.name.squash() == rest[0].squash() }
                ?.let { palette(PaletteTarget.HomeSection(it)) }
            else -> null
        }
        "search" -> if (rest.isEmpty()) palette(PaletteTarget.Tab(AppScreenTab.Search))
            else DevStartScreen.Search(rest.joinToString("/"))
        "downloads" -> if (rest.isEmpty()) palette(PaletteTarget.Downloads) else null
        "reels", "trailerreels" -> if (rest.isEmpty()) palette(PaletteTarget.TrailerReels) else null
        "palette", "commandpalette" -> if (rest.isEmpty()) DevStartScreen.OpenPalette else null
        "settings" -> when (rest.size) {
            0 -> palette(PaletteTarget.Tab(AppScreenTab.Settings))
            1 -> settingsPageNamed(rest[0])?.let { palette(PaletteTarget.SettingsRailPage(it)) }
            else -> null
        }
        "details", "detail" -> if (rest.size == 2 && rest[0].squash() in setOf("movie", "series")) {
            DevStartScreen.AppUrl(buildMetaDeepLinkUrl(type = rest[0].squash(), id = rest[1]))
        } else {
            null
        }
        "service" -> rest.singleOrNull()?.let { slug ->
            streamingProviderSpecs.firstOrNull { it.slug == slug.trim().lowercase() }?.let { spec ->
                palette(PaletteTarget.Folder(StreamingCollection.ID, StreamingCollection.folderId(spec), spec.name))
            }
        }
        else -> AppScreenTab.entries
            .firstOrNull { it.name.squash() == head && rest.isEmpty() }
            ?.let { palette(PaletteTarget.Tab(it)) }
    }
}

private fun settingsPageNamed(name: String): SettingsPage? {
    val wanted = name.squash()
    if (wanted.isEmpty()) return null
    SettingsPage.entries.firstOrNull { it.name.squash() == wanted }?.let { return it }
    // "subtitles" for PlaybackSubtitles: only when one page's name ends with it.
    return SettingsPage.entries.filter { it.name.squash().endsWith(wanted) }.singleOrNull()
}

private fun String.squash(): String = lowercase().filter(Char::isLetterOrDigit)

/** The start screen this launch asked for, until the app has opened it. */
internal object DevStartScreenRequest {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun request(spec: String) {
        _pending.value = spec.trim().takeIf(String::isNotEmpty)
    }

    fun markHandled() {
        _pending.value = null
    }
}
