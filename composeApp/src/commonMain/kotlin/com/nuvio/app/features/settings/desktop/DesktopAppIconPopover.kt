package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.LocalRedesignMenuSurface
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.AppIconOption
import com.nuvio.app.features.settings.AppIconSettingsState
import com.nuvio.app.features.settings.AppIconThumbnail
import com.nuvio.app.features.settings.labelResource
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_app_icon_restart_note
import nuvio.composeapp.generated.resources.settings_appearance_app_icon_change_failed
import org.jetbrains.compose.resources.stringResource

/**
 * The design's App icon chooser ("Editors · App icon"): a small popover under the row's pill, end
 * aligned like the Settings dropdowns, with every icon and its name in a grid of three. The current
 * icon is ringed and a pending one shows a spinner. Place it in the same Box as the pill. Picking a
 * different icon calls [onPick] (the page confirms the restart). Esc or a click outside closes it.
 */
@Composable
internal fun DesktopAppIconPopover(
    visible: MutableTransitionState<Boolean>,
    state: AppIconSettingsState,
    onPick: (AppIconOption) -> Unit,
) {
    if (!(visible.currentState || visible.targetState)) return
    val dismiss = { visible.targetState = false }
    OverlayEscapeHandler { dismiss() }
    val gapPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    val marginPx = with(LocalDensity.current) { 16.dp.roundToPx() }
    val provider = remember(gapPx, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = (anchorBounds.right - popupContentSize.width)
                    .coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                val below = anchorBounds.bottom + gapPx
                val y = if (below + popupContentSize.height <= windowSize.height - marginPx) below
                    else (anchorBounds.top - gapPx - popupContentSize.height).coerceAtLeast(marginPx)
                return IntOffset(x, y)
            }
        }
    }
    val origin = TransformOrigin(1f, 0f)
    val failed = stringResource(Res.string.settings_appearance_app_icon_change_failed)
    val note = stringResource(Res.string.settings_app_icon_restart_note)
    val labels = AppIconOption.entries.associateWith { stringResource(it.labelResource) }
    Popup(popupPositionProvider = provider, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.96f, transformOrigin = origin),
            exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.97f, transformOrigin = origin),
        ) {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.width(380.dp).clip(shape).background(LocalRedesignMenuSurface.current)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                    .padding(16.dp)
                    .testTag("appearance_app_icon_popover"),
            ) {
                AnimatedVisibility(state.changeFailed, enter = fadeIn(tween(160)) + expandVertically(tween(160)), exit = fadeOut(tween(120)) + shrinkVertically(tween(160))) {
                    Text(failed, style = redesignText(12.5.sp, color = Color(0xFFF3A2A2)), modifier = Modifier.padding(bottom = 12.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppIconOption.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { icon ->
                                IconChoice(
                                    icon = icon,
                                    label = labels.getValue(icon),
                                    selected = state.selected == icon,
                                    pending = state.pending == icon,
                                    enabled = state.pending == null,
                                    onClick = { if (icon != state.selected) onPick(icon) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Text(note, style = redesignText(12.sp, color = RedesignColors.textMuted), modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun IconChoice(
    icon: AppIconOption,
    label: String,
    selected: Boolean,
    pending: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateColorAsState(if (hovered && enabled) Color.White.copy(alpha = 0.06f) else Color.Transparent, tween(140), label = "app_icon_fill")
    val ring by animateColorAsState(if (selected) RedesignColors.textPrimary else Color.Transparent, tween(160), label = "app_icon_ring")
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(fill)
            .settingsFocusRing(focused, 14.dp)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag("appearance_app_icon_${icon.key}")
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.border(2.dp, ring, RoundedCornerShape(18.dp)).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIconThumbnail(icon, Modifier.size(56.dp), cornerRadius = 14.dp)
            if (pending) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    NuvioLoadingIndicator(color = Color.White, size = 16.dp)
                }
            }
        }
        Text(
            label,
            style = redesignText(11.5.sp, if (selected) FontWeight.SemiBold else FontWeight.Medium, if (selected) RedesignColors.textPrimary else RedesignColors.textMuted),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
        )
    }
}
