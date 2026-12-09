package com.nuvio.app.features.home.components

import com.nuvio.app.controller.controllerFocusable
import com.nuvio.app.controller.LocalControllerGroupKey
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.nuvio.app.core.ui.displayRatingText
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.key
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.build.TrailerPlaybackMode
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.skeleton
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTightTracking
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.core.ui.containedScroll
import com.nuvio.app.core.ui.PosterZoomAnchor
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibrarySaveList
import com.nuvio.app.features.watched.watchedItemKeys
import nuvio.composeapp.generated.resources.library_source_saved
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.computeAirDateBadgeText
import com.nuvio.app.isCloudLibraryContinueWatchingItem
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import nuvio.composeapp.generated.resources.cw_new_episode
import nuvio.composeapp.generated.resources.cw_new_season
import nuvio.composeapp.generated.resources.home_quick_look_next_episode
import com.nuvio.app.features.watchprogress.continueWatchingItemKey
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.home_row_view_details
import nuvio.composeapp.generated.resources.action_resume
import nuvio.composeapp.generated.resources.compose_settings_page_continue_watching
import nuvio.composeapp.generated.resources.cw_action_go_to_details
import nuvio.composeapp.generated.resources.home_board_up_next
import org.jetbrains.compose.resources.stringResource

/** Below this content width the board is the featured title alone and resuming stays in its row. */
internal val HomeBoardSideColumnMinWidth = 900.dp

private val BoardTileShape = RoundedCornerShape(18.dp)

/** A pause after the hover delay, so sweeping the pointer across a row never starts a stream. */
private const val LEAD_TRAILER_DEBOUNCE_MILLIS = 500L
private val BoardSideColumnWidth = 352.dp
private val BoardGap = 14.dp
private val tileScrim = Brush.verticalGradient(0.30f to Color.Transparent, 1f to Color(0xEB08090B))

/**
 * What the board's side column shows (Home design "For you · first screen"). Titles are sorted by
 * what they are, never by their place in Continue Watching: [resume] is the latest title you are
 * partway through, [upNext] everything that starts from the beginning (the next episode after one
 * you finished, a new episode, a new season), newest activity first and never capped.
 */
internal data class HomeBoardSide(
    val resume: ContinueWatchingItem?,
    val upNext: List<ContinueWatchingItem>,
    /** Movies' Up next: the next films from the Library source's Save list (Home design "Movies · first screen"). */
    val savedFilms: List<HomeSavedFilm> = emptyList(),
) {
    val hasUpNext: Boolean get() = upNext.isNotEmpty() || savedFilms.isNotEmpty()
    val isEmpty: Boolean get() = resume == null && !hasUpNext

    companion object {
        val Empty = HomeBoardSide(resume = null, upNext = emptyList())
    }
}

/**
 * Sorts the tab's Continue Watching items into the board. A show you are partway through is never
 * also in Up next: one show, one place. Without the side column the board shows nothing.
 */
internal fun homeBoardSide(items: List<ContinueWatchingItem>, hasSideColumn: Boolean): HomeBoardSide {
    if (!hasSideColumn) return HomeBoardSide.Empty
    val inProgress = items.filter { it.isInProgressForContinueWatchingRow() }
    val started = inProgress.mapTo(HashSet()) { it.parentMetaId }
    val upNext = items.filter { !it.isInProgressForContinueWatchingRow() && it.parentMetaId !in started }
    return HomeBoardSide(resume = inProgress.firstOrNull(), upNext = upNext)
}

/** A film from the Library source's Save list, tagged with that list's name (null: Nuvio's own library). */
data class HomeSavedFilm(val item: LibraryItem, val listTitle: String?)

/** Movies' Up next shows the Save list's first 5 films and stops: a watchlist can hold a thousand. */
internal const val HOME_MOVIES_UP_NEXT_FILMS = 5

/** For you lists its episodes first, then this many Save-list films (Shows and Movies together). */
internal const val HOME_FOR_YOU_UP_NEXT_FILMS = 3

/**
 * Up next's films: the first [limit] of the Save list's films, in the list's order, less films
 * watched, films partway through (they are the Resume tile and the row) and films not released yet
 * (Calendar has those). No count or "more" row: the whole list lives in Library.
 */
internal fun homeSavedFilms(
    saveList: LibrarySaveList,
    continueWatching: List<ContinueWatchingItem>,
    watchedKeys: Set<String>,
    todayIsoDate: String,
    limit: Int = HOME_MOVIES_UP_NEXT_FILMS,
): List<HomeSavedFilm> {
    val started = continueWatching.mapTo(HashSet()) { it.parentMetaId }
    return saveList.items.asSequence()
        .filter { it.type.equals("movie", ignoreCase = true) }
        .filter { it.id !in started }
        .filter { item -> watchedItemKeys(item.type, item.id).none { it in watchedKeys } }
        .filter { it.isReleasedBy(todayIsoDate) }
        .distinctBy { it.id }
        .take(limit)
        .map { HomeSavedFilm(it, saveList.title) }
        .toList()
}

/** A full release date must have passed; a bare year counts as released unless it is a later year. */
internal fun LibraryItem.isReleasedBy(todayIsoDate: String): Boolean {
    val info = releaseInfo?.trim().orEmpty()
    val date = ReleaseDatePattern.find(info)?.value
    if (date != null) return todayIsoDate.length < 10 || date <= todayIsoDate.take(10)
    val year = info.take(4).toIntOrNull() ?: return true
    val thisYear = todayIsoDate.take(4).toIntOrNull() ?: return true
    return year <= thisYear
}

private val ReleaseDatePattern = Regex("""^\d{4}-\d{2}-\d{2}""")

/** The Continue Watching row under the board: the titles you are partway through, less the Resume tile's. */
internal fun homeContinueWatchingRowItems(items: List<ContinueWatchingItem>, side: HomeBoardSide): List<ContinueWatchingItem> {
    val resumeKey = side.resume?.let(::continueWatchingItemKey)
    return items.filter { it.isInProgressForContinueWatchingRow() && continueWatchingItemKey(it) != resumeKey }
}

/**
 * Desktop Home's opening board: the featured carousel as a tile beside a Resume tile and an Up
 * next list. Either tile fills the column when the other has nothing, and with neither, or while
 * [expanded], the featured tile takes the whole width.
 */
@Composable
internal fun HomeBoard(
    height: Dp,
    expanded: Boolean,
    side: HomeBoardSide,
    onResumeClick: ((ContinueWatchingItem) -> Unit)?,
    onResumeLongPress: ((ContinueWatchingItem) -> Unit)?,
    modifier: Modifier = Modifier,
    onResumeDetails: ((ContinueWatchingItem) -> Unit)? = null,
    sideLoading: Boolean = false,
    onSavedFilmClick: ((HomeSavedFilm) -> Unit)? = null,
    onSavedFilmLongPress: ((HomeSavedFilm) -> Unit)? = null,
    /**
     * The Home tab. A tab switch rebuilds the side column at its final state: no fade, fold or
     * crossfade between tabs (user, 2026-12-08), and Up next never reorders rows in view.
     */
    upNextKey: Any? = null,
    featured: @Composable () -> Unit,
) {
    // One focus group: the arrow keys treat the board as one band above the rows, and move between
    // its stacked tiles inside it (NUVIO-BUG-69).
    CompositionLocalProvider(LocalControllerGroupKey provides HomeBoardFocusGroup) {
    Row(modifier.fillMaxWidth().height(height).testTag("home_board")) {
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(BoardTileShape)
                .border(1.dp, RedesignColors.hairline, BoardTileShape),
        ) { featured() }
        // A new tab starts a new column, already at its final state (AnimatedVisibility and the
        // tiles' weights start at their targets); within a tab, expand, loading and column states animate.
        key(upNextKey) {
        // While folding away the column keeps drawing what it last showed.
        val lastShown = remember { arrayOfNulls<HomeBoardSide>(1) }
        if (!side.isEmpty) lastShown[0] = side
        val shown = if (side.isEmpty) lastShown[0] ?: side else side
        // While the featured tile is expanded it takes the whole board and the side column folds away.
        // While Continue Watching is still loading the column holds its place as two placeholders
        // (Home design "For you · loading") and crossfades into Resume / Up next, or folds away.
        AnimatedVisibility(
            visible = (!side.isEmpty || sideLoading) && !expanded,
            enter = fadeIn(tween(240, delayMillis = 120)) + expandHorizontally(tween(360, easing = FastOutSlowInEasing), expandFrom = Alignment.Start),
            exit = fadeOut(tween(160)) + shrinkHorizontally(tween(360, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start),
        ) {
            Crossfade(targetState = !shown.isEmpty, animationSpec = tween(320), label = "home_board_side") { loaded ->
                Column(Modifier.padding(start = BoardGap).width(BoardSideColumnWidth).fillMaxHeight()) {
                    if (!loaded) {
                        repeat(2) { index ->
                            if (index > 0) Spacer(Modifier.height(BoardGap))
                            Box(Modifier.weight(1f).fillMaxWidth().skeleton(BoardTileShape).testTag("home_board_side_skeleton"))
                        }
                    } else {
                        HomeBoardSideColumn(shown, onResumeClick, onResumeLongPress, onResumeDetails, onSavedFilmClick, onSavedFilmLongPress)
                    }
                }
            }
        }
        }
    }
    }
}

internal const val HomeBoardFocusGroup = "home_board"

/**
 * Resume above Up next, each half the column. When one has nothing the other grows to the full
 * height and the empty one shrinks and fades out (Home design "For you · column states").
 */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.HomeBoardSideColumn(
    side: HomeBoardSide,
    onResumeClick: ((ContinueWatchingItem) -> Unit)?,
    onResumeLongPress: ((ContinueWatchingItem) -> Unit)?,
    onResumeDetails: ((ContinueWatchingItem) -> Unit)?,
    onSavedFilmClick: ((HomeSavedFilm) -> Unit)?,
    onSavedFilmLongPress: ((HomeSavedFilm) -> Unit)?,
) {
    val lastResume = remember { arrayOfNulls<ContinueWatchingItem>(1) }
    side.resume?.let { lastResume[0] = it }
    val lastUpNext = remember { arrayOfNulls<HomeBoardSide>(1) }
    if (side.hasUpNext) lastUpNext[0] = side
    val spec = tween<Float>(360, easing = FastOutSlowInEasing)
    val resumeWeight by animateFloatAsState(if (side.resume != null) 1f else 0f, spec, label = "board_resume_weight")
    val upNextWeight by animateFloatAsState(if (side.hasUpNext) 1f else 0f, spec, label = "board_up_next_weight")
    val resumeItem = side.resume ?: lastResume[0]
    if (resumeWeight > MinTileWeight && resumeItem != null) {
        HomeResumeTile(
            item = resumeItem,
            onClick = onResumeClick,
            onLongPress = onResumeLongPress,
            // Cloud files have no Details page, so their tile shows no (i).
            onDetails = onResumeDetails?.takeIf { !resumeItem.isCloudLibraryContinueWatchingItem() },
            modifier = Modifier.weight(resumeWeight).fillMaxWidth().graphicsLayer { alpha = resumeWeight },
        )
    }
    Spacer(Modifier.height(BoardGap * minOf(resumeWeight, upNextWeight)))
    val upNextSource = if (side.hasUpNext) side else lastUpNext[0]
    if (upNextWeight > MinTileWeight && upNextSource != null) {
        HomeUpNextCard(
            items = upNextSource.upNext,
            films = upNextSource.savedFilms,
            fullColumn = side.resume == null,
            onClick = onResumeClick,
            onLongPress = onResumeLongPress,
            onFilmClick = onSavedFilmClick,
            onFilmLongPress = onSavedFilmLongPress,
            modifier = Modifier.weight(upNextWeight).fillMaxWidth().graphicsLayer { alpha = upNextWeight },
        )
    }
}

private const val MinTileWeight = 0.001f

private fun ContinueWatchingItem.boardArtwork(): String? =
    background ?: episodeThumbnail ?: imageUrl ?: poster

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.boardClickable(
    interaction: MutableInteractionSource,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    zoomImageUrl: String? = null,
    zoomCornerRadius: Dp = 18.dp,
): Modifier = if (onClick == null) this else hoverable(interaction).posterCardClickable(
    // The shared poster click: right-click and press-and-hold lift this card into the same
    // zoomed options menu the Continue Watching row opens. The board keeps its own hover look.
    onClick = onClick,
    onLongClick = onLongClick,
    zoomImageUrl = zoomImageUrl,
    zoomCornerRadius = zoomCornerRadius,
    hoverScaleEnabled = false,
)

@Composable
private fun HomeResumeTile(
    item: ContinueWatchingItem,
    onClick: ((ContinueWatchingItem) -> Unit)?,
    onLongPress: ((ContinueWatchingItem) -> Unit)?,
    modifier: Modifier = Modifier,
    onDetails: ((ContinueWatchingItem) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val border by animateColorAsState(if (hovered) RedesignColors.hairlineFocused else RedesignColors.hairline, tween(180), label = "resume_border")
    Box(
        modifier.clip(BoardTileShape).background(RedesignColors.fill).border(1.dp, border, BoardTileShape)
            .boardClickable(interaction, onClick?.let { { it(item) } }, onLongPress?.let { { it(item) } }, item.boardArtwork())
            .testTag("home_board_resume"),
    ) {
        NuvioAsyncImage(
            model = item.boardArtwork(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(tileScrim))
        if (onDetails != null) {
            Box(Modifier.align(Alignment.TopStart).padding(12.dp)) {
                HomeResumeDetailsButton(onClick = { onDetails(item) })
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.height(ResumeControlHeight).clip(CircleShape)
                    .background(RedesignColors.textPrimary).padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF0B0C0E), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text(stringResource(Res.string.action_resume), style = redesignText(12.5.sp, FontWeight.Bold, Color(0xFF0B0C0E)))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
            Text(
                text = stringResource(Res.string.compose_settings_page_continue_watching).uppercase(),
                style = redesignText(11.sp, FontWeight.Medium, RedesignColors.textSecondary, letterSpacing = 0.1.em),
                maxLines = 1,
            )
            Text(
                text = item.title,
                style = redesignText(18.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = redesignText(12.5.sp, FontWeight.Medium, RedesignColors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.progressFraction > 0f) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f))) {
                    Box(Modifier.fillMaxWidth(item.progressFraction.coerceIn(0f, 1f)).fillMaxHeight().background(RedesignColors.textPrimary))
                }
            }
        }
    }
}

private val ResumeControlHeight = 26.dp
private val UpNextThumbRadius = 7.dp

/** The Resume tile's small (i): opens the title's Details while the tile itself resumes. */
@Composable
private fun HomeResumeDetailsButton(onClick: () -> Unit) {
    // Styled like the Resume pill beside it: white fill, dark icon.
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(ResumeControlHeight).clip(CircleShape).background(RedesignColors.textPrimary)
            .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("home_board_resume_details"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = stringResource(Res.string.cw_action_go_to_details),
            tint = Color(0xFF0B0C0E),
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * Up next for you: every title that starts from the beginning, each with its tag (Next episode,
 * New episode, New season, or when it airs). Rows keep one height and the list scrolls inside the
 * tile, its foot fading while more rows wait below, so nothing is dropped.
 */
@Composable
private fun HomeUpNextCard(
    items: List<ContinueWatchingItem>,
    films: List<HomeSavedFilm>,
    fullColumn: Boolean,
    onClick: ((ContinueWatchingItem) -> Unit)?,
    onLongPress: ((ContinueWatchingItem) -> Unit)?,
    onFilmClick: ((HomeSavedFilm) -> Unit)?,
    onFilmLongPress: ((HomeSavedFilm) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rowHeight = if (fullColumn) UpNextFullRowHeight else UpNextRowHeight
    Column(
        modifier.clip(BoardTileShape).background(RedesignColors.fill).border(1.dp, RedesignColors.hairline, BoardTileShape)
            .padding(horizontal = 10.dp, vertical = 12.dp).testTag("home_board_up_next"),
    ) {
        Text(
            text = stringResource(Res.string.home_board_up_next).uppercase(),
            style = redesignText(11.sp, FontWeight.Medium, RedesignColors.textMuted, letterSpacing = 0.1.em),
            modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 4.dp),
        )
        // Each tab's list arrives whole (HomeBoard rebuilds the column per tab), never reordering
        // rows in view (user, 1 Dec) and with no crossfade between tabs (user, 2026-12-08).
        Box(Modifier.weight(1f).fillMaxWidth()) {
            HomeUpNextList(items, films, rowHeight, onClick, onLongPress, onFilmClick, onFilmLongPress)
        }
    }
}

/** One tab's Up next rows: episodes, then films; rows fold in and out only within the same tab. */
@Composable
private fun HomeUpNextList(
    items: List<ContinueWatchingItem>,
    films: List<HomeSavedFilm>,
    rowHeight: Dp,
    onClick: ((ContinueWatchingItem) -> Unit)?,
    onLongPress: ((ContinueWatchingItem) -> Unit)?,
    onFilmClick: ((HomeSavedFilm) -> Unit)?,
    onFilmLongPress: ((HomeSavedFilm) -> Unit)?,
) {
    val listState = rememberLazyListState()
    // The foot fade starts at its final state: a tab switch rebuilds this list, and animating from
    // "nothing below" made the last row flash bright for a frame first (user, 2026-12-08). Scrolling
    // to and from the end still fades it.
    val footFadeAnim = remember { Animatable(0f) }
    var footFadeSettled by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        snapshotFlow { (listState.layoutInfo.totalItemsCount > 0) to listState.canScrollForward }
            .collect { (measured, forward) ->
                if (!measured) return@collect
                val target = if (forward) 1f else 0f
                if (footFadeSettled) {
                    footFadeAnim.animateTo(target, tween(200))
                } else {
                    footFadeAnim.snapTo(target)
                    footFadeSettled = true
                }
            }
    }
    // Wheel and trackpad scroll stay in the list: at its end the page must not scroll under the
    // pointer (ui-consistency "A list scrolling inside a tile"). A list that fits lets the page scroll.
    val scrollable = listState.canScrollForward || listState.canScrollBackward
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
            .then(if (scrollable) Modifier.containedScroll() else Modifier)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Until the first measured value lands, draw straight from the list (post-measure here).
                val footFade = if (footFadeSettled) footFadeAnim.value else if (listState.canScrollForward) 1f else 0f
                if (footFade > 0f) {
                    drawRect(
                        Brush.verticalGradient(
                            0.78f to Color.Black,
                            1f to Color.Black.copy(alpha = 1f - footFade),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .testTag("home_board_up_next_list"),
    ) {
        items(items, key = { continueWatchingItemKey(it) }) { item ->
            val tag = upNextTag(item)
            HomeUpNextRow(
                artwork = item.boardArtwork(),
                title = item.title,
                tag = tag,
                line = cwMetaLine(item),
                height = rowHeight,
                onClick = onClick?.let { { it(item) } },
                onLongPress = onLongPress?.let { { it(item) } },
                modifier = Modifier.animateItem(),
            )
        }
        items(films, key = { "film:${it.item.type}:${it.item.id}" }) { film ->
            HomeUpNextRow(
                artwork = film.item.banner ?: film.item.landscapePoster ?: film.item.poster,
                title = film.item.name,
                tag = UpNextTag(film.listTitle ?: stringResource(Res.string.library_source_saved), isNew = false),
                line = savedFilmLine(film.item),
                height = rowHeight,
                onClick = onFilmClick?.let { { it(film) } },
                onLongPress = onFilmLongPress?.let { { it(film) } },
                modifier = Modifier.animateItem().testTag("home_board_up_next_film"),
            )
        }
    }
}

@Composable
private fun HomeUpNextRow(
    artwork: String?,
    title: String,
    tag: UpNextTag,
    line: String,
    height: Dp,
    onClick: (() -> Unit)?,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(if (hovered) RedesignColors.fill else Color.Transparent, tween(160), label = "up_next_row")
    // A row the arrow keys reach below the list's edge scrolls into view (NUVIO-BUG-69).
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    // The options menu zooms the row's 16:9 still, not the thin row itself.
    var thumbBounds by remember { mutableStateOf<Rect?>(null) }
    val openOptions = onLongPress?.let { longPress ->
        {
            thumbBounds?.let { bounds ->
                PosterZoomAnchorHolder.stash(PosterZoomAnchor(bounds, artwork, UpNextThumbRadius))
            }
            longPress()
        }
    }
    Row(
        modifier.height(height).fillMaxWidth().bringIntoViewRequester(bringIntoView)
            .clip(RoundedCornerShape(10.dp)).background(fill)
            .then(
                if (onClick == null) Modifier else Modifier.hoverable(interaction).controllerFocusable(
                    id = "home_up_next_$title",
                    cornerRadius = 10.dp,
                    onFocused = { scope.launch { bringIntoView.bringIntoView() } },
                    selectLabel = "Open",
                    secondaryActionLabel = if (openOptions != null) "Options" else null,
                    onSecondaryAction = openOptions,
                    onSelect = onClick,
                ).combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onLongClick = openOptions,
                    onClick = onClick,
                ).secondaryClick(openOptions),
            )
            .padding(horizontal = 6.dp)
            .testTag("home_board_up_next_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NuvioAsyncImage(
            model = artwork,
            contentDescription = null,
            modifier = Modifier.width(64.dp).height(36.dp)
                .onGloballyPositioned { thumbBounds = it.boundsInRoot() }
                .clip(RoundedCornerShape(UpNextThumbRadius)).background(RedesignColors.fill),
            contentScale = ContentScale.Crop,
        )
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, style = redesignText(13.5.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tag.label.uppercase(),
                    style = redesignText(
                        10.5.sp,
                        FontWeight.Bold,
                        if (tag.isNew) Color(0xFF0B0C0E) else Color(0xFFD7DADE),
                        letterSpacing = 0.04.em,
                    ),
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(5.dp))
                        .background(if (tag.isNew) RedesignColors.textPrimary else RedesignColors.fillStrong)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("home_board_up_next_tag"),
                )
                Text(
                    line,
                    style = redesignText(12.sp, color = RedesignColors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        Box(Modifier.size(26.dp).clip(CircleShape).background(RedesignColors.fillStrong), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RedesignColors.textPrimary, modifier = Modifier.size(15.dp))
        }
    }
}

private val UpNextRowHeight = 54.dp
private val UpNextFullRowHeight = 58.dp

private class UpNextTag(val label: String, val isNew: Boolean)

/** A saved film's line: year · first genre. */
private fun savedFilmLine(item: LibraryItem): String =
    listOfNotNull(
        item.releaseInfo?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
        item.genres.firstOrNull()?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

/** An episode not aired yet says when it airs; otherwise New season, New episode or Next episode. */
@Composable
private fun upNextTag(item: ContinueWatchingItem): UpNextTag {
    val airs = computeAirDateBadgeText(item.released, CurrentDateProvider.todayIsoDate())
    return when {
        airs != null -> UpNextTag(airs, isNew = false)
        item.isNewSeasonRelease -> UpNextTag(stringResource(Res.string.cw_new_season), isNew = true)
        item.isReleaseAlert -> UpNextTag(stringResource(Res.string.cw_new_episode), isNew = true)
        else -> UpNextTag(stringResource(Res.string.home_quick_look_next_episode), isNew = false)
    }
}

/**
 * The wide card that opens a Home row: the row's first title with its landscape art, a meta line
 * and a line of plot. It is as tall as the row's posters so the shelf keeps one baseline.
 *
 * The card is there from the first frame. Catalog previews often carry no landscape art, so it is
 * looked up in place (the same lookup landscape poster cards use) and fades in; the poster is the
 * last resort. Showing the card only once art was known made the row jump after it had loaded.
 */
@Composable
internal fun HomeRowLeadCard(
    item: MetaPreview,
    width: Dp,
    height: Dp,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** "Row styles · Spotlight": 600 × 338 with the logo, meta, overview, View Details and ▶ sound. */
    spotlight: Boolean = false,
) {
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val border by animateColorAsState(if (hovered) RedesignColors.hairlineFocused else RedesignColors.hairline, tween(180), label = "lead_border")
    Box(
        modifier.width(width).height(height).clip(shape).background(RedesignColors.fill).border(1.dp, border, shape)
            .boardClickable(interaction, onClick, onLongClick, item.banner ?: item.landscapePoster ?: item.poster, 14.dp)
            .testTag(if (spotlight) "home_row_spotlight" else "home_row_lead"),
    ) {
        val supplied = item.banner ?: item.landscapePoster
        val lookup = rememberLandscapeMediaArtwork(item.id, item.type, enabled = supplied.isNullOrBlank() && isTitleArtworkMedia(item.type))
        val art = supplied?.takeIf { it.isNotBlank() }
            ?: lookup.artwork?.let { it.cleanBackdrop ?: it.backdrop }
            ?: item.poster.takeIf { !lookup.isLoading }
        Crossfade(targetState = art, animationSpec = tween(260), label = "lead_art", modifier = Modifier.fillMaxSize()) { url ->
            if (url != null) {
                NuvioAsyncImage(
                    model = url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    alignment = Alignment.TopCenter,
                    contentScale = ContentScale.Crop,
                )
            }
        }
        // Hovering plays the title's trailer inside the card, under the same settings as the poster
        // hover preview (trailer on hover, sound, start position).
        val posterCardStyle = rememberPosterCardStyleUiState()
        val trailersEnabled = AppFeaturePolicy.trailerPlaybackMode == TrailerPlaybackMode.IN_APP &&
            posterCardStyle.hoverPreviewEnabled && posterCardStyle.hoverPreviewTrailerEnabled
        val screenActive = LocalScreenActive.current
        var trailer by remember(item.type, item.id) { mutableStateOf<TrailerPlaybackSource?>(null) }
        LaunchedEffect(hovered, trailersEnabled, screenActive, item.type, item.id) {
            if (!hovered || !trailersEnabled || !screenActive) {
                trailer = null
                return@LaunchedEffect
            }
            delay(posterCardStyle.hoverPreviewOpenDelayMillis.toLong() + LEAD_TRAILER_DEBOUNCE_MILLIS)
            trailer = resolveHomePosterHoverTrailerPlaybackSource(item)
        }
        // Spotlight's ▶ corner turns the trailer's sound on for this card.
        var soundOn by remember(item.type, item.id) { mutableStateOf(posterCardStyle.hoverPreviewTrailerSoundEnabled) }
        HomePosterHoverTrailer(
            playbackSource = trailer,
            soundEnabled = if (spotlight) soundOn else posterCardStyle.hoverPreviewTrailerSoundEnabled,
            startPositionSeconds = posterCardStyle.hoverPreviewTrailerStartSeconds,
            modifier = Modifier.fillMaxSize(),
        )
        if (spotlight) {
            SpotlightCopy(item, trailerPlaying = trailer != null, soundOn = soundOn, onSound = { soundOn = !soundOn }, onViewDetails = onClick)
            return@Box
        }
        Box(Modifier.fillMaxSize().background(tileScrim))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp)) {
            val meta = listOfNotNull(
                item.genres.firstOrNull(),
                item.releaseInfo?.takeIf { it.isNotBlank() },
                displayRatingText(item.imdbRating)?.let { "★ $it" },
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta.uppercase(),
                    style = redesignText(11.sp, FontWeight.Medium, RedesignColors.textSecondary, letterSpacing = 0.08.em),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = item.name,
                style = redesignText(17.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.description?.takeIf { it.isNotBlank() }?.let { plot ->
                // The plot steps back while the trailer plays; its space stays so the title doesn't move.
                val plotAlpha by animateFloatAsState(if (trailer != null) 0f else 1f, tween(260), label = "lead_plot")
                Text(
                    text = plot,
                    style = redesignText(12.5.sp, color = RedesignColors.textSecondary, lineHeight = 17.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp).graphicsLayer { alpha = plotAlpha },
                )
            }
        }
    }
}

private val spotlightScrimSide = Brush.horizontalGradient(0f to Color(0xD9060607), 0.7f to Color(0x33060607))
private val spotlightScrimFoot = Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0x99060607))

/** The copy over a Spotlight card: logo (or title), meta, two lines of plot and View Details. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SpotlightCopy(
    item: MetaPreview,
    trailerPlaying: Boolean,
    soundOn: Boolean,
    onSound: () -> Unit,
    onViewDetails: (() -> Unit)?,
) {
    Box(Modifier.fillMaxSize().background(spotlightScrimSide))
    Box(Modifier.fillMaxSize().background(spotlightScrimFoot))
    com.nuvio.app.core.ui.RedesignIconButton(
        contentDescription = item.name,
        onClick = onSound,
        vector = if (trailerPlaying && soundOn) androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeUp
            else androidx.compose.material.icons.Icons.Rounded.PlayArrow,
        size = 36.dp,
        modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).testTag("home_row_spotlight_sound"),
    )
    Column(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 20.dp).width(360.dp)) {
        if (!item.logo.isNullOrBlank()) {
            NuvioAsyncImage(
                model = item.logo,
                contentDescription = item.name,
                modifier = Modifier.padding(bottom = 10.dp).width(220.dp).height(70.dp),
                alignment = Alignment.BottomStart,
                contentScale = ContentScale.Fit,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White, androidx.compose.ui.graphics.BlendMode.SrcIn),
            )
        } else {
            Text(
                item.name,
                style = redesignText(28.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Text(
            titleMetaLine(item, withGenre = true),
            style = redesignText(13.5.sp, FontWeight.SemiBold, Color(0xFFF1F2F4)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        item.description?.takeIf { it.isNotBlank() }?.let { plot ->
            Text(
                plot,
                style = redesignText(13.5.sp, color = Color(0xFFE3E5E8), lineHeight = 19.5.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (onViewDetails != null) {
            Spacer(Modifier.height(14.dp))
            com.nuvio.app.core.ui.RedesignPillButton(
                label = org.jetbrains.compose.resources.stringResource(Res.string.home_row_view_details),
                onClick = onViewDetails,
                primary = true,
                trailing = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowForward,
            )
        }
    }
}
