package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.LocalRedesignMenuSurface
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.details.components.BoardAnchoredPopover
import com.nuvio.app.features.details.components.BoardPopoverPlacement
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.typingField
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private val PopoverShape = RoundedCornerShape(20.dp)
private val PopoverEdge = Color.White.copy(alpha = 0.12f)

/** One result in the Add popover: a section (added as a tile) or a setting (added as a card). */
private data class AddResult(val id: String, val name: String, val crumb: String, val isSection: Boolean, val status: String?)

/**
 * Add on Overview (design frame "Adding to Overview"): one search popover over the dimmed page,
 * searching the same registry as Settings search. Results split into Sections and Settings, each
 * labelled as on its page. What's already there says On Overview, or In … tile when a tile shows it.
 * Add drops it at the end with a glow and the popover stays open. With no query it lists suggestions.
 */
@Composable
internal fun OverviewAddPopover(
    state: MutableTransitionState<Boolean>,
    anchor: Rect,
    layout: DesktopOverviewLayout,
    model: OverviewModel,
    destinations: List<DesktopSettingsDestination>,
    entries: List<SettingsSearchEntry>,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(state.targetState) { if (!state.targetState) query = "" }
    val railTitles = destinations.associateWith { stringResource(it.titleRes) }
    val groupLabels = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) }
    val placeholder = stringResource(Res.string.settings_overview_add_search)
    val sectionsLabel = stringResource(Res.string.settings_overview_add_sections)
    val settingsLabel = stringResource(Res.string.settings_overview_add_settings)
    val suggestedLabel = stringResource(Res.string.settings_overview_add_suggested)
    val sectionKind = stringResource(Res.string.settings_overview_kind_section)
    val settingKind = stringResource(Res.string.settings_overview_kind_setting)
    val onOverview = stringResource(Res.string.settings_overview_on_overview)
    val inTilePattern = stringResource(Res.string.settings_overview_in_tile, "\u0000")
    val noMatchPattern = stringResource(Res.string.settings_overview_add_no_match, "\u0000")
    val addLabel = stringResource(Res.string.settings_overview_add)

    fun sectionResult(destination: DesktopSettingsDestination): AddResult {
        val id = tileId(destination)
        return AddResult(id, railTitles[destination].orEmpty(), destination.group?.let(groupLabels::getValue).orEmpty(), true, onOverview.takeIf { id in layout })
    }
    fun settingResult(id: String): AddResult? {
        val card = model.cards[id] ?: return null
        val key = id.overviewCardKey() ?: return null
        val status = when {
            id in layout -> onOverview
            else -> model.tileHolding(key, layout)?.let { inTilePattern.replace("\u0000", it.title) }
        }
        return AddResult(id, card.label, card.crumb, false, status)
    }

    val terms = settingsSearchTerms(query)
    val sectionDestinations = destinations.filter { it != DesktopSettingsDestination.Overview && tileId(it) in model.tiles }
    val sections: List<AddResult>
    val settings: List<AddResult>
    val suggested: List<AddResult>
    if (terms.isEmpty()) {
        sections = emptyList()
        settings = emptyList()
        // Suggestions live here, not on the page: the starting set you removed, then a few common ones.
        val ids = DesktopOverviewLayout.Default.ids + listOf(
            tileId(DesktopSettingsDestination.Subtitles),
            tileId(DesktopSettingsDestination.Player),
            cardId("playback-secondary-subtitles"),
            tileId(DesktopSettingsDestination.Addons),
            cardId("trakt-comments"),
        )
        suggested = ids.filter { it !in layout }.mapNotNull { id ->
            id.overviewTileDestination()?.takeIf { it in sectionDestinations }?.let(::sectionResult) ?: settingResult(id)
        }.take(8)
    } else {
        suggested = emptyList()
        sections = sectionDestinations.filter { d ->
            val text = (railTitles[d].orEmpty() + " " + d.group?.let(groupLabels::getValue).orEmpty()).lowercase()
            terms.all { text.contains(it) }
        }.map(::sectionResult)
        settings = desktopSettingsSearch(query, entries.filter { !it.isPageEntry }, destinations, railTitles)
            .groups.flatMap { it.entries }
            .mapNotNull { settingResult(cardId(it.key)) }
            .take(40)
    }
    val firstAddable = (suggested + sections + settings).firstOrNull { it.status == null }

    BoardAnchoredPopover(state = state, anchor = anchor, tile = anchor, placement = BoardPopoverPlacement.Below, onDismiss = onDismiss) {
        RedesignTypography {
            val surface = LocalRedesignMenuSurface.current
            val field = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { field.requestFocus() }
            }
            Column(
                Modifier.width(470.dp)
                    .shadow(30.dp, PopoverShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(PopoverShape).background(surface).border(1.dp, PopoverEdge, PopoverShape)
                    .padding(16.dp)
                    .testTag("settings_overview_add_popover"),
            ) {
                AddSearchField(query, { query = it }, placeholder, field, onSubmit = { firstAddable?.let { onAdd(it.id) } })
                Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    when {
                        terms.isEmpty() -> {
                            if (suggested.isNotEmpty()) AddHeading(suggestedLabel)
                            suggested.forEach { AddRow(it, if (it.isSection) sectionKind else settingKind, addLabel, onAdd) }
                        }
                        sections.isEmpty() && settings.isEmpty() -> Text(
                            noMatchPattern.replace("\u0000", query.trim()),
                            style = redesignText(13.5.sp, color = RedesignColors.textMuted),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 18.dp).testTag("settings_overview_add_no_match"),
                        )
                        else -> {
                            if (sections.isNotEmpty()) {
                                AddHeading(sectionsLabel)
                                sections.forEach { AddRow(it, sectionKind, addLabel, onAdd) }
                            }
                            if (settings.isNotEmpty()) {
                                AddHeading(settingsLabel)
                                settings.forEach { AddRow(it, settingKind, addLabel, onAdd) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddHeading(text: String) {
    Text(text, style = redesignText(12.5.sp, FontWeight.SemiBold, RedesignColors.textSecondary), modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun AddRow(result: AddResult, kind: String, addLabel: String, onAdd: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val addable = result.status == null
    val fill by animateColorAsState(if (hovered && addable) Color.White.copy(alpha = 0.07f) else Color.Transparent, tween(140), label = "overview_add_row")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(fill).hoverable(interaction)
            .then(if (addable) Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button) { onAdd(result.id) } else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("settings_overview_add_${result.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(result.name, style = redesignText(14.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (result.crumb.isNotBlank()) {
                Text(result.crumb, style = redesignText(12.sp, color = RedesignColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        OverviewChip(kind)
        if (addable) {
            val ink by animateColorAsState(if (hovered) RedesignColors.textPrimary else RedesignColors.textSecondary, tween(140), label = "overview_add_ink")
            Row(
                Modifier.height(30.dp).clip(CircleShape)
                    .background(if (hovered) Color(0xFFF5F6F7) else RedesignColors.fill)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tint = if (hovered) Color(0xFF0B0C0E) else ink
                Icon(Icons.Rounded.Add, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                Text(addLabel, style = redesignText(12.5.sp, FontWeight.SemiBold, tint))
            }
        } else {
            Text(result.status.orEmpty(), style = redesignText(12.5.sp, color = RedesignColors.textMuted), maxLines = 1)
        }
    }
}

@Composable
private fun AddSearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String, focus: FocusRequester, onSubmit: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(shape).background(RedesignColors.fill)
            .border(1.dp, RedesignColors.hairlineFocused, shape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(placeholder, style = redesignText(14.sp, color = RedesignColors.textMuted), maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = redesignText(14.sp),
                cursorBrush = SolidColor(RedesignColors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).typingField().testTag("settings_overview_add_search"),
            )
        }
        Text("esc", style = redesignText(11.sp, FontWeight.SemiBold, RedesignColors.textMuted), modifier = Modifier.border(1.dp, RedesignColors.hairline, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}
