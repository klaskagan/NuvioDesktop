package com.nuvio.app.features.settings

import nuvio.composeapp.generated.resources.settings_state_offline_status
import nuvio.composeapp.generated.resources.home_state_offline_title
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.settings.desktop.LocalTrackingPageStatus
import com.nuvio.app.core.ui.SkeletonBlock
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.desktop.settingsFocusRing
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.settings_tracking_brand_copy_code
import nuvio.composeapp.generated.resources.settings_tracking_not_connected
import nuvio.composeapp.generated.resources.settings_trakt_failed_open_browser
import org.jetbrains.compose.resources.stringResource

/**
 * The desktop Settings redesign's tracker card (design doc Pages → Services → "Tracking" and
 * Sign-in → "Tracking: connecting Simkl"): today's colored provider card unified to one layout.
 * Wordmark, a faint watermark, the title (Connected as, Not connected or Finish signing in), a
 * one-line purpose, then a status line and the actions as pills on one line, the main one white.
 * At least 160 dp with the shared 22 dp radius. A tracker that isn't connected keeps the same card,
 * desaturated, so nothing moves when it connects. The sign-in code shows in the card, which grows
 * for it. Every action of [TrackingProviderCard] stays, including Disconnect's confirmation.
 */
@Composable
internal fun TrackingBrandCard(
    brand: TrackingBrand,
    mode: TrackingConnectionCardMode,
    credentialsConfigured: Boolean,
    isLoading: Boolean,
    connectedLabel: String,
    connectedDescription: String,
    signInDescription: String,
    finishSignInLabel: String,
    approvalDescription: String,
    connectLabel: String,
    openLoginLabel: String,
    disconnectLabel: String,
    missingCredentialsMessage: String,
    approvalCode: String?,
    approvalUrl: String?,
    approvalCodeCopiedMessage: String?,
    modifier: Modifier,
    syncLabel: String?,
    infoLabel: String?,
    isSyncing: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    websiteLabel: String?,
    websiteUrl: String?,
    onConnectRequested: suspend () -> String?,
    onResumeAuthorization: suspend () -> String?,
    onCancelAuthorization: () -> Unit,
    onSyncRequested: (() -> Unit)?,
    onInfoRequested: (() -> Unit)?,
    onDisconnect: () -> Unit,
) {
    val pageStatus = LocalTrackingPageStatus.current
    // Offline the card keeps what it knew and offers nothing that needs the network. While a
    // connected account's details load, only its values are skeletons, so nothing moves.
    val offline = pageStatus.offline
    val detailsLoading = !offline && mode == TrackingConnectionCardMode.CONNECTED && brand.providerId in pageStatus.loading
    val offlineStatus = statusMessage?.takeIf(String::isNotBlank)?.let { stringResource(Res.string.settings_state_offline_status, it) }
        ?: stringResource(Res.string.home_state_offline_title).takeIf { mode == TrackingConnectionCardMode.CONNECTED }
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val actionScope = rememberCoroutineScope()
    val failedOpenBrowserMessage = stringResource(Res.string.settings_trakt_failed_open_browser)
    val notConnected = stringResource(Res.string.settings_tracking_not_connected)
    val cancel = stringResource(Res.string.action_cancel)
    val copyCode = stringResource(Res.string.settings_tracking_brand_copy_code)
    var browserError by rememberSaveable { mutableStateOf(false) }
    var showDisconnectDialog by rememberSaveable { mutableStateOf(false) }
    var copiedMessage by rememberSaveable(approvalCode) { mutableStateOf<String?>(null) }
    val connected = mode == TrackingConnectionCardMode.CONNECTED
    val tagPrefix = "tracking_card_${brand.name.lowercase()}"
    val code = approvalCode?.takeIf { mode == TrackingConnectionCardMode.AWAITING_APPROVAL && it.isNotBlank() }

    fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        browserError = false
        runCatching { uriHandler.openUri(url) }.onFailure { browserError = true }
    }

    // Not connected: the same card, desaturated (the design's saturate .35, brightness .8).
    val saturation by animateFloatAsState(if (connected || mode == TrackingConnectionCardMode.AWAITING_APPROVAL) 1f else 0.35f, tween(320), label = "tracking_card_saturation")
    val brightness by animateFloatAsState(if (saturation >= 0.999f) 1f else 0.8f, tween(320), label = "tracking_card_brightness")
    val shape = RoundedCornerShape(22.dp)

    val title = when (mode) {
        TrackingConnectionCardMode.CONNECTED -> connectedLabel
        TrackingConnectionCardMode.AWAITING_APPROVAL -> finishSignInLabel
        TrackingConnectionCardMode.DISCONNECTED -> notConnected
    }
    val purpose = when (mode) {
        TrackingConnectionCardMode.CONNECTED -> connectedDescription
        TrackingConnectionCardMode.AWAITING_APPROVAL -> approvalDescription
        TrackingConnectionCardMode.DISCONNECTED -> signInDescription
    }
    // One status line: errors first (in a light error color), then the latest message.
    val error = errorMessage?.takeIf(String::isNotBlank)
        ?: failedOpenBrowserMessage.takeIf { browserError }
        ?: missingCredentialsMessage.takeIf { mode == TrackingConnectionCardMode.DISCONNECTED && !credentialsConfigured }
    val status = if (offline) offlineStatus else error ?: (copiedMessage ?: statusMessage)?.takeIf(String::isNotBlank)

    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(brand.redesignCardBrush(saturation, brightness), shape)
            .border(1.dp, Color.White.copy(alpha = 0.1f), shape)
            .animateContentSize(tween(260))
            .testTag(tagPrefix),
    ) {
        if (brand == TrackingBrand.TRAKT) {
            // Trakt keeps its gradient, darkened a little so it doesn't overpower the others.
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.18f)))
        }
        TrackingBrandGlyph(
            brand = brand,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 6.dp, y = (-18).dp)
                .size(150.dp)
                .alpha(0.07f),
        )
        // The text block leaves room for the action line, which sits on the card's bottom edge.
        Column(Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 16.dp + 34.dp + 14.dp)) {
            Box(Modifier.alpha(if (connected) 1f else 0.8f)) {
                TrackingBrandWordmark(brand = brand, contentDescription = brand.displayName)
            }
            Spacer(Modifier.height(12.dp))
            SkeletonOver(detailsLoading, 200.dp, 16.dp, "${tagPrefix}_title_skeleton") { shown ->
                Text(
                    title,
                    style = redesignText(16.sp, FontWeight.Bold, Color.White),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = shown.testTag("${tagPrefix}_title"),
                )
            }
            Text(
                purpose,
                style = redesignText(13.sp, color = Color.White.copy(alpha = 0.78f)),
                modifier = Modifier.padding(top = 3.dp),
            )
            if (code != null) {
                Text(
                    code,
                    style = redesignText(24.sp, FontWeight.ExtraBold, Color.White, letterSpacing = 0.2.em),
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("${tagPrefix}_code"),
                )
                approvalUrl?.takeIf(String::isNotBlank)?.let { url ->
                    Text(url, style = redesignText(12.5.sp, color = Color.White.copy(alpha = 0.7f)), modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
                SkeletonOver(detailsLoading, 140.dp, 10.dp, "${tagPrefix}_status_skeleton", Modifier.weight(1f)) { shown ->
                    Text(
                        status.orEmpty(),
                        style = redesignText(12.5.sp, color = if (error != null && !offline) TrackingBrandErrorColor else Color.White.copy(alpha = 0.7f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = shown.testTag("${tagPrefix}_status"),
                    )
                }
                val hasWebsite = !websiteLabel.isNullOrBlank() && !websiteUrl.isNullOrBlank()
                AnimatedContent(
                    targetState = when {
                        detailsLoading -> BrandActions.Loading
                        // Cancelling and copying a code still work without a connection.
                        offline && mode != TrackingConnectionCardMode.AWAITING_APPROVAL -> BrandActions.Offline
                        else -> BrandActions.Live
                    },
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                    contentAlignment = Alignment.CenterEnd,
                    label = "tracking_card_actions",
                ) { actions ->
                    when (actions) {
                        BrandActions.Loading -> SkeletonBlock(Modifier.testTag("${tagPrefix}_action_skeleton"), width = 96.dp, height = 34.dp, cornerRadius = 17.dp)
                        // The line keeps its height, so the status doesn't drop when the pills leave.
                        BrandActions.Offline -> Spacer(Modifier.height(34.dp))
                        BrandActions.Live -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (mode) {
                            TrackingConnectionCardMode.CONNECTED -> {
                                if (hasWebsite) BrandPill(websiteLabel.orEmpty(), BrandPillKind.Plain, "${tagPrefix}_visit") { openUrl(websiteUrl) }
                                if (infoLabel != null && onInfoRequested != null) {
                                    BrandPill(infoLabel, BrandPillKind.Plain, "${tagPrefix}_info", onClick = onInfoRequested)
                                }
                                BrandPill(disconnectLabel, BrandPillKind.Ghost, "${tagPrefix}_disconnect", enabled = !isLoading && !isSyncing) {
                                    showDisconnectDialog = true
                                }
                                if (syncLabel != null && onSyncRequested != null) {
                                    BrandPill(
                                        syncLabel, BrandPillKind.Primary, "${tagPrefix}_sync",
                                        enabled = !isLoading && !isSyncing, busy = isSyncing, sync = true, onClick = onSyncRequested,
                                    )
                                }
                            }
                            TrackingConnectionCardMode.AWAITING_APPROVAL -> {
                                BrandPill(cancel, BrandPillKind.Plain, "${tagPrefix}_cancel", enabled = !isLoading, onClick = onCancelAuthorization)
                                if (code != null) {
                                    BrandPill(copyCode, BrandPillKind.Ghost, "${tagPrefix}_copy") {
                                        clipboardManager.setText(AnnotatedString(code))
                                        copiedMessage = approvalCodeCopiedMessage
                                    }
                                }
                                if (!offline) BrandPill(openLoginLabel, BrandPillKind.Primary, "${tagPrefix}_open", enabled = !isLoading, busy = isLoading) {
                                    actionScope.launch { openUrl(onResumeAuthorization()) }
                                }
                            }
                            TrackingConnectionCardMode.DISCONNECTED -> {
                                if (hasWebsite) BrandPill(websiteLabel.orEmpty(), BrandPillKind.Plain, "${tagPrefix}_visit") { openUrl(websiteUrl) }
                                BrandPill(
                                    connectLabel, BrandPillKind.Primary, "${tagPrefix}_connect",
                                    enabled = credentialsConfigured && !isLoading, busy = isLoading,
                                ) {
                                    actionScope.launch { openUrl(onConnectRequested()) }
                                }
                            }
                        }
                        }
                    }
                }
        }
    }

    if (showDisconnectDialog) {
        TrackingDisconnectDialog(
            brand = brand,
            onConfirm = {
                showDisconnectDialog = false
                onDisconnect()
            },
            onDismiss = { showDisconnectDialog = false },
        )
    }
}

/** What the card's action line holds. */
private enum class BrandActions { Loading, Offline, Live }

private val TrackingBrand.providerId: TrackingProviderId?
    get() = when (this) {
        TrackingBrand.TRAKT -> TrackingProviderId.TRAKT
        TrackingBrand.SIMKL -> TrackingProviderId.SIMKL
        TrackingBrand.MDBLIST -> TrackingProviderId.MDBLIST
        TrackingBrand.WETRAKR -> TrackingProviderId.WETRAKR
        TrackingBrand.NUVIO, TrackingBrand.TMDB -> null
    }

/** [content] keeps its room and fades under a skeleton while [loading]; screen readers skip it then. */
@Composable
private fun SkeletonOver(
    loading: Boolean,
    width: Dp,
    height: Dp,
    tag: String,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val skeleton by animateFloatAsState(if (loading) 1f else 0f, tween(220), label = "tracking_card_skeleton")
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        content(Modifier.graphicsLayer { alpha = 1f - skeleton }.then(if (loading) Modifier.clearAndSetSemantics { } else Modifier))
        if (skeleton > 0f) {
            SkeletonBlock(Modifier.graphicsLayer { alpha = skeleton }.testTag(tag), width = width, height = height, cornerRadius = height / 2)
        }
    }
}

private enum class BrandPillKind { Primary, Ghost, Plain }

/** The design's card pills: 34 dp, white primary, frosted ghost, plain text. */
@Composable
private fun BrandPill(
    label: String,
    kind: BrandPillKind,
    tag: String,
    enabled: Boolean = true,
    busy: Boolean = false,
    sync: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val (fill, text) = when (kind) {
        BrandPillKind.Primary -> Color.White to Color(0xFF0B0C0E)
        BrandPillKind.Ghost -> Color.White.copy(alpha = if (hovered) 0.22f else 0.14f) to Color.White
        BrandPillKind.Plain -> (if (hovered) Color.White.copy(alpha = 0.08f) else Color.Transparent) to Color.White.copy(alpha = 0.85f)
    }
    Row(
        Modifier
            .settingsFocusRing(focused, 17.dp)
            .height(34.dp)
            .clip(CircleShape)
            .background(if (kind == BrandPillKind.Primary && hovered) Color.White.copy(alpha = 0.9f) else fill)
            .alpha(if (enabled) 1f else 0.5f)
            .hoverable(interaction, enabled)
            .focusable(enabled, interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        when {
            busy -> NuvioLoadingIndicator(color = text, modifier = Modifier.size(15.dp))
            sync -> Icon(Icons.Rounded.Sync, contentDescription = null, tint = text, modifier = Modifier.size(15.dp))
        }
        Text(label, style = redesignText(13.5.sp, FontWeight.SemiBold, text), maxLines = 1)
    }
}

/** The brand gradient at the design's 110°, mixed toward grey by [saturation] and dimmed by [brightness]. */
private fun TrackingBrand.redesignCardBrush(saturation: Float, brightness: Float): Brush {
    val stops = when (this) {
        TrackingBrand.TRAKT -> listOf(Color(0xFF7D279B), Color(0xFFD61F56), Color(0xFFF22125))
        TrackingBrand.SIMKL -> listOf(Color(0xFF050505), Color(0xFF292929), Color(0xFF111111))
        TrackingBrand.MDBLIST -> listOf(Color(0xFF173D69), Color(0xFF225C97), Color(0xFF16385D))
        TrackingBrand.WETRAKR -> listOf(Color(0xFF0A0A0C), Color(0xFF24200A), Color(0xFF0A0A0C))
        TrackingBrand.NUVIO, TrackingBrand.TMDB -> listOf(Color(0xFF242424), Color(0xFF111111), Color(0xFF111111))
    }.map { it.adjusted(saturation, brightness) }
    return Brush.linearGradient(0f to stops[0], 0.55f to stops[1], 1f to stops[2])
}

private fun Color.adjusted(saturation: Float, brightness: Float): Color {
    val grey = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    fun mix(c: Float) = ((grey + (c - grey) * saturation) * brightness).coerceIn(0f, 1f)
    return Color(mix(red), mix(green), mix(blue), alpha)
}

private val TrackingBrandErrorColor = Color(0xFFFFDAD6)
