package com.nuvio.app.features.details.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignOnLight
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.tracking.TrackingFavoriteState
import com.nuvio.app.features.tracking.TrackingFavorites
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingRatingState
import com.nuvio.app.features.tracking.TrackingRatings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_clear
import nuvio.composeapp.generated.resources.action_save
import nuvio.composeapp.generated.resources.rating_failed
import nuvio.composeapp.generated.resources.rating_favorite
import nuvio.composeapp.generated.resources.rating_rate
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val RateHoverCloseDelayMillis = 420L
/** How far the mouse must move after the strip opens before the stars follow it (NUVIO-BUG-116). */
private val StripArmDistance = 6.dp
private val RatingGold = Color(0xFFF5C518)
private val FavoriteRed = Color(0xFFF09595)
// "Rate B · states": a light frosted strip, unlike the dark pills around it, so it reads as open.
private val StripFill = Color(0x24FFFFFF)
private val StripBorder = Color(0x4DFFFFFF)
private val StripDivider = Color(0x33FFFFFF)
private val StarOff = Color(0x59FFFFFF)
private val SaveReady = Color(0xFF7BE0B0)

/**
 * The value a key press picks in the strip: ← → step, 1–9 pick that score and 0 picks 10. Null for
 * keys the strip ignores.
 */
internal fun rateStripKeyValue(key: Key, current: Int): Int? = when (key) {
    Key.DirectionLeft -> (current - 1).coerceAtLeast(1)
    Key.DirectionRight -> (current + 1).coerceAtMost(TrackingRatings.MAX)
    Key.Zero, Key.NumPad0 -> 10
    Key.One, Key.NumPad1 -> 1
    Key.Two, Key.NumPad2 -> 2
    Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4
    Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6
    Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8
    Key.Nine, Key.NumPad9 -> 9
    else -> null
}

/**
 * Rate, option B: inline in the action row. Idle it looks like the other buttons; hovering or
 * clicking it opens a 10-star strip with a live label, the tracker's favorite ♥ and ✓ / ✕. A click
 * on a star sets it; Enter or ✓ saves, Esc or ✕ cancels, ← → and 1–9/0 pick. Once saved the strip
 * folds into a "★ 8 ♥" chip that reopens it, and the open strip has Clear to remove the rating.
 * The strip opens under a pointer that came to click Rate: the stars ignore that pointer until it
 * moves, so the click doesn't pick the star that slid under it (NUVIO-BUG-116). [onOpenChange] lets the row collapse its other
 * buttons to icons so nothing reflows.
 */
@Composable
internal fun BoardRateControl(
    media: TrackingMediaReference,
    rating: TrackingRatingState,
    favorite: TrackingFavoriteState,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    /** Always the strip (an episode's context menu), never the idle button. */
    alwaysOpen: Boolean = false,
    /** Keeps a hover-opened strip open after the pointer leaves it (a menu of the hero is up). */
    holdOpen: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var pinned by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val saved = rating.rating?.roundToInt()?.takeIf { it > 0 }
    var picked by remember(saved) { mutableIntStateOf(saved ?: 0) }
    var preview by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    // Whether the stars follow the mouse yet: not until it has moved after the strip opened.
    var armed by remember { mutableStateOf(false) }
    var armOrigin by remember { mutableStateOf<Offset?>(null) }
    // Hover opens the strip on the way in; Cancel or Esc closes it even while the pointer is still over it.
    var hoverOpen by remember { mutableStateOf(false) }
    // On Details the strip stays open while the pointer is anywhere on the hero: closing it as the
    // pointer moved on to ⋯ slid ⋯ away from under it. Elsewhere leaving the strip closes it, only
    // after the row's resize has settled so a pointer that ends up just outside doesn't flicker it.
    val heroHovered = LocalBoardHeroHovered.current?.value == true
    LaunchedEffect(hovered, heroHovered, holdOpen) {
        if (hovered) {
            hoverOpen = true
        } else if (!heroHovered && !holdOpen) {
            delay(RateHoverCloseDelayMillis)
            hoverOpen = false
        }
    }
    val open = alwaysOpen || pinned || hoverOpen || saving
    LaunchedEffect(open) {
        if (open) {
            armed = false
            armOrigin = null
        }
    }
    // Only the star strip needs the row's width; a favorite-only strip (♥ ✕) fits where Rate was,
    // so the other buttons keep their labels and nothing moves under the pointer.
    LaunchedEffect(open, rating.isAvailable) { onOpenChange(open && rating.isAvailable) }
    LaunchedEffect(media, favorite.provider) { if (favorite.isAvailable) TrackingFavorites.refresh(media) }
    val settle = remember { Animatable(1f) }
    val pulse = remember { Animatable(1f) }
    val providerName = rating.provider?.displayName.orEmpty()

    fun close() {
        pinned = false
        hoverOpen = false
        preview = 0
        picked = saved ?: 0
    }

    fun save(value: Int?) {
        if (!rating.isAvailable || saving) return
        saving = true
        scope.launch {
            val ok = try {
                TrackingRatings.rate(media, value)
            } finally {
                saving = false
            }
            if (!ok) NuvioToastController.show(getString(Res.string.rating_failed, providerName))
            pinned = false
            hoverOpen = false
            preview = 0
        }
    }

    fun pick(value: Int) {
        // A pick keeps the strip open after the pointer leaves it.
        pinned = true
        picked = value
        // A pick wins over the star under the pointer until the pointer moves to another star.
        preview = 0
        scope.launch {
            settle.snapTo(1.25f)
            settle.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
        }
        scope.launch {
            pulse.snapTo(1.2f)
            pulse.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
        }
    }

    if (pinned) OverlayEscapeHandler { close() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(pinned) { if (pinned) runCatching { focus.requestFocus() } }

    Box(
        modifier.hoverable(interaction)
            // Above the focus target, so keys reach it while the strip or one of its stars has focus.
            .onPreviewKeyEvent { event ->
                if (!open || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> { if (picked > 0) save(picked); true }
                    Key.Escape -> { close(); true }
                    else -> rateStripKeyValue(event.key, picked.coerceAtLeast(1))?.let { pick(it); true } ?: false
                }
            }
            .focusRequester(focus)
            .focusable()
            .testTag("detail_board_rate"),
    ) {
        AnimatedContent(
            targetState = when {
                open -> 2
                // An unrated favorite keeps "Rate" visible (☆ Rate ♥); the bare chip is for a score, or ♥ alone without a rating source.
                saved != null || (favorite.isFavorite && !rating.isAvailable) -> 1
                else -> 0
            },
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.98f)) using
                    SizeTransform(clip = false) { _, _ -> tween(260, easing = FastOutSlowInEasing) }
            },
            label = "rate_control",
        ) { state ->
            when (state) {
                // Without a rating source only favorites remain, so the idle button is a ♡ instead of "Rate".
                0 -> if (!rating.isAvailable) {
                    RatePill(height, onClick = { pinned = true }, padding = PaddingValues(horizontal = 14.dp)) {
                        Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = RedesignColors.textPrimary, modifier = Modifier.size(16.dp))
                    }
                } else RatePill(height, onClick = { pinned = true }) {
                    Icon(Icons.Rounded.StarBorder, contentDescription = null, tint = RedesignColors.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.rating_rate), style = redesignText(14.sp, FontWeight.SemiBold), maxLines = 1)
                    if (favorite.isFavorite) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FavoriteRed, modifier = Modifier.size(16.dp))
                    }
                }
                // The chip starts and ends with an icon (★ 8 ♥, or ♥ alone), so it is padded evenly to stay centred.
                1 -> RatePill(height, onClick = { pinned = true }, tag = "detail_board_rate_chip", padding = PaddingValues(horizontal = 14.dp), gold = saved != null) {
                    if (saved != null) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = RatingGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(saved.toString(), style = redesignText(15.sp, FontWeight.Bold), maxLines = 1)
                    }
                    if (favorite.isFavorite) {
                        if (saved != null) Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FavoriteRed, modifier = Modifier.size(16.dp))
                    }
                }
                else -> {
                    val shown = preview.takeIf { it > 0 } ?: picked
                    val ready = rating.isAvailable && picked > 0 && picked != saved
                    // A picked, unsaved score rings the strip in gold and turns ✓ green, as in "3 · Click a star".
                    var stripInWindow by remember { mutableStateOf(Offset.Zero) }
                    val ring by animateColorAsState(if (ready) RatingGold.copy(alpha = 0.25f) else Color.Transparent, tween(200), label = "rate_ring")
                    Row(
                        // Drawn outside the strip's bounds, so the ring never changes the row's height.
                        Modifier.drawBehind {
                            val out = 3.dp.toPx()
                            drawRoundRect(
                                ring,
                                topLeft = Offset(-out, -out),
                                size = Size(size.width + out * 2, size.height + out * 2),
                                cornerRadius = CornerRadius(size.height / 2 + out),
                            )
                        }
                            .height(height).clip(CircleShape).background(StripFill).border(1.dp, StripBorder, CircleShape)
                            .onGloballyPositioned { stripInWindow = it.positionInWindow() }
                            // Seen before the stars: a touch arms at once; the mouse once it has moved
                            // (in window terms, so the strip settling under a still pointer doesn't count).
                            .pointerInput(Unit) {
                                val distance = StripArmDistance.toPx()
                                awaitPointerEventScope {
                                    while (true) {
                                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                                        if (armed) continue
                                        if (change.type != PointerType.Mouse) {
                                            armed = true
                                            continue
                                        }
                                        val at = change.position + stripInWindow
                                        val origin = armOrigin ?: at.also { armOrigin = it }
                                        if ((at - origin).getDistance() > distance) armed = true
                                    }
                                }
                            }
                            .padding(start = 14.dp, end = 8.dp)
                            .testTag("detail_board_rate_strip"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (rating.isAvailable) {
                            (1..TrackingRatings.MAX).forEach { value ->
                                val lit = value <= shown
                                val starInteraction = remember { MutableInteractionSource() }
                                val starHovered by starInteraction.collectIsHoveredAsState()
                                LaunchedEffect(starHovered, armed) { if (starHovered && armed) preview = value else if (preview == value) preview = 0 }
                                val tint by animateColorAsState(if (lit) RatingGold else StarOff, tween(120), label = "rate_star")
                                // The star under the pointer lifts, so it is clear which score a click sets.
                                val lift by animateFloatAsState(if (value == preview) 1.25f else 1f, tween(140), label = "rate_star_lift")
                                Box(
                                    Modifier.size(width = 21.dp, height = 28.dp)
                                        .hoverable(starInteraction)
                                        // A click before the mouse moved was meant for Rate: keep the strip open, pick nothing.
                                        .clickable(interactionSource = starInteraction, indication = null, role = Role.Button) { if (armed) pick(value) else pinned = true }
                                        .semantics { contentDescription = "$value" }
                                        .testTag("detail_board_rate_star_$value"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (lit) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                            .graphicsLayer { val s = lift * (if (value == picked) settle.value else 1f); scaleX = s; scaleY = s },
                                    )
                                }
                            }
                            Text(
                                if (shown > 0) "$shown" else "–",
                                style = redesignText(17.sp, FontWeight.Bold, if (shown > 0) RedesignColors.textPrimary else RedesignColors.textMuted),
                                maxLines = 1,
                                // Fixed width (just the number): a word label changed the strip's width as stars were hovered.
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(start = 6.dp).width(26.dp).testTag("detail_board_rate_label"),
                            )
                            if (saved != null) ClearButton { save(null) }
                            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(22.dp).background(StripDivider))
                        }
                        if (favorite.isAvailable) {
                            StripButton(
                                icon = if (favorite.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                description = stringResource(Res.string.rating_favorite, favorite.provider?.displayName.orEmpty()),
                                tint = FavoriteRed,
                                tag = "detail_board_rate_favorite",
                            ) {
                                scope.launch {
                                    if (!TrackingFavorites.setFavorite(media, !favorite.isFavorite)) {
                                        TrackingFavorites.showSaveFailed(favorite.provider)
                                    }
                                }
                            }
                        }
                        if (rating.isAvailable) {
                            val saveFill by animateColorAsState(if (ready) SaveReady else RedesignColors.textPrimary, tween(200), label = "rate_save_fill")
                            val glow by animateColorAsState(if (ready) SaveReady.copy(alpha = 0.25f) else Color.Transparent, tween(200), label = "rate_save_glow")
                            Box(
                                Modifier.padding(start = 4.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
                                    .border(6.dp, glow, CircleShape).padding(6.dp),
                            ) {
                                StripButton(
                                    Icons.Rounded.Check,
                                    stringResource(Res.string.action_save),
                                    RedesignOnLight,
                                    "detail_board_rate_save",
                                    fill = saveFill,
                                    spacing = 0.dp,
                                ) { if (ready) save(picked) }
                            }
                        }
                        // ✕ only closes ("✕ or Esc cancels"); Clear is what removes a saved rating.
                        StripButton(Icons.Rounded.Close, stringResource(Res.string.action_cancel), RedesignColors.textMuted, "detail_board_rate_cancel", spacing = 0.dp) { close() }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatePill(
    height: Dp,
    onClick: () -> Unit,
    tag: String = "detail_board_rate_idle",
    padding: PaddingValues = PaddingValues(start = 14.dp, end = 18.dp),
    /** The saved chip is tinted gold ("Rate B · states", 4 · Saved). */
    gold: Boolean = false,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        when {
            gold -> RatingGold.copy(alpha = if (hovered) 0.24f else 0.16f)
            hovered -> RedesignColors.fillStrong
            else -> Color(0x33101114)
        },
        tween(180),
        label = "rate_pill",
    )
    Row(
        Modifier.height(height).clip(CircleShape).background(fill).border(1.dp, if (gold) RatingGold.copy(alpha = 0.45f) else RedesignColors.hairline, CircleShape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** "Clear" in the open strip of a rated title ("Rate B · states", 4 · Saved): removes the rating. */
@Composable
private fun ClearButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(if (hovered) RedesignColors.fillStrong else Color.Transparent, tween(160), label = "rate_clear")
    Text(
        stringResource(Res.string.action_clear),
        style = redesignText(13.sp, FontWeight.SemiBold, if (hovered) RedesignColors.textPrimary else RedesignColors.textMuted),
        maxLines = 1,
        modifier = Modifier.padding(start = 2.dp).clip(CircleShape).background(fill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("detail_board_rate_clear"),
    )
}

@Composable
private fun StripButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    tag: String,
    /** A solid disc (✓); otherwise the button only shows a fill on hover. */
    fill: Color? = null,
    spacing: Dp = 4.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val hoverFill by animateColorAsState(if (hovered) RedesignColors.fillStrong else Color.Transparent, tween(160), label = "strip_button")
    Box(
        Modifier.padding(start = spacing).size(30.dp).clip(CircleShape).background(fill ?: hoverFill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
    }
}

/** The rating and favorite of [media], kept current. */
@Composable
internal fun rememberFavoriteState(media: TrackingMediaReference): TrackingFavoriteState {
    val flow = remember(media) { TrackingFavorites.observe(media) }
    return flow.collectAsState(remember(media) { TrackingFavorites.current(media) }).value
}
