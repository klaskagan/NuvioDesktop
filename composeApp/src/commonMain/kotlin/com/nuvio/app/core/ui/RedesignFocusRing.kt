package com.nuvio.app.core.ui

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager

/** The one keyboard focus ring: 2 dp of white at 70%. */
internal val RedesignFocusRingColor = Color.White.copy(alpha = 0.7f)
internal val RedesignFocusRingWidth = 2.dp

/** Space between a control and its ring. */
internal val RedesignFocusRingGap = 3.dp

/**
 * Focus that should show a ring: keyboard focus only. A mouse click also focuses a clickable, and
 * the ring then stayed on the clicked item (NUVIO-BUG-87). After a press the ring stays hidden
 * until the item loses focus, so Tab and the arrow keys still show it.
 */
@Composable
internal fun MutableInteractionSource.collectIsKeyboardFocusedAsState(): State<Boolean> {
    val focused = collectIsFocusedAsState()
    val pressedSinceFocus = remember { mutableStateOf(false) }
    LaunchedEffect(this) {
        interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressedSinceFocus.value = true
                is FocusInteraction.Unfocus -> pressedSinceFocus.value = false
            }
        }
    }
    return remember { derivedStateOf { focused.value && !pressedSinceFocus.value } }
}

/**
 * Draws the ring [gap] outside a control with [corner] rounding. Place it before the control's own
 * `clip`, which would cut it off. A control inside a clipped track or menu passes a smaller gap; a
 * negative one draws the ring inside the control, and then belongs after its background.
 */
internal fun Modifier.redesignFocusRing(focused: Boolean, corner: Dp = 12.dp, gap: Dp = RedesignFocusRingGap): Modifier = drawBehind {
    if (!focused) return@drawBehind
    val stroke = RedesignFocusRingWidth.toPx()
    val inset = -(gap.toPx() + stroke / 2f)
    drawRoundRect(
        color = RedesignFocusRingColor,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius((corner.toPx() + gap.toPx()).coerceAtLeast(0f)),
        style = Stroke(stroke),
    )
}

/**
 * The ring for a shared redesign control, from its own [interaction]. It shows while the keyboard is
 * in use, and never beside the controller selection's own ring (NUVIO-BUG-69).
 */
@Composable
internal fun Modifier.redesignFocusRing(interaction: MutableInteractionSource, corner: Dp, gap: Dp = RedesignFocusRingGap): Modifier {
    val focused by interaction.collectIsKeyboardFocusedAsState()
    val navigating by ControllerManager.isNavigationActive.collectAsState()
    val engineSelection by ControllerFocusEngine.focusedNodeId.collectAsState()
    return redesignFocusRing(focused && navigating && engineSelection == null && !LocalClassicLook.current, corner, gap)
}
