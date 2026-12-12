package com.nuvio.app.features.reels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.MediaKeysHandler
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.BackdropFocusController
import com.nuvio.app.core.ui.LocalShellBackdropMode
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignIconButton
import com.nuvio.app.core.ui.RedesignMessageTile
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignTileShape
import com.nuvio.app.core.ui.ShellBackdrop
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.details.DesktopHeroTrailerAttempt
import com.nuvio.app.features.details.DesktopHeroTrailerEnd
import com.nuvio.app.features.details.components.DesktopHeroTrailerClock
import com.nuvio.app.features.details.components.DesktopHeroTrailerPreview
import com.nuvio.app.features.details.components.TrailerKeySeekMs
import com.nuvio.app.features.details.components.rememberDesktopHeroTrailer
import com.nuvio.app.features.details.startDesktopHeroTrailer
import com.nuvio.app.features.details.youtubePlaybackUrl
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeHeroMetaRows
import com.nuvio.app.features.home.components.HomeStateCard
import com.nuvio.app.features.home.components.HomeStateKind
import com.nuvio.app.features.home.components.HomeStateCardMaxWidth
import com.nuvio.app.features.home.components.WithPosterLibraryToggle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.detail_trailers_cant_play
import nuvio.composeapp.generated.resources.detail_trailers_open_youtube
import nuvio.composeapp.generated.resources.reels_back_home
import nuvio.composeapp.generated.resources.reels_blocked_message
import nuvio.composeapp.generated.resources.reels_details
import nuvio.composeapp.generated.resources.reels_end_message
import nuvio.composeapp.generated.resources.reels_end_title
import nuvio.composeapp.generated.resources.reels_in_watchlist
import nuvio.composeapp.generated.resources.reels_key_leave
import nuvio.composeapp.generated.resources.reels_key_mute
import nuvio.composeapp.generated.resources.reels_key_pause
import nuvio.composeapp.generated.resources.reels_key_previous_next
import nuvio.composeapp.generated.resources.reels_key_seek
import nuvio.composeapp.generated.resources.reels_key_space
import nuvio.composeapp.generated.resources.reels_loading_trailer
import nuvio.composeapp.generated.resources.reels_mute
import nuvio.composeapp.generated.resources.reels_next_in
import nuvio.composeapp.generated.resources.reels_next_label
import nuvio.composeapp.generated.resources.reels_next_trailer
import nuvio.composeapp.generated.resources.reels_not_interested
import nuvio.composeapp.generated.resources.reels_previous_trailer
import nuvio.composeapp.generated.resources.reels_start_over
import nuvio.composeapp.generated.resources.reels_title
import nuvio.composeapp.generated.resources.reels_trailer_fallback
import nuvio.composeapp.generated.resources.reels_unmute
import nuvio.composeapp.generated.resources.reels_watchlist
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The player behind a reel: the Details hero's [rememberDesktopHeroTrailer] (one live decoder).
 * Tests hand in a fake through [LocalReelPlayer].
 */
internal interface ReelPlayerFactory {
    @Composable
    fun player(
        preview: DesktopHeroTrailerPreview?,
        playWhenReady: Boolean,
        muted: Boolean,
        onReady: () -> Unit,
        onTerminal: (DesktopHeroTrailerEnd) -> Unit,
        clock: DesktopHeroTrailerClock,
    ): (@Composable (Modifier, Boolean) -> Unit)?
}

private object HeroTrailerReelPlayer : ReelPlayerFactory {
    @Composable
    override fun player(
        preview: DesktopHeroTrailerPreview?,
        playWhenReady: Boolean,
        muted: Boolean,
        onReady: () -> Unit,
        onTerminal: (DesktopHeroTrailerEnd) -> Unit,
        clock: DesktopHeroTrailerClock,
    ) = rememberDesktopHeroTrailer(preview, playWhenReady, muted, onReady, onTerminal, clock)
}

internal val LocalReelPlayer = staticCompositionLocalOf<ReelPlayerFactory> { HeroTrailerReelPlayer }

/** "After 12 s without a picture it is treated as blocked" ("Reel · loading"). */
internal const val ReelStartTimeoutMillis = 12_000L

/** A blocked reel moves on by itself after this many seconds ("Reel · blocked"). */
internal const val ReelBlockedCountdownSeconds = 5

/**
 * This visit's feed as it stood when the screen left composition (Details opened over it). The route
 * stays on the back stack, so Back restores it from saved state: the same reel, the same order, the
 * featured film not put first again, and the trailer resumed where it was.
 */
@Serializable
internal data class ReelsVisit(
    val reels: List<ReelItem>,
    val index: Int,
    val dayFeedSize: Int,
    val positionMs: Long,
    val notInterested: List<Int> = emptyList(),
)

/** Holds the restored [ReelsVisit]; [capture] reads the live feed when the saved state is written. */
private class ReelsVisitMemory(val restored: ReelsVisit?) {
    var capture: () -> ReelsVisit? = { null }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        val saver = Saver<ReelsVisitMemory, String>(
            save = { memory -> memory.capture()?.let { json.encodeToString(ReelsVisit.serializer(), it) } },
            restore = { saved -> ReelsVisitMemory(runCatching { json.decodeFromString(ReelsVisit.serializer(), saved) }.getOrNull()) },
        )
    }
}

/** A started trailer, tied to the move ([generation]) it was started for. */
private class ReelAttempt(val generation: Int, val tmdbId: Int, val attempt: DesktopHeroTrailerAttempt)

private sealed interface ReelsLoad {
    data object Loading : ReelsLoad
    data object Ready : ReelsLoad
    data object Offline : ReelsLoad
    data object Failed : ReelsLoad
}

/** Frame geometry from the design (dp at 1360 × 850), scaled down for smaller windows. */
private data class ReelsGeometry(val videoX: Dp, val videoY: Dp, val videoW: Dp, val videoH: Dp, val railX: Dp, val railW: Dp) {
    val step: Dp get() = videoH + 24.dp
}

private fun reelsGeometry(width: Dp, height: Dp): ReelsGeometry {
    val x = 48.dp
    val y = 104.dp
    val railW = 300.dp
    var w = width - x - 32.dp - railW - 84.dp
    var h = w * 9f / 16f
    val maxH = height - y - 200.dp
    if (h > maxH) {
        h = maxH
        w = h * 16f / 9f
    }
    return ReelsGeometry(x, y, w.coerceAtLeast(160.dp), h.coerceAtLeast(90.dp), x + w + 32.dp, railW)
}

/**
 * Trailer reels (Home design, "Trailer reels"): official trailers one at a time, a daily mix.
 * [featured] plays first when the feed is opened from Home's featured tile.
 */
@Composable
internal fun TrailerReelsScreen(
    featured: MetaPreview?,
    onBack: () -> Unit,
    onPlay: (MetaPreview) -> Unit,
    onOpenDetails: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val feed = remember { ReelsFeedState(scope) }
    var load by remember { mutableStateOf<ReelsLoad>(ReelsLoad.Loading) }
    var dayFeedSize by remember { mutableIntStateOf(0) }
    val prepared = remember { mutableStateMapOf<Int, PreparedReel>() }
    val skipped = remember { mutableStateMapOf<Int, Boolean>() }
    val inFlight = remember { HashSet<Int>() }
    val notInterested = remember { mutableStateMapOf<Int, Boolean>() }
    var muted by remember { mutableStateOf(TrailerReelsRepository.muted()) }
    var paused by remember { mutableStateOf(false) }
    val clock = remember { DesktopHeroTrailerClock() }
    val backdrop = remember { BackdropFocusController(featured?.banner) }
    val wheel = remember { ReelWheelGesture() }
    val focus = remember { FocusRequester() }
    val uriHandler = LocalUriHandler.current
    val visit = rememberSaveable(saver = ReelsVisitMemory.saver) { ReelsVisitMemory(null) }
    // A trailer to resume at a position once it plays (coming back from Details): tmdb id to ms.
    var resumeAt by remember { mutableStateOf<Pair<Int, Long>?>(null) }

    suspend fun open(startOver: Boolean) {
        load = ReelsLoad.Loading
        val day = TrailerReelsRepository.today(startOver)
        val items = mutableListOf<ReelItem>()
        if (!startOver && featured != null) {
            TrailerReelsRepository.featuredCandidate(featured)?.let { items += ReelItem(it, dailyIndex = null, allowSeen = true) }
        }
        val first = items.firstOrNull()?.candidate?.tmdbId
        day.feed.forEachIndexed { i, candidate ->
            if (i >= day.position && candidate.tmdbId != first) items += ReelItem(candidate, i, allowSeen = startOver)
        }
        dayFeedSize = day.feed.size
        skipped.clear()
        feed.reels.clear()
        feed.reels.addAll(items)
        feed.jumpTo(0)
        load = when {
            items.isNotEmpty() || day.feed.isNotEmpty() -> ReelsLoad.Ready
            NetworkStatusRepository.uiState.value.isOfflineLike -> ReelsLoad.Offline
            else -> ReelsLoad.Failed
        }
    }
    fun restore(saved: ReelsVisit) {
        dayFeedSize = saved.dayFeedSize
        saved.notInterested.forEach { notInterested[it] = true }
        skipped.clear()
        feed.reels.clear()
        // Reels this visit already reached were marked seen as they played: they stay playable here.
        feed.reels.addAll(saved.reels.mapIndexed { i, item -> if (i <= saved.index) item.copy(allowSeen = true) else item })
        feed.jumpTo(saved.index)
        resumeAt = feed.current?.takeIf { saved.positionMs > 0 }?.let { it.candidate.tmdbId to saved.positionMs }
        load = ReelsLoad.Ready
    }
    LaunchedEffect(Unit) {
        val saved = visit.restored?.takeIf { it.reels.isNotEmpty() }
        if (saved != null) restore(saved) else open(startOver = false)
    }

    // Trailers and details for the current reel and the next three, so the rail is complete before
    // its trailer starts and the peek knows what it shows.
    LaunchedEffect(feed.index, feed.reels.size, load) {
        if (load != ReelsLoad.Ready) return@LaunchedEffect
        for (i in feed.index until minOf(feed.index + 4, feed.reels.size)) {
            val item = feed.reels[i]
            val id = item.candidate.tmdbId
            if (id in prepared || id in skipped || !inFlight.add(id)) continue
            scope.launch {
                try {
                    val reel = TrailerReelsRepository.prepare(item.candidate, item.allowSeen)
                    if (reel == null) skipped[id] = true else prepared[id] = reel
                } finally {
                    inFlight.remove(id)
                }
            }
        }
    }
    // Films with nothing to play leave the feed before they are reached.
    LaunchedEffect(Unit) {
        snapshotFlow { skipped.keys.toSet() to feed.index }.collect { (gone, index) ->
            for (i in feed.reels.indices.reversed()) {
                if (i >= index && feed.reels[i].candidate.tmdbId in gone) feed.drop(i)
            }
        }
    }
    // Titles marked Not interested leave once the feed has moved past them.
    LaunchedEffect(feed.settledIndex) {
        for (i in feed.reels.indices.reversed()) {
            if (i < feed.settledIndex && feed.reels[i].candidate.tmdbId in notInterested) feed.drop(i)
        }
        val daily = feed.reels.getOrNull(feed.settledIndex)?.dailyIndex
            ?: if (feed.atEnd && feed.reels.isNotEmpty()) dayFeedSize else null
        if (daily != null) TrailerReelsRepository.savePosition(daily)
    }

    val current = feed.current
    val currentReel = current?.let { prepared[it.candidate.tmdbId] }
    val ambient = currentReel?.preview()?.banner ?: current?.candidate?.backdrop
    LaunchedEffect(ambient) { if (ambient != null) backdrop.base = ambient }

    // ---- playback: only on the reel the move settled on, and only while it is still that reel.
    var attempt by remember { mutableStateOf<ReelAttempt?>(null) }
    var ready by remember { mutableStateOf(false) }
    var blockedGeneration by remember { mutableStateOf<Int?>(null) }
    val playable = feed.playable
    val playableReel = playable?.let { prepared[it.candidate.tmdbId] }
    val generation = feed.generation
    LaunchedEffect(playable?.candidate?.tmdbId, generation, playableReel != null) {
        attempt = null
        ready = false
        blockedGeneration = null
        paused = false
        clock.reset()
        val reel = playableReel ?: return@LaunchedEffect
        val started = withTimeoutOrNull(ReelStartTimeoutMillis) {
            startDesktopHeroTrailer(
                trailers = reel.trailers.take(2),
                resolve = { TrailerReelsRepository.resolve(it) },
                tryRendition = { next ->
                    // A newer move owns the feed: never start this reel's trailer.
                    if (feed.generation != generation) return@startDesktopHeroTrailer false
                    ready = false
                    val tagged = ReelAttempt(generation, reel.candidate.tmdbId, next)
                    attempt = tagged
                    var ok = false
                    try {
                        next.ready.await().also { ok = it }
                    } finally {
                        if (!ok && attempt === tagged) attempt = null
                    }
                },
            )
        } ?: false
        if (!started && feed.generation == generation) {
            attempt = null
            blockedGeneration = generation
        }
    }
    // Coming back from Details: the reel it was opened from continues where it was.
    LaunchedEffect(ready, generation) {
        val (id, ms) = resumeAt ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        if (playable?.candidate?.tmdbId != id) {
            resumeAt = null
            return@LaunchedEffect
        }
        withTimeoutOrNull(3_000) { snapshotFlow { clock.canSeek }.first { it } }
        clock.seekTo(ms)
        resumeAt = null
    }
    visit.capture = {
        if (load == ReelsLoad.Ready && feed.reels.isNotEmpty()) {
            ReelsVisit(
                reels = feed.reels.toList(),
                index = feed.index,
                dayFeedSize = dayFeedSize,
                positionMs = if (ready) clock.positionMs else 0L,
                notInterested = notInterested.keys.toList(),
            )
        } else null
    }
    // The next reels' streams are fetched while this one plays, so the move is instant.
    LaunchedEffect(ready, generation) {
        if (!ready) return@LaunchedEffect
        delay(1_500)
        for (i in feed.index + 1..feed.index + 2) {
            val next = feed.reels.getOrNull(i)?.let { prepared[it.candidate.tmdbId] } ?: continue
            next.trailer?.let { TrailerReelsRepository.resolve(it) }
        }
    }

    fun pullMoreLike(item: ReelItem) {
        scope.launch {
            val more = TrailerReelsRepository.moreLike(item.candidate)
            val at = feed.reels.indexOf(item).takeIf { it >= 0 } ?: return@launch
            val updated = insertMoreLikeThis(feed.reels.map { it.candidate }, at, more, TrailerReelsRepository.exclusions())
            val existing = feed.reels.mapTo(HashSet()) { it.candidate.tmdbId }
            updated.forEachIndexed { index, candidate ->
                if (candidate.tmdbId !in existing && index > feed.index) feed.reels.add(index, ReelItem(candidate, dailyIndex = null))
            }
        }
    }

    val live = attempt?.takeIf { it.generation == feed.generation && it.tmdbId == playable?.candidate?.tmdbId }
    val player = LocalReelPlayer.current.player(
        preview = live?.let { a ->
            DesktopHeroTrailerPreview(
                rendition = a.attempt.rendition,
                title = playableReel?.candidate?.title.orEmpty(),
                watchUrl = a.attempt.trailer.youtubePlaybackUrl(),
                visible = ready,
                attemptIdentity = a.attempt,
            )
        },
        playWhenReady = live != null && !paused,
        muted = muted,
        onReady = {
            val a = live
            if (a != null && attempt === a && a.attempt.markReady()) {
                ready = true
                TrailerReelsRepository.markSeen(a.tmdbId, a.attempt.trailer.key)
            }
        },
        onTerminal = { end ->
            val a = live
            if (a != null && attempt === a) {
                a.attempt.finish(end)?.let { result ->
                    ready = false
                    if (result == DesktopHeroTrailerEnd.Completed) {
                        playable?.let(::pullMoreLike)
                        feed.move(1)
                    } else {
                        attempt = null
                        blockedGeneration = a.generation
                    }
                }
            }
        },
        clock = clock,
    )

    val toggleMute = {
        muted = !muted
        TrailerReelsRepository.setMuted(muted)
    }
    val onKey: (Key) -> Boolean = { key ->
        when (key) {
            Key.DirectionUp, Key.K -> { feed.move(-1); true }
            Key.DirectionDown, Key.J -> { feed.move(1); true }
            Key.DirectionLeft -> { if (ready) clock.seekBy(-TrailerKeySeekMs); true }
            Key.DirectionRight -> { if (ready) clock.seekBy(TrailerKeySeekMs); true }
            Key.Spacebar -> { if (ready) paused = !paused; true }
            Key.M -> { toggleMute(); true }
            else -> false
        }
    }
    MediaKeysHandler { onKey(it) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val shellMode = LocalShellBackdropMode.current
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("reels_screen")
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && onKey(event.key)
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val result = wheel.onScroll(change.scrollDelta, change.uptimeMillis)
                        // The feed keeps every vertical scroll: nothing behind it may move.
                        if (result.consumes) event.changes.forEach { it.consume() }
                        if (result.move != 0) feed.move(result.move)
                    }
                }
            },
    ) {
        if (shellMode != ShellBackdropMode.Solid) {
            ShellBackdrop(backdrop, Modifier.fillMaxSize(), showArtwork = shellMode == ShellBackdropMode.Ambient)
        }
        val geometry = reelsGeometry(maxWidth, maxHeight)
        AnimatedContent(
            targetState = load,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            contentKey = { it::class },
            label = "reels_load",
        ) { state ->
            when (state) {
                ReelsLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NuvioLoadingIndicator(Modifier.testTag("reels_loading"))
                }
                ReelsLoad.Offline -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    HomeStateCard(HomeStateKind.Offline, horizontalPadding = 32.dp, onRetry = { scope.launch { open(false) } })
                }
                ReelsLoad.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    HomeStateCard(HomeStateKind.LoadFailed, horizontalPadding = 32.dp, onRetry = { scope.launch { open(false) } })
                }
                ReelsLoad.Ready -> ReelsFeed(
                    feed = feed,
                    geometry = geometry,
                    prepared = prepared,
                    playerSurface = player,
                    ready = ready,
                    paused = paused,
                    muted = muted,
                    blocked = blockedGeneration != null && blockedGeneration == feed.generation,
                    clock = clock,
                    onTogglePause = { if (ready) paused = !paused },
                    onToggleMute = toggleMute,
                    onOpenYouTube = { trailer -> runCatching { uriHandler.openUri(trailer.youtubePlaybackUrl()) } },
                    onPlay = { item, reel -> pullMoreLike(item); onPlay(reel.preview()) },
                    onWatchlistAdded = { item -> pullMoreLike(item) },
                    onDetails = { reel -> onOpenDetails(reel.preview()) },
                    onNotInterested = { item, reel ->
                        TrailerReelsRepository.markNotInterested(item.candidate, reel?.candidate?.genreIds.orEmpty())
                        notInterested[item.candidate.tmdbId] = true
                        feed.move(1)
                    },
                    onBackHome = onBack,
                    onStartOver = { scope.launch { open(startOver = true) } },
                )
            }
        }
        // Back and the name top-left; the feed covers the window, no top bar.
        Row(
            Modifier.padding(start = 32.dp, top = 19.dp).height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RedesignIconButton(
                contentDescription = stringResource(Res.string.action_back),
                onClick = onBack,
                vector = Icons.AutoMirrored.Rounded.ArrowBack,
                size = 44.dp,
                modifier = Modifier.testTag("reels_back"),
            )
            Text(stringResource(Res.string.reels_title), style = redesignText(20.sp, FontWeight.Bold))
        }
    }
}

@Composable
private fun ReelsFeed(
    feed: ReelsFeedState,
    geometry: ReelsGeometry,
    prepared: Map<Int, PreparedReel>,
    playerSurface: (@Composable (Modifier, Boolean) -> Unit)?,
    ready: Boolean,
    paused: Boolean,
    muted: Boolean,
    blocked: Boolean,
    clock: DesktopHeroTrailerClock,
    onTogglePause: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenYouTube: (com.nuvio.app.features.details.MetaTrailer) -> Unit,
    onPlay: (ReelItem, PreparedReel) -> Unit,
    onWatchlistAdded: (ReelItem) -> Unit,
    onDetails: (PreparedReel) -> Unit,
    onNotInterested: (ReelItem, PreparedReel?) -> Unit,
    onBackHome: () -> Unit,
    onStartOver: () -> Unit,
) {
    val density = LocalDensity.current
    val stepPx = with(density) { geometry.step.toPx() }
    val position = feed.position
    val count = feed.reels.size
    val first = floor(position).toInt() - 1
    val last = ceil(position).toInt() + 1
    Box(Modifier.fillMaxSize()) {
        // Videos (and the peek under the current one).
        for (i in first.coerceAtLeast(0)..minOf(last, count - 1)) {
            val item = feed.reels.getOrNull(i) ?: continue
            key(item.candidate.tmdbId) {
                val offset = i - position
                if (abs(offset) < 1.5f) {
                    val layer = reelVideoLayer(offset, stepPx)
                    val isCurrent = i == feed.index
                    ReelVideoTile(
                        item = item,
                        reel = prepared[item.candidate.tmdbId],
                        geometry = geometry,
                        layer = layer,
                        peekFade = offset.coerceIn(0f, 1f),
                        playerSurface = playerSurface.takeIf { isCurrent && !blocked },
                        showLoading = isCurrent && !ready && !blocked,
                        ready = isCurrent && ready,
                        paused = paused,
                        muted = muted,
                        blocked = isCurrent && blocked,
                        clock = clock,
                        onTogglePause = onTogglePause,
                        onToggleMute = onToggleMute,
                        onOpenYouTube = onOpenYouTube,
                        onNext = { feed.move(1) },
                    )
                }
            }
        }
        // The rail beside each reel, clipped to the video's row so only the moving pair shows.
        Box(
            Modifier.offset(x = geometry.railX).width(geometry.railW).height(geometry.videoY + geometry.videoH).clipToBounds(),
        ) {
            for (i in first.coerceAtLeast(0)..minOf(last, count - 1)) {
                val item = feed.reels.getOrNull(i) ?: continue
                key(item.candidate.tmdbId) {
                    val offset = i - position
                    val layer = reelRailLayer(offset, stepPx)
                    if (layer.alpha > 0f) {
                        val next = feed.reels.getOrNull(i + 1)
                        ReelRail(
                            item = item,
                            reel = prepared[item.candidate.tmdbId],
                            next = next?.let { it to prepared[it.candidate.tmdbId] },
                            durationMs = if (i == feed.index && ready) clock.durationMs else 0L,
                            modifier = Modifier.offset(y = geometry.videoY).height(geometry.videoH).fillMaxWidth()
                                .graphicsLayer { translationY = layer.translationY; alpha = layer.alpha },
                            interactive = i == feed.index,
                            onPlay = onPlay,
                            onWatchlistAdded = onWatchlistAdded,
                            onDetails = onDetails,
                            onNotInterested = onNotInterested,
                        )
                    }
                }
            }
        }
        // Past the last trailer: Home's state card, centred.
        val endOffset = count - position
        if (abs(endOffset) < 1f) {
            val layer = reelVideoLayer(endOffset, stepPx)
            Box(
                Modifier.fillMaxSize().padding(top = 40.dp)
                    .graphicsLayer { translationY = layer.translationY; alpha = if (endOffset > 0f) 1f - endOffset else layer.alpha },
                contentAlignment = Alignment.Center,
            ) {
                RedesignMessageTile(
                    title = stringResource(Res.string.reels_end_title),
                    message = stringResource(Res.string.reels_end_message),
                    icon = Icons.Rounded.SmartDisplay,
                    actionLabel = stringResource(Res.string.reels_start_over),
                    onAction = onStartOver,
                    secondaryLabel = stringResource(Res.string.reels_back_home),
                    onSecondary = onBackHome,
                    modifier = Modifier.widthIn(max = HomeStateCardMaxWidth),
                    tag = "reels_end",
                )
            }
        }
        // Previous / next and the count, at the right edge.
        Column(
            Modifier.align(Alignment.TopEnd).padding(end = 20.dp)
                .offset(y = geometry.videoY + geometry.videoH / 2 - 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RedesignIconButton(
                contentDescription = stringResource(Res.string.reels_previous_trailer),
                onClick = (fun() { feed.move(-1) }).takeIf { feed.index > 0 },
                vector = Icons.Rounded.KeyboardArrowUp,
                size = 40.dp,
                modifier = Modifier.testTag("reels_previous"),
            )
            Text(
                if (count == 0) "" else "${(feed.index + 1).coerceAtMost(count)}/$count",
                style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textMuted),
                modifier = Modifier.testTag("reels_counter"),
            )
            RedesignIconButton(
                contentDescription = stringResource(Res.string.reels_next_trailer),
                onClick = (fun() { feed.move(1) }).takeIf { feed.index < count },
                vector = Icons.Rounded.KeyboardArrowDown,
                size = 40.dp,
                modifier = Modifier.testTag("reels_next"),
            )
        }
        ReelKeysHint(Modifier.align(Alignment.BottomStart).padding(start = geometry.videoX, bottom = 22.dp))
    }
}

@Composable
private fun ReelVideoTile(
    item: ReelItem,
    reel: PreparedReel?,
    geometry: ReelsGeometry,
    layer: ReelLayer,
    peekFade: Float,
    playerSurface: (@Composable (Modifier, Boolean) -> Unit)?,
    showLoading: Boolean,
    ready: Boolean,
    paused: Boolean,
    muted: Boolean,
    blocked: Boolean,
    clock: DesktopHeroTrailerClock,
    onTogglePause: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenYouTube: (com.nuvio.app.features.details.MetaTrailer) -> Unit,
    onNext: () -> Unit,
) {
    val density = LocalDensity.current
    val fadePx = with(density) { 210.dp.toPx() }
    val art = reel?.preview()?.banner ?: item.candidate.backdrop
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier
            .offset(x = geometry.videoX, y = geometry.videoY)
            .size(geometry.videoW, geometry.videoH)
            .graphicsLayer {
                translationY = layer.translationY
                alpha = layer.alpha
                scaleX = layer.scale
                scaleY = layer.scale
                transformOrigin = TransformOrigin(0.5f, 0f)
                compositingStrategy = if (peekFade > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            // The peek fades out towards the window's foot, and less so as it rises into place.
            .drawWithContent {
                drawContent()
                if (peekFade > 0f) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            (fadePx / size.height).coerceIn(0f, 1f) to Color.Black.copy(alpha = 1f - peekFade),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .clip(RedesignTileShape)
            .background(RedesignColors.fill)
            .border(1.dp, RedesignColors.hairline, RedesignTileShape)
            .hoverable(hover)
            .testTag("reel_video_${item.candidate.tmdbId}"),
    ) {
        NuvioAsyncImage(model = art, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        val videoAlpha by animateFloatAsState(if (ready) 1f else 0f, tween(300), label = "reel_video_alpha")
        if (playerSurface != null) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = videoAlpha }) { playerSurface(Modifier.fillMaxSize(), false) }
        }
        if (ready) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onTogglePause).testTag("reel_pause_area"))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(90.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
            // While a trailer plays untouched its controls step back, so the picture leads.
            val controlsAlpha by animateFloatAsState(if (hovered || paused) 1f else 0.55f, tween(220), label = "reel_controls_alpha")
            RedesignIconButton(
                contentDescription = stringResource(if (muted) Res.string.reels_unmute else Res.string.reels_mute),
                onClick = onToggleMute,
                vector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                size = 40.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).graphicsLayer { alpha = controlsAlpha }.testTag("reels_mute"),
            )
            ReelProgress(
                clock = clock,
                paused = paused,
                showButton = hovered || paused,
                onTogglePause = onTogglePause,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 18.dp, bottom = 12.dp),
            )
        }
        AnimatedContent(
            targetState = when {
                blocked -> 2
                showLoading -> 1
                else -> 0
            },
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
            modifier = Modifier.fillMaxSize(),
            label = "reel_overlay",
        ) { overlay ->
            when (overlay) {
                1 -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        NuvioLoadingIndicator(size = 38.dp, color = RedesignColors.textPrimary)
                        Text(stringResource(Res.string.reels_loading_trailer), style = redesignText(13.sp, FontWeight.SemiBold, RedesignColors.textPrimary))
                    }
                }
                2 -> ReelBlocked(
                    hovered = hovered,
                    onOpenYouTube = { reel?.trailer?.let(onOpenYouTube) },
                    onNext = onNext,
                )
                else -> Box(Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * The video's bottom bar. The play/pause button's slot is always there and the button only fades in
 * (paused or hovered), so the time and the bar never move.
 */
@Composable
private fun ReelProgress(
    clock: DesktopHeroTrailerClock,
    paused: Boolean,
    showButton: Boolean,
    onTogglePause: () -> Unit,
    modifier: Modifier,
) {
    val duration = clock.durationMs
    val fraction = if (duration > 0) (clock.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val buttonAlpha by animateFloatAsState(if (showButton) 1f else 0f, tween(180), label = "reel_play_pause_alpha")
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RedesignIconButton(
            contentDescription = stringResource(if (paused) Res.string.action_play else Res.string.reels_key_pause),
            onClick = onTogglePause,
            vector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            size = ReelPlayPauseSlot,
            modifier = Modifier.graphicsLayer { alpha = buttonAlpha }.testTag("reel_play_pause"),
        )
        val style = redesignText(12.5.sp, FontWeight.SemiBold, RedesignColors.textPrimary)
        Text(formatReelTime(clock.positionMs), style = style, modifier = Modifier.testTag("reel_position"))
        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape).background(RedesignColors.textPrimary))
        }
        Text(formatReelTime(duration), style = style)
    }
}

/** The play/pause button's fixed slot at the start of the bottom bar. */
private val ReelPlayPauseSlot = 32.dp

internal fun formatReelTime(ms: Long): String {
    val total = (ms / 1_000).coerceAtLeast(0)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

@Composable
private fun ReelBlocked(hovered: Boolean, onOpenYouTube: () -> Unit, onNext: () -> Unit) {
    var left by remember { mutableIntStateOf(ReelBlockedCountdownSeconds) }
    val hoveredNow by rememberUpdatedState(hovered)
    val next by rememberUpdatedState(onNext)
    // Counts down while the pointer is away from the tile, then moves on.
    LaunchedEffect(Unit) {
        var heldMs = 0L
        while (left > 0) {
            delay(100)
            if (hoveredNow) continue
            heldMs += 100
            if (heldMs >= 1_000) {
                heldMs = 0
                left--
            }
        }
        next()
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).testTag("reel_blocked"), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, null, tint = RedesignColors.textSecondary, modifier = Modifier.size(28.dp))
            Text(stringResource(Res.string.detail_trailers_cant_play), style = redesignText(18.sp, FontWeight.Bold), textAlign = TextAlign.Center)
            Text(
                stringResource(Res.string.reels_blocked_message),
                style = redesignText(14.sp, color = RedesignColors.textSecondary, lineHeight = 21.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RedesignPillButton(
                    label = stringResource(Res.string.detail_trailers_open_youtube),
                    onClick = onOpenYouTube,
                    leading = Icons.AutoMirrored.Rounded.OpenInNew,
                    modifier = Modifier.testTag("reel_open_youtube"),
                )
                RedesignPillButton(
                    label = stringResource(Res.string.reels_next_trailer),
                    onClick = onNext,
                    primary = true,
                    modifier = Modifier.testTag("reel_blocked_next"),
                )
            }
            Text(
                stringResource(Res.string.reels_next_in, left),
                style = redesignText(12.5.sp, color = RedesignColors.textMuted),
                modifier = Modifier.padding(top = 6.dp).testTag("reel_blocked_countdown"),
            )
        }
    }
}

@Composable
private fun ReelRail(
    item: ReelItem,
    reel: PreparedReel?,
    next: Pair<ReelItem, PreparedReel?>?,
    durationMs: Long,
    interactive: Boolean,
    modifier: Modifier,
    onPlay: (ReelItem, PreparedReel) -> Unit,
    onWatchlistAdded: (ReelItem) -> Unit,
    onDetails: (PreparedReel) -> Unit,
    onNotInterested: (ReelItem, PreparedReel?) -> Unit,
) {
    val preview = reel?.preview()
    val trailerFallback = stringResource(Res.string.reels_trailer_fallback)
    Column(modifier) {
        // The text takes the height the pinned actions leave: anchored above them while it fits,
        // from the top with a soft fade at the foot once it is longer than the space.
        ReelRailText(Modifier.weight(1f).fillMaxWidth().testTag("reel_rail_text")) {
            Row(
                Modifier.padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    reel?.trailer?.name ?: trailerFallback,
                    style = redesignText(12.5.sp, FontWeight.Medium, RedesignColors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (durationMs > 0) {
                    Text(formatReelTime(durationMs), style = redesignText(12.5.sp, FontWeight.Medium, RedesignColors.textMuted))
                }
            }
            val logo = preview?.logo
            var logoFailed by remember(logo) { mutableStateOf(false) }
            if (logo != null && !logoFailed) {
                NuvioAsyncImage(
                    model = logo,
                    contentDescription = preview.name,
                    modifier = Modifier.padding(bottom = 14.dp).width(250.dp).height(92.dp),
                    alignment = Alignment.BottomStart,
                    contentScale = ContentScale.Fit,
                    onError = { logoFailed = true },
                )
            } else {
                Text(
                    preview?.name ?: item.candidate.title,
                    style = redesignText(30.sp, FontWeight.ExtraBold, lineHeight = 33.sp),
                    modifier = Modifier.padding(bottom = 12.dp).testTag("reel_title"),
                )
            }
            if (preview != null) {
                HomeHeroMetaRows(item = preview, isTablet = true, showImdbRating = true, showMdbListRatings = true, allGenresOnOwnLine = true)
                Spacer(Modifier.height(12.dp))
            }
            Text(
                preview?.description ?: item.candidate.overview.orEmpty(),
                style = redesignText(14.sp, color = RedesignColors.textSecondary, lineHeight = 21.sp),
                modifier = Modifier.testTag("reel_overview"),
            )
        }
        Spacer(Modifier.height(20.dp))
        val enabled = interactive && reel != null
        RedesignPillButton(
            label = stringResource(Res.string.action_play),
            onClick = { reel?.let { onPlay(item, it) } },
            primary = true,
            leading = Icons.Rounded.PlayArrow,
            enabled = enabled,
            modifier = Modifier.height(40.dp).fillMaxWidth().testTag("reel_play"),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (preview != null) {
                WithPosterLibraryToggle(preview) { isSaved, toggle ->
                    RedesignPillButton(
                        label = stringResource(if (isSaved) Res.string.reels_in_watchlist else Res.string.reels_watchlist),
                        onClick = {
                            if (!isSaved) onWatchlistAdded(item)
                            toggle()
                        },
                        leading = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        enabled = enabled,
                        active = isSaved,
                        modifier = Modifier.weight(1f).height(40.dp).testTag("reel_watchlist"),
                    )
                }
            } else {
                RedesignPillButton(stringResource(Res.string.reels_watchlist), {}, leading = Icons.Rounded.BookmarkBorder, enabled = false, modifier = Modifier.weight(1f).height(40.dp))
            }
            RedesignPillButton(
                label = stringResource(Res.string.reels_details),
                onClick = { reel?.let(onDetails) },
                leading = Icons.Rounded.Info,
                enabled = enabled,
                modifier = Modifier.weight(1f).height(40.dp).testTag("reel_details"),
            )
        }
        Spacer(Modifier.height(8.dp))
        RedesignPillButton(
            label = stringResource(Res.string.reels_not_interested),
            onClick = { onNotInterested(item, reel) },
            leading = Icons.Rounded.VisibilityOff,
            enabled = interactive,
            modifier = Modifier.height(40.dp).fillMaxWidth().testTag("reel_not_interested"),
        )
        // The next reel's name; its slot is kept when there is none, so the actions never move.
        Box(Modifier.height(ReelRailNextHeight).fillMaxWidth().testTag("reel_next_slot")) {
            if (next != null) {
                val (nextItem, nextReel) = next
                Box(Modifier.padding(top = 20.dp).fillMaxWidth().height(1.dp).background(RedesignColors.hairline))
                Row(
                    Modifier.padding(top = 35.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(Res.string.reels_next_label), style = redesignText(12.5.sp, FontWeight.Medium, RedesignColors.textMuted))
                    Text(
                        nextReel?.preview()?.name ?: nextItem.candidate.title,
                        style = redesignText(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).testTag("reel_next_name"),
                    )
                }
            }
        }
    }
}

/** Height of the rail's foot that names the next reel (reserved even at the last reel). */
private val ReelRailNextHeight = 56.dp

/** How tall the fade is when the rail's text is cut at the foot. */
private val ReelRailFade = 48.dp

private class RailOverflow { var cut = false }

/**
 * The rail's text column in the height left above the actions. Text that fits sits at the bottom,
 * next to the actions; text that doesn't starts at the top and fades out at the foot.
 */
@Composable
private fun ReelRailText(modifier: Modifier, content: @Composable () -> Unit) {
    val overflow = remember { RailOverflow() }
    val fadePx = with(LocalDensity.current) { ReelRailFade.toPx() }
    Layout(
        content = { Column { content() } },
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (overflow.cut) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            ((size.height - fadePx) / size.height).coerceIn(0f, 1f) to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
        overflow.cut = placeable.height > height
        layout(placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth), height) {
            placeable.place(0, if (overflow.cut) 0 else height - placeable.height)
        }
    }
}

@Composable
private fun ReelKeysHint(modifier: Modifier) {
    val keys = listOf(
        "↑ ↓" to stringResource(Res.string.reels_key_previous_next),
        "← →" to stringResource(Res.string.reels_key_seek),
        stringResource(Res.string.reels_key_space) to stringResource(Res.string.reels_key_pause),
        "M" to stringResource(Res.string.reels_key_mute),
        "Esc" to stringResource(Res.string.reels_key_leave),
    )
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        keys.forEach { (cap, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    cap,
                    style = redesignText(11.5.sp, FontWeight.SemiBold, RedesignColors.textSecondary),
                    modifier = Modifier.border(1.dp, RedesignColors.hairline, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                )
                Text(label, style = redesignText(12.5.sp, FontWeight.Medium, RedesignColors.textMuted))
            }
        }
    }
}
