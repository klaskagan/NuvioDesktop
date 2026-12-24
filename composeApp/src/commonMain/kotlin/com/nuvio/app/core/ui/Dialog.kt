package com.nuvio.app.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.nuvio.app.isDesktop

enum class DialogButtonStyle {
    Primary,
    Secondary,
    Destructive,
}

/** True inside a dialog drawn in the redesign's style, so its buttons and options match it. */
private val LocalRedesignDialog = staticCompositionLocalOf { false }

/** The redesign's dialog panel: near-black, 22 dp corners, a hairline. Settings' own dialogs use it too. */
internal val RedesignDialogShape = RoundedCornerShape(22.dp)
internal val RedesignDialogFill = Color(0xF7141519)
internal val RedesignDialogEdge = Color.White.copy(alpha = 0.12f)
internal val RedesignDialogPadding = 26.dp

/**
 * The app's dialog. On desktop it is the redesign's panel, which fades and settles in; mobile and the
 * [LocalClassicLook] screens keep the older one. [shown] lets the owner play the exit before removing
 * it (see [NuvioStatusModal]). [classic] is for the PIN pad, which keeps its look wherever it opens.
 */
@Composable
fun DialogSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
    properties: DialogProperties = DialogProperties(),
    shown: MutableTransitionState<Boolean> = remember { MutableTransitionState(false) },
    classic: Boolean = LocalClassicLook.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!isDesktop || classic) {
        CompositionLocalProvider(LocalClassicLook provides classic) {
            ClassicDialogSurface(onDismissRequest, modifier, title, message, properties, content)
        }
        return
    }
    RedesignDialogPanel(onDismissRequest, modifier, properties, shown) {
        Column(
            modifier = Modifier.padding(RedesignDialogPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) {
                Text(title, style = redesignText(20.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking))
            }
            if (message != null) {
                Text(message, style = redesignText(14.sp, color = RedesignColors.textSecondary, lineHeight = 21.sp))
            }
            content()
        }
    }
}

/** The desktop dialog's panel and motion without its padding, for content that lays out its own edges. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RedesignDialogPanel(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    shown: MutableTransitionState<Boolean> = remember { MutableTransitionState(false) },
    content: @Composable () -> Unit,
) {
    com.nuvio.app.navigation.BlockDesktopHistoryGestures()
    LaunchedEffect(shown) { if (!shown.currentState) shown.targetState = true }
    val transition = rememberTransition(shown, label = "dialog")
    val alpha by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "dialog_alpha") { if (it) 1f else 0f }
    val scale by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "dialog_scale") { if (it) 1f else 0.96f }
    val width = MaterialTheme.nuvio.components.dialogMaxWidth
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.platformTouchScroll(),
        properties = properties,
    ) {
        RedesignTypography {
            Surface(
                modifier = Modifier
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .then(modifier),
                shape = RedesignDialogShape,
                color = RedesignDialogFill,
                contentColor = RedesignColors.textPrimary,
                border = BorderStroke(1.dp, RedesignDialogEdge),
            ) {
                CompositionLocalProvider(LocalRedesignDialog provides true, content = content)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassicDialogSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    title: String?,
    message: String?,
    properties: DialogProperties,
    content: @Composable ColumnScope.() -> Unit,
) {
    com.nuvio.app.navigation.BlockDesktopHistoryGestures()
    val tokens = MaterialTheme.nuvio
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.platformTouchScroll(),
        properties = properties,
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = tokens.components.dialogMaxWidth),
            shape = tokens.shapes.dialog,
            color = tokens.colors.surfaceDialog,
            contentColor = tokens.colors.textPrimary,
            border = BorderStroke(tokens.borders.thin, SurfaceEdge),
        ) {
            Column(
                modifier = Modifier.padding(tokens.spacing.dialogPadding),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.listGap),
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.colors.textPrimary,
                    )
                }
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textSecondary,
                    )
                }
                content()
            }
        }
    }
}

/** A dialog's actions. In the redesign they sit at the right at their own width, the main one last. */
@Composable
fun DialogButtons(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val redesign = LocalRedesignDialog.current
    Layout(
        content = content,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = NuvioTokens.Space.s8),
    ) { measurables, constraints ->
        val gap = (if (redesign) 8.dp else NuvioTokens.Space.s10).roundToPx()
        val width = constraints.maxWidth
        if (redesign) {
            val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
            if (natural.sum() + gap * (measurables.size - 1).coerceAtLeast(0) <= width) {
                val placeables = measurables.map { it.measure(Constraints(maxWidth = width)) }
                val height = placeables.maxOfOrNull { it.height } ?: 0
                return@Layout layout(width, height) {
                    var x = width - placeables.sumOf { it.width } - gap * (placeables.size - 1).coerceAtLeast(0)
                    placeables.forEach { placeable ->
                        placeable.placeRelative(x, (height - placeable.height) / 2)
                        x += placeable.width + gap
                    }
                }
            }
        }
        val totalGap = gap * (measurables.size - 1).coerceAtLeast(0)
        val itemWidth = (width - totalGap) / measurables.size.coerceAtLeast(1)
        if (measurables.all { it.maxIntrinsicWidth(constraints.maxHeight) <= itemWidth }) {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(itemWidth)) }
            layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(index * (itemWidth + gap), 0)
                }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }.asReversed()
            layout(width, placeables.sumOf { it.height } + totalGap) {
                var y = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height + gap
                }
            }
        }
    }
}

@Composable
fun DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DialogButtonStyle = DialogButtonStyle.Secondary,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    if (LocalRedesignDialog.current) {
        RedesignPillButton(
            label = text,
            onClick = onClick,
            modifier = modifier,
            primary = style == DialogButtonStyle.Primary,
            danger = style == DialogButtonStyle.Destructive,
            enabled = enabled,
            loading = loading,
        )
        return
    }
    val tokens = MaterialTheme.nuvio
    val containerColor = when (style) {
        DialogButtonStyle.Primary -> tokens.colors.accent
        DialogButtonStyle.Secondary -> tokens.colors.textPrimary.copy(alpha = tokens.opacity.hover)
        DialogButtonStyle.Destructive -> tokens.colors.danger
    }
    val contentColor = if (style == DialogButtonStyle.Secondary) tokens.colors.textPrimary else tokens.colors.onAccent
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = NuvioTokens.Space.s48),
        enabled = enabled && !loading,
        elevation = ButtonDefaults.buttonElevation(
            hoveredElevation = 0.dp,
        ),
        shape = tokens.shapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = containerColor.alpha * tokens.opacity.disabled),
            disabledContentColor = contentColor.copy(alpha = tokens.opacity.disabled),
        ),
        contentPadding = PaddingValues(horizontal = NuvioTokens.Space.s16),
    ) {
        if (loading) {
            NuvioLoadingIndicator(
                modifier = Modifier.size(tokens.icons.sm),
                color = contentColor,
            )
            Spacer(modifier = Modifier.width(NuvioTokens.Space.s8))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DialogOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    leading: (@Composable () -> Unit)? = null,
) {
    if (LocalRedesignDialog.current) {
        RedesignDialogOption(text, selected, onClick, modifier, description, enabled, role, leading)
        return
    }
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(tokens.shapes.compactCard)
            .background(
                if (selected) {
                    tokens.colors.accent.copy(alpha = tokens.opacity.selected)
                } else {
                    tokens.colors.textPrimary.copy(alpha = tokens.opacity.subtle)
                },
            )
            .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
            .padding(horizontal = NuvioTokens.Space.s14, vertical = NuvioTokens.Space.s12),
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s2),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else null,
                color = if (enabled) tokens.colors.textPrimary else tokens.colors.textDisabled,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = tokens.colors.accent,
                modifier = Modifier.size(tokens.icons.md),
            )
        }
    }
}

private val DialogOptionShape = RoundedCornerShape(12.dp)

@Composable
private fun RedesignDialogOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    description: String?,
    enabled: Boolean,
    role: Role,
    leading: (@Composable () -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        Color.White.copy(alpha = if (selected) 0.12f else if (hovered && enabled) 0.09f else 0.05f),
        tween(160),
        label = "dialog_option_fill",
    )
    val check by animateFloatAsState(if (selected) 1f else 0f, tween(160), label = "dialog_option_check")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DialogOptionShape)
            .background(fill)
            // Options sit in scrolling lists that clip them: the ring stays inside.
            .redesignFocusRing(interaction, corner = 12.dp, gap = (-2).dp)
            .hoverable(interaction)
            .selectable(selected = selected, interactionSource = interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = redesignText(14.sp, if (selected) FontWeight.SemiBold else FontWeight.Medium, if (enabled) RedesignColors.textPrimary else RedesignColors.textMuted))
            if (description != null) {
                Text(description, style = redesignText(12.sp, color = RedesignColors.textMuted, lineHeight = 17.sp))
            }
        }
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = RedesignColors.textPrimary,
            modifier = Modifier.size(18.dp).graphicsLayer { alpha = check },
        )
    }
}
