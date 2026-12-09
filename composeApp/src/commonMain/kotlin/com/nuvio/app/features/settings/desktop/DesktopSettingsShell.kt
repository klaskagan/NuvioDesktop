package com.nuvio.app.features.settings.desktop

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.FindShortcutHandler
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.typingField
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.SettingsPage
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_rail_eyebrow_settings
import nuvio.composeapp.generated.resources.settings_rail_overview
import nuvio.composeapp.generated.resources.settings_rail_search
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize

private val RailOuterPadding = 20.dp
private val RailWidth = 236.dp
private val RailNarrowWidth = 220.dp
private val RailNarrowBelowWindowWidth = 1100.dp
private val RailItemHeight = 29.dp
private val RailGroupHeight = 30.dp
private val RailItemShape = RoundedCornerShape(10.dp)
private val RailShape = RoundedCornerShape(20.dp)
private val RailFill = Color(0xFF141519).copy(alpha = 0.72f)
private val RailSelectedFill = Color.White.copy(alpha = 0.10f)
private const val PageSwitchMillis = 280

private val DesktopSettingsGroup.icon: ImageVector
    get() = when (this) {
        DesktopSettingsGroup.You -> Icons.Rounded.Person
        DesktopSettingsGroup.Look -> Icons.Rounded.Palette
        DesktopSettingsGroup.Watch -> Icons.Rounded.PlayArrow
        DesktopSettingsGroup.Content -> Icons.Rounded.Extension
        DesktopSettingsGroup.Services -> Icons.Rounded.Link
        DesktopSettingsGroup.System -> Icons.Rounded.Settings
    }

/** What the content column shows: a page, or search results while the rail's field has text. */
private sealed interface ShellContent {
    data class Page(val page: SettingsPage) : ShellContent
    data object Search : ShellContent
}

/**
 * Desktop Settings (design doc "Pages", build step 1): a frosted rail on the left lists every page
 * in six groups with search on top and Overview pinned under it. The content column to its right
 * shows the page. Switching pages fades the old one out lifting 12 dp while the new one fades in
 * (Home's hero carousel, 280 ms).
 *
 * [page] is already canonical (`desktopCanonicalPage`). [pageContent] draws one page, redrawn or
 * not. Typing in the rail's field replaces the page with [DesktopSettingsSearchResults] over the
 * setting registry ([searchEntries]) and the installed [searchAddons].
 *
 * Shortcuts (design doc "Settings search"): ⌘F finds in the current screen, so here it focuses the
 * rail's field. ⌘F again, or the results' last row, hands the text to top-bar Search, and ⌘K always
 * opens it (Main.kt). ↓ moves into the results, Return opens the first one, Esc clears.
 */
@Composable
internal fun DesktopSettingsShell(
    page: SettingsPage,
    destinations: List<DesktopSettingsDestination>,
    topInset: Dp,
    onOpenPage: (SettingsPage) -> Unit,
    searchEntries: @Composable () -> List<SettingsSearchEntry>,
    onOpenSearchEntry: (SettingsSearchEntry) -> Unit,
    searchAddons: List<ManagedAddon> = emptyList(),
    onAddonEnabledChange: (ManagedAddon, Boolean) -> Unit = { _, _ -> },
    pageContent: @Composable (page: SettingsPage, contentTopInset: Dp) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val fieldRequester = remember { FocusRequester() }
    val firstResult = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    val handOff = {
        val text = query
        query = ""
        AppKeyboardShortcuts.requestSearchFocus(text)
    }
    FindShortcutHandler(enabled = LocalScreenActive.current) {
        if (fieldFocused) handOff() else runCatching { fieldRequester.requestFocus() }
        true
    }
    OverlayEscapeHandler(enabled = query.isNotEmpty()) { query = "" }
    val railTitles = destinations.associateWith { stringResource(it.titleRes) }
    val groupLabels = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) }
    // Read the registry only while searching: it resolves a few hundred strings.
    val entries = if (query.isBlank()) emptyList() else searchEntries()
    val results = remember(query, entries, searchAddons, destinations) {
        desktopSettingsSearch(query, entries, destinations, railTitles, searchAddons)
    }
    val openFirst = {
        val entry = results.groups.firstOrNull()?.entries?.firstOrNull()
        if (entry != null) {
            query = ""
            onOpenSearchEntry(entry)
        }
    }
    val pageStates = rememberSaveableStateHolder()
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    BoxWithConstraints(Modifier.fillMaxSize().testTag("settings_shell")) {
        val windowWidth = if (windowWidthPx > 0) with(density) { windowWidthPx.toDp() } else maxWidth
        val railWidth = if (windowWidth < RailNarrowBelowWindowWidth) RailNarrowWidth else RailWidth
        val active = (page.desktopParentPage ?: page).desktopDestination

        RedesignTypography {
            SettingsRail(
                active = active.takeIf { query.isBlank() },
                destinations = destinations,
                query = query,
                onQueryChange = { query = it },
                fieldRequester = fieldRequester,
                onFieldFocusChange = { fieldFocused = it },
                onMoveIntoResults = { runCatching { firstResult.requestFocus() } },
                onSubmit = openFirst,
                onSelect = { destination ->
                    query = ""
                    if (destination.page != page) onOpenPage(destination.page)
                },
                modifier = Modifier
                    .padding(start = RailOuterPadding, top = topInset, bottom = RailOuterPadding)
                    .width(railWidth)
                    .fillMaxSize(),
            )
        }

        val content: ShellContent = if (query.isBlank()) ShellContent.Page(page) else ShellContent.Search
        val liftPx = with(density) { 12.dp.roundToPx() }
        AnimatedContent(
            targetState = content,
            transitionSpec = {
                fadeIn(tween(PageSwitchMillis, delayMillis = 60, easing = FastOutSlowInEasing)) togetherWith
                    (fadeOut(tween(PageSwitchMillis - 60, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(PageSwitchMillis, easing = FastOutSlowInEasing)) { -liftPx })
            },
            contentKey = { it },
            label = "settings_page_switch",
            modifier = Modifier.fillMaxSize().padding(start = RailOuterPadding + railWidth - 2.dp).testTag("settings_content"),
        ) { shown ->
            when (shown) {
                is ShellContent.Page -> pageStates.SaveableStateProvider(shown.page.name) {
                    // The page's layout takes a search or ⌘K hit for this page (DesktopSettingsRowFocus).
                    androidx.compose.runtime.CompositionLocalProvider(LocalDesktopSettingsShownPage provides shown.page) {
                        pageContent(shown.page, topInset)
                    }
                }
                ShellContent.Search -> DesktopSettingsSearchResults(
                    query = query,
                    results = results,
                    suggestions = if (results.isEmpty) settingsSearchSuggestions(query, entries, railTitles.values) else emptyList(),
                    railTitles = railTitles,
                    groupLabels = groupLabels,
                    topInset = topInset,
                    firstResult = firstResult,
                    onOpenEntry = { entry ->
                        query = ""
                        onOpenSearchEntry(entry)
                    },
                    onOpenPage = { destination ->
                        query = ""
                        if (destination.page != page) onOpenPage(destination.page)
                    },
                    onAddonEnabledChange = onAddonEnabledChange,
                    onSuggestion = { query = it },
                    onHandOff = handOff,
                )
            }
        }
    }
}

@Composable
private fun SettingsRail(
    active: DesktopSettingsDestination?,
    destinations: List<DesktopSettingsDestination>,
    query: String,
    onQueryChange: (String) -> Unit,
    fieldRequester: FocusRequester,
    onFieldFocusChange: (Boolean) -> Unit,
    onMoveIntoResults: () -> Unit,
    onSubmit: () -> Unit,
    onSelect: (DesktopSettingsDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = destinations.associateWith { stringResource(it.titleRes) }
    val groupLabels = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) }
    val searchPlaceholder = stringResource(Res.string.settings_rail_search)
    // Rows in rail order, Overview excluded: it is pinned above the list.
    val rows = remember(destinations) {
        buildList {
            for (group in DesktopSettingsGroup.entries) {
                val pages = destinations.filter { it.group == group }
                if (pages.isEmpty()) continue
                add(RailRow.Group(group))
                pages.forEach { add(RailRow.Item(it)) }
            }
        }
    }
    Column(
        modifier.clip(RailShape).background(RailFill).border(1.dp, RedesignColors.hairline, RailShape)
            .padding(start = 8.dp, end = 8.dp, top = 14.dp)
            .testTag("settings_rail"),
    ) {
        RailSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = searchPlaceholder,
            fieldRequester = fieldRequester,
            onFocusChange = onFieldFocusChange,
            onMoveIntoResults = onMoveIntoResults,
            onSubmit = onSubmit,
            modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 10.dp),
        )
        RailEntry(
            label = labels[DesktopSettingsDestination.Overview] ?: stringResource(Res.string.settings_rail_overview),
            selected = active == DesktopSettingsDestination.Overview,
            icon = Icons.Rounded.Dashboard,
            onClick = { onSelect(DesktopSettingsDestination.Overview) },
            tag = "settings_rail_Overview",
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(RedesignColors.hairline))

        val listState = rememberLazyListState()
        val activeIndex = rows.indexOfFirst { it is RailRow.Item && it.destination == active }
        LaunchedEffect(activeIndex) {
            // Auto-scroll: the active page sits in view, about 40% down when it was off screen.
            if (activeIndex < 0) return@LaunchedEffect
            // On first composition the rail isn't laid out yet: wait, or every page looks off screen.
            snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo.firstOrNull { it.index == activeIndex }
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            val fullyVisible = visible != null && visible.offset >= 0 && visible.offset + visible.size <= viewport
            if (!fullyVisible) listState.animateScrollToItem(activeIndex, -(viewport * 0.4f).toInt())
        }
        val fade = 24.dp
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val f = fade.toPx() / size.height
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            f to Color.Black,
                            1f - f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .testTag("settings_rail_list"),
            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        ) {
            rows.forEach { row ->
                when (row) {
                    is RailRow.Group -> item(key = "group_${row.group.name}") {
                        Row(
                            Modifier.fillMaxWidth().height(RailGroupHeight).padding(start = 12.dp, top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(row.group.icon, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(14.dp))
                            Text(groupLabels.getValue(row.group), style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textMuted))
                        }
                    }
                    is RailRow.Item -> item(key = row.destination.name) {
                        RailEntry(
                            label = labels.getValue(row.destination),
                            selected = row.destination == active,
                            icon = null,
                            onClick = { onSelect(row.destination) },
                            tag = "settings_rail_${row.destination.name}",
                        )
                    }
                }
            }
        }
    }
}

private sealed interface RailRow {
    data class Group(val group: DesktopSettingsGroup) : RailRow
    data class Item(val destination: DesktopSettingsDestination) : RailRow
}

@Composable
private fun RailEntry(
    label: String,
    selected: Boolean,
    icon: ImageVector?,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsKeyboardFocusedAsState()
    val fill by animateColorAsState(
        when {
            selected -> RailSelectedFill
            hovered -> Color.White.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        tween(200), label = "rail_fill",
    )
    val ink by animateColorAsState(
        if (selected || hovered) RedesignColors.textPrimary else RedesignColors.textSecondary,
        tween(200), label = "rail_ink",
    )
    Row(
        modifier.fillMaxWidth().height(if (icon != null) 33.dp else RailItemHeight)
            .settingsFocusRing(focused, 10.dp)
            .clip(RailItemShape).background(fill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(tag)
            .padding(start = if (icon != null) 12.dp else 34.dp, end = if (icon != null) 12.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(15.dp))
        BasicText(
            label,
            style = redesignText(13.5.sp, if (selected) FontWeight.SemiBold else FontWeight.Normal, ink),
            maxLines = 1,
            // Never wrap: a selected label is semibold and wider, and wrapping hid its last word
            // ("Navigation &", 30 Nov). A long translation shrinks a little to fit instead of ending
            // in an ellipsis ("Аккаунт и синхронизац…", NUVIO-BUG-98).
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.5.sp, maxFontSize = 13.5.sp, stepSize = 0.5.sp),
        )
    }
}

@Composable
private fun RailSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    fieldRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    onMoveIntoResults: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val currentFocusChange by rememberUpdatedState(onFocusChange)
    LaunchedEffect(focused) { currentFocusChange(focused) }
    val line by animateColorAsState(
        if (focused || query.isNotEmpty()) RedesignColors.hairlineFocused else RedesignColors.hairline,
        tween(160), label = "rail_search_line",
    )
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().height(38.dp).clip(shape).background(RedesignColors.fill).border(1.dp, line, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(17.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(placeholder, style = redesignText(13.5.sp, color = RedesignColors.textMuted), maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = redesignText(13.5.sp),
                cursorBrush = SolidColor(RedesignColors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                interactionSource = interaction,
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(fieldRequester)
                    .typingField()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || query.isBlank()) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> { onMoveIntoResults(); true }
                            Key.Enter, Key.NumPadEnter -> { onSubmit(); true }
                            else -> false
                        }
                    }
                    .testTag("settings_rail_search"),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = null,
                tint = RedesignColors.textMuted,
                modifier = Modifier.size(16.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onQueryChange("") }
                    .testTag("settings_rail_search_clear"),
            )
        }
    }
}

/**
 * Overview until build step 3 draws its tiles and cards: every rail page by group, each row opening
 * its page.
 */
@Composable
internal fun DesktopSettingsOverviewInterim(
    destinations: List<DesktopSettingsDestination>,
    topInset: Dp,
    onOpenPage: (SettingsPage) -> Unit,
    scrollToTopRequests: Flow<Unit>,
) {
    val titles = destinations.associateWith { stringResource(it.titleRes) }
    val descriptions = destinations.associateWith { stringResource(it.descriptionRes) }
    val groups = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) }
    val sections = DesktopSettingsGroup.entries.mapNotNull { group ->
        val pages = destinations.filter { it.group == group }
        if (pages.isEmpty()) return@mapNotNull null
        DesktopSettingsSection(key = group.name, title = groups.getValue(group)) {
            pages.forEachIndexed { index, destination ->
                SettingsRow(
                    title = titles.getValue(destination),
                    description = descriptions.getValue(destination),
                    first = index == 0,
                    onClick = { onOpenPage(destination.page) },
                    role = Role.Button,
                    tag = "settings_overview_${destination.name}",
                )
            }
        }
    }
    DesktopSettingsPageLayout(
        eyebrow = stringResource(Res.string.settings_rail_eyebrow_settings),
        title = titles[DesktopSettingsDestination.Overview] ?: stringResource(Res.string.settings_rail_overview),
        description = descriptions[DesktopSettingsDestination.Overview].orEmpty(),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}
