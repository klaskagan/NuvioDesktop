package com.nuvio.app.features.settings.desktop

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuButton
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignPillGroup
import com.nuvio.app.core.ui.RedesignSwitch
import com.nuvio.app.core.ui.redesignText

/*
 * What a tile or card on Overview shows, described as plain data. Everything here is built in the
 * Overview page's own composition, with every string already resolved, because the board is a lazy
 * grid and a first `stringResource` load inside lazy items can hang (project skill, "Resolve strings
 * outside lazy items").
 */

/** One live control: the same control the setting has on its page. */
internal sealed interface OverviewControl {
    data class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit) : OverviewControl

    /** 2 to 4 short exclusive options. Drawn under the label so long labels fit a lane. */
    data class Choice(val options: List<String>, val selected: String, val labels: Map<String, String>, val onSelect: (String) -> Unit) : OverviewControl

    data class Menu(val label: String, val options: List<RedesignMenuOption<String>>, val selected: String?, val onSelect: (String) -> Unit) : OverviewControl

    data class Action(val label: String, val onClick: () -> Unit, val busy: Boolean = false, val icon: ImageVector? = null, val primary: Boolean = false) : OverviewControl
}

/** A setting's card: its page label above, its own label, an optional muted line, and its control. */
internal data class OverviewCardSpec(
    val id: String,
    val crumb: String,
    val label: String,
    val sub: String? = null,
    /** Null: no live control on Overview yet, so the card opens the setting's page. */
    val control: OverviewControl?,
    val onOpen: () -> Unit,
)

/** A row inside a section tile: the page's label and its control. */
internal data class OverviewTileRow(val label: String, val control: OverviewControl)

/** One connected service on the Services tile. */
internal data class OverviewServiceRow(
    val name: String,
    val status: String,
    val connected: Boolean,
    val brand: Brush,
    val onOpen: () -> Unit,
)

internal val OverviewCardShape = RoundedCornerShape(18.dp)
internal val OverviewTileShape = RoundedCornerShape(22.dp)
internal val OverviewFill = Color(0xFF18191D).copy(alpha = 0.62f)
internal val OverviewLine = Color.White.copy(alpha = 0.08f)
private val StatusMint = Color(0xFFBFE6D4)

/** A status chip. Mint is only for a good status (design "Which control"). */
@Composable
internal fun OverviewChip(text: String, ok: Boolean = false, modifier: Modifier = Modifier) {
    Box(
        modifier.height(24.dp).clip(CircleShape)
            .background(if (ok) StatusMint.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = redesignText(11.5.sp, FontWeight.SemiBold, if (ok) StatusMint else RedesignColors.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The control a card or tile row shows. */
@Composable
internal fun OverviewControlView(control: OverviewControl, tag: String, fill: Boolean = false) {
    when (control) {
        is OverviewControl.Toggle -> Box(
            Modifier.clip(CircleShape)
                .clickable(role = Role.Switch) { control.onChange(!control.checked) }
                .semantics { toggleableState = if (control.checked) ToggleableState.On else ToggleableState.Off }
                .testTag(tag),
        ) { RedesignSwitch(control.checked) }
        is OverviewControl.Choice -> RedesignPillGroup(
            options = control.options,
            selected = control.selected,
            label = { control.labels[it] ?: it },
            onSelect = control.onSelect,
            fill = fill,
            optionTag = { "${tag}_$it" },
        )
        is OverviewControl.Menu -> RedesignMenuButton(
            label = control.label,
            options = control.options,
            selected = control.selected,
            onSelect = control.onSelect,
            alignEnd = true,
            tag = tag,
        )
        is OverviewControl.Action -> RedesignPillButton(
            label = control.label,
            onClick = { if (!control.busy) control.onClick() },
            leading = control.icon,
            primary = control.primary,
            modifier = Modifier.testTag(tag),
        )
    }
}

/** A setting card's body (`pcard()` in the design): crumb, label and control. */
@Composable
internal fun OverviewCardBody(spec: OverviewCardSpec, openLabel: String) {
    val tag = "settings_overview_card_${spec.id.removePrefix("card:")}"
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            spec.crumb,
            style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 64.dp),
        )
        val choice = spec.control as? OverviewControl.Choice
        LabelBesideControl(
            label = {
                Column {
                    Text(spec.label, style = redesignText(15.sp, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (spec.sub != null) {
                        Text(spec.sub, style = redesignText(12.5.sp, color = RedesignColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            },
            control = when {
                choice != null -> null
                spec.control != null -> ({ OverviewControlView(spec.control, "${tag}_control") })
                else -> ({ OverviewOpenLink(openLabel, spec.onOpen, "${tag}_open") })
            },
            gap = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        if (choice != null) OverviewControlView(choice, "${tag}_control", fill = true)
    }
}

/** "Open ›": a card or tile whose setting has no live control here yet opens its page. */
@Composable
internal fun OverviewOpenLink(label: String, onClick: () -> Unit, tag: String) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val ink by animateColorAsState(if (hovered) RedesignColors.textPrimary else RedesignColors.textSecondary, tween(160), label = "overview_open")
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = redesignText(13.sp, FontWeight.Medium, ink))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
    }
}

/**
 * A tile's heading (`thead()`): the section's icon and name. The name opens the section's page,
 * which the design asks for ("Clicking a tile's title opens its page").
 */
@Composable
internal fun OverviewTileHeading(icon: ImageVector?, title: String, onOpen: () -> Unit, tag: String, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val ink by animateColorAsState(if (hovered) RedesignColors.textPrimary else RedesignColors.textPrimary.copy(alpha = 0.92f), tween(160), label = "overview_tile_head")
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(18.dp))
        Text(title, style = redesignText(15.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (hovered) RedesignColors.textSecondary else Color.Transparent,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** A labelled control row inside a tile (`mini()`): a hairline above, label left, control right. */
@Composable
internal fun OverviewTileRowView(row: OverviewTileRow, tag: String) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(OverviewLine))
        val choice = row.control as? OverviewControl.Choice
        LabelBesideControl(
            label = {
                Text(row.label, style = redesignText(13.5.sp, color = RedesignColors.textSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            control = if (choice == null) ({ OverviewControlView(row.control, tag) }) else null,
            gap = 10.dp,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp),
        )
        if (choice != null) Box(Modifier.padding(bottom = 8.dp)) { OverviewControlView(choice, tag, fill = true) }
    }
}

/** One service on the Services tile (`svc()`): a brand square, the name and a status chip. */
@Composable
internal fun OverviewServiceRowView(row: OverviewServiceRow, tag: String) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(if (hovered) Color.White.copy(alpha = 0.04f) else Color.Transparent, tween(160), label = "overview_service")
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(OverviewLine))
        Row(
            Modifier.fillMaxWidth().height(46.dp).background(fill).hoverable(interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = row.onOpen)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(row.brand),
                contentAlignment = Alignment.Center,
            ) {
                Text(row.name.take(1), style = redesignText(12.sp, FontWeight.ExtraBold, Color.White))
            }
            Text(row.name, style = redesignText(14.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // A long status ("Синхронизировано 07.12.2026, 19:04") took the whole row and hid the name.
            OverviewChip(row.status, ok = row.connected, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/**
 * A label with its control at the end of the same line, or under it when the label's longest word
 * would not fit beside the control. A Russian label ("Предпочитаемый") next to a wide menu broke
 * mid-word ("Предпочи / таемый"). The control then sits under the label, at the end.
 */
@Composable
private fun LabelBesideControl(
    label: @Composable () -> Unit,
    control: (@Composable () -> Unit)?,
    gap: Dp,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(label, control ?: {}),
        modifier = modifier,
    ) { (labelMeasurables, controlMeasurables), constraints ->
        val maxWidth = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val controlPlaceables = controlMeasurables.map { it.measure(Constraints(maxWidth = maxWidth)) }
        val controlWidth = controlPlaceables.maxOfOrNull { it.width } ?: 0
        val controlHeight = controlPlaceables.maxOfOrNull { it.height } ?: 0
        val besideWidth = (maxWidth - controlWidth - if (controlWidth > 0) gapPx else 0).coerceAtLeast(0)
        val longestWord = labelMeasurables.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
        val stacked = controlWidth > 0 && longestWord > besideWidth
        val labelWidth = if (stacked) maxWidth else besideWidth
        val labelPlaceables = labelMeasurables.map { it.measure(Constraints(maxWidth = labelWidth)) }
        val labelHeight = labelPlaceables.maxOfOrNull { it.height } ?: 0
        val height = if (stacked) labelHeight + gapPx / 2 + controlHeight else maxOf(labelHeight, controlHeight)
        val layoutHeight = height.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(maxWidth, layoutHeight) {
            if (stacked) {
                labelPlaceables.forEach { it.place(0, 0) }
                controlPlaceables.forEach { it.place(maxWidth - it.width, labelHeight + gapPx / 2) }
            } else {
                labelPlaceables.forEach { it.place(0, (layoutHeight - it.height) / 2) }
                controlPlaceables.forEach { it.place(maxWidth - it.width, (layoutHeight - it.height) / 2) }
            }
        }
    }
}
