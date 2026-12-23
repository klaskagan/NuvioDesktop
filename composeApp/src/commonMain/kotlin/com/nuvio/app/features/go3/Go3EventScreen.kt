package com.nuvio.app.features.go3

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import com.nuvio.app.core.ui.BackdropFocusController
import com.nuvio.app.core.ui.LocalShellBackdropMode
import com.nuvio.app.core.ui.ShellBackdrop
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.LocalBackdropContentStartInset
import com.nuvio.app.core.ui.NavLayer
import com.nuvio.app.core.ui.NavSide
import com.nuvio.app.core.ui.navTransitionLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.Go3Playback
import com.nuvio.app.LocalDetailTopBarState
import com.nuvio.app.core.ui.DesktopMergedTopBarHeight
import com.nuvio.app.core.ui.DesktopTopBarContentGap
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTightTracking
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.core.ui.isFullscreenActionActive
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.components.BoardKicker
import com.nuvio.app.features.details.components.BoardPlayButton
import com.nuvio.app.features.details.components.BoardTitleTextMaxWidth
import com.nuvio.app.features.details.components.DetailBoard
import com.nuvio.app.features.details.components.DetailFeatureTile
import kotlinx.coroutines.CancellationException

/**
 * A Go3 programme's page, on Details' board: the event art as the featured tile (Back in its corner,
 * the competition, the match, the schedule and the white Watch pill), over the whole board width.
 */
@Composable
fun Go3EventScreen(id: String, onBack: () -> Unit) {
    val fullscreen = isFullscreenActionActive()
    val loader = Go3Catalog.programmeLoader
    var event by remember(id) { mutableStateOf(Go3Catalog.find(id)) }
    var loading by remember(id) { mutableStateOf(loader != null) }
    var refreshFailed by remember(id) { mutableStateOf(false) }
    var retry by remember(id) { mutableIntStateOf(0) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id, retry) {
        if (loader == null) return@LaunchedEffect
        try {
            val refreshed = loader(id)
            // The listed title is in Nuvio's language; the refresh may come back in Go3's own.
            event = refreshed.copy(title = event?.title ?: refreshed.title, artwork = event?.artwork ?: refreshed.artwork)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            refreshFailed = true
            error = "Go3 programme could not refresh."
        } finally {
            loading = false
        }
    }
    val topBar = LocalDetailTopBarState.current
    val listTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + if (topBar != null) DesktopMergedTopBarHeight else 0.dp
    val boardGap = if (topBar != null) DesktopTopBarContentGap else 16.dp
    val current = event
    val (competition, match) = remember(current?.title) { go3SplitTitle(current?.title ?: "Go3") }
    val meta = remember(id, current?.artwork, match) {
        MetaDetails(id = id, type = "sport", name = match, background = current?.artwork, poster = current?.artwork)
    }
    val stateLabel = when (current?.state) {
        "live" -> "Live now"
        "upcoming" -> "Upcoming"
        "replay" -> "Catch-up"
        else -> null
    }
    val onPlay: () -> Unit = {
        if (refreshFailed) {
            loading = true
            refreshFailed = false
            error = null
            retry++
        } else {
            event?.takeIf { it.playable }?.let {
                if (Go3Playback.open?.invoke(Go3Playback.Request(it.url, it.title, fullscreen)) != true) {
                    error = "Go3 player could not open. Check Go3 settings."
                }
            }
        }
    }

    // As Person and a service page: an opaque page (a see-through one showed the grid under the board)
    // whose backdrop and board move as the shared navigation's Background and Content layers.
    val backdropMode = LocalShellBackdropMode.current
    val backdrop = remember(backdropMode == ShellBackdropMode.Solid) {
        if (backdropMode == ShellBackdropMode.Solid) null else BackdropFocusController(current?.artwork)
    }
    if (backdrop != null) LaunchedEffect(backdrop, current?.artwork) { backdrop.base = current?.artwork }
    Box(
        Modifier.fillMaxSize()
            .then(if (backdrop == null) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)
            .testTag("go3_event_page"),
    ) {
        if (backdrop != null) {
            Box(Modifier.fillMaxSize().navTransitionLayer(NavLayer.Background, NavSide.Above)) {
                ShellBackdrop(backdrop, showArtwork = backdropMode == ShellBackdropMode.Ambient)
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().navTransitionLayer(NavLayer.Content, NavSide.Above)
                .padding(start = LocalBackdropContentStartInset.current),
        ) {
            val padding = desktopPageHorizontalPaddingForWidth((maxWidth + LocalBackdropContentStartInset.current).value)
            val viewport = maxHeight
            Column(Modifier.fillMaxSize().padding(top = listTop).verticalScroll(rememberScrollState())) {
                DetailBoard(
                    expanded = false,
                    hasSide = false,
                    viewportHeight = viewport - listTop,
                    modifier = Modifier.padding(top = boardGap, bottom = 24.dp).padding(horizontal = padding),
                    side = {},
                ) {
                    DetailFeatureTile(
                        meta = meta,
                        expanded = false,
                        trailer = null,
                        trailerReady = false,
                        trailerMuted = true,
                        onMuteToggle = {},
                        onToggleExpanded = {},
                        onBack = onBack,
                        onArtworkLoaded = {},
                    ) {
                        BoardKicker(listOfNotNull("Go3", competition, stateLabel).joinToString(" · "))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            match,
                            style = redesignText(40.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = BoardTitleTextMaxWidth).testTag("go3_event_title"),
                        )
                        Text(
                            current?.schedule?.takeIf { it.isNotBlank() } ?: "This listing is no longer loaded. Return to Discover.",
                            style = redesignText(14.5.sp, color = RedesignColors.textSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp).widthIn(max = BoardTitleTextMaxWidth),
                        )
                        Spacer(Modifier.height(18.dp))
                        val label = when {
                            loading -> "Checking Go3…"
                            refreshFailed -> "Retry"
                            current?.state == "upcoming" -> "Upcoming on Go3"
                            current?.playable == true -> "Watch on Go3"
                            else -> "Unavailable on Go3"
                        }
                        // One pill whose width follows its label as availability resolves; its fill animates itself.
                        BoardPlayButton(
                            label = label,
                            enabled = !loading && (refreshFailed || current?.playable == true),
                            onClick = onPlay,
                            onLongClick = null,
                            disabledLabel = label,
                            modifier = Modifier.animateContentSize(tween(220)).testTag("go3_event_play"),
                        )
                        AnimatedVisibility(error != null, enter = fadeIn(tween(220)) + expandVertically(tween(220)), exit = fadeOut(tween(160)) + shrinkVertically(tween(220))) {
                            Text(
                                error.orEmpty(),
                                style = redesignText(13.sp, color = RedesignColors.textMuted),
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Premier League. Aston Villa – Everton" → ("Premier League", "Aston Villa – Everton");
 * "Basketball: NCAA. Duke - Florida" → ("Basketball · NCAA", "Duke - Florida"). A title with no
 * short competition before the match is kept whole.
 */
internal fun go3SplitTitle(title: String): Pair<String?, String> {
    val known = title.replace(go3CompetitionPrefix, "")
    val match = if (known != title && known.isNotBlank()) known else {
        val dash = Regex("""\s[-–—]\s""").find(title)?.range?.first ?: title.length
        val cut = Regex("""[.:]\s+""").findAll(title.substring(0, dash)).lastOrNull()
        if (cut == null || cut.range.first > 64) title else title.substring(cut.range.last + 1)
    }
    val competition = title.removeSuffix(match).trim().trimEnd('.', ':', '-', '–', '—').trim()
        .split(Regex("""[.:]\s+""")).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
    return competition to match
}
