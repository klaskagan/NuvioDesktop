package com.nuvio.app.features.player

import androidx.compose.animation.Crossfade
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import com.nuvio.app.core.ui.FullscreenActionButton
import com.nuvio.app.isDesktop
import nuvio.composeapp.generated.resources.compose_player_episode_title_format
import nuvio.composeapp.generated.resources.player_opening_step_buffer
import nuvio.composeapp.generated.resources.player_opening_step_connect
import nuvio.composeapp.generated.resources.player_opening_step_find
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import com.nuvio.app.core.ui.LocalNuvioPlatformDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.crossfade
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.centeredVerticalBarPadding
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_close
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun OpeningOverlay(
    artwork: String?,
    logo: String?,
    title: String?,
    onBack: () -> Unit,
    horizontalSafePadding: Dp,
    modifier: Modifier = Modifier,
    message: String? = null,
    progress: Float? = null,
    episodeText: String? = null,
    step: OpeningStep = OpeningStep.Connect,
) {
    if (isDesktop) {
        DesktopOpeningOverlay(
            artwork = artwork,
            logo = logo,
            title = title,
            onBack = onBack,
            modifier = modifier,
            progress = progress,
            episodeText = episodeText,
            step = step,
            p2pMessage = message.takeIf { progress != null },
        )
        return
    }
    val contentAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 700, delayMillis = 400, easing = LinearEasing),
        label = "openingOverlayContentAlpha",
    )
    val pulse = rememberInfiniteTransition(label = "openingOverlayContentPulse")
    val contentScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "openingOverlayContentScale",
    )
    var logoLoadError by remember(logo) { mutableStateOf(false) }
    val logoUrl = logo?.takeIf { it.isNotBlank() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val logoWidth = minOf(320.dp, maxWidth - 48.dp)
        val logoHeight = minOf(180.dp, maxHeight * 0.4f)
        val titleFontSize = if (maxWidth < 600.dp) 30.sp else 42.sp
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.3f),
                                0.35f to Color.Black.copy(alpha = 0.6f),
                                0.7f to Color.Black.copy(alpha = 0.8f),
                                1f to Color.Black.copy(alpha = 0.9f),
                            ),
                        ),
                    ),
            )
        }

        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(LocalVerticalBarPadding.current)
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                .padding(top = 20.dp, start = horizontalSafePadding, end = horizontalSafePadding + 20.dp),
            containerColor = Color.Black.copy(alpha = 0.3f),
            contentColor = Color.White,
            buttonSize = 44.dp,
            iconSize = 24.dp,
            contentDescription = stringResource(Res.string.compose_player_close),
        )

        val targetProgress = progress?.coerceIn(0f, 1f)
        val animatedProgress by animateFloatAsState(
            targetValue = targetProgress ?: 0f,
            animationSpec = tween(
                durationMillis = if ((targetProgress ?: 0f) >= 0.999f) 160 else 400,
                easing = LinearEasing,
            ),
            label = "openingOverlayP2pProgress",
        )
        val progressActive = targetProgress != null
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .padding(centeredVerticalBarPadding(24.dp)),
            content = {
                Box(contentAlignment = Alignment.Center) {
                    if (logoUrl != null && !logoLoadError) {
                        Box(
                            modifier = Modifier
                                .width(logoWidth)
                                .height(logoHeight),
                        ) {
                            AsyncImage(
                                model = logoUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = if (progressActive) 0.25f else contentAlpha
                                        if (!progressActive) {
                                            scaleX = contentScale
                                            scaleY = contentScale
                                        }
                                    },
                                contentScale = ContentScale.Fit,
                                onError = { logoLoadError = true },
                            )
                            if (progressActive) {
                                AsyncImage(
                                    model = logoUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            clipRect(right = size.width * animatedProgress) {
                                                this@drawWithContent.drawContent()
                                            }
                                        },
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    } else if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            style = MaterialTheme.nuvioTypeScale.displayMd.copy(
                                fontSize = titleFontSize,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            modifier = Modifier
                                .padding(horizontal = 24.dp)
                                .graphicsLayer {
                                    alpha = contentAlpha
                                    scaleX = contentScale
                                    scaleY = contentScale
                                },
                        )
                    } else {
                        NuvioLoadingIndicator(
                            modifier = Modifier.size(54.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val showHorizontalProgress = progressActive && (logoUrl == null || logoLoadError)
                    Spacer(modifier = Modifier.height(16.dp))
                    Crossfade(
                        targetState = message?.takeIf { it.isNotBlank() },
                        animationSpec = tween(260),
                        label = "openingLoadingMessage",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    ) { loadingMessage ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (loadingMessage != null) {
                                Text(
                                    text = loadingMessage,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                )
                            }
                        }
                    }
                    if (showHorizontalProgress) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .width(240.dp)
                                .height(4.dp)
                                .background(
                                    color = Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(2.dp),
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress)
                                    .height(4.dp)
                                    .background(
                                        color = Color.White.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(2.dp),
                                    ),
                            )
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val artworkContent = measurables[0].measure(looseConstraints)
            val artworkTop = (constraints.maxHeight - artworkContent.height) / 2
            val statusTop = artworkTop + artworkContent.height
            val statusContent = measurables[1].measure(
                looseConstraints.copy(maxHeight = constraints.maxHeight - statusTop),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                artworkContent.placeRelative((constraints.maxWidth - artworkContent.width) / 2, artworkTop)
                statusContent.placeRelative((constraints.maxWidth - statusContent.width) / 2, statusTop)
            }
        }
    }
}

/** Where starting playback is; the desktop opening shows it as three steps. */
internal enum class OpeningStep { Find, Connect, Buffer }

/**
 * Desktop: the same opening the native player's page draws (player-ui `.opening-overlay`, Player
 * design "Opening · starting playback"): backdrop under a vignette, the logo dimmed and filling
 * with progress, the episode, and the three steps. The native player fades in over this one, so
 * the two must match to the pixel or the handoff shows; keep the sizes in step with controls.css.
 */
@Composable
private fun DesktopOpeningOverlay(
    artwork: String?,
    logo: String?,
    title: String?,
    onBack: () -> Unit,
    modifier: Modifier,
    progress: Float?,
    episodeText: String?,
    step: OpeningStep,
    p2pMessage: String?,
) {
    // The page draws in plain pixels; the app's desktop UI and font scale would make this one
    // larger, so the logo and text visibly shrank at the handoff.
    CompositionLocalProvider(LocalDensity provides LocalNuvioPlatformDensity.current) {
        DesktopOpeningOverlayContent(artwork, logo, title, onBack, modifier, progress, episodeText, step, p2pMessage)
    }
}

/**
 * The opening's backdrop paints the moment it loads, with no crossfade. Its onSuccess opens the
 * reveal gate; the app loader's default 200 ms fade from the opening's black background was then
 * shown over the page playback starts from, as a dark dip (known bug "Dark flash when playback
 * starts from Home").
 */
internal fun openingArtworkRequest(context: coil3.PlatformContext, url: String): coil3.request.ImageRequest =
    coil3.request.ImageRequest.Builder(context)
        .data(url)
        .crossfade(false)
        .build()

/** The last opening's fill, so the next screen of the same start picks it up instead of restarting. */
private object OpeningFillMemory {
    private var key: String? = null
    private var value = 0f
    private var updatedAt = kotlin.time.TimeSource.Monotonic.markNow()

    fun valueFor(forKey: String): Float =
        if (forKey == key && updatedAt.elapsedNow().inWholeSeconds < 30) value else 0f

    fun remember(forKey: String, fill: Float) {
        if (forKey != key) { key = forKey; value = 0f }
        value = maxOf(value, fill)
        updatedAt = kotlin.time.TimeSource.Monotonic.markNow()
    }
}

/**
 * How full the logo is: it starts filling at once and only moves forward. Finding a source fills
 * to 15 %, Connecting to 30 %; the native page continues from 30 % (controls.js `logoFill`),
 * creeping to 40 % and then filling the rest with the buffer.
 */
internal fun openingLogoFillTarget(step: OpeningStep, progress: Float?): Float = when {
    (progress ?: 0f) > 0f -> 0.4f + 0.6f * progress!!.coerceIn(0f, 1f)
    step == OpeningStep.Find -> 0.15f
    else -> 0.3f
}

@Composable
private fun DesktopOpeningOverlayContent(
    artwork: String?,
    logo: String?,
    title: String?,
    onBack: () -> Unit,
    modifier: Modifier,
    progress: Float?,
    episodeText: String?,
    step: OpeningStep,
    p2pMessage: String?,
) {
    val fillKey = "$title|$episodeText"
    var logoLoadError by remember(logo) { mutableStateOf(false) }
    val logoUrl = logo?.takeIf { it.isNotBlank() && !logoLoadError }
    // The stream screen and the player each draw this opening; the second continues the first's fill.
    val fillAnimation = remember(fillKey) { Animatable(OpeningFillMemory.valueFor(fillKey)) }
    val fillTarget = maxOf(openingLogoFillTarget(step, progress), OpeningFillMemory.valueFor(fillKey))
    LaunchedEffect(fillAnimation, fillTarget) {
        if (fillTarget > fillAnimation.value) {
            fillAnimation.animateTo(
                fillTarget,
                tween(durationMillis = if (step == OpeningStep.Find) 3000 else 1200, easing = LinearOutSlowInEasing),
            )
        }
    }
    LaunchedEffect(fillAnimation, fillKey) {
        snapshotFlow { fillAnimation.value }.collect { OpeningFillMemory.remember(fillKey, it) }
    }
    val fill = fillAnimation.value
    val buttonColor = Color(0xFF141416).copy(alpha = 0.45f)
    val buttonBorder = Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
    // The first opening of a start appears once its backdrop has painted (at most 600 ms), so the
    // screen it opens over is never replaced by a black frame; the player's own copy, which follows
    // straight after, shows at once.
    val revealGate = LocalOpeningRevealGate.current
    var artworkReady by remember(artwork) { mutableStateOf(artwork == null) }
    LaunchedEffect(artworkReady, revealGate) { if (artworkReady) revealGate?.ready = true }
    // Extends up over the update banner, so it covers the whole window like the native player.
    val bannerHeightPx = com.nuvio.app.features.updater.LocalAppBannerHeightPx.current
    com.nuvio.app.navigation.AllowDesktopHistoryTopOverflow(bannerHeightPx)
    BoxWithConstraints(
        modifier = modifier
            .layout { measurable, constraints ->
                val height = constraints.maxHeight + bannerHeightPx
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -bannerHeightPx) }
            }
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                // Own covered pixels too; update actions underneath must not receive clicks.
                detectTapGestures { }
            },
    ) {
        if (artwork != null) {
            val platformContext = coil3.compose.LocalPlatformContext.current
            val artworkRequest = remember(artwork, platformContext) { openingArtworkRequest(platformContext, artwork) }
            AsyncImage(
                model = artworkRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                onSuccess = { artworkReady = true },
                onError = { artworkReady = true },
            )
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                // CSS `radial-gradient(ellipse at 50% 55%, …)`: an ellipse through the farthest
                // corner with the farthest sides' aspect, drawn as a circle scaled vertically.
                val center = Offset(size.width * 0.5f, size.height * 0.55f)
                val radiusX = size.width * 0.5f * 1.41421356f
                val radiusY = size.height * 0.55f * 1.41421356f
                scale(scaleX = 1f, scaleY = radiusY / radiusX, pivot = center) {
                    drawRect(
                        Brush.radialGradient(
                            colorStops = arrayOf(0f to Color.Black.copy(alpha = 0.35f), 1f to Color.Black.copy(alpha = 0.82f)),
                            center = center,
                            radius = radiusX,
                        ),
                        topLeft = Offset(0f, center.y - (center.y) * radiusX / radiusY),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height * radiusX / radiusY),
                    )
                }
            },
        )
        // controls.css `--header-icon`: 22 px, 24 px from 1024 px wide, 26 px from 1440 px.
        val headerIcon = when {
            maxWidth >= 1440.dp -> 26.dp
            maxWidth >= 1024.dp -> 24.dp
            else -> 22.dp
        }
        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 32.dp, top = 28.dp).then(buttonBorder),
            showContainerOnDesktop = true,
            shape = CircleShape,
            containerColor = buttonColor,
            contentColor = Color(0xFFF5F6F7),
            buttonSize = 44.dp,
            iconSize = headerIcon,
            contentDescription = stringResource(Res.string.compose_player_close),
            // The page's own glyphs: Material's arrow showed as a different icon at the handoff.
            icon = com.nuvio.app.core.ui.PlayerOutlineIcons.Back,
        )
        FullscreenActionButton(
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 32.dp, top = 28.dp).then(buttonBorder),
            buttonSize = 44.dp,
            iconSize = headerIcon,
            containerColor = buttonColor,
            contentColor = Color(0xFFF5F6F7),
            outlineIcons = true,
        )
        val logoWidth = minOf(400.dp, maxWidth * 0.8f)
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (logoUrl != null) {
                Box(Modifier.width(logoWidth).height(110.dp)) {
                    val white = ColorFilter.tint(Color.White)
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.28f },
                        contentScale = ContentScale.Fit,
                        colorFilter = white,
                        onError = { logoLoadError = true },
                    )
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().drawWithContent {
                            clipRect(right = size.width * fill) { this@drawWithContent.drawContent() }
                        },
                        contentScale = ContentScale.Fit,
                        colorFilter = white,
                    )
                }
            } else if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    style = MaterialTheme.nuvioTypeScale.displayMd.copy(fontSize = 44.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            if (!episodeText.isNullOrBlank()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = episodeText,
                    color = Color(0xFFF5F6F7),
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(28.dp))
            OpeningSteps(step = step)
            if (!p2pMessage.isNullOrBlank()) {
                // Hangs below the steps without taking space, like the page's `.opening-below`.
                Text(
                    text = p2pMessage,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, 0) { placeable.place(0, 12.dp.roundToPx()) }
                    },
                )
            }
        }
    }
}

@Composable
private fun OpeningSteps(step: OpeningStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            OpeningStep.Find to stringResource(Res.string.player_opening_step_find),
            OpeningStep.Connect to stringResource(Res.string.player_opening_step_connect),
            OpeningStep.Buffer to stringResource(Res.string.player_opening_step_buffer),
        ).forEach { (itemStep, label) ->
            val done = itemStep.ordinal < step.ordinal
            val now = itemStep == step
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .drawBehind {
                            if (now) drawCircle(Color.White.copy(alpha = 0.18f), radius = size.minDimension / 2 + 4.dp.toPx())
                        }
                        .background(
                            when {
                                now -> Color.White
                                done -> Color(0xFF9FD8C0)
                                else -> Color.White.copy(alpha = 0.25f)
                            },
                            CircleShape,
                        ),
                )
                Text(
                    text = label,
                    color = when {
                        now -> Color(0xFFF5F6F7)
                        done -> Color.White.copy(alpha = 0.78f)
                        else -> Color.White.copy(alpha = 0.5f)
                    },
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** "S1 E1 • Pilot" under the opening's logo, or null for a movie. */
@Composable
internal fun openingEpisodeText(seasonNumber: Int?, episodeNumber: Int?, episodeTitle: String?): String? =
    if (seasonNumber != null && episodeNumber != null && !episodeTitle.isNullOrBlank()) {
        stringResource(Res.string.compose_player_episode_title_format, seasonNumber, episodeNumber, episodeTitle)
    } else {
        null
    }

/**
 * Desktop: the page a start opens in (the stream route) stays invisible, with the page it opens
 * from still drawn underneath, until its opening has painted its backdrop; otherwise its frame
 * showed dark, then black, for a moment. A page that settles on the Sources list reveals itself
 * after 250 ms, and every page after 650 ms at most.
 */
internal class OpeningRevealGate {
    var ready by mutableStateOf(false)
}

internal val LocalOpeningRevealGate = staticCompositionLocalOf<OpeningRevealGate?> { null }
