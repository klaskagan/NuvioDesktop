package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.profiles.ActiveProfileMiniAvatar
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.updater.AppUpdaterUiState
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyStaggeredGridState

private val StartPadding = 36.dp
private val EndPadding = 40.dp
private val Gap = 14.dp
private val ThreeLanesMinWidth = 900.dp
/**
 * Tiles and cards slide only in Edit (drag and drop, Option+arrows). A staggered grid re-places items
 * while scrolling back up, and a placement animation outside Edit made tiles glide over each other.
 * Added and removed items still fade. Same spring as the reorder library's default.
 */
private val PlacementSpring = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
private val GlowMint = Color(0xFFBFE6D4)

/** Strings resolved once in the page's composition (lazy items must not load resources). */
private class OverviewTexts(
    val eyebrow: String,
    val title: String,
    val add: String,
    val edit: String,
    val done: String,
    val reset: String,
    val empty: String,
    val open: String,
    val movePattern: String,
    val removePattern: String,
) {
    fun move(name: String) = movePattern.replace("\u0000", name)
    fun remove(name: String) = removePattern.replace("\u0000", name)
}

/**
 * Desktop Settings' Overview (design doc "Overview page": Overview, Adding to Overview, Editing
 * Overview, Generic section tile). Section tiles sit above single-setting cards in a three-lane
 * board (two below 900 dp of content). Add (one search popover) is the only way on, and Edit is the
 * only time handles show: every item gets a dashed outline, a grip and ×, and its controls go inert,
 * while the grid keeps its lanes so nothing jumps. Drag and drop and Option+arrows move an item
 * within its kind, Delete removes it, Return or Esc is Done. The layout is per profile and syncs.
 */
@Composable
internal fun DesktopSettingsOverview(
    destinations: List<DesktopSettingsDestination>,
    entries: List<SettingsSearchEntry>,
    topInset: Dp,
    onOpenPage: (SettingsPage) -> Unit,
    scrollToTopRequests: Flow<Unit>,
    onSwitchProfile: (() -> Unit)? = null,
    updater: AppUpdaterUiState? = null,
    onCheckForUpdates: (() -> Unit)? = null,
) = RedesignTypography {
    SettingsPageChromeEffects()
    val layout by remember { DesktopOverviewLayoutRepository.ensureLoaded(); DesktopOverviewLayoutRepository.layout }.collectAsStateWithLifecycle()
    val model = rememberOverviewModel(destinations, entries, onOpenPage, onSwitchProfile, updater, onCheckForUpdates)
    val texts = OverviewTexts(
        eyebrow = stringResource(Res.string.settings_rail_eyebrow_settings),
        title = stringResource(Res.string.settings_rail_overview),
        add = stringResource(Res.string.settings_overview_add),
        edit = stringResource(Res.string.settings_overview_edit),
        done = stringResource(Res.string.settings_overview_done),
        reset = stringResource(Res.string.settings_overview_reset),
        empty = stringResource(Res.string.settings_overview_empty),
        open = stringResource(Res.string.settings_overview_open),
        movePattern = stringResource(Res.string.settings_overview_move, "\u0000"),
        removePattern = stringResource(Res.string.settings_overview_remove, "\u0000"),
    )

    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val addState = remember { MutableTransitionState(false) }
    addState.targetState = adding
    var addAnchor by remember { mutableStateOf(Rect.Zero) }
    var glowId by remember { mutableStateOf<String?>(null) }

    val shownTiles = layout.tiles.filter { it in model.tiles }
    val shownCards = layout.cards.filter { it in model.cards }
    val hidden = layout.ids.toSet() - shownTiles.toSet() - shownCards.toSet()
    val isEmpty = shownTiles.isEmpty() && shownCards.isEmpty()
    OverlayEscapeHandler(enabled = editing && !adding) { editing = false }

    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(scrollToTopRequests) { scrollToTopRequests.collect { gridState.animateScrollToItem(0) } }
    // Something just added: bring it into view while it glows.
    val latestTiles by rememberUpdatedState(shownTiles)
    val latestCards by rememberUpdatedState(shownCards)
    LaunchedEffect(glowId) {
        val id = glowId ?: return@LaunchedEffect
        val tileAt = latestTiles.indexOf(id)
        val index = if (tileAt >= 0) 1 + tileAt else latestCards.indexOf(id).takeIf { it >= 0 }?.let { 1 + latestTiles.size + it }
        if (index != null) gridState.animateScrollToItem(index)
    }
    val reorder = rememberReorderableLazyStaggeredGridState(gridState) { from, to ->
        val a = from.key as? String
        val b = to.key as? String
        if (a != null && b != null) DesktopOverviewLayoutRepository.update { it.moveOnto(a, b) }
    }
    val openAdd: (Rect) -> Unit = { anchor ->
        addAnchor = anchor
        adding = true
    }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("settings_overview")) {
        val lanes = if (maxWidth - StartPadding - EndPadding >= ThreeLanesMinWidth) 3 else 2
        Box(Modifier.fillMaxSize().padding(top = topInset + 4.dp).overviewScrollFade(gridState)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(lanes),
                state = gridState,
                contentPadding = PaddingValues(start = StartPadding, end = EndPadding, top = 8.dp, bottom = 56.dp),
                verticalItemSpacing = Gap,
                horizontalArrangement = Arrangement.spacedBy(Gap),
                modifier = Modifier.fillMaxSize().testTag("settings_overview_grid"),
            ) {
                item(key = "title", span = StaggeredGridItemSpan.FullLine) {
                    OverviewHeader(texts, editing, onAdd = openAdd, onEdit = { editing = true }, onDone = { editing = false }, onReset = DesktopOverviewLayoutRepository::resetToDefault)
                }
                if (isEmpty) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) { OverviewEmpty(texts, openAdd) }
                }
                items(shownTiles, key = { it }, span = { if (model.tiles.getValue(it).fullLine) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }) { id ->
                    val spec = model.tiles.getValue(id)
                    ReorderableItem(reorder, key = id, enabled = editing, animateItemModifier = Modifier.animateItem(placementSpec = if (editing) PlacementSpring else null)) { dragging ->
                        OverviewEditable(
                            editing = editing,
                            dragging = dragging,
                            glowing = glowId == id,
                            onGlowDone = { if (glowId == id) glowId = null },
                            shape = OverviewTileShape,
                            moveLabel = texts.move(spec.title),
                            removeLabel = texts.remove(spec.title),
                            dragHandle = Modifier.draggableHandle(),
                            onStep = { step -> DesktopOverviewLayoutRepository.update { it.step(id, step, hidden) } },
                            onRemove = { DesktopOverviewLayoutRepository.update { it.remove(id) } },
                            onDone = { editing = false },
                            tag = "settings_overview_tile_${spec.destination.name}",
                        ) {
                            OverviewTile(spec, texts, servicesColumns = lanes)
                        }
                    }
                }
                items(shownCards, key = { it }) { id ->
                    val spec = model.cards.getValue(id)
                    ReorderableItem(reorder, key = id, enabled = editing, animateItemModifier = Modifier.animateItem(placementSpec = if (editing) PlacementSpring else null)) { dragging ->
                        OverviewEditable(
                            editing = editing,
                            dragging = dragging,
                            glowing = glowId == id,
                            onGlowDone = { if (glowId == id) glowId = null },
                            shape = OverviewCardShape,
                            moveLabel = texts.move(spec.label),
                            removeLabel = texts.remove(spec.label),
                            dragHandle = Modifier.draggableHandle(),
                            onStep = { step -> DesktopOverviewLayoutRepository.update { it.step(id, step, hidden) } },
                            onRemove = { DesktopOverviewLayoutRepository.update { it.remove(id) } },
                            onDone = { editing = false },
                            tag = "settings_overview_card_${id.removePrefix("card:")}_frame",
                        ) {
                            OverviewCardBody(spec, texts.open)
                        }
                    }
                }
                if (!editing && !isEmpty) {
                    item(key = "add_card") { OverviewAddCard(texts.add, openAdd) }
                }
            }
        }
    }

    OverviewAddPopover(
        state = addState,
        anchor = addAnchor,
        layout = layout,
        model = model,
        destinations = destinations,
        entries = entries,
        onAdd = { id ->
            DesktopOverviewLayoutRepository.update { it.add(id) }
            glowId = id
        },
        onDismiss = { adding = false },
    )
}

@Composable
private fun OverviewHeader(
    texts: OverviewTexts,
    editing: Boolean,
    onAdd: (Rect) -> Unit,
    onEdit: () -> Unit,
    onDone: () -> Unit,
    onReset: () -> Unit,
) {
    var addRect by remember { mutableStateOf(Rect.Zero) }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            SettingsEyebrow(texts.eyebrow)
            Text(texts.title, style = redesignText(34.sp, FontWeight.Bold, letterSpacing = (-0.03).em, lineHeight = 40.sp), modifier = Modifier.padding(top = 2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RedesignPillButton(
                label = texts.add,
                onClick = { onAdd(addRect) },
                leading = Icons.Rounded.Add,
                modifier = Modifier.onGloballyPositioned { addRect = it.boundsInWindow() }.testTag("settings_overview_add"),
            )
            AnimatedContent(
                targetState = editing,
                transitionSpec = { fadeIn(tween(200, delayMillis = 40)) togetherWith fadeOut(tween(160)) },
                label = "overview_edit_buttons",
            ) { isEditing ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isEditing) {
                        RedesignPillButton(texts.reset, onReset, modifier = Modifier.testTag("settings_overview_reset"))
                        RedesignPillButton(texts.done, onDone, primary = true, modifier = Modifier.testTag("settings_overview_done"))
                    } else {
                        RedesignPillButton(texts.edit, onEdit, modifier = Modifier.testTag("settings_overview_edit"))
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewEmpty(texts: OverviewTexts, onAdd: (Rect) -> Unit) {
    var rect by remember { mutableStateOf(Rect.Zero) }
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp).testTag("settings_overview_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(texts.empty, style = redesignText(14.sp, color = RedesignColors.textMuted))
        RedesignPillButton(
            label = texts.add,
            onClick = { onAdd(rect) },
            leading = Icons.Rounded.Add,
            primary = true,
            modifier = Modifier.onGloballyPositioned { rect = it.boundsInWindow() },
        )
    }
}

/** The dashed Add card after the last card (`pinned_grid()`), opening the same popover. */
@Composable
private fun OverviewAddCard(label: String, onAdd: (Rect) -> Unit) {
    var rect by remember { mutableStateOf(Rect.Zero) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val ink by animateColorAsState(if (hovered) RedesignColors.textPrimary else RedesignColors.textMuted, tween(160), label = "overview_add_card")
    val line by animateColorAsState(Color.White.copy(alpha = if (hovered) 0.32f else 0.18f), tween(160), label = "overview_add_line")
    Box(
        Modifier.fillMaxWidth().heightIn(min = 96.dp)
            .onGloballyPositioned { rect = it.boundsInWindow() }
            .dashedOutline(line, OverviewCardShape, 18.dp)
            .clip(OverviewCardShape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onAdd(rect) }
            .testTag("settings_overview_add_card"),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
            Text(label, style = redesignText(13.5.sp, color = ink))
        }
    }
}

/**
 * A tile or card on the board. At rest: the frosted surface. In Edit: a dashed outline, the grip and
 * × (28 dp ghost buttons inset 10 dp), controls at 60% that ignore clicks, and keyboard focus for
 * Option+arrows, Delete and Return. A just-added item glows mint for a moment.
 */
@Composable
private fun OverviewEditable(
    editing: Boolean,
    dragging: Boolean,
    glowing: Boolean,
    onGlowDone: () -> Unit,
    shape: Shape,
    moveLabel: String,
    removeLabel: String,
    dragHandle: Modifier,
    onStep: (Int) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
    tag: String,
    content: @Composable () -> Unit,
) {
    val corner = if (shape == OverviewTileShape) 22.dp else 18.dp
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val contentAlpha by animateFloatAsState(if (editing) 0.6f else 1f, tween(200), label = "overview_inert")
    val lift by animateFloatAsState(if (dragging) 1f else 0f, tween(220, easing = FastOutSlowInEasing), label = "overview_lift")
    val solidLine by animateColorAsState(if (editing) Color.Transparent else OverviewLine, tween(200), label = "overview_line")
    val dashLine by animateColorAsState(if (editing) Color.White.copy(alpha = 0.3f) else Color.Transparent, tween(200), label = "overview_dash")
    val glow = remember { Animatable(0f) }
    LaunchedEffect(glowing) {
        if (!glowing) return@LaunchedEffect
        glow.snapTo(1f)
        glow.animateTo(0f, tween(1400, delayMillis = 300))
        onGlowDone()
    }
    Box(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                val scale = 1f + 0.015f * lift
                scaleX = scale
                scaleY = scale
            }
            .shadow((26 * lift).dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .settingsFocusRing(focused, corner)
            .drawBehind {
                if (glow.value > 0f) {
                    val inset = 2.dp.toPx()
                    drawRoundRect(
                        GlowMint.copy(alpha = 0.8f * glow.value),
                        topLeft = androidx.compose.ui.geometry.Offset(-inset, -inset),
                        size = androidx.compose.ui.geometry.Size(size.width + inset * 2, size.height + inset * 2),
                        cornerRadius = CornerRadius(corner.toPx() + inset),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            .clip(shape)
            .background(OverviewFill)
            .border(1.dp, solidLine, shape)
            .dashedOutline(dashLine, shape, corner)
            .focusable(enabled = editing, interactionSource = interaction)
            .onPreviewKeyEvent { event ->
                if (!editing || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.isAltPressed && (event.key == Key.DirectionUp || event.key == Key.DirectionLeft) -> { onStep(-1); true }
                    event.isAltPressed && (event.key == Key.DirectionDown || event.key == Key.DirectionRight) -> { onStep(1); true }
                    event.key == Key.Delete || event.key == Key.Backspace -> { onRemove(); true }
                    event.key == Key.Enter || event.key == Key.NumPadEnter -> { onDone(); true }
                    else -> false
                }
            }
            .testTag(tag),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .graphicsLayer { alpha = contentAlpha }
                // Edit: the item's own controls are inert (clicks are swallowed before they reach them).
                // The wheel passes through, so the board still scrolls under the pointer.
                .pointerInput(editing) {
                    if (!editing) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Scroll) event.changes.forEach { it.consume() }
                        }
                    }
                },
        ) { content() }
        AnimatedVisibility(
            visible = editing,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditToolButton(Icons.Rounded.DragIndicator, moveLabel, onClick = null, modifier = dragHandle, tag = "${tag}_grip")
                EditToolButton(Icons.Rounded.Close, removeLabel, onClick = onRemove, tag = "${tag}_remove")
            }
        }
    }
}

@Composable
private fun EditToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: (() -> Unit)?, tag: String, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(Color.White.copy(alpha = if (hovered) 0.24f else 0.14f), tween(160), label = "overview_tool")
    Box(
        modifier.size(28.dp).clip(CircleShape).background(fill).hoverable(interaction)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = label }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RedesignColors.textPrimary, modifier = Modifier.size(if (onClick == null) 15.dp else 14.dp))
    }
}

/** A tile's inside, by kind (`t_profile()`, `t_look()`, `t_downloads()`, `t_update()`, `t_services()`, `gtile()`). */
@Composable
private fun OverviewTile(spec: OverviewTileSpec, texts: OverviewTexts, servicesColumns: Int) {
    val tag = "settings_overview_tile_${spec.destination.name}"
    val summary = spec.content is OverviewTileContent.Summary
    Column(Modifier.fillMaxWidth().padding(horizontal = if (summary) 18.dp else 20.dp, vertical = if (summary) 14.dp else 18.dp)) {
        when (val content = spec.content) {
            is OverviewTileContent.Profile -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ActiveProfileMiniAvatar(content.profile, content.avatars, selected = false, size = 56)
                    Column(Modifier.weight(1f)) {
                        Text(
                            content.name.ifBlank { spec.title },
                            style = redesignText(19.sp, FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(role = Role.Button, onClick = spec.onOpen).testTag("${tag}_title"),
                        )
                        Text(content.account, style = redesignText(13.sp, color = RedesignColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (content.chips.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        content.chips.forEach { (text, ok) -> OverviewChip(text, ok) }
                    }
                }
                FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content.actions.forEachIndexed { i, action -> OverviewControlView(action, "${tag}_action_$i") }
                }
            }
            is OverviewTileContent.Look -> {
                OverviewTileHeading(spec.icon, spec.title, spec.onOpen, "${tag}_title", Modifier.padding(bottom = 10.dp))
                Box(Modifier.padding(bottom = 10.dp)) {
                    SettingsSwatches(content.swatches, content.selected, content.onSwatch, tag = "${tag}_swatch")
                }
                content.rows.forEachIndexed { i, row -> OverviewTileRowView(row, "${tag}_row_$i") }
            }
            is OverviewTileContent.Summary -> {
                OverviewTileHeading(spec.icon, spec.title, spec.onOpen, "${tag}_title", Modifier.padding(bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(content.line, style = redesignText(13.sp, color = RedesignColors.textMuted), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    content.action?.let { OverviewControlView(it, "${tag}_action") }
                }
            }
            is OverviewTileContent.Services -> {
                OverviewTileHeading(spec.icon, spec.title, spec.onOpen, "${tag}_title", Modifier.padding(bottom = 12.dp))
                content.rows.chunked(servicesColumns).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        line.forEach { row ->
                            Box(Modifier.weight(1f)) { OverviewServiceRowView(row, "${tag}_${row.name}") }
                        }
                        repeat(servicesColumns - line.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
            is OverviewTileContent.Generic -> {
                OverviewTileHeading(spec.icon, spec.title, spec.onOpen, "${tag}_title", Modifier.padding(bottom = 4.dp))
                Text(content.status, style = redesignText(13.sp, color = RedesignColors.textMuted), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
                if (content.rows.isEmpty()) {
                    OverviewOpenLink(texts.open, spec.onOpen, "${tag}_open")
                } else {
                    content.rows.forEachIndexed { i, row -> OverviewTileRowView(row, "${tag}_row_$i") }
                }
            }
        }
    }
}

/** Edit's dashed outline (`border:1.5px dashed`), drawn inside the shape. */
private fun Modifier.dashedOutline(color: Color, @Suppress("UNUSED_PARAMETER") shape: Shape, corner: Dp): Modifier = drawWithContent {
    drawContent()
    if (color.alpha <= 0f) return@drawWithContent
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(corner.toPx() - stroke / 2),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
    )
}

/** The viewport under the top bar fades its top 24 dp once the board has scrolled, like every Settings page. */
@Composable
private fun Modifier.overviewScrollFade(state: LazyStaggeredGridState): Modifier {
    val density = LocalDensity.current
    val strength by remember(state) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f
            else (state.firstVisibleItemScrollOffset / with(density) { 24.dp.toPx() }).coerceIn(0f, 1f)
        }
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - strength), 1f to Color.Black, startY = 0f, endY = 24.dp.toPx()),
                blendMode = BlendMode.DstIn,
            )
        }
}
