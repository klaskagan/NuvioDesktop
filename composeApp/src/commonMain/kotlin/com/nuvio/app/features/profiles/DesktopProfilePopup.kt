package com.nuvio.app.features.profiles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.LocalRedesignMenuSurface
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.nuvioFocusBorder
import com.nuvio.app.core.ui.redesignText
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_profile_add_profile
import nuvio.composeapp.generated.resources.pin_enter_for
import nuvio.composeapp.generated.resources.profile_label_number
import nuvio.composeapp.generated.resources.profile_security_pin_enabled
import org.jetbrains.compose.resources.stringResource

/** The top bar's profile menu on desktop: the redesign's menu surface, one row per profile, as in the sidebar. */
@Composable
internal fun DesktopProfilePopup(
    profiles: List<NuvioProfile>,
    avatars: List<AvatarCatalogItem>,
    activeProfileIndex: Int?,
    hoveredProfileIndex: Int?,
    pinProfile: NuvioProfile?,
    opensBelow: Boolean,
    availableHeight: Dp?,
    modifier: Modifier,
    onBoundsChanged: (Int, Rect) -> Unit,
    onDismissRequest: () -> Unit,
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
    onPinCancelled: () -> Unit,
    onPinVerified: (NuvioProfile) -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val panelAlignment = if (opensBelow) Alignment.TopCenter else Alignment.BottomCenter
    val dismissPopup by rememberUpdatedState(onDismissRequest)
    var panelBounds by remember { mutableStateOf(Rect.Zero) }
    var closedPinIndex by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(modifier.widthIn(max = 288.dp)) {
        val panelWidth = 256.dp.coerceAtMost((maxWidth - 32.dp).coerceAtLeast(0.dp))
        val popupHeight = (maxHeight * 0.65f).coerceAtMost(440.dp).coerceAtMost(availableHeight ?: maxHeight)
        Box(
            Modifier.width(panelWidth).height(popupHeight).pointerInput(Unit) {
                detectTapGestures { position -> if (!panelBounds.contains(position)) dismissPopup() }
            },
            contentAlignment = panelAlignment,
        ) {
            Column(
                Modifier.fillMaxWidth().onGloballyPositioned { panelBounds = it.boundsInParent() }
                    .shadow(12.dp, shape).clip(shape).background(LocalRedesignMenuSurface.current)
                    .border(1.dp, RedesignColors.hairline, shape),
            ) {
                AnimatedContent(
                    targetState = pinProfile,
                    transitionSpec = {
                        (fadeIn(tween(180, delayMillis = 20, easing = LinearOutSlowInEasing)) togetherWith
                            fadeOut(tween(120, easing = FastOutSlowInEasing)))
                            .using(SizeTransform(sizeAnimationSpec = { _, _ -> tween(220, easing = FastOutSlowInEasing) }))
                    },
                    contentAlignment = panelAlignment,
                    label = "profile_popup_content",
                ) { lockedProfile ->
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        if (lockedProfile != null) {
                            DisposableEffect(Unit) { onDispose { closedPinIndex = lockedProfile.profileIndex } }
                            DesktopPinPad(
                                title = stringResource(Res.string.pin_enter_for, lockedProfile.name),
                                size = DesktopPinPadSize.Popup,
                                verifyPin = { ProfileRepository.verifyPin(lockedProfile.profileIndex, it) },
                                onVerified = { onPinVerified(lockedProfile) },
                                onCancel = onPinCancelled,
                                modifier = Modifier.padding(14.dp),
                                avatar = { ActiveProfileMiniAvatar(lockedProfile, avatars, selected = false, size = 32) },
                            )
                        } else {
                            Column(Modifier.padding(6.dp)) {
                                profiles.forEach { profile ->
                                    val isActive = profile.profileIndex == activeProfileIndex
                                    PopupRow(
                                        name = profile.name.ifBlank { stringResource(Res.string.profile_label_number, profile.profileIndex) },
                                        isActive = isActive,
                                        isTarget = !isActive && profile.profileIndex == hoveredProfileIndex,
                                        isLocked = profile.pinEnabled,
                                        onClick = { onProfileSelected(profile) },
                                        modifier = Modifier.onGloballyPositioned { onBoundsChanged(profile.profileIndex, it.boundsOnScreen()) }
                                            .focusAfterPinPad(closed = profile.profileIndex == closedPinIndex),
                                    ) { ActiveProfileMiniAvatar(profile, avatars, selected = false, size = 32) }
                                }
                                if (profiles.size < MAX_PROFILES) {
                                    Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(RedesignColors.hairline))
                                    PopupRow(
                                        name = stringResource(Res.string.compose_profile_add_profile),
                                        isActive = false,
                                        isTarget = false,
                                        isLocked = false,
                                        onClick = onAddProfileRequested,
                                    ) { Icon(Icons.Rounded.Add, null, tint = RedesignColors.textSecondary, modifier = Modifier.size(20.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupRow(
    name: String,
    isActive: Boolean,
    isTarget: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lit = hovered || isTarget
    val shape = RoundedCornerShape(10.dp)
    val fill by animateColorAsState(if (lit) Color.White.copy(alpha = 0.08f) else Color.Transparent, tween(140), label = "profile_row_fill")
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(shape).background(fill).nuvioFocusBorder(shape).hoverable(interaction)
            .selectable(selected = isActive, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(12.dp))
        Text(
            name,
            style = redesignText(14.sp, if (isActive) FontWeight.SemiBold else FontWeight.Medium, if (isActive || lit) RedesignColors.textPrimary else RedesignColors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isLocked) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = stringResource(Res.string.profile_security_pin_enabled),
                tint = RedesignColors.textMuted,
                modifier = Modifier.padding(start = 8.dp).size(14.dp),
            )
        }
        if (isActive) {
            Icon(Icons.Rounded.Check, null, tint = RedesignColors.textPrimary, modifier = Modifier.padding(start = 8.dp).size(18.dp))
        }
    }
}
