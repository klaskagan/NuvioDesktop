package com.nuvio.app.features.settings.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.AppScreenTab
import com.nuvio.app.core.ui.LocalNuvioNavBarScrollState
import com.nuvio.app.core.ui.LocalBackdropFocusController
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillGroup
import com.nuvio.app.core.ui.RedesignTileShape
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.redesignText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_redesign_back_to
import nuvio.composeapp.generated.resources.settings_redesign_hide_preview
import nuvio.composeapp.generated.resources.settings_redesign_live_preview
import nuvio.composeapp.generated.resources.settings_redesign_on_this_page
import nuvio.composeapp.generated.resources.settings_redesign_show_preview
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.navigation.excludeFromHistoryGestures

/** One section of a [DesktopSettingsPageLayout]: a title above a frosted group of rows. */
internal class DesktopSettingsSection(
    val key: String,
    val title: String,
    val description: String? = null,
    /** False draws [content] as is, without the frosted row group (an editor that brings its own list). */
    val grouped: Boolean = true,
    val content: @Composable ColumnScope.() -> Unit,
)

/** At this window width and wider the page has two columns (design doc "Window sizes"). */
internal val SettingsTwoColumnMinWindowWidth = 1240.dp
internal val SettingsColumnWidth = 640.dp
internal val SettingsNarrowColumnMaxWidth = 720.dp
internal val SettingsRightColumnWidth = 340.dp
internal val SettingsWidePreviewHeight = 270.dp
/** On wide windows the right column grows left into the free space, up to this. */
internal val SettingsRightColumnMaxWidth = 560.dp
internal val SettingsPreviewStripHeight = 200.dp
private val ColumnStartPadding = 36.dp
private val ColumnEndPadding = 40.dp
private val ColumnGap = 24.dp
private val ScrollFade = 24.dp
/** How long a landed row keeps its focus token: the scroll into view plus the 1.2 s flash. */
private const val RowFocusHoldMillis = 3_000L

/**
 * The desktop Settings page layout (design doc "Pages", generator `apage()`), shared by every
 * redesigned page. Two columns at a [SettingsTwoColumnMinWindowWidth] window: a 640 dp settings
 * column and a 340 dp right column holding a sticky "On this page" list (scroll-spy, clickable)
 * and, on pages that change a look, the sticky [preview]. Below it, one column of up to 720 dp:
 * the preview becomes a collapsible 200 dp strip under the description and section pills replace
 * "On this page".
 *
 * Content scrolls inside a viewport that starts under the top bar and fades out over its top
 * 24 dp once scrolled. It never passes under or over the bar, so the page reports no scroll to it.
 * The title block scrolls away with the content.
 */
@Composable
internal fun DesktopSettingsPageLayout(
    eyebrow: String,
    title: String,
    description: String,
    sections: List<DesktopSettingsSection>,
    topInset: Dp,
    modifier: Modifier = Modifier,
    preview: (@Composable (height: Dp) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    scrollToTopRequests: Flow<Unit> = emptyFlow(),
    belowDescription: (@Composable () -> Unit)? = null,
    /**
     * Today's lazy page body (Debrid), appended after [sections] in the settings column and drawn
     * with the redesign's rows ([com.nuvio.app.features.settings.LocalSettingsRedesignRows]).
     */
    legacyItems: (LazyListScope.() -> Unit)? = null,
) = RedesignTypography {
    SettingsPageChromeEffects()
    // Strings for lazy items are resolved here: lazy items compose inside scroll handling, where a
    // first blocking resource load never finishes (DesktopSubtitlesSettingsPageTest hung on it).
    val backDescription = stringResource(Res.string.settings_redesign_back_to, eyebrow)
    val livePreviewLabel = stringResource(Res.string.settings_redesign_live_preview)
    val showPreview = stringResource(Res.string.settings_redesign_show_preview)
    val hidePreview = stringResource(Res.string.settings_redesign_hide_preview)
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    BoxWithConstraints(modifier.fillMaxSize().testTag("settings_page_layout")) {
        val windowWidth = if (windowWidthPx > 0) with(density) { windowWidthPx.toDp() } else maxWidth
        val wide = windowWidth >= SettingsTwoColumnMinWindowWidth
        val columnWidth = settingsColumnWidth(wide, maxWidth)
        // The settings column stays put. The right column takes the space beside it (340 to 560 dp)
        // and the preview keeps its 340 x 270 proportions at that width.
        val rightWidth = (maxWidth - ColumnStartPadding - columnWidth - ColumnGap - ColumnEndPadding)
            .coerceIn(SettingsRightColumnWidth, SettingsRightColumnMaxWidth)

        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        LaunchedEffect(scrollToTopRequests) {
            scrollToTopRequests.collect { listState.animateScrollToItem(0) }
        }
        val leadingItems = 1 + (if (!wide && preview != null) 1 else 0) + (if (!wide && sections.size >= 2) 1 else 0) +
            (if (belowDescription != null) 1 else 0)
        val thresholdPx = with(density) { 96.dp.toPx() }
        val spySection by remember(leadingItems, sections.size) {
            derivedStateOf {
                val info = listState.layoutInfo
                if (sections.isEmpty()) return@derivedStateOf 0
                if (!listState.canScrollForward && listState.canScrollBackward) return@derivedStateOf sections.lastIndex
                var active = 0
                val firstVisible = listState.firstVisibleItemIndex
                for (i in sections.indices) {
                    val index = leadingItems + i
                    val visible = info.visibleItemsInfo.firstOrNull { it.index == index }
                    if (index < firstVisible || (visible != null && visible.offset <= thresholdPx)) active = i
                }
                active
            }
        }
        // A clicked section stays highlighted while the list rests where the click scrolled it,
        // even when a short last section can't reach the top.
        var clicked by remember { mutableStateOf<Pair<Int, Pair<Int, Int>>?>(null) }
        val activeSection by remember(leadingItems) {
            derivedStateOf {
                val pinned = clicked
                val position = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                if (pinned != null && pinned.second == position) pinned.first else spySection
            }
        }
        val goToSection: (Int) -> Unit = { i ->
            scope.launch {
                clicked = null
                listState.animateScrollToItem(leadingItems + i)
                clicked = i to (listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset)
            }
        }
        var stripOpen by rememberSaveable { mutableStateOf(true) }

        // A Settings search or ⌘K hit for this page lands on its row (DesktopSettingsRowFocus).
        val shownPage = LocalDesktopSettingsShownPage.current
        var rowFocus by remember { mutableStateOf<SettingsRowFocusToken?>(null) }
        var rowFocusSection by remember { mutableStateOf(-1) }
        val currentSections by rememberUpdatedState(sections)
        val currentLeadingItems by rememberUpdatedState(leadingItems)
        LaunchedEffect(shownPage) {
            val page = shownPage?.desktopCanonicalPage() ?: return@LaunchedEffect
            DesktopSettingsRowFocus.pending.filterNotNull().filter { it.page == page }.collectLatest { request ->
                DesktopSettingsRowFocus.consume(request)
                if (!request.fresh) return@collectLatest
                rowFocus = null
                // Wait for layout: before it the list reports no items and a scroll lands at the top
                // (the rail's auto-scroll did, see the skill's "Lazy-list effects must wait for layout").
                snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
                val section = currentSections.indexOfFirst { it.title.trim().equals(request.section, ignoreCase = true) }
                if (section >= 0) {
                    clicked = null
                    listState.animateScrollToItem(currentLeadingItems + section)
                }
                // No matching section: a row already composed can still land, else the page just stays open.
                rowFocusSection = section
                rowFocus = SettingsRowFocusToken(request.row)
                delay(RowFocusHoldMillis)
                rowFocus = null
            }
        }

        Box(Modifier.fillMaxSize().padding(top = topInset + 4.dp).settingsScrollFade(listState)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("settings_page_list"),
                contentPadding = PaddingValues(start = ColumnStartPadding, top = 8.dp, bottom = 56.dp),
            ) {
                item(key = "title") {
                    SettingsTitleBlock(eyebrow, title, description, onBack, backDescription, Modifier.width(columnWidth))
                }
                if (belowDescription != null) {
                    item(key = "below_description") { Box(Modifier.width(columnWidth)) { belowDescription() } }
                }
                if (!wide && preview != null) {
                    item(key = "preview_strip") {
                        SettingsPreviewStrip(stripOpen, { stripOpen = !stripOpen }, livePreviewLabel, if (stripOpen) hidePreview else showPreview, Modifier.width(columnWidth).padding(top = 16.dp)) {
                            preview(SettingsPreviewStripHeight)
                        }
                    }
                }
                if (!wide && sections.size >= 2) {
                    item(key = "pills") {
                        val pillScroll = rememberScrollState()
                        Row(Modifier.width(columnWidth).padding(top = 14.dp).excludeFromHistoryGestures(pillScroll).horizontalScroll(pillScroll)) {
                            RedesignPillGroup(
                                options = sections.indices.toList(),
                                selected = activeSection,
                                label = { sections[it].title },
                                onSelect = goToSection,
                                optionTag = { "settings_pill_${sections[it].key}" },
                            )
                        }
                    }
                }
                sections.forEachIndexed { index, section ->
                    item(key = "section_${section.key}") {
                        Column(Modifier.width(columnWidth).testTag("settings_section_${section.key}")) {
                            Text(
                                section.title,
                                style = redesignText(13.sp, FontWeight.SemiBold, RedesignColors.textSecondary),
                                modifier = Modifier.padding(start = 4.dp, top = if (index == 0) 20.dp else 22.dp, bottom = if (section.description == null) 8.dp else 2.dp),
                            )
                            if (section.description != null) {
                                Text(
                                    section.description,
                                    style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp),
                                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                )
                            }
                            val focus = rowFocus?.takeIf { rowFocusSection < 0 || rowFocusSection == index }
                            CompositionLocalProvider(LocalSettingsRowFocus provides focus) {
                                if (section.grouped) SettingsRowGroup(content = section.content) else Column(content = section.content)
                            }
                        }
                    }
                }
                if (legacyItems != null) BridgedLazyListScope(this, columnWidth, rowFocus?.takeIf { rowFocusSection < 0 }).legacyItems()
            }
            NuvioDesktopVerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(bottom = 8.dp, end = 4.dp),
            )
        }

        AnimatedVisibility(
            visible = wide,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = topInset + 12.dp, end = ColumnEndPadding),
        ) {
            Column(Modifier.width(rightWidth).testTag("settings_right_column")) {
                if (sections.size >= 2) {
                    SettingsOnThisPage(sections, activeSection, goToSection)
                    Spacer(Modifier.height(22.dp))
                }
                if (preview != null) {
                    SettingsEyebrow(stringResource(Res.string.settings_redesign_live_preview), Modifier.padding(bottom = 10.dp))
                    preview(SettingsWidePreviewHeight * (rightWidth / SettingsRightColumnWidth))
                }
            }
        }
    }
}

@Composable
internal fun SettingsEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(text, style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textMuted, letterSpacing = 0.02.em), modifier = modifier)
}

@Composable
private fun SettingsTitleBlock(eyebrow: String, title: String, description: String, onBack: (() -> Unit)?, backDescription: String, modifier: Modifier) {
    Column(modifier) {
        if (onBack != null) {
            // On a sub-page (Media server, Licenses) the eyebrow doubles as the way back to its parent.
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val color by animateColorAsState(if (hovered) RedesignColors.textPrimary else RedesignColors.textMuted, tween(160), label = "settings_back")
            Row(
                Modifier.clip(RedesignTileShape).hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onBack)
                    .testTag("settings_page_back"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = backDescription, tint = color, modifier = Modifier.size(16.dp))
                Text(eyebrow, style = redesignText(12.sp, FontWeight.SemiBold, color, letterSpacing = 0.02.em))
            }
        } else {
            SettingsEyebrow(eyebrow)
        }
        Text(
            title,
            style = redesignText(34.sp, FontWeight.Bold, letterSpacing = (-0.03).em, lineHeight = 40.sp),
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        )
        Text(description, style = redesignText(14.sp, color = RedesignColors.textMuted))
    }
}

/** The sticky "On this page" list: a 2 dp rule beside each name, bright for the section in view. */
@Composable
private fun SettingsOnThisPage(sections: List<DesktopSettingsSection>, active: Int, onSelect: (Int) -> Unit) {
    Column {
        SettingsEyebrow(stringResource(Res.string.settings_redesign_on_this_page), Modifier.padding(bottom = 8.dp))
        sections.forEachIndexed { index, section ->
            val isActive = index == active
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val rule by animateColorAsState(if (isActive) RedesignColors.textPrimary else Color.White.copy(alpha = 0.1f), tween(200), label = "toc_rule")
            val ink by animateColorAsState(
                when {
                    isActive -> RedesignColors.textPrimary
                    hovered -> RedesignColors.textSecondary
                    else -> RedesignColors.textMuted
                },
                tween(200), label = "toc_ink",
            )
            Row(
                Modifier.fillMaxWidth().hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(index) }
                    .semantics { selected = isActive }
                    .testTag("settings_toc_${section.key}"),
            ) {
                Box(Modifier.width(2.dp).height(27.dp).background(rule))
                Text(
                    section.title,
                    style = redesignText(12.5.sp, if (isActive) FontWeight.Medium else FontWeight.Normal, ink),
                    modifier = Modifier.padding(start = 12.dp, top = 5.dp, bottom = 5.dp),
                )
            }
        }
    }
}

/** Below 1240: the live preview as a collapsible strip under the description. */
@Composable
private fun SettingsPreviewStrip(open: Boolean, onToggle: () -> Unit, label: String, toggleDescription: String, modifier: Modifier, preview: @Composable () -> Unit) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, tween(200, easing = FastOutSlowInEasing), label = "strip_chevron")
    SettingsRowGroup(modifier.testTag("settings_preview_strip")) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle)
                .semantics { }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = redesignText(12.5.sp, FontWeight.SemiBold, RedesignColors.textSecondary),
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = toggleDescription,
                tint = RedesignColors.textSecondary,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation },
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
        ) {
            Box(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) { preview() }
        }
    }
}

/** Every desktop Settings page: the shell's theme mesh behind it, and nothing passes under the bar. */
@Composable
internal fun SettingsPageChromeEffects() {
    val navBarScrollState = LocalNuvioNavBarScrollState.current
    val backdrop = LocalBackdropFocusController.current
    LaunchedEffect(backdrop) {
        // Settings has no focused title: the shell shows its theme mesh, not the last tab's artwork.
        backdrop?.base = null
    }
    LaunchedEffect(navBarScrollState) {
        // Nothing passes under the bar: the viewport starts below it.
        navBarScrollState?.updateScrollOffset(AppScreenTab.Settings, 0f)
    }
}

/** The settings column: 640 dp beside the 340 dp right column when [wide], else up to 720 dp. */
internal fun settingsColumnWidth(wide: Boolean, maxWidth: Dp): Dp = if (wide) {
    minOf(SettingsColumnWidth, maxWidth - ColumnStartPadding - ColumnEndPadding - SettingsRightColumnWidth - ColumnGap)
} else {
    minOf(SettingsNarrowColumnMaxWidth, maxWidth - ColumnStartPadding - ColumnEndPadding)
}.coerceAtLeast(320.dp)

/** The viewport under the top bar fades its top 24 dp once the list has scrolled. */
@Composable
private fun Modifier.settingsScrollFade(listState: LazyListState): Modifier {
    val density = LocalDensity.current
    val fadeStrength by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / with(density) { ScrollFade.toPx() }).coerceIn(0f, 1f)
        }
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 1f - fadeStrength),
                    1f to Color.Black,
                    startY = 0f,
                    endY = ScrollFade.toPx(),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
}

/**
 * A page that isn't redrawn yet: the same title block, column width and faded viewport as
 * [DesktopSettingsPageLayout], holding today's rows from [content] (design doc build step 4 moves
 * each page onto real sections). The right column stays empty until then.
 */
@Composable
internal fun DesktopSettingsLegacyPageLayout(
    eyebrow: String,
    title: String,
    description: String,
    topInset: Dp,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    scrollToTopRequests: Flow<Unit> = emptyFlow(),
    content: LazyListScope.() -> Unit,
) {
    SettingsPageChromeEffects()
    val backDescription = stringResource(Res.string.settings_redesign_back_to, eyebrow)
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    BoxWithConstraints(modifier.fillMaxSize().testTag("settings_page_layout")) {
        val windowWidth = if (windowWidthPx > 0) with(density) { windowWidthPx.toDp() } else maxWidth
        val columnWidth = settingsColumnWidth(windowWidth >= SettingsTwoColumnMinWindowWidth, maxWidth)
        val listState = rememberLazyListState()
        LaunchedEffect(scrollToTopRequests) {
            scrollToTopRequests.collect { listState.animateScrollToItem(0) }
        }
        val endPadding = (maxWidth - ColumnStartPadding - columnWidth).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxSize().padding(top = topInset + 4.dp).settingsScrollFade(listState)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("settings_page_list"),
                contentPadding = PaddingValues(
                    start = ColumnStartPadding,
                    end = endPadding,
                    top = 8.dp,
                    bottom = 56.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(key = "title") {
                    RedesignTypography {
                        SettingsTitleBlock(eyebrow, title, description, onBack, backDescription, Modifier.fillMaxWidth().padding(bottom = 2.dp))
                    }
                }
                content()
            }
            NuvioDesktopVerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(bottom = 8.dp, end = 4.dp),
            )
        }
    }
}

/** Wraps each of today's lazy items in the settings column, with the redesign's rows. */
private class BridgedLazyListScope(
    private val base: LazyListScope,
    private val columnWidth: Dp,
    private val rowFocus: SettingsRowFocusToken? = null,
) : LazyListScope {
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        val w = columnWidth
        val focus = rowFocus
        base.item(key, contentType) {
            val scope = this
            Box(Modifier.width(w)) {
                CompositionLocalProvider(com.nuvio.app.features.settings.LocalSettingsRedesignRows provides true, LocalSettingsRowFocus provides focus) { scope.content() }
            }
        }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        val w = columnWidth
        val focus = rowFocus
        base.items(count, key, contentType) { index ->
            val scope = this
            Box(Modifier.width(w)) {
                CompositionLocalProvider(com.nuvio.app.features.settings.LocalSettingsRedesignRows provides true, LocalSettingsRowFocus provides focus) { scope.itemContent(index) }
            }
        }
    }
}
