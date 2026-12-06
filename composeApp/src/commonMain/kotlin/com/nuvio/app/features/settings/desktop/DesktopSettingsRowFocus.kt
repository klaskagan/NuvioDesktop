package com.nuvio.app.features.settings.desktop

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * A Settings hit lands on its row (design doc: a hit opens "a setting's row"). The ⌘K palette and
 * Settings search set a request just before they open the page. The page's
 * [DesktopSettingsPageLayout] takes a request for its own page once: it scrolls to the section
 * titled [section], then the [SettingsRow] titled [row] brings itself into view and flashes.
 * Nothing matching (a page not redrawn, a renamed row, a row on a sub-page) leaves the page open.
 */
internal data class SettingsRowFocusRequest(
    /** The page desktop Settings shows for the hit ([SettingsPage.desktopCanonicalPage]). */
    val page: SettingsPage,
    val row: String,
    val section: String,
    val nonce: Long,
    val at: TimeMark,
) {
    /** A request the page never took (Settings closed first) must not fire on a later visit. */
    val fresh: Boolean get() = at.elapsedNow().inWholeMilliseconds < RowFocusFreshMillis
}

private const val RowFocusFreshMillis = 10_000L

internal object DesktopSettingsRowFocus {
    private val _pending = MutableStateFlow<SettingsRowFocusRequest?>(null)
    private var nonce = 0L
    val pending: StateFlow<SettingsRowFocusRequest?> = _pending.asStateFlow()

    /**
     * Asks [page] to land on [row] in [section]. A blank [row] (a recent palette pick saved before
     * rows were kept) asks for nothing, so the page just opens.
     */
    fun request(page: SettingsPage, row: String, section: String) {
        if (row.isBlank()) {
            _pending.value = null
            return
        }
        _pending.value = SettingsRowFocusRequest(page.desktopCanonicalPage(), row.trim(), section.trim(), ++nonce, TimeSource.Monotonic.markNow())
    }

    /** A Settings search or palette hit: a row a switch hides lands on that switch ([SettingsSearchEntry.needs]). */
    fun request(entry: SettingsSearchEntry) {
        val target = entry.target as? SettingsSearchTarget.Page ?: return
        request(target.page, entry.focusRow, entry.section)
    }

    /** Takes [request] if it is still the pending one. */
    fun consume(request: SettingsRowFocusRequest) {
        _pending.compareAndSet(request, null)
    }
}

/** The row a hit on [this] lands on: its own, or the switch that shows it while that switch is off. */
internal val SettingsSearchEntry.focusRow: String get() = needs ?: title

/** The Settings page the shell is showing, so a page layout knows which requests are its own. */
internal val LocalDesktopSettingsShownPage = staticCompositionLocalOf<SettingsPage?> { null }

/** The row a page is landing on right now, read by every [SettingsRow]. Null almost always. */
internal class SettingsRowFocusToken(val row: String) {
    /** The first row that matches takes it, so a row composed again doesn't flash twice. */
    var claimed = false
}

internal val LocalSettingsRowFocus = compositionLocalOf<SettingsRowFocusToken?> { null }
