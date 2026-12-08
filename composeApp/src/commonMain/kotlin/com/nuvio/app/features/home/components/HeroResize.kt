package com.nuvio.app.features.home.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * A screen's "hero is resizing" flag. The hero's corner control (expand, play the trailer) grows
 * it over [HERO_RESIZE_MILLIS]; a lazy row with its own placement animation kept chasing every
 * frame of that and trailed the hero (the service page's Top 10 ran under it, Home's Continue
 * Watching row lagged). Rows read [placementSpec], which is null while the hero resizes, so they
 * move exactly with it. One per screen: Home, the service page and Search's tag page each keep their own.
 */
@Stable
internal class HeroResizeState {
    var active by mutableStateOf(false)
        internal set

    /** A row's placement spec: [animated] normally, none while the hero resizes. */
    fun placementSpec(
        animated: FiniteAnimationSpec<IntOffset>? = RowPlacementSpec,
    ): FiniteAnimationSpec<IntOffset>? = if (active) null else animated
}

@Composable
internal fun rememberHeroResizeState(): HeroResizeState = remember { HeroResizeState() }

internal const val HERO_RESIZE_MILLIS = 360

/** Rows' usual placement animation where a screen keeps one (the service page; Home's row reorder). */
internal val RowPlacementSpec: FiniteAnimationSpec<IntOffset> = tween(260, easing = FastOutSlowInEasing)

/**
 * The hero's animated height toward [target], marking [state] active while it is on its way so
 * rows under it follow without their own placement animation.
 */
@Composable
internal fun animateHeroHeight(target: Dp, state: HeroResizeState, label: String): State<Dp> {
    val height = animateDpAsState(
        targetValue = target,
        animationSpec = tween(HERO_RESIZE_MILLIS, easing = FastOutSlowInEasing),
        label = label,
    )
    val resizing = height.value != target
    SideEffect { if (state.active != resizing) state.active = resizing }
    DisposableEffect(state) { onDispose { state.active = false } }
    return height
}
