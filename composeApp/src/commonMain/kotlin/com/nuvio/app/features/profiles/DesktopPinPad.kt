package com.nuvio.app.features.profiles

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignDanger
import com.nuvio.app.core.ui.nuvioFocusBorder
import com.nuvio.app.core.ui.redesignText
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.pin_backspace
import nuvio.composeapp.generated.resources.pin_cancel
import nuvio.composeapp.generated.resources.pin_incorrect
import nuvio.composeapp.generated.resources.pin_locked_try_again
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The pad's measures in the top bar's popup and in the sidebar. */
internal enum class DesktopPinPadSize(
    val key: Dp,
    val box: Dp,
    val gap: Dp,
    val corner: Dp,
    val digit: TextUnit,
    val title: TextUnit,
    val titleGap: Dp,
    val note: TextUnit,
    val noteHeight: Dp,
) {
    Popup(key = 42.dp, box = 46.dp, gap = 8.dp, corner = 10.dp, digit = 16.sp, title = 14.sp, titleGap = 14.dp, note = 12.sp, noteHeight = 26.dp),
    Sidebar(key = 34.dp, box = 34.dp, gap = 6.dp, corner = 9.dp, digit = 14.sp, title = 12.sp, titleGap = 8.dp, note = 11.sp, noteHeight = 22.dp),
}

/**
 * The PIN pad of the profile menus in the top bar and in the sidebar, so typing, Backspace and the
 * reason a PIN was refused work the same in both. The menu that shows it claims Esc.
 */
@Composable
internal fun DesktopPinPad(
    title: String,
    size: DesktopPinPadSize,
    verifyPin: suspend (String) -> PinVerifyResult,
    onVerified: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    avatar: (@Composable () -> Unit)? = null,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var noteRoom by remember { mutableStateOf(size.noteHeight) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    fun submitDigit(digit: String) {
        if (pin.length >= 4 || isVerifying) return
        error = null
        pin += digit
        if (pin.length < 4) return
        isVerifying = true
        scope.launch {
            val result = verifyPin(pin)
            // The check falls back to this computer when it is cancelled, so a pad that is gone could still unlock.
            ensureActive()
            if (result.unlocked) {
                onVerified()
            } else {
                error = result.message ?: if (result.retryAfterSeconds > 0) {
                    getString(Res.string.pin_locked_try_again, result.retryAfterSeconds)
                } else {
                    getString(Res.string.pin_incorrect)
                }
                pin = ""
            }
            isVerifying = false
        }
    }

    fun deleteDigit() {
        if (pin.isEmpty() || isVerifying) return
        pin = pin.dropLast(1)
        error = null
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier.fillMaxWidth().focusRequester(focusRequester).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val digit = event.utf16CodePoint.takeIf { it in '0'.code..'9'.code }?.toChar()?.toString()
            when {
                digit != null -> submitDigit(digit)
                event.key == Key.Backspace || event.key == Key.Delete -> deleteDigit()
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            avatar?.let {
                it()
                Spacer(Modifier.width(12.dp))
            }
            Text(title, style = redesignText(size.title, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(size.titleGap))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(size.gap)) {
            repeat(4) { index ->
                PinBox(filled = index < pin.length, next = index == pin.length, failed = error != null, size = size, modifier = Modifier.weight(1f))
            }
        }

        // Room for a one-line message is kept free and a longer one keeps its room, so the keys stay under the pointer.
        Crossfade(error, Modifier.animateContentSize(tween(160)), tween(160), label = "pin_error") { message ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = noteRoom)
                    .onSizeChanged { noteRoom = maxOf(noteRoom, with(density) { it.height.toDp() }) }
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (message != null) {
                    Text(message, style = redesignText(size.note, FontWeight.Medium, RedesignDanger), textAlign = TextAlign.Center)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(size.gap)) {
            listOf("123", "456", "789").forEach { digits ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(size.gap)) {
                    digits.forEach { digit -> PinKey(size, Modifier.weight(1f), { submitDigit(digit.toString()) }) { PinDigit(digit.toString(), size) } }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(size.gap)) {
                PinKey(size, Modifier.weight(1f), onCancel, plain = true) {
                    Text(
                        stringResource(Res.string.pin_cancel),
                        style = redesignText(12.sp, FontWeight.Medium, RedesignColors.textSecondary),
                        maxLines = 1,
                        softWrap = false,
                        // The sidebar's key is 48 dp wide: "Atšaukti" and "Отмена" need a smaller size there.
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                        modifier = Modifier.padding(horizontal = 3.dp),
                    )
                }
                PinKey(size, Modifier.weight(1f), { submitDigit("0") }) { PinDigit("0", size) }
                PinKey(size, Modifier.weight(1f), ::deleteDigit) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = stringResource(Res.string.pin_backspace),
                        tint = RedesignColors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * For a profile's row in the list: takes keyboard focus back once the row's PIN pad has closed.
 * Set [closed] only then, or the row would take focus from the pad.
 */
@Composable
internal fun Modifier.focusAfterPinPad(closed: Boolean): Modifier {
    if (!closed) return this
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (ControllerManager.isNavigationActive.value) focusRequester.requestFocus() }
    return focusRequester(focusRequester)
}

@Composable
private fun PinBox(filled: Boolean, next: Boolean, failed: Boolean, size: DesktopPinPadSize, modifier: Modifier) {
    val shape = RoundedCornerShape(size.corner)
    val edge by animateColorAsState(
        when {
            failed -> RedesignDanger
            next -> RedesignColors.hairlineFocused
            else -> RedesignColors.hairline
        },
        tween(140),
        label = "pin_box_edge",
    )
    val dot by animateColorAsState(if (filled) RedesignColors.textPrimary else Color.Transparent, tween(100), label = "pin_box_dot")
    Box(
        modifier.height(size.box).clip(shape).background(RedesignColors.fill).border(1.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
    }
}

@Composable
private fun PinKey(size: DesktopPinPadSize, modifier: Modifier, onClick: () -> Unit, plain: Boolean = false, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        when {
            hovered -> Color.White.copy(alpha = if (plain) 0.06f else 0.14f)
            plain -> Color.Transparent
            else -> RedesignColors.fill
        },
        tween(140),
        label = "pin_key_fill",
    )
    val shape = RoundedCornerShape(size.corner)
    Box(
        modifier.height(size.key).clip(shape).background(fill).nuvioFocusBorder(shape).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun PinDigit(digit: String, size: DesktopPinPadSize) = Text(digit, style = redesignText(size.digit, FontWeight.SemiBold))
