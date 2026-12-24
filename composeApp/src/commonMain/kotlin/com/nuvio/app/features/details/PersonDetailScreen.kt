package com.nuvio.app.features.details

import com.nuvio.app.core.ui.RedesignLoadProblem
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.person_credit_summary_titles
import nuvio.composeapp.generated.resources.person_credit_summary_since
import nuvio.composeapp.generated.resources.person_birth_line_died
import nuvio.composeapp.generated.resources.person_birth_line_age
import androidx.compose.animation.AnimatedVisibilityScope
import com.nuvio.app.core.ui.ProvideRedesignMenuSurface
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import com.nuvio.app.core.ui.nuvioConsumePointerEvents
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.ui.unit.em
import com.nuvio.app.core.ui.BackdropFocusController
import com.nuvio.app.core.ui.LocalShellBackdropMode
import com.nuvio.app.core.ui.LocalBackdropContentStartInset
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTightTracking
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.ShellBackdrop
import com.nuvio.app.core.ui.NavLayer
import com.nuvio.app.core.ui.NavSide
import com.nuvio.app.core.ui.navTransitionLayer
import com.nuvio.app.core.ui.redesignText
import nuvio.composeapp.generated.resources.person_favorite
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import com.nuvio.app.features.details.components.InlineTmdbRating
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.core.ui.DesktopMergedTopBarHeight
import com.nuvio.app.LocalDetailTopBarState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.testTag
import com.nuvio.app.core.ui.NuvioShelfSectionHeader
import com.nuvio.app.core.ui.NuvioViewAllPillSize
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.watching.application.WatchingState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed

import kotlinx.datetime.LocalDate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.isDesktop
import com.nuvio.app.core.ui.NuvioAsyncImage as AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.core.ui.SkeletonPosterRow
import com.nuvio.app.core.ui.landscapePosterHeightForWidth
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.core.ui.skeleton
import com.nuvio.app.features.details.components.DetailPosterRailSection
import com.nuvio.app.features.details.components.ExpandableDescription
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.core.poster.withCustomPosterUrls
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.navigation.LocalUseNativeNavigation

private sealed interface PersonDetailUiState {
    data object Loading : PersonDetailUiState
    data class Success(val personDetail: PersonDetail) : PersonDetailUiState
    data class Error(val message: String) : PersonDetailUiState
}

internal class PersonDetailLoaders(
    val detail: suspend (Int, Boolean) -> PersonDetail? = TmdbMetadataService::fetchPersonDetail,
    val knownFor: suspend (PersonDetail) -> List<MetaPreview> = TmdbMetadataService::fetchPersonKnownFor,
    val cachedKnownFor: (Int) -> List<MetaPreview>? = TmdbMetadataService::cachedPersonKnownFor,
)

internal val LocalPersonDetailLoaders = staticCompositionLocalOf { PersonDetailLoaders() }

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
fun PersonDetailScreen(
    personId: Int,
    personName: String,
    initialProfilePhoto: String? = null,
    avatarTransitionKey: String? = null,
    preferCrew: Boolean = false,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier,
    initialSubview: PersonSubview? = null,
    onOpenNativeSubview: ((PersonSubview) -> Unit)? = null,
    /** The title the page was opened from, for the board's "In …" tile. */
    fromTitle: PersonTitleContext? = null,
) {
    val loaders = LocalPersonDetailLoaders.current
    var localSubview by rememberSaveable(personId, preferCrew) { mutableStateOf<String?>(null) }
    val subview = initialSubview ?: localSubview?.let(PersonSubview::valueOf)
    val goBack = { if (localSubview != null) localSubview = null else onBack() }
    PlatformBackHandler(enabled = localSubview != null, onBack = goBack)
    var retry by remember(personId, preferCrew) { mutableStateOf(0) }
    var uiState by remember(personId, preferCrew) { mutableStateOf<PersonDetailUiState>(PersonDetailUiState.Loading) }
    val watchedUiState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val resolvedAvatarTransitionKey = avatarTransitionKey ?: castAvatarSharedTransitionKey(personId)

    LaunchedEffect(personId, preferCrew, retry, loaders) {
        uiState = PersonDetailUiState.Loading
        val detail = loaders.detail(personId, preferCrew)
        uiState = if (detail != null) {
            val pattern = com.nuvio.app.core.poster.CustomPosterUrlRepository.let { repo ->
                repo.ensureLoaded()
                repo.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.DETAILS)
            }
            PersonDetailUiState.Success(detail.withCustomPosterUrls(pattern))
        } else {
            PersonDetailUiState.Error(getString(Res.string.person_load_failed, personName))
        }
    }

    // Desktop redesign: ambient backdrop from the person's most popular credit (personBackdropArt), Inter type, and
    // a crossfade between loading, error and content instead of a hard swap.
    val backdropMode = LocalShellBackdropMode.current
    val backdrop = remember(backdropMode == ShellBackdropMode.Solid) {
        if (isDesktop && backdropMode != ShellBackdropMode.Solid) BackdropFocusController() else null
    }
    val backdropArt = (uiState as? PersonDetailUiState.Success)?.personDetail?.let(::personBackdropArt)
    LaunchedEffect(backdrop, backdropArt) { backdrop?.base = backdropArt }
    // The merged top bar draws over this page: it takes the backdrop's colour (Tinted), and the
    // overview/expanded lists report when content is under it (PersonTopBarScrollReport).
    val topBarState = LocalDetailTopBarState.current
    LaunchedEffect(topBarState, backdrop) {
        if (topBarState == null || backdrop == null) return@LaunchedEffect
        snapshotFlow { backdrop.tint }.collect { topBarState.tint = it }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (backdrop == null) Modifier.background(MaterialTheme.colorScheme.background) else Modifier),
    ) {
        // Wide desktop windows: the person board (design doc "Person page"); narrower
        // windows and mobile keep the header-and-rails layout.
        val boardLayout = isDesktop && maxWidth - LocalBackdropContentStartInset.current >= PersonBoardMinWidth
        // Layers animate with the shared desktop nav transition (navTransitionLayer): Home hero's
        // layered parallax or a full slide, while the nav entry itself switches instantly.
        if (backdrop != null) {
            Box(Modifier.fillMaxSize().navTransitionLayer(NavLayer.Background, NavSide.Above)) {
                ShellBackdrop(backdrop, showArtwork = backdropMode == ShellBackdropMode.Ambient)
            }
        }
        val slide = Modifier.navTransitionLayer(NavLayer.Content, NavSide.Above)
        Box(Modifier.fillMaxSize().then(slide).padding(start = LocalBackdropContentStartInset.current)) {
        ProvideRedesignMenuSurface(backdrop) {
        RedesignTypography(enabled = isDesktop) {
        AnimatedContent(
            targetState = uiState,
            contentKey = { it::class },
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
            label = "person_detail_state",
        ) { state ->
        when (state) {
            is PersonDetailUiState.Loading -> if (boardLayout) {
                PersonBoardSkeleton(personName = personName, profilePhoto = initialProfilePhoto, onBack = goBack)
            } else PersonDetailSkeleton(
                personId = personId,
                personName = personName,
                profilePhoto = initialProfilePhoto,
                avatarTransitionKey = resolvedAvatarTransitionKey,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
            )
            is PersonDetailUiState.Error -> if (isDesktop) Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                RedesignLoadProblem(
                    onRetry = { retry++ },
                    title = state.message,
                    secondaryLabel = stringResource(Res.string.action_back),
                    onSecondary = goBack,
                    tag = "person-error",
                )
            } else PersonDetailError(
                message = state.message,
                onRetry = { retry++ },
            )
            is PersonDetailUiState.Success -> {
                val person = state.personDetail
                val pattern = com.nuvio.app.core.poster.CustomPosterUrlRepository
                    .patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.DETAILS)
                var knownFor by remember(person, loaders, pattern) {
                    mutableStateOf(loaders.cachedKnownFor(person.tmdbId)?.withCustomPosterUrls(pattern))
                }
                LaunchedEffect(person, loaders, pattern) {
                    if (knownFor == null) knownFor = loaders.knownFor(person).withCustomPosterUrls(pattern)
                }
                if (boardLayout && subview == null) PersonBoardPage(
                    person = person,
                    knownFor = knownFor,
                    fromTitle = fromTitle,
                    watchedKeys = watchedUiState.watchedKeys,
                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    watchedItems = watchedUiState.items,
                    tint = backdrop?.tint,
                    initialProfilePhoto = initialProfilePhoto,
                    avatarTransitionKey = resolvedAvatarTransitionKey,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onOpenMeta = onOpenMeta,
                    onBack = goBack,
                ) else PersonDetailContent(
                    person = person,
                    knownFor = knownFor,
                    subview = subview,
                    onOpenSubview = onOpenNativeSubview ?: { localSubview = it.name },
                    watchedKeys = watchedUiState.watchedKeys,
                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    onOpenMeta = onOpenMeta,
                    onBack = goBack,
                    initialProfilePhoto = initialProfilePhoto,
                    avatarTransitionKey = resolvedAvatarTransitionKey,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                )
            }
        }
        }
        }
        }
        }


        // The board carries its own back button on the featured tile.
        if (!LocalUseNativeNavigation.current && !boardLayout) {
            if (isDesktop) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    NuvioBackButton(
                        onClick = goBack,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(
                                start = desktopPageHorizontalPaddingForWidth(maxWidth.value),
                                top = personBackButtonTop(),
                            )
                            .align(Alignment.TopStart),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        buttonSize = 48.dp,
                        iconSize = 24.dp,
                    )
                }
            } else {
                IconButton(
                    onClick = goBack,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(start = 4.dp, top = 4.dp)
                        .align(Alignment.TopStart),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(Res.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun PersonDetailContent(
    person: PersonDetail,
    knownFor: List<MetaPreview>?,
    subview: PersonSubview?,
    onOpenSubview: (PersonSubview) -> Unit,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onOpenMeta: (MetaPreview) -> Unit,
    onBack: () -> Unit,
    initialProfilePhoto: String?,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
) {
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val gradient = remember(accent, background) {
        Brush.verticalGradient(
            0.0f to accent.copy(alpha = 0.18f),
            0.15f to accent.copy(alpha = 0.10f),
            0.30f to accent.copy(alpha = 0.04f),
            0.50f to Color.Transparent,
        )
    }
    val today = LocalDate.parse(CurrentDateProvider.todayIsoDate())
    val sections = remember(person, today) {
        listOf(
            PersonSubview.Movies to filterPersonCredits(person.movieCredits, PersonCreditQuery(), today),
            PersonSubview.Series to filterPersonCredits(person.tvCredits, PersonCreditQuery(), today),
            PersonSubview.Upcoming to upcomingPersonCredits(person, today),
        ).filter { it.second.isNotEmpty() }
    }
    val wideList = rememberLazyListState()
    val compactList = rememberLazyListState()
    val paneState = rememberSaveableStateHolder()

    BoxWithConstraints(
        Modifier.fillMaxSize().then(if (isDesktop) Modifier else Modifier.background(background).background(gradient)),
    ) {
        val wide = maxWidth >= PERSON_DETAIL_WIDE_LAYOUT_MIN_WIDTH
        val padding = if (wide) PERSON_WIDE_PADDING else 20.dp
        val list = if (wide) wideList else compactList
        val topPadding = if (wide) 34.dp else 48.dp
        val controlsTopInset = when {
            wide || LocalUseNativeNavigation.current -> 0.dp
            isDesktop -> 36.dp
            else -> 8.dp
        }
        // Desktop redesign: a full-width header scrolls with the page instead of a pinned side pane.
        val redesignHeader = wide && isDesktop
        val sidebar = wide && !isDesktop
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = if (redesignHeader) 0.dp else topPadding)) {
            if (sidebar) {
                PersonIdentitySidebar(
                    person, initialProfilePhoto, avatarTransitionKey, sharedTransitionScope, animatedVisibilityScope,
                    Modifier.width(PERSON_DETAIL_WIDE_SIDEBAR_WIDTH).fillMaxHeight().testTag("actor_preview_wide")
                        .then(if (isDesktop) Modifier.background(Color.White.copy(alpha = 0.035f)) else Modifier),
                )
                Box(
                    Modifier.width(1.dp).fillMaxHeight().background(
                        if (isDesktop) RedesignColors.hairline else MaterialTheme.colorScheme.outline.copy(alpha = 0.30f),
                    ),
                )
            }
            Column(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                if (subview != null) {
                    paneState.SaveableStateProvider(subview.name) {
                        PersonExpandedContent(
                            person, subview, knownFor, padding,
                            profileHeader = when {
                                redesignHeader -> {
                                    { _ ->
                                        PersonCompactHeader(
                                            person, initialProfilePhoto, avatarTransitionKey,
                                            Modifier.padding(top = personRedesignTopInset()).testTag("actor_header_compact"),
                                        )
                                    }
                                }
                                !wide -> {
                                    { grid ->
                                        HeroSection(
                                            person, initialProfilePhoto, avatarTransitionKey, horizontalPadding = 0.dp,
                                            scrollOffset = {
                                                heroScrollOffset(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
                                            },
                                        )
                                    }
                                }
                                else -> null
                            },
                            controlsTopInset = controlsTopInset,
                            watchedKeys = watchedKeys,
                            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                            onOpenMeta = onOpenMeta,
                            onBack = onBack,
                        )
                    }
                } else {
                    paneState.SaveableStateProvider(if (wide) "wide-overview" else "compact-overview") {
                        PersonOverview(
                            person, knownFor, sections, today, list, wide, padding, initialProfilePhoto, avatarTransitionKey,
                            sharedTransitionScope, animatedVisibilityScope, watchedKeys, fullyWatchedSeriesKeys,
                            onOpenSubview, onOpenMeta,
                            header = if (redesignHeader) {
                                {
                                    PersonRedesignHeader(
                                        person, initialProfilePhoto, avatarTransitionKey, sharedTransitionScope, animatedVisibilityScope,
                                        Modifier.padding(horizontal = padding).padding(top = personRedesignTopInset(), bottom = PERSON_HEADER_BOTTOM)
                                            .testTag("actor_preview_wide"),
                                    )
                                }
                            } else null,
                        )
                    }
                }
            }
        }
    }
}

/** Desktop pages with at least this much room beside the sidebar show the person board. */
private val PersonBoardMinWidth = 1000.dp
private val PERSON_DETAIL_WIDE_LAYOUT_MIN_WIDTH = 900.dp
private val PERSON_DETAIL_WIDE_SIDEBAR_WIDTH = 392.dp
/**
 * Where the desktop back button sits. Under the merged top bar it starts below the bar: at 32dp
 * its upper half was inside the bar's hit area, so most clicks on the arrow did nothing.
 */
@Composable
private fun personBackButtonTop(): Dp =
    if (LocalDetailTopBarState.current != null) DesktopMergedTopBarHeight + 12.dp else 32.dp

/** Clears the 48dp desktop back button before the redesigned header (and its skeleton) starts. */
@Composable
private fun personRedesignTopInset(): Dp = personBackButtonTop() + 64.dp

/**
 * Tells the merged top bar when this page's content is under it, so the bar draws its surface.
 * Without it the bar stayed clear and the timeline's titles ran through its labels.
 */
@Composable
internal fun PersonTopBarScrollReport(isScrolled: () -> Boolean) {
    val topBarState = LocalDetailTopBarState.current ?: return
    val current by rememberUpdatedState(isScrolled)
    LaunchedEffect(topBarState) {
        snapshotFlow { current() }.collect { topBarState.scrolled = it }
    }
    DisposableEffect(topBarState) { onDispose { topBarState.scrolled = false } }
}
/** Wide-layout page padding (PersonDetailContent's `padding` when wide) and header bottom gap. */
private val PERSON_WIDE_PADDING = 40.dp
private val PERSON_HEADER_BOTTOM = 28.dp
private const val HERO_COLLAPSE_SCROLL_RANGE = 220
private fun heroScrollOffset(firstItem: Int, offset: Int): Int =
    if (firstItem > 0) HERO_COLLAPSE_SCROLL_RANGE else offset
private const val HAPTIC_TRIGGER_SCROLL_THRESHOLD_PX = 56

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun PersonOverview(
    person: PersonDetail,
    knownFor: List<MetaPreview>?,
    sections: List<Pair<PersonSubview, List<MetaPreview>>>,
    today: LocalDate,
    list: LazyListState,
    wide: Boolean,
    padding: Dp,
    fallbackProfilePhoto: String?,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onOpenSubview: (PersonSubview) -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    val career = remember(person) { person.career() }
    val careerTabs = remember(person) { careerTabs(person) }
    val careerCounts = remember(career) { career.mapValues { it.value.size } }
    // Saved with the overview, so Back from a title returns to the same tab.
    var careerTabName by rememberSaveable(person.tmdbId) { mutableStateOf<String?>(null) }
    val careerTab = careerTabs.firstOrNull { it.name == careerTabName } ?: careerTabs.firstOrNull()
    val timeline = remember(career, careerTab, today) {
        careerTab?.let { personActingTimeline(career.getValue(it), today).values.flatten() }.orEmpty()
    }
    PersonTopBarScrollReport { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag("actor_overview"),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            if (header != null) {
                item("actor-header") { header() }
            }
            if (!wide) {
                item("actor-hero") {
                    HeroSection(
                        person, fallbackProfilePhoto, avatarTransitionKey, sharedTransitionScope, animatedVisibilityScope,
                        scrollOffset = { heroScrollOffset(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) },
                    )
                }
            }
            if (knownFor == null || knownFor.isNotEmpty()) {
                item("shelf:KnownFor") {
                    Crossfade(knownFor, animationSpec = tween(320), label = "known_for") { knownFor ->
                    if (knownFor == null) {
                        // Keep this key at the top while the curated shelf loads. A prepended item
                        // would leave LazyColumn anchored to Movies after the response arrives.
                        // On desktop it reserves the row's height, so arriving data doesn't push the
                        // rows below down (that shift read as motion starting from the top right).
                        if (isDesktop) {
                            PersonRailPlaceholder(
                                stringResource(Res.string.person_known_for_shelf), padding,
                                Modifier.padding(top = if (wide) 0.dp else 24.dp),
                            )
                        } else Spacer(Modifier.height(1.dp))
                    } else {
                        DetailPosterRailSection(
                            title = stringResource(Res.string.person_known_for_shelf),
                            items = knownFor,
                            modifier = Modifier.padding(top = if (wide) 0.dp else 24.dp),
                            watchedKeys = watchedKeys,
                            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                            headerHorizontalPadding = padding,
                            onPosterClick = onOpenMeta,
                            onViewAllClick = { onOpenSubview(PersonSubview.KnownFor) },
                            viewAllPillSize = NuvioViewAllPillSize.Compact,
                        )
                    }
                    }
                }
            }
            items(sections, key = { "shelf:${it.first.name}" }) { (section, credits) ->
                DetailPosterRailSection(
                    title = stringResource(section.titleResource),
                    items = credits,
                    // Desktop shows a Known For placeholder while it loads, so the first row keeps its gap
                    // throughout; otherwise the gap appearing on load pushed every row down 24dp.
                    modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = tween(260))
                        .padding(top = if (wide && !(knownFor == null && isDesktop) && knownFor.isNullOrEmpty() && section == sections.first().first) 0.dp else 24.dp),
                    watchedKeys = watchedKeys,
                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    headerHorizontalPadding = padding,
                    onPosterClick = onOpenMeta,
                    onViewAllClick = { onOpenSubview(section) },
                    viewAllPillSize = NuvioViewAllPillSize.Compact,
                )
            }
            personCareerTimeline(
                tabs = careerTabs,
                selected = careerTab,
                counts = careerCounts,
                credits = timeline,
                today = today,
                padding = padding,
                notBeforeYear = person.careerFloorYear(),
                // The wide desktop page passes its redesigned header; other layouts keep their row style.
                redesign = header != null,
                watchedKeys = watchedKeys,
                fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                onSelect = { careerTabName = it.name },
                onOpenMeta = onOpenMeta,
            )
        }
        NuvioDesktopVerticalScrollbar(
            state = list,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 8.dp, horizontal = 4.dp),
        )
    }
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun PersonIdentitySidebar(
    person: PersonDetail,
    fallbackProfilePhoto: String?,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val avatarUrl = person.profilePhoto?.takeIf { it.isNotBlank() } ?: fallbackProfilePhoto
    val platformContext = LocalPlatformContext.current
    val avatarRequest = if (!avatarUrl.isNullOrBlank()) {
        remember(platformContext, avatarUrl, avatarTransitionKey) {
            ImageRequest.Builder(platformContext)
                .data(avatarUrl)
                .memoryCacheKey(avatarTransitionKey)
                .placeholderMemoryCacheKey(avatarTransitionKey)
                .diskCacheKey(avatarUrl)
                .build()
        }
    } else {
        null
    }
    val avatarSharedElementModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(key = avatarTransitionKey),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }
    val credits = remember(person.movieCredits, person.tvCredits) {
        (person.movieCredits + person.tvCredits).distinctBy { it.id }
    }
    val creditSummary = creditSummaryText(remember(credits) { buildCreditSummary(credits, person.careerFloorYear()) })
    val scrollState = rememberScrollState()

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    start = 40.dp,
                    end = 36.dp,
                    top = if (isDesktop) 72.dp else 40.dp,
                    bottom = 42.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Box(
                modifier = Modifier.size(162.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                )
                Box(
                    modifier = Modifier
                        .then(avatarSharedElementModifier)
                        .size(148.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.40f), CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarRequest ?: avatarUrl,
                            contentDescription = person.name,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Text(
                            text = person.name.initials(),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Desktop uses PersonRedesignHeader instead of this side pane; this is the tablet layout.
            run {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        lineHeight = 34.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                person.birthday?.let { birthday ->
                    PersonSidebarFact(
                        label = stringResource(Res.string.person_detail_born),
                        value = personBirthLine(birthday = birthday, deathday = person.deathday),
                    )
                }
                person.placeOfBirth?.takeIf { it.isNotBlank() }?.let { place ->
                    PersonSidebarFact(label = stringResource(Res.string.person_detail_place_of_birth), value = place)
                }
                if (creditSummary.isNotBlank()) {
                    PersonSidebarFact(label = stringResource(Res.string.person_detail_credits), value = creditSummary)
                }
            }
            }

            person.biography?.takeIf { it.isNotBlank() }?.let { biography ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SidebarLabel(text = stringResource(Res.string.person_detail_biography))
                    ExpandableDescription(
                        text = biography,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        collapsedMaxLines = 12,
                    )
                }
            }
        }
        NuvioDesktopVerticalScrollbar(
            state = scrollState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(vertical = 8.dp, horizontal = 4.dp),
        )
    }
}

@Composable
private fun PersonSidebarFact(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SidebarLabel(text = label)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.0.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun HeroSection(
    person: PersonDetail,
    fallbackProfilePhoto: String? = null,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    horizontalPadding: Dp = 20.dp,
    scrollOffset: () -> Int,
) {
    val offset = scrollOffset()
    val collapseProgress = (offset.toFloat() / HERO_COLLAPSE_SCROLL_RANGE).coerceIn(0f, 1f)
    val haptic = LocalHapticFeedback.current
    var hapticPlayed by rememberSaveable(person.tmdbId) { mutableStateOf(false) }
    val shouldPlay = offset >= HAPTIC_TRIGGER_SCROLL_THRESHOLD_PX
    LaunchedEffect(shouldPlay) {
        if (shouldPlay && !hapticPlayed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            hapticPlayed = true
        }
    }
    val avatarSize = lerp(140.dp, 72.dp, collapseProgress)
    val heroScale = 1f - (collapseProgress * 0.12f)
    val heroAlpha = 1f - (collapseProgress * 0.35f)
    val avatarUrl = person.profilePhoto?.takeIf { it.isNotBlank() } ?: fallbackProfilePhoto
    val avatarCacheKey = avatarTransitionKey
    val platformContext = LocalPlatformContext.current
    val avatarRequest = if (!avatarUrl.isNullOrBlank()) {
        remember(platformContext, avatarUrl, avatarCacheKey) {
            ImageRequest.Builder(platformContext)
                .data(avatarUrl)
                .memoryCacheKey(avatarCacheKey)
                .placeholderMemoryCacheKey(avatarCacheKey)
                .diskCacheKey(avatarUrl)
                .build()
        }
    } else {
        null
    }
    val avatarSharedElementModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(
                    key = avatarTransitionKey,
                ),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .graphicsLayer {
                scaleX = heroScale
                scaleY = heroScale
                alpha = heroAlpha
                translationY = -(collapseProgress * 40f)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Profile Photo
        Box(
            modifier = Modifier
                .then(avatarSharedElementModifier)
                .size(avatarSize)
                .testTag("actor_profile_photo")
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarRequest ?: avatarUrl,
                    contentDescription = person.name,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    text = person.name.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Name
        Text(
            text = person.name,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Personal info
        val infoItems = buildList {
            person.birthday?.let { bday ->
                val age = calculateAge(bday, person.deathday)
                val ageStr = if (age != null) stringResource(Res.string.person_age, age) else ""
                val bdayDisplay = formatDateForDisplay(bday) ?: bday
                val deathDisplay = person.deathday?.let { formatDateForDisplay(it) ?: it }
                val line = if (deathDisplay != null) {
                    buildString {
                        append(stringResource(Res.string.person_born, bdayDisplay, ""))
                        append(" — ")
                        append(stringResource(Res.string.person_died, deathDisplay))
                        append(ageStr)
                    }
                } else {
                    stringResource(Res.string.person_born, bdayDisplay, ageStr)
                }
                add(line)
            }
            person.placeOfBirth?.let { add(it) }
            person.knownFor?.let { add(stringResource(Res.string.person_known_for, it)) }
        }
        if (infoItems.isNotEmpty()) {
            infoItems.forEach { info ->
                Text(
                    text = info,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        }

        // Biography
        person.biography?.let { bio ->
            Spacer(modifier = Modifier.height(12.dp))
            ExpandableDescription(
                text = bio,
                style = MaterialTheme.typography.bodyMedium.copy(
                    lineHeight = 20.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                collapsedMaxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ─── Loading / Error States ───

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun PersonDetailSkeleton(
    personId: Int,
    personName: String,
    profilePhoto: String? = null,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val posterCardStyle = rememberPosterCardStyleUiState()
    val isLandscapeShelfMode = posterCardStyle.catalogLandscapeModeEnabled
    val skeletonPosterWidth = if (isLandscapeShelfMode) {
        landscapePosterWidth(posterCardStyle.widthDp)
    } else {
        posterCardStyle.widthDp.dp
    }
    val skeletonPosterHeight = if (isLandscapeShelfMode) {
        landscapePosterHeightForWidth(skeletonPosterWidth)
    } else {
        posterCardStyle.heightDp.dp
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val avatarCacheKey = avatarTransitionKey
    val platformContext = LocalPlatformContext.current
    val avatarRequest = if (!profilePhoto.isNullOrBlank()) {
        remember(platformContext, profilePhoto, avatarCacheKey) {
            ImageRequest.Builder(platformContext)
                .data(profilePhoto)
                .memoryCacheKey(avatarCacheKey)
                .placeholderMemoryCacheKey(avatarCacheKey)
                .diskCacheKey(profilePhoto)
                .build()
        }
    } else {
        null
    }
    val accentGradient = remember(accentColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to accentColor.copy(alpha = 0.18f),
                0.15f to accentColor.copy(alpha = 0.10f),
                0.30f to accentColor.copy(alpha = 0.04f),
                0.50f to Color.Transparent,
            ),
        )
    }
    val avatarSharedElementModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(
                    key = avatarTransitionKey,
                ),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isDesktop) Modifier else Modifier.background(MaterialTheme.colorScheme.background)),
    ) {
        if (!isDesktop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accentGradient),
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (maxWidth >= PERSON_DETAIL_WIDE_LAYOUT_MIN_WIDTH && isDesktop) {
                // Mirrors PersonRedesignHeader so loading → content is a crossfade, not a re-layout.
                DesktopPersonDetailSkeleton(
                    personName = personName,
                    avatarRequest = avatarRequest ?: profilePhoto,
                )
            } else if (maxWidth >= PERSON_DETAIL_WIDE_LAYOUT_MIN_WIDTH) {
                WidePersonDetailSkeleton(
                    personName = personName,
                    profilePhoto = profilePhoto,
                    avatarRequest = avatarRequest,
                    avatarSharedElementModifier = avatarSharedElementModifier,
                    skeletonPosterWidth = skeletonPosterWidth,
                    skeletonPosterHeight = skeletonPosterHeight,
                    skeletonPosterCornerRadius = posterCardStyle.cornerRadiusDp.dp,
                    showPosterLabels = !isLandscapeShelfMode && !posterCardStyle.hideLabelsEnabled,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .then(avatarSharedElementModifier)
                                .size(140.dp)
                                .skeleton(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!profilePhoto.isNullOrBlank()) {
                                AsyncImage(
                                    model = avatarRequest ?: profilePhoto,
                                    contentDescription = personName,
                                    modifier = Modifier.matchParentSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Text(
                                    text = personName.firstOrNull()?.uppercase() ?: "?",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = personName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        SkeletonLine(
                            widthFraction = 0.58f,
                            height = 14.dp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SkeletonLine(
                            widthFraction = 0.42f,
                            height = 14.dp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SkeletonLine(
                            widthFraction = 0.34f,
                            height = 14.dp,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        listOf(1.0f, 0.96f, 0.92f, 0.98f, 0.88f, 0.94f, 0.82f, 0.74f).forEachIndexed { index, widthFraction ->
                            SkeletonLine(
                                widthFraction = widthFraction,
                                height = 16.dp,
                            )
                            if (index != 7) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(120.dp)
                                .height(18.dp)
                                .skeleton(RoundedCornerShape(4.dp)),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SkeletonPosterRow(
                        width = skeletonPosterWidth,
                        height = skeletonPosterHeight,
                        cornerRadius = posterCardStyle.cornerRadiusDp.dp,
                        horizontalPadding = 20.dp,
                        showLabels = !isLandscapeShelfMode && !posterCardStyle.hideLabelsEnabled,
                    )

                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable
private fun WidePersonDetailSkeleton(
    personName: String,
    profilePhoto: String?,
    avatarRequest: ImageRequest?,
    avatarSharedElementModifier: Modifier,
    skeletonPosterWidth: Dp,
    skeletonPosterHeight: Dp,
    skeletonPosterCornerRadius: Dp,
    showPosterLabels: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 34.dp),
    ) {
        Column(
            modifier = Modifier
                .width(PERSON_DETAIL_WIDE_SIDEBAR_WIDTH)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 40.dp, end = 36.dp, top = 40.dp, bottom = 42.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Box(
                modifier = Modifier.size(162.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                )
                Box(
                    modifier = Modifier
                        .then(avatarSharedElementModifier)
                        .size(148.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.40f), CircleShape)
                        .skeleton(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!profilePhoto.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarRequest ?: profilePhoto,
                            contentDescription = personName,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Text(
                            text = personName.initials(),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = personName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 34.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                repeat(3) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SkeletonLine(widthFraction = 0.34f, height = 10.dp)
                        SkeletonLine(widthFraction = if (it == 1) 0.88f else 0.58f, height = 14.dp)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonLine(
                    widthFraction = 0.32f,
                    height = 10.dp,
                )
                listOf(0.96f, 1f, 0.92f, 0.98f, 0.84f, 0.90f).forEach { widthFraction ->
                    SkeletonLine(widthFraction = widthFraction, height = 16.dp)
                }
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 40.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(34.dp),
        ) {
            repeat(3) {
                WideSkeletonPosterRail(
                    skeletonPosterWidth = skeletonPosterWidth,
                    skeletonPosterHeight = skeletonPosterHeight,
                    skeletonPosterCornerRadius = skeletonPosterCornerRadius,
                    showPosterLabels = showPosterLabels,
                )
            }
        }
    }
}

@Composable
private fun WideSkeletonPosterRail(
    skeletonPosterWidth: Dp,
    skeletonPosterHeight: Dp,
    skeletonPosterCornerRadius: Dp,
    showPosterLabels: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(18.dp)
                .skeleton(RoundedCornerShape(4.dp)),
        )

        SkeletonPosterRow(
            width = skeletonPosterWidth,
            height = skeletonPosterHeight,
            cornerRadius = skeletonPosterCornerRadius,
            showLabels = showPosterLabels,
        )
    }
}

@Composable
private fun SkeletonLine(
    widthFraction: Float,
    height: Dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .skeleton(RoundedCornerShape(4.dp)),
    )
}

@Composable
private fun PersonDetailError(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(Res.string.person_something_wrong),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(stringResource(Res.string.action_retry))
            }
        }
    }
}

// ─── Utility ───

private fun String.initials(): String {
    val parts = trim()
        .split(" ")
        .filter { it.isNotBlank() }
    return parts
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercase() }
        .joinToString("")
        .ifBlank { firstOrNull()?.uppercase() ?: "?" }
}

/** "38 titles · since 1953": how many titles, and the first year at or after [notBeforeYear]. */
internal data class CreditSummary(val titles: Int, val sinceYear: Int?)

internal fun buildCreditSummary(credits: List<MetaPreview>, notBeforeYear: Int? = null): CreditSummary? {
    if (credits.isEmpty()) return null
    val firstYear = credits
        .mapNotNull { it.rawReleaseDate?.take(4)?.toIntOrNull() }
        .filter { notBeforeYear == null || it >= notBeforeYear }
        .minOrNull()
    return CreditSummary(credits.size, firstYear)
}

@Composable
private fun creditSummaryText(summary: CreditSummary?): String {
    summary ?: return ""
    val titles = pluralStringResource(Res.plurals.person_credit_summary_titles, summary.titles, summary.titles)
    return summary.sinceYear?.let { stringResource(Res.string.person_credit_summary_since, titles, it.toString()) } ?: titles
}

@Composable
private fun personBirthLine(birthday: String, deathday: String?): String {
    val birthdayDisplay = formatDateForDisplay(birthday) ?: birthday
    val deathDisplay = deathday?.let { formatDateForDisplay(it) ?: it }
    val age = calculateAge(birthday, deathday)
    return listOfNotNull(
        birthdayDisplay,
        deathDisplay?.let { stringResource(Res.string.person_birth_line_died, it) },
        age?.let { pluralStringResource(Res.plurals.person_birth_line_age, it, it) },
    ).joinToString(" · ")
}

internal fun calculateAge(birthday: String, deathday: String?): Int? {
    val birthParts = birthday.split("-").mapNotNull { it.toIntOrNull() }
    if (birthParts.size < 3) return null
    val birthYear = birthParts[0]
    val birthMonth = birthParts[1]
    val birthDay = birthParts[2]

    val endParts = deathday?.split("-")?.mapNotNull { it.toIntOrNull() }
    // Use a rough current date approximation for KMP compatibility
    val endYear: Int
    val endMonth: Int
    val endDay: Int
    if (endParts != null && endParts.size >= 3) {
        endYear = endParts[0]
        endMonth = endParts[1]
        endDay = endParts[2]
    } else {
        // Today, from the app's date provider (a hard-coded date here made every age drift).
        val today = CurrentDateProvider.todayIsoDate().split("-").mapNotNull { it.toIntOrNull() }
        if (today.size < 3) return null
        endYear = today[0]
        endMonth = today[1]
        endDay = today[2]
    }

    var age = endYear - birthYear
    if (endMonth < birthMonth || (endMonth == birthMonth && endDay < birthDay)) {
        age--
    }
    return age.takeIf { it >= 0 }
}

/** Birth and death dates use the same locale-aware format as release dates ("12 September 1990"). */
internal fun formatDateForDisplay(date: String): String? {
    val parts = date.split("-").mapNotNull { it.toIntOrNull() }
    if (parts.size < 3 || parts[1] !in 1..12) return null
    return formatReleaseDateForDisplay(date).takeIf { it != date }
}


/**
 * Backdrop art for the person page: the banner of their most popular credit, leaving out series they
 * only guested in or appeared in as themselves (a Family Guy voice spot once outranked Euphoria for
 * Sydney Sweeney). Falls back to every credit when nothing else has a banner.
 */
internal fun personBackdropArt(person: PersonDetail): String? {
    val guest = personGuestSeriesKeys(person.actingCredits)
    val art = (person.movieCredits + person.tvCredits).filter { !it.banner.isNullOrBlank() }
    return art.filter { it.stableKey() !in guest }.ifEmpty { art }
        .maxByOrNull { it.popularity ?: -1.0 }
        ?.banner
        ?.let(::personBackdropFullSize)
}

/**
 * Credit banners are fetched at TMDB's w780 for cards; stretched across the person board's
 * full-width hero they looked soft. The hero asks for w1280, as Details does on desktop.
 */
internal fun personBackdropFullSize(url: String): String = url.replace("/t/p/w780/", "/t/p/w1280/")

@Composable
private fun PersonAvatarImage(person: PersonDetail, fallbackProfilePhoto: String?, avatarTransitionKey: String, modifier: Modifier) {
    val avatarUrl = person.profilePhoto?.takeIf { it.isNotBlank() } ?: fallbackProfilePhoto
    val platformContext = LocalPlatformContext.current
    val request = avatarUrl?.takeIf { it.isNotBlank() }?.let { url ->
        remember(platformContext, url, avatarTransitionKey) {
            ImageRequest.Builder(platformContext).data(url).memoryCacheKey(avatarTransitionKey)
                .placeholderMemoryCacheKey(avatarTransitionKey).diskCacheKey(url).build()
        }
    }
    Box(
        modifier.clip(PersonPortraitShape).background(Color(0xFF24262B)).border(1.dp, Color.White.copy(alpha = 0.16f), PersonPortraitShape),
        contentAlignment = Alignment.Center,
    ) {
        if (request != null) {
            AsyncImage(model = request, contentDescription = person.name, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            Text(person.name.initials(), style = redesignText(28.sp, FontWeight.Bold, RedesignColors.textSecondary))
        }
    }
}

/** Desktop redesign header for a loaded person. Shares [PersonHeaderLayout] with the skeleton. */
@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun PersonRedesignHeader(
    person: PersonDetail,
    fallbackProfilePhoto: String?,
    avatarTransitionKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val credits = remember(person.movieCredits, person.tvCredits) { (person.movieCredits + person.tvCredits).distinctBy { it.id } }
    val creditSummary = creditSummaryText(remember(credits) { buildCreditSummary(credits, person.careerFloorYear()) })
    PersonHeaderLayout(
        name = person.name,
        eyebrow = person.knownFor?.takeIf { it.isNotBlank() },
        pills = listOfNotNull(
            person.birthday?.let { personBirthLine(birthday = it, deathday = person.deathday) },
            person.placeOfBirth?.takeIf { it.isNotBlank() },
            creditSummary.takeIf { it.isNotBlank() },
        ),
        biography = person.biography?.takeIf { it.isNotBlank() },
        loading = false,
        avatar = { avatarModifier ->
            // No shared-element flight: the avatar moves with the content layer, like hero text.
            PersonAvatarImage(person, fallbackProfilePhoto, avatarTransitionKey, avatarModifier)
        },
        modifier = modifier,
    )
}

/** Real lengths for skeleton pills, so placeholders take the same width and height as typical data. */
private val PersonSkeletonPills = listOf("Oct 3, 1967 · 58 years", "Gentilly, Québec, Canada", "38 titles · since 1953")

/**
 * The one layout for the desktop person header, loaded or loading. Every slot keeps the same size in
 * both states and the bio area always reserves four lines plus "Show more", so the skeleton → content
 * crossfade never moves the rows below (the redesign's no-shift rule).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonHeaderLayout(
    name: String,
    eyebrow: String?,
    pills: List<String>,
    biography: String?,
    loading: Boolean,
    avatar: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(999.dp)
    val density = LocalDensity.current
    val bioStyle = redesignText(15.sp, color = RedesignColors.textSecondary, lineHeight = 23.sp)
    val bioReserve = with(density) { (bioStyle.lineHeight * PERSON_BIO_LINES).toDp() } + PERSON_BIO_SHOW_MORE_HEIGHT
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A 2:3 portrait, like the cast tiles on Details: the redesign has no round avatars.
            avatar(Modifier.size(width = 120.dp, height = 180.dp))
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Always present (blank when unknown) so the name never moves.
                    PersonSkeletonSlot(loading, pill) {
                        Text(
                            (eyebrow ?: if (loading) "DIRECTING" else " ").uppercase(),
                            style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textSecondary, letterSpacing = 0.08.em),
                        )
                    }
                    Text(
                        name,
                        style = redesignText(40.sp, FontWeight.ExtraBold, lineHeight = 44.8.sp, letterSpacing = RedesignTightTracking),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shown = when {
                        loading -> PersonSkeletonPills
                        pills.isEmpty() -> listOf(" ")
                        else -> pills
                    }
                    shown.forEach { text ->
                        PersonSkeletonSlot(loading, pill) {
                            Text(
                                text,
                                style = redesignText(12.sp, FontWeight.Medium, RedesignColors.textSecondary),
                                modifier = Modifier.clip(pill)
                                    .then(if (loading || pills.isEmpty()) Modifier else Modifier.background(RedesignColors.fill).border(1.dp, RedesignColors.hairline, pill))
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                // Placeholder: favouriting people isn't built yet, so the button intentionally does nothing.
                Row(
                    Modifier.clip(pill).background(RedesignColors.fillStrong)
                        .border(1.dp, RedesignColors.hairline, pill)
                        .clickable(enabled = !loading, role = Role.Button) {}
                        .then(if (loading) Modifier else Modifier.testTag("person_favorite"))
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = RedesignColors.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(Res.string.person_favorite), style = redesignText(14.sp, FontWeight.SemiBold))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.widthIn(max = 860.dp).fillMaxWidth().heightIn(min = bioReserve)) {
            when {
                loading -> Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 4.dp)) {
                    listOf(1f, 0.96f, 0.62f).forEach { fraction ->
                        Box(Modifier.fillMaxWidth(fraction).height(14.dp).skeleton())
                    }
                }
                biography != null -> ExpandableDescription(
                    text = biography,
                    style = bioStyle,
                    color = RedesignColors.textSecondary,
                    collapsedMaxLines = PERSON_BIO_LINES,
                )
            }
        }
    }
}

/** While loading, shows a shimmer the exact size of [content] (rendered invisibly to measure it). */
@Composable
private fun PersonSkeletonSlot(loading: Boolean, shape: Shape, content: @Composable () -> Unit) {
    if (!loading) {
        content()
        return
    }
    Box(Modifier.skeleton(shape)) {
        Box(Modifier.graphicsLayer { alpha = 0f }) { content() }
    }
}

private const val PERSON_BIO_LINES = 4
/** Height of ExpandableDescription's "Show more" row below the collapsed text. */
private val PERSON_BIO_SHOW_MORE_HEIGHT = 34.dp

/**
 * A loading row that is the real rail (title, View-all pill, poster sizes, hover inset) with blank,
 * inert cards, so the loaded row replaces it without any size or position change.
 */
@Composable
private fun PersonRailPlaceholder(title: String, horizontalPadding: Dp, modifier: Modifier = Modifier) {
    val blanks = remember {
        List(10) { index -> MetaPreview(id = "person-rail-placeholder:$index", type = "placeholder", name = " ", releaseInfo = " ") }
    }
    Box(modifier.fillMaxWidth()) {
        DetailPosterRailSection(
            title = title,
            items = blanks,
            watchedKeys = emptySet(),
            headerHorizontalPadding = horizontalPadding,
            onViewAllClick = {},
            viewAllPillSize = NuvioViewAllPillSize.Compact,
        )
        // Blank cards and the pill are not interactive (no hover previews, no View all).
        Box(Modifier.matchParentSize().nuvioConsumePointerEvents())
    }
}

/** Compact identity above a "View all" grid on desktop. */
@Composable
private fun PersonCompactHeader(person: PersonDetail, fallbackProfilePhoto: String?, avatarTransitionKey: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        PersonAvatarImage(person, fallbackProfilePhoto, avatarTransitionKey, Modifier.size(width = 40.dp, height = 60.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            person.knownFor?.takeIf { it.isNotBlank() }?.let {
                Text(it.uppercase(), style = redesignText(11.sp, FontWeight.SemiBold, RedesignColors.textSecondary, letterSpacing = 0.08.em))
            }
            Text(person.name, style = redesignText(22.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
private fun DesktopPersonDetailSkeleton(
    personName: String,
    avatarRequest: Any?,
) {
    // Same structure, paddings and components as the loaded overview (PersonOverview + header), so
    // loading → content is a pure crossfade with nothing moving.
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        PersonHeaderLayout(
            name = personName,
            eyebrow = null,
            pills = emptyList(),
            biography = null,
            loading = true,
            avatar = { avatarModifier ->
                Box(avatarModifier.clip(PersonPortraitShape).skeleton(PersonPortraitShape), contentAlignment = Alignment.Center) {
                    if (avatarRequest != null) {
                        AsyncImage(model = avatarRequest, contentDescription = personName, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    }
                }
            },
            modifier = Modifier.padding(horizontal = PERSON_WIDE_PADDING).padding(top = personRedesignTopInset(), bottom = PERSON_HEADER_BOTTOM),
        )
        PersonRailPlaceholder(stringResource(Res.string.person_known_for_shelf), PERSON_WIDE_PADDING)
        PersonRailPlaceholder(stringResource(PersonSubview.Movies.titleResource), PERSON_WIDE_PADDING, Modifier.padding(top = 24.dp))
    }
}

/** The person's portrait on the redesigned page: the cast tiles' 2:3 shape and corners. */
private val PersonPortraitShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
