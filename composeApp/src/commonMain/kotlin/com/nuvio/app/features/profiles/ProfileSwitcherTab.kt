package com.nuvio.app.features.profiles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.hazeEffect
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.NuvioDesktopAnimation
import com.nuvio.app.core.ui.NuvioAsyncImage as AsyncImage
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioFocusBorder
import com.nuvio.app.core.ui.platformTouchScroll
import dev.chrisbanes.haze.HazeState
import com.nuvio.app.isIos
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

@Composable
fun ProfileSwitcherTab(
    selected: Boolean,
    onClick: () -> Unit,
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
    triggerContent: (@Composable (selected: Boolean) -> Unit)? = null,
    openPopupOnClick: Boolean = false,
    onPopupStateChanged: ((Boolean) -> Unit)? = null,
    avatarSize: Int = 28,
    hazeState: HazeState? = null,
    popupAlignment: Alignment = Alignment.BottomCenter,
    modifier: Modifier = Modifier,
    popupBelowAnchor: Boolean = false,
) {
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val activeProfile = profileState.activeProfile
    val profiles = profileState.profiles
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        AvatarRepository.refreshAvatars()
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var showPopup by remember { mutableStateOf(false) }
    // Keep popup composed while exit animation plays
    var popupVisible by remember { mutableStateOf(false) }
    var pinProfile by remember { mutableStateOf<NuvioProfile?>(null) }
    var dragTargetProfileIndex by remember { mutableStateOf<Int?>(null) }
    var triggerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val profileBubbleBounds = remember(profiles.map { it.profileIndex }) {
        mutableStateMapOf<Int, Rect>()
    }

    fun performProfileHoldHaptic() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun performProfileHoverHaptic() {
        if (isIos) {
            ProfileHoverHapticFeedback.perform()
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun updateDragTarget(localPosition: Offset) {
        if (pinProfile != null) return
        val trigger = triggerCoordinates ?: return
        val screenPosition = trigger.localToScreen(localPosition)
        val nextTargetProfileIndex = profileBubbleBounds.entries
            .firstOrNull { (_, bounds) -> bounds.contains(screenPosition) }
            ?.key
        if (nextTargetProfileIndex != null && nextTargetProfileIndex != dragTargetProfileIndex) {
            performProfileHoverHaptic()
        }
        dragTargetProfileIndex = nextTargetProfileIndex
    }

    fun chooseProfile(profile: NuvioProfile) {
        routeProfileSelection(
            profile = profile,
            isEditMode = false,
            activeProfileIndex = ProfileRepository.state.value.activeProfile?.profileIndex,
            onEditProfile = {},
            onActiveProfileSelected = {
                scope.launch {
                    showAlreadyActiveProfileToast(it)
                    showPopup = false
                }
            },
            onPinRequired = { pinProfile = it },
            onProfileSelected = {
                showPopup = false
                onProfileSelected(it)
            },
        )
    }

    fun chooseDragTarget() {
        val profile = profiles.firstOrNull { it.profileIndex == dragTargetProfileIndex }
        dragTargetProfileIndex = null
        if (profile != null) {
            chooseProfile(profile)
        }
    }

    // Popup entrance/exit animation
    val popupAlpha = remember { Animatable(0f) }
    val popupScale = remember { Animatable(0.96f) }

    LaunchedEffect(showPopup) {
        onPopupStateChanged?.invoke(showPopup)
        if (showPopup) {
            popupVisible = true
            launch { popupAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
            launch {
                popupScale.animateTo(
                    1f,
                    tween(180, easing = FastOutSlowInEasing),
                )
            }
        } else {
            ProfileHoverHapticFeedback.release()
            // Animate out
            launch { popupAlpha.animateTo(0f, tween(140, easing = FastOutSlowInEasing)) }
            launch {
                popupScale.animateTo(0.96f, tween(160, easing = FastOutSlowInEasing))
                // Remove from composition after animation completes
                popupVisible = false
                pinProfile = null
                dragTargetProfileIndex = null
            }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { triggerCoordinates = it }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (openPopupOnClick && profiles.isNotEmpty()) {
                        showPopup = true
                    } else {
                        onClick()
                    }
                },
            )
            .pointerInput(profiles, activeProfile?.profileIndex) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        if (profiles.isNotEmpty()) {
                            performProfileHoldHaptic()
                            ProfileHoverHapticFeedback.prepare()
                            profileBubbleBounds.clear()
                            dragTargetProfileIndex = null
                            showPopup = true
                            updateDragTarget(startOffset)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        updateDragTarget(change.position)
                    },
                    onDragEnd = {
                        ProfileHoverHapticFeedback.release()
                        chooseDragTarget()
                    },
                    onDragCancel = {
                        ProfileHoverHapticFeedback.release()
                        dragTargetProfileIndex = null
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (triggerContent != null) {
            triggerContent(selected)
        } else {
            ActiveProfileMiniAvatar(
                profile = activeProfile,
                avatars = avatars,
                selected = selected,
                size = avatarSize,
            )
        }

        // Floating profile popup (stays composed during exit animation)
        if (popupVisible && profiles.isNotEmpty()) {
            com.nuvio.app.navigation.BlockDesktopHistoryGestures()
            var opensBelow by remember { mutableStateOf(popupBelowAnchor) }
            var availableHeight by remember { mutableStateOf<Dp?>(null) }
            val dismissPopup = { if (pinProfile != null) pinProfile = null else showPopup = false }
            OverlayEscapeHandler(enabled = showPopup, onEscape = dismissPopup)
            Popup(
                popupPositionProvider = remember(density, popupBelowAnchor) {
                    ProfilePopupPositionProvider(
                        margin = with(density) { 16.dp.roundToPx() },
                        gap = with(density) { 18.dp.roundToPx() },
                        preferBelow = popupBelowAnchor,
                        onPositioned = { below, height ->
                            opensBelow = below
                            availableHeight = with(density) { height.toDp() }
                        },
                    )
                },
                properties = PopupProperties(focusable = true),
                onDismissRequest = dismissPopup,
            ) {
                ProfilePopupContent(
                    profiles = profiles,
                    avatars = avatars,
                    activeProfileIndex = activeProfile?.profileIndex,
                    hoveredProfileIndex = dragTargetProfileIndex,
                    pinProfile = pinProfile,
                    hazeState = hazeState,
                    opensBelow = opensBelow,
                    availableHeight = availableHeight,
                    modifier = Modifier.platformTouchScroll().graphicsLayer {
                        alpha = popupAlpha.value
                        scaleX = popupScale.value
                        scaleY = popupScale.value
                        transformOrigin = TransformOrigin(
                            0.5f,
                            if (opensBelow) 0f else 1f,
                        )
                    },
                    onBoundsChanged = { index, bounds -> profileBubbleBounds[index] = bounds },
                    onDismissRequest = dismissPopup,
                    onProfileSelected = ::chooseProfile,
                    onAddProfileRequested = {
                        showPopup = false
                        onAddProfileRequested()
                    },
                    onPinCancelled = { pinProfile = null },
                    onPinVerified = { profile ->
                        if (
                            showPopup && pinProfile?.profileIndex == profile.profileIndex &&
                            profile.profileIndex != ProfileRepository.state.value.activeProfile?.profileIndex
                        ) {
                            onProfileSelected(profile)
                            showPopup = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun SidebarProfileSwitcherStack(
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val activeProfile = profileState.activeProfile
    val profiles = profileState.profiles
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    var pinProfile by remember { mutableStateOf<NuvioProfile?>(null) }

    LaunchedEffect(Unit) {
        AvatarRepository.fetchAvatars()
        AvatarRepository.refreshAvatars()
    }

    fun chooseProfile(profile: NuvioProfile) {
        if (profile.profileIndex == activeProfile?.profileIndex) {
            onDismissRequest()
            return
        }
        if (profile.pinEnabled) {
            pinProfile = profile
        } else {
            onProfileSelected(profile)
            onDismissRequest()
        }
    }

    OverlayEscapeHandler { if (pinProfile != null) pinProfile = null else onDismissRequest() }
    var closedPinIndex by remember { mutableStateOf<Int?>(null) }

    AnimatedContent(
        targetState = pinProfile,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(180, delayMillis = 20)) togetherWith fadeOut(tween(120)))
                .using(SizeTransform(sizeAnimationSpec = { _, _ -> tween(200, easing = FastOutSlowInEasing) }))
        },
        label = "sidebar_profile_stack",
    ) { lockedProfile ->
        if (lockedProfile != null) {
            DisposableEffect(Unit) { onDispose { closedPinIndex = lockedProfile.profileIndex } }
            DesktopPinPad(
                title = stringResource(Res.string.pin_enter_for, lockedProfile.name),
                size = DesktopPinPadSize.Sidebar,
                verifyPin = { pin -> ProfileRepository.verifyPin(lockedProfile.profileIndex, pin) },
                onVerified = {
                    // The check can finish while a cancelled pad is still fading away.
                    if (pinProfile?.profileIndex == lockedProfile.profileIndex) {
                        onProfileSelected(lockedProfile)
                        onDismissRequest()
                    }
                },
                onCancel = { pinProfile = null },
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                profiles.forEach { profile ->
                    SidebarProfileSwitcherRow(
                        profile = profile,
                        avatars = avatars,
                        isActive = profile.profileIndex == activeProfile?.profileIndex,
                        onClick = { chooseProfile(profile) },
                        modifier = Modifier.focusAfterPinPad(closed = profile.profileIndex == closedPinIndex),
                    )
                }

                if (profiles.size < MAX_PROFILES) {
                    SidebarAddProfileRow(
                        onClick = {
                            onDismissRequest()
                            onAddProfileRequested()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarProfileSwitcherRow(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(tokens.shapes.compactCard)
            .background(
                if (isActive) {
                    tokens.colors.overlaySelected
                } else {
                    tokens.colors.surface.copy(alpha = 0f)
                },
            )
            .nuvioFocusBorder(tokens.shapes.compactCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            ActiveProfileMiniAvatar(
                profile = profile,
                avatars = avatars,
                selected = isActive,
                size = 26,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = profile.name.ifBlank {
                stringResource(Res.string.profile_label_number, profile.profileIndex)
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) tokens.colors.textPrimary else tokens.colors.textMuted,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (profile.pinEnabled) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = stringResource(Res.string.profile_security_pin_enabled),
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun SidebarAddProfileRow(
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(tokens.shapes.compactCard)
            .nuvioFocusBorder(tokens.shapes.compactCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(tokens.shapes.avatar)
                .background(tokens.colors.surfaceCard),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(Res.string.compose_profile_add_profile),
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(Res.string.compose_profile_add_profile),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textMuted,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun LayoutCoordinates.boundsOnScreen(): Rect {
    val topLeft = localToScreen(Offset.Zero)
    val bottomRight = localToScreen(Offset(size.width.toFloat(), size.height.toFloat()))
    return Rect(
        left = min(topLeft.x, bottomRight.x),
        top = min(topLeft.y, bottomRight.y),
        right = max(topLeft.x, bottomRight.x),
        bottom = max(topLeft.y, bottomRight.y),
    )
}

@Composable
fun ActiveProfileMiniAvatar(
    profile: NuvioProfile?,
    avatars: List<AvatarCatalogItem>,
    selected: Boolean,
    size: Int = 24,
) {
    val tokens = MaterialTheme.nuvio
    if (profile == null) {
        Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = stringResource(Res.string.compose_nav_profile),
            modifier = Modifier.size(size.dp),
        )
        return
    }

    val avatarColor = remember(profile.avatarColorHex) { parseHexColor(profile.avatarColorHex) }
    val avatarItem = remember(profile.avatarId, avatars) {
        profile.avatarId?.let { id -> avatars.find { it.id == id } }
    }
    val avatarImageUrl = remember(profile.avatarUrl, avatarItem) {
        profileAvatarImageUrl(profile, avatarItem)
    }

    val borderColor = if (selected) {
        tokens.colors.borderSelected
    } else {
        avatarColor.copy(alpha = 0.5f)
    }

    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(tokens.shapes.avatar)
            .background(
                if (avatarImageUrl != null) {
                    avatarItem?.bgColor?.let { parseHexColor(it) } ?: avatarColor
                } else {
                    avatarColor.copy(alpha = 0.15f)
                },
            )
            .border(tokens.borders.thin + NuvioTokens.Space.hairline, borderColor, tokens.shapes.avatar),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarImageUrl != null) {
            AsyncImage(
                model = avatarImageUrl,
                contentDescription = profile.name,
                modifier = Modifier.size(size.dp).clip(tokens.shapes.avatar),
                contentScale = ContentScale.Crop,
                desktopAnimation = NuvioDesktopAnimation.Always,
            )
        } else if (profile.name.isNotBlank()) {
            Text(
                text = profile.name.take(1).uppercase(),
                fontSize = (size * 0.45f).sp,
                color = avatarColor,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = avatarColor,
                modifier = Modifier.size((size * 0.6f).dp),
            )
        }
    }
}
