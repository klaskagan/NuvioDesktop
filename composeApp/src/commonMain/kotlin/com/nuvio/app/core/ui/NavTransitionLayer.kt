package com.nuvio.app.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import com.nuvio.app.isDesktop
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_page_transition_hero
import nuvio.composeapp.generated.resources.settings_page_transition_slide
import org.jetbrains.compose.resources.StringResource

/**
 * Screen-to-screen motion for the desktop redesign. Navigation entries switch instantly; each
 * screen animates its own layers, so the app sidebar both entries draw never moves.
 */
enum class NavTransitionStyle(val labelRes: StringResource) {
    /** Home hero carousel: layers fade as they drift (background 5.5%, content 18%), both screens at once. */
    HeroParallax(Res.string.settings_page_transition_hero),

    /** The current screen slides fully out to the left while the new one slides in from the right. */
    FullSlide(Res.string.settings_page_transition_slide),
    ;

    companion object {
        val Default = HeroParallax

        fun fromName(name: String?): NavTransitionStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Default
    }
}

/** The user's choice (Settings → Appearance → Page transitions), provided per nav entry. */
val LocalNavTransitionStyle = compositionLocalOf { NavTransitionStyle.Default }

/** How far a layer drifts in [NavTransitionStyle.HeroParallax]; the same values as Home's hero. */
enum class NavLayer(val heroParallax: Float) {
    Background(0.055f),
    Content(0.18f),
}

/** Where a screen sits: underneath (Search) leaves to the left; above (Person) arrives from the right. */
enum class NavSide { Underneath, Above }

/** The nav entry's AnimatedVisibilityScope; null outside a NavDisplay (tests, previews) means no motion. */
val LocalNavLayerScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * While playback opens (the stream page's opening fades in over the page it starts from), the page
 * being left keeps its layers still: their usual drift and fade showed it darkening over black
 * before the opening had painted.
 */
object NavLayerExitHold {
    private var armed by mutableStateOf(false)
    private var count by mutableStateOf(0)
    val active: Boolean get() = armed || count > 0

    /** Call in the same step as the navigation, so the page being left gets the held exit at once. */
    fun arm() {
        armed = true
    }

    /** Keeps the hold while the page that opens playback is shown; ends it when that page closes. */
    @Composable
    fun While() {
        DisposableEffect(Unit) {
            count += 1
            onDispose {
                count -= 1
                armed = false
            }
        }
    }
}

/** Home hero's pager spring: no bounce, medium-low stiffness. */
private fun <T> navSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

/**
 * Animates this layer when its screen enters or leaves. Underneath screens leave to (and return
 * from) the left; above screens arrive from (and leave to) the right, so push and pop mirror.
 */
@Composable
fun Modifier.navTransitionLayer(layer: NavLayer, side: NavSide): Modifier {
    if (!isDesktop) return this
    val scope = LocalNavLayerScope.current ?: return this
    val direction = if (side == NavSide.Above) 1 else -1
    val (enter, exit) = when (LocalNavTransitionStyle.current) {
        NavTransitionStyle.HeroParallax -> {
            val drift = layer.heroParallax
            Pair<EnterTransition, ExitTransition>(
                slideInHorizontally(navSpring()) { (it * drift * direction).toInt() } + fadeIn(navSpring()),
                slideOutHorizontally(navSpring()) { (it * drift * direction).toInt() } + fadeOut(navSpring()),
            )
        }
        NavTransitionStyle.FullSlide -> Pair<EnterTransition, ExitTransition>(
            slideInHorizontally(navSpring()) { it * direction },
            slideOutHorizontally(navSpring()) { it * direction },
        )
    }
    val effectiveExit = if (NavLayerExitHold.active) fadeOut(tween(durationMillis = 160, delayMillis = 820)) else exit
    return then(with(scope) { Modifier.animateEnterExit(enter = enter, exit = effectiveExit) })
}
