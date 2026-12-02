package com.nuvio.app.features.palette

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.containedScroll
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.typingField
import com.nuvio.app.features.settings.desktop.settingsSearchMarked
import com.nuvio.app.features.settings.desktop.settingsSearchTerms
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The Search everything row's place in the keyboard order: always the last stop. */
private const val SearchEverythingKey = "search-everything"

/** How the palette was closed: only a click outside lets ⌘K bring the query back (within 10 s). */
internal enum class PaletteDismissal { Escape, Picked, Toggle, ClickOutside }

/**
 * Open/close state of the palette and the query a click outside left behind. One per window,
 * remembered by the host so the restore survives the panel leaving composition.
 */
internal class CommandPaletteState {
    val visibility = MutableTransitionState(false)
    val isOpen: Boolean get() = visibility.targetState
    internal var openCount by mutableIntStateOf(0)
        private set
    private var leftBehind: Pair<String, TimeSource.Monotonic.ValueTimeMark>? = null

    /** The query to open with: the last one, selected, only after a click outside less than 10 s ago. */
    internal var initialQuery: String = ""
        private set

    fun open() {
        if (isOpen) return
        initialQuery = leftBehind?.takeIf { (_, at) -> at.elapsedNow() < RestoreWindow }?.first.orEmpty()
        leftBehind = null
        openCount++
        visibility.targetState = true
    }

    fun close(how: PaletteDismissal, query: String) {
        if (!isOpen) return
        leftBehind = if (how == PaletteDismissal.ClickOutside && query.isNotBlank()) query to TimeSource.Monotonic.markNow() else null
        visibility.targetState = false
    }

    private companion object {
        val RestoreWindow = 10.seconds
    }
}

/**
 * The ⌘K panel over the dimmed page (design "Palette · open"). [goTo] and [settingsItems] are built
 * by the host from the app's own lists; [settingsItems] takes the query and returns the registry
 * rows Settings search finds for it plus the rail pages.
 */
@Composable
internal fun CommandPalette(
    state: CommandPaletteState,
    surface: Color,
    goTo: List<PaletteItem>,
    settingsItems: @Composable (String) -> List<PaletteItem>,
    onRun: (PaletteTarget) -> Unit,
    onSearchEverything: (query: String, scope: PaletteScope) -> Unit,
    modifier: Modifier = Modifier,
    /** Search's titles for a query in a scope. Collected after the debounce, cancelled by the next key. */
    titleSearch: (query: String, scope: PaletteScope) -> Flow<PaletteTitles> = { _, _ -> emptyFlow() },
) {
    val visibility = state.visibility
    if (!visibility.currentState && !visibility.targetState) return

    var field by remember(state.openCount) {
        val initial = state.initialQuery
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    var scope by remember(state.openCount) { mutableStateOf(PaletteScope.All) }
    // The row the user moved to, by key, so titles arriving above it never move the highlight to
    // another row. Null: the first row (nothing in an empty field, which keeps ← → for scopes).
    var pinnedKey by remember(state.openCount) { mutableStateOf<String?>(null) }
    // A pointer that happens to rest over a row when the panel opens doesn't highlight it: hover
    // counts only once the pointer moves (it hid the ← → Scope hint on open).
    var pointerMoved by remember(state.openCount) { mutableStateOf(false) }
    val query = field.text
    val trimmed = query.trim()
    val terms = remember(query) { settingsSearchTerms(query) }

    // Titles: the latest answer and the query it answers. A new key restarts the effect, which
    // cancels the older search, so an older answer can never replace a newer query.
    var titles by remember(state.openCount) { mutableStateOf<Pair<Pair<String, PaletteScope>, PaletteTitles>?>(null) }
    var placeholdersDue by remember(state.openCount) { mutableStateOf(false) }
    val currentTitleSearch by rememberUpdatedState(titleSearch)
    LaunchedEffect(state.openCount, trimmed, scope) {
        placeholdersDue = false
        if (trimmed.isEmpty() || !scope.searchesTitles) {
            titles = null
            return@LaunchedEffect
        }
        if (titles?.first == (trimmed to scope)) return@LaunchedEffect
        val due = launch { delay(PaletteTitlePlaceholderDelayMs); placeholdersDue = true }
        delay(PaletteTitleDebounceMs)
        currentTitleSearch(trimmed, scope).collect { answer ->
            titles = (trimmed to scope) to answer
            if (answer.finished) due.cancel()
        }
        // A search that ended without answering found nothing.
        if (titles?.first != (trimmed to scope)) titles = (trimmed to scope) to PaletteTitles(emptyList(), finished = true)
        due.cancel()
    }
    val filmLabel = stringResource(Res.string.palette_type_film)
    val seriesLabel = stringResource(Res.string.palette_type_series)
    val currentTitles = titles?.takeIf { it.first == (trimmed to scope) }?.second
    // Until placeholders are due, the previous query's titles stay, so a quick answer never flashes.
    val shownTitles = when {
        trimmed.isEmpty() || !scope.searchesTitles -> null
        currentTitles != null -> currentTitles
        !placeholdersDue -> titles?.takeIf { it.first.second == scope }?.second
        else -> null
    }
    val titleItems = remember(shownTitles, filmLabel, seriesLabel) {
        shownTitles?.results.orEmpty().map { it.toPaletteItem(filmLabel, seriesLabel) }
    }
    val titlesPending = scope.searchesTitles && trimmed.isNotEmpty() &&
        (currentTitles == null || (!currentTitles.finished && currentTitles.results.isEmpty()))

    val settingRows = settingsItems(query)
    val sections = remember(query, scope, goTo, settingRows, titleItems, titlesPending, placeholdersDue) {
        if (query.isBlank()) {
            if (scope == PaletteScope.All) listOf(PaletteSection(PaletteGroup.GoTo, goTo.filter { it.target !is PaletteTarget.Folder })) else emptyList()
        } else {
            val local = buildPaletteSections(query, scope, goTo, settingRows, titleItems)
            // Placeholders wait 200 ms, unless nothing else would show (no empty panel, no
            // "No matches" before the titles have answered).
            if (titlesPending && (placeholdersDue || local.isEmpty())) {
                buildPaletteSections(query, scope, goTo, settingRows, titleItems, titlesLoading = true)
            } else local
        }
    }
    val rows = sections.rows
    val showsSearchEverything = query.isNotBlank() && scope.searchesTitles && sections.isNotEmpty()
    // The Search everything row is the last keyboard stop (index rows.size).
    val stopKeys = rows.map { it.key } + if (showsSearchEverything) listOf(SearchEverythingKey) else emptyList()
    val stops = stopKeys.size
    LaunchedEffect(query, scope) { pinnedKey = null }
    val highlighted = pinnedKey?.let { key -> stopKeys.indexOf(key).takeIf { it >= 0 } }
        ?: if (query.isNotBlank() && stops > 0) 0 else -1
    val highlight: (Int) -> Unit = { index -> pinnedKey = stopKeys.getOrNull(index) }
    val shownTitleCount = sections.filter { it.group == PaletteGroup.Titles || it.group == PaletteGroup.TopHit }
        .sumOf { section -> section.items.count { it.target is PaletteTarget.Title } }
    val moreTitles = (currentTitles?.results?.size ?: 0) - shownTitleCount

    val clipboard = LocalClipboardManager.current
    var copiedAt by remember(state.openCount) { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    val highlightedTitle = (rows.getOrNull(highlighted)?.target as? PaletteTarget.Title)?.meta
    LaunchedEffect(copiedAt) { if (copiedAt != null) { delay(1_200); copiedAt = null } }
    LaunchedEffect(highlightedTitle) { copiedAt = null }

    val close: (PaletteDismissal) -> Unit = { how -> state.close(how, field.text) }
    val run: (Int) -> Unit = run@{ index ->
        if (index == rows.size && showsSearchEverything) {
            close(PaletteDismissal.Picked)
            onSearchEverything(query.trim(), scope)
            return@run
        }
        val item = rows.getOrNull(index) ?: return@run
        close(PaletteDismissal.Picked)
        onRun(item.target)
    }
    val handleKey: (Key, Boolean) -> Boolean = handle@{ key, command ->
        if (!state.isOpen) return@handle false
        when (key) {
            Key.DirectionDown -> { if (stops > 0) highlight((highlighted + 1).mod(stops)); true }
            Key.DirectionUp -> { if (stops > 0) highlight(if (highlighted <= 0) stops - 1 else highlighted - 1); true }
            // ⌘C on a highlighted title copies "Title (Year)", unless query text is selected.
            Key.C -> {
                val title = highlightedTitle
                if (!command || title == null || !field.selection.collapsed) return@handle false
                clipboard.setText(AnnotatedString(title.paletteCopyText()))
                copiedAt = TimeSource.Monotonic.markNow()
                true
            }
            Key.DirectionRight, Key.DirectionLeft -> {
                // Scopes switch only in an empty field with nothing highlighted (owner, 1 Dec 2026).
                if (query.isNotEmpty() || highlighted >= 0 || command) return@handle false
                scope = if (key == Key.DirectionRight) scope.next() else scope.previous()
                true
            }
            Key.Enter -> { if (command) false else { if (highlighted >= 0) run(highlighted); true } }
            Key.Tab -> {
                if (query.isNotBlank() && scope != PaletteScope.Settings) {
                    close(PaletteDismissal.Picked)
                    onSearchEverything(query.trim(), scope)
                }
                true
            }
            Key.Backspace -> if (command) { field = TextFieldValue(""); true } else false
            else -> false
        }
    }
    val currentKeyHandler by rememberUpdatedState(handleKey)
    DisposableEffect(Unit) {
        AppKeyboardShortcuts.claimModalKeys { key, command -> currentKeyHandler(key, command) }
        onDispose { AppKeyboardShortcuts.claimModalKeys(null) }
    }
    // Esc clears typed text first, then closes.
    OverlayEscapeHandler(enabled = state.isOpen) {
        if (field.text.isNotEmpty()) field = TextFieldValue("") else close(PaletteDismissal.Escape)
    }

    BoxWithConstraints(modifier.fillMaxSize().testTag("command_palette_layer")) {
        val windowHeight = maxHeight
        val panelWidth = min(680.dp, maxWidth - 96.dp)
        AnimatedVisibility(visibleState = visibility, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
            Box(
                Modifier.fillMaxSize().background(Color(0xFF040507).copy(alpha = 0.55f))
                    .testTag("command_palette_dim")
                    .pointerInput(Unit) { detectAnyPress { close(PaletteDismissal.ClickOutside) } },
            )
        }
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.96f, transformOrigin = TransformOrigin(0.5f, 0f)),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.98f, transformOrigin = TransformOrigin(0.5f, 0f)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 112.dp),
        ) {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.width(panelWidth).clip(shape).background(surface)
                    .border(1.dp, RedesignColors.hairline, shape)
                    .pointerInput(Unit) { detectAnyPress { } }
                    .pointerInput(Unit) {
                        // Rows moving under a still pointer send Move events too: only a changed
                        // position counts.
                        awaitPointerEventScope {
                            var first: androidx.compose.ui.geometry.Offset? = null
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != androidx.compose.ui.input.pointer.PointerEventType.Move) continue
                                val at = event.changes.firstOrNull()?.position ?: continue
                                val start = first ?: at.also { first = it }
                                if ((at - start).getDistance() > 3f) pointerMoved = true
                            }
                        }
                    }
                    .testTag("command_palette"),
            ) {
                PaletteField(
                    value = field,
                    onValueChange = { field = it },
                    placeholder = placeholderFor(scope),
                    openCount = state.openCount,
                    onKey = { key, command -> currentKeyHandler(key, command) },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(RedesignColors.hairline))
                PaletteResults(
                    sections = sections,
                    scope = scope,
                    terms = terms,
                    highlighted = highlighted,
                    query = query,
                    showsSearchEverything = showsSearchEverything,
                    moreTitles = moreTitles,
                    maxHeight = windowHeight * 0.6f,
                    hoverEnabled = pointerMoved,
                    onHover = highlight,
                    onRun = run,
                )
                PaletteFooter(
                    showScopeHint = query.isEmpty() && highlighted < 0,
                    canSearchEverything = scope.searchesTitles,
                    showCopyHint = highlightedTitle != null,
                    copied = copiedAt != null,
                )
            }
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectAnyPress(onPress: () -> Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) {
                event.changes.forEach { it.consume() }
                onPress()
            }
        }
    }
}

@Composable
private fun placeholderFor(scope: PaletteScope): String = stringResource(
    when (scope) {
        PaletteScope.All -> Res.string.palette_placeholder_all
        PaletteScope.Movies -> Res.string.palette_placeholder_movies
        PaletteScope.Shows -> Res.string.palette_placeholder_shows
        PaletteScope.Settings -> Res.string.palette_placeholder_settings
    },
)

@Composable
private fun PaletteField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    openCount: Int,
    onKey: (Key, Boolean) -> Boolean,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(openCount) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = if (value.text.isEmpty()) RedesignColors.textMuted else RedesignColors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.text.isEmpty()) {
                Text(placeholder, style = redesignText(18.sp, FontWeight.Normal, RedesignColors.textMuted), maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = redesignText(18.sp, FontWeight.Medium, RedesignColors.textPrimary),
                cursorBrush = SolidColor(Color(0xFFF5F6F7)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(focus)
                    .typingField()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || event.isAltPressed || event.isShiftPressed) return@onPreviewKeyEvent false
                        onKey(event.key, event.isMetaPressed || event.isCtrlPressed)
                    }
                    .testTag("command_palette_field"),
            )
        }
        KeyCap("esc")
    }
}

@Composable
private fun PaletteResults(
    sections: List<PaletteSection>,
    scope: PaletteScope,
    terms: List<String>,
    highlighted: Int,
    query: String,
    showsSearchEverything: Boolean,
    moreTitles: Int,
    maxHeight: androidx.compose.ui.unit.Dp,
    hoverEnabled: Boolean,
    onHover: (Int) -> Unit,
    onRun: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val rowCount = sections.sumOf { it.items.size }
    // Keep the highlighted row in view: list position = row index + the group labels above it.
    LaunchedEffect(highlighted, sections) {
        if (highlighted < 0) return@LaunchedEffect
        var position = 0
        var seen = 0
        for (section in sections) {
            position++ // label
            if (highlighted < seen + section.items.size) { position += highlighted - seen; break }
            position += if (section.loading) PaletteTitlePlaceholders else section.items.size
            seen += section.items.size
        }
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) return@LaunchedEffect
        val first = visible.first().index
        val last = visible.last().index
        if (position <= first) listState.animateScrollToItem((position - 1).coerceAtLeast(0))
        else if (position >= last) listState.animateScrollToItem(position, -(listState.layoutInfo.viewportSize.height - 60))
    }
    if (sections.isEmpty() && query.isNotBlank()) {
        Text(
            stringResource(Res.string.palette_no_matches, query.trim()),
            style = redesignText(14.sp, FontWeight.Normal, RedesignColors.textSecondary),
            modifier = Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 22.dp).testTag("command_palette_no_results"),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        return
    }
    val groupLabels = mapOf(
        PaletteGroup.TopHit to stringResource(Res.string.palette_group_top_hit),
        PaletteGroup.Titles to when (scope) {
            PaletteScope.Movies -> stringResource(Res.string.home_tab_movies)
            PaletteScope.Shows -> stringResource(Res.string.home_tab_shows)
            else -> stringResource(Res.string.palette_group_titles)
        },
        PaletteGroup.GoTo to stringResource(Res.string.palette_group_go_to),
        PaletteGroup.Settings to stringResource(Res.string.compose_nav_settings),
        PaletteGroup.Actions to stringResource(Res.string.palette_group_actions),
    )
    val everythingLabel = stringResource(
        when (scope) {
            PaletteScope.Movies -> Res.string.palette_search_movies_for
            PaletteScope.Shows -> Res.string.palette_search_shows_for
            else -> Res.string.palette_search_everything_for
        },
        query.trim(),
    )
    val everythingSub = when {
        moreTitles == 1 -> stringResource(Res.string.palette_more_title_one)
        moreTitles > 1 -> stringResource(Res.string.palette_more_titles, moreTitles)
        else -> stringResource(Res.string.palette_search_everything_sub)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight).containedScroll().testTag("command_palette_results"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
    ) {
        var index = 0
        sections.forEach { section ->
            item(key = "label:${section.group}", contentType = "label") {
                Row(
                    paletteItemFade().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        groupLabels.getValue(section.group),
                        style = redesignText(12.5.sp, FontWeight.SemiBold, RedesignColors.textMuted),
                    )
                    AnimatedVisibility(section.loading, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp).testTag("command_palette_titles_spinner"),
                            color = Color(0xFFF5F6F7),
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }
            if (section.loading) {
                // Design "Loading titles": three placeholder rows shaped like title rows.
                listOf(0.42f to 0.26f, 0.34f to 0.30f, 0.48f to 0.22f).forEachIndexed { i, (first, second) ->
                    item(key = "placeholder:$i", contentType = "placeholder") {
                        PaletteRowPlaceholder(first, second, paletteItemFade().testTag("command_palette_title_placeholder"))
                    }
                }
            }
            section.items.forEach { item ->
                val rowIndex = index++
                item(key = "row:${item.key}", contentType = "row") {
                    PaletteRow(
                        label = settingsSearchMarked(item.label, terms),
                        subtitle = item.subtitle,
                        icon = item.icon,
                        poster = item.poster,
                        isTitle = item.target is PaletteTarget.Title,
                        selected = rowIndex == highlighted,
                        tag = "command_palette_row_${item.key}",
                        hoverEnabled = hoverEnabled,
                        onHover = { onHover(rowIndex) },
                        onClick = { onRun(rowIndex) },
                        modifier = paletteItemFade(),
                    )
                }
            }
        }
        if (showsSearchEverything) {
            item(key = "search-everything", contentType = "row") {
                PaletteRow(
                    label = AnnotatedString(everythingLabel),
                    subtitle = everythingSub,
                    icon = Icons.Rounded.Search,
                    selected = highlighted == rowCount,
                    tag = "command_palette_search_everything",
                    trailing = { KeyCap("⇥") },
                    hoverEnabled = hoverEnabled,
                    onHover = { onHover(rowCount) },
                    onClick = { onRun(rowCount) },
                    modifier = paletteItemFade(),
                )
            }
        }
    }
}

@Composable
private fun PaletteRow(
    label: AnnotatedString,
    subtitle: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    selected: Boolean,
    tag: String,
    hoverEnabled: Boolean,
    onHover: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    poster: String? = null,
    isTitle: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered, hoverEnabled) { if (hovered && hoverEnabled) onHover() }
    val fill by animateColorAsState(if (selected) Color.White.copy(alpha = 0.10f) else Color.Transparent, tween(120), label = "palette_row_fill")
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(fill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isTitle) {
            // A title's poster, 30 × 45 with 5 dp corners (design `.po`); the tint stands in until it loads.
            Box(Modifier.size(30.dp, 45.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.07f))) {
                if (!poster.isNullOrBlank()) {
                    NuvioAsyncImage(
                        model = poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary, modifier = Modifier.size(17.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = redesignText(14.sp, FontWeight.Medium, if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = redesignText(12.5.sp, FontWeight.Normal, RedesignColors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        trailing?.invoke()
    }
}

/** A title row while titles load: poster tile and two bars (design "Loading titles"). */
@Composable
private fun PaletteRowPlaceholder(firstWidth: Float, secondWidth: Float, modifier: Modifier = Modifier) {
    val bar = Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.06f)))
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(30.dp, 45.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.07f)))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(firstWidth).height(12.dp).clip(RoundedCornerShape(6.dp)).background(bar))
            Box(Modifier.padding(top = 8.dp).fillMaxWidth(secondWidth).height(9.dp).clip(RoundedCornerShape(6.dp)).background(bar))
        }
    }
}

@Composable
private fun PaletteFooter(showScopeHint: Boolean, canSearchEverything: Boolean, showCopyHint: Boolean, copied: Boolean) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(RedesignColors.hairline))
    Row(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 18.dp).testTag("command_palette_footer"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        FooterHint(listOf("↑", "↓"), stringResource(Res.string.palette_hint_move))
        FooterHint(listOf("↵"), stringResource(Res.string.palette_hint_open))
        AnimatedVisibility(showScopeHint, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
            FooterHint(listOf("←", "→"), stringResource(Res.string.palette_hint_scope))
        }
        // Only while a title is highlighted, and it reads Copied for a moment after ⌘C.
        AnimatedVisibility(showCopyHint, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { KeyCap("⌘"); KeyCap("C") }
                androidx.compose.animation.Crossfade(copied, animationSpec = tween(140), label = "palette_copy_hint") { done ->
                    Text(
                        stringResource(if (done) Res.string.palette_hint_copied else Res.string.palette_hint_copy_title),
                        style = redesignText(12.sp, FontWeight.Normal, if (done) RedesignColors.textSecondary else RedesignColors.textMuted),
                        maxLines = 1,
                        modifier = Modifier.testTag("command_palette_copy_hint"),
                    )
                }
            }
        }
        if (canSearchEverything) FooterHint(listOf("⇥"), stringResource(Res.string.palette_hint_search_everything))
        Spacer(Modifier.weight(1f))
        FooterHint(listOf("⌘", "K"), stringResource(Res.string.palette_hint_anywhere))
    }
}

@Composable
private fun FooterHint(keys: List<String>, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { keys.forEach { KeyCap(it) } }
        Text(label, style = redesignText(12.sp, FontWeight.Normal, RedesignColors.textMuted), maxLines = 1)
    }
}

/** A key cap like the design's `.kbd`: 22 × 20, 5 dp corners, white 10 %. */
@Composable
private fun KeyCap(text: String) {
    Box(
        Modifier.widthIn(min = 22.dp).height(20.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = redesignText(11.sp, FontWeight.SemiBold, RedesignColors.textSecondary), maxLines = 1)
    }
}

/**
 * Results crossfade (design "Motion"): items fade in and out over 140 ms but take their new
 * place at once. Never add a placement spec: the owner found rows and groups sliding annoying.
 */
private fun LazyItemScope.paletteItemFade(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(140), placementSpec = null, fadeOutSpec = tween(140))
