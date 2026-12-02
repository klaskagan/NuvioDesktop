package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.CustomThemeColors
import com.nuvio.app.core.ui.HsvColor
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.formatHexColor
import com.nuvio.app.core.ui.parseHexColor
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.core.ui.toColorPalette
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.features.settings.colorSwatches
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.custom_theme_brightness
import nuvio.composeapp.generated.resources.custom_theme_color_number
import nuvio.composeapp.generated.resources.custom_theme_hex_error
import nuvio.composeapp.generated.resources.custom_theme_hex_title
import nuvio.composeapp.generated.resources.custom_theme_hue
import nuvio.composeapp.generated.resources.custom_theme_mode_gradient
import nuvio.composeapp.generated.resources.custom_theme_mode_solid
import nuvio.composeapp.generated.resources.custom_theme_saturation
import nuvio.composeapp.generated.resources.custom_theme_save
import nuvio.composeapp.generated.resources.custom_theme_solid_subtitle
import nuvio.composeapp.generated.resources.settings_custom_theme_dialog_subtitle
import nuvio.composeapp.generated.resources.settings_custom_theme_dialog_title
import nuvio.composeapp.generated.resources.settings_custom_theme_hex_hint
import org.jetbrains.compose.resources.stringResource

/**
 * Custom theme as the design's centred dialog ("More pages · Custom theme"): Single color or
 * Gradient, a strip of the accent, the three colours of a gradient (select one to edit it), the
 * preset colours, hue, saturation and brightness, and the hex field. Everything today's editor
 * sheet has stays. [onDraft] reports every change so the page's live preview repaints behind the
 * dialog. Save theme applies it, Cancel, Esc or a click outside keeps the saved theme.
 */
@Composable
internal fun DesktopCustomThemeDialog(
    initialColors: CustomThemeColors,
    allowGradient: Boolean,
    onDraft: (CustomThemeColors?) -> Unit,
    onSave: (CustomThemeColors) -> Unit,
    onDismiss: () -> Unit,
) {
    val shown = remember { MutableTransitionState(false) }
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(initialColors) }
    var gradient by remember { mutableStateOf(allowGradient && !initialColors.isSolid) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    // A single colour edits the middle one, as today's editor does.
    val editIndex = if (gradient) selectedIndex else 1
    val colors = if (gradient) draft else CustomThemeColors.solid(draft.second)
    val editing = colors.colors[editIndex]
    var hex by remember(editIndex, gradient) { mutableStateOf(formatHexColor(editing)) }
    // Hue and saturation are kept apart from the colour, so black or grey doesn't lose them.
    var hsv by remember(editIndex, gradient) { mutableStateOf(HsvColor.fromRgb(editing)) }
    val validHex = parseHexColor(hex) != null
    val latestDraft by rememberUpdatedState(onDraft)
    LaunchedEffect(colors) { latestDraft(colors) }

    fun setColor(color: Int, fromHex: Boolean = false, fromSliders: Boolean = false) {
        draft = draft.withColor(editIndex, color)
        if (!fromHex) hex = formatHexColor(color)
        if (!fromSliders) hsv = HsvColor.fromRgb(color)
    }
    fun close(save: Boolean) {
        if (!shown.targetState) return
        if (save) onSave(colors)
        scope.launch {
            closeSettingsDialog(shown) {
                onDraft(null)
                onDismiss()
            }
        }
    }

    val title = stringResource(Res.string.settings_custom_theme_dialog_title)
    val subtitle = stringResource(if (allowGradient) Res.string.settings_custom_theme_dialog_subtitle else Res.string.custom_theme_solid_subtitle)
    val sSingle = stringResource(Res.string.custom_theme_mode_solid)
    val sGradient = stringResource(Res.string.custom_theme_mode_gradient)
    val sHue = stringResource(Res.string.custom_theme_hue)
    val sSaturation = stringResource(Res.string.custom_theme_saturation)
    val sBrightness = stringResource(Res.string.custom_theme_brightness)
    val sHexTitle = stringResource(Res.string.custom_theme_hex_title)
    val sHex = stringResource(Res.string.settings_custom_theme_hex_hint)
    val sHexError = stringResource(Res.string.custom_theme_hex_error)
    val sCancel = stringResource(Res.string.action_cancel)
    val sSave = stringResource(Res.string.custom_theme_save)
    val slotNames = (1..3).map { stringResource(Res.string.custom_theme_color_number, it) }

    SettingsDialogFrame(shown, onDismissRequest = { close(save = false) }, width = 480.dp, tag = "custom_theme_dialog") {
        Text(title, redesignText(20.sp, FontWeight.Bold))
        Spacer(Modifier.height(6.dp))
        Text(subtitle, redesignText(14.sp, color = RedesignColors.textSecondary, lineHeight = 20.sp))
        if (allowGradient) {
            Spacer(Modifier.height(16.dp))
            SettingsSegmented(
                options = listOf(false, true),
                selected = gradient,
                label = { if (it) sGradient else sSingle },
                onSelect = { gradient = it },
                tag = "custom_theme_mode",
            )
        }
        Spacer(Modifier.height(16.dp))
        val stripShape = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().height(90.dp).clip(stripShape)
                .background(colors.toColorPalette().accentBrush())
                .border(1.dp, Color.White.copy(alpha = 0.12f), stripShape)
                .testTag("custom_theme_strip")
                .semantics { stateDescription = colors.encode() },
        )
        AnimatedVisibility(
            gradient,
            enter = expandVertically(tween(200)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
        ) {
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                draft.colors.forEachIndexed { index, color ->
                    ColorSlot(color, slotNames[index], selected = index == selectedIndex, tag = "custom_theme_slot_$index") {
                        selectedIndex = index
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        SettingsSwatches(
            swatches = colorSwatches.map { SettingsSwatch(Color(it or 0xFF000000.toInt()), formatHexColor(it)) },
            selected = Color(editing or 0xFF000000.toInt()),
            onSelect = { setColor(it.toArgb() and 0xFFFFFF) },
            tag = "custom_theme_swatch",
        )
        Spacer(Modifier.height(8.dp))
        ChannelRow(sHue, hsv.hue.roundToInt(), 0..359, "${hsv.hue.roundToInt()}°",
            Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 1f, 1f) }), "custom_theme_hue") {
            hsv = hsv.copy(hue = it.toFloat()); setColor(hsv.toRgb(), fromSliders = true)
        }
        ChannelRow(sSaturation, (hsv.saturation * 100).roundToInt(), 0..100, "${(hsv.saturation * 100).roundToInt()}%",
            Brush.horizontalGradient(listOf(Color.White, Color.hsv(hsv.hue, 1f, 1f))), "custom_theme_saturation") {
            hsv = hsv.copy(saturation = it / 100f); setColor(hsv.toRgb(), fromSliders = true)
        }
        ChannelRow(sBrightness, (hsv.brightness * 100).roundToInt(), 0..100, "${(hsv.brightness * 100).roundToInt()}%",
            Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hsv.hue, hsv.saturation, 1f))), "custom_theme_brightness") {
            hsv = hsv.copy(brightness = it / 100f); setColor(hsv.toRgb(), fromSliders = true)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sHexTitle, redesignText(14.sp, FontWeight.Medium))
                Text(sHex, redesignText(12.5.sp, color = RedesignColors.textMuted))
            }
            SettingsTextField(
                value = hex,
                onValueChange = { value ->
                    hex = value
                    parseHexColor(value)?.let { setColor(it, fromHex = true) }
                },
                placeholder = "#B75AFF",
                monospace = true,
                tag = "custom_theme_hex",
                onSubmit = { if (validHex) close(save = true) },
                modifier = Modifier.width(130.dp),
            )
        }
        AnimatedVisibility(!validHex, enter = fadeIn(tween(160)) + expandVertically(tween(160)), exit = fadeOut(tween(120)) + shrinkVertically(tween(160))) {
            Text(sHexError, redesignText(12.5.sp, color = Color(0xFFF3A2A2)), Modifier.padding(top = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            RedesignPillButton(sCancel, onClick = { close(save = false) }, modifier = Modifier.testTag("custom_theme_cancel"))
            RedesignPillButton(sSave, onClick = { close(save = true) }, primary = true, enabled = validHex, modifier = Modifier.testTag("custom_theme_save"))
        }
    }
}

@Composable
private fun Text(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) =
    androidx.compose.material3.Text(text, style = style, modifier = modifier)

/** One colour of the gradient: a 40 dp circle, ringed in white while it's the one being edited. */
@Composable
private fun ColorSlot(color: Int, name: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val ring by animateColorAsState(
        when {
            selected -> RedesignColors.textPrimary
            hovered -> Color.White.copy(alpha = 0.35f)
            else -> Color.Transparent
        },
        tween(160), label = "custom_theme_slot_ring",
    )
    Box(
        Modifier.size(48.dp)
            .settingsFocusRing(focused, 24.dp)
            .border(2.dp, ring, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color(color or 0xFF000000.toInt()))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = "$name ${formatHexColor(color)}"
                this.selected = selected
            }
            .testTag(tag),
    )
}

/** Hue, saturation or brightness: the label on the left, the colour track and its value on the right. */
@Composable
private fun ChannelRow(label: String, value: Int, range: IntRange, valueText: String, brush: Brush, tag: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, redesignText(14.sp, FontWeight.Medium), Modifier.weight(1f))
        SettingsSlider(
            value = value,
            range = range,
            step = 1,
            valueText = valueText,
            contentDescription = label,
            onValueChange = onChange,
            tag = tag,
            trackBrush = brush,
            width = 240.dp,
        )
    }
}
