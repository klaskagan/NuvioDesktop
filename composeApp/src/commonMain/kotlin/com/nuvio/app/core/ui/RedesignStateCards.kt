package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_retry
import nuvio.composeapp.generated.resources.details_servers_unreachable
import nuvio.composeapp.generated.resources.home_state_offline_title
import nuvio.composeapp.generated.resources.network_cannot_reach_servers
import nuvio.composeapp.generated.resources.state_load_failed_message
import nuvio.composeapp.generated.resources.state_load_failed_title
import nuvio.composeapp.generated.resources.state_offline_message
import org.jetbrains.compose.resources.stringResource

/** Home design `.state`: a page's state card is at most 440 dp wide. */
internal val RedesignStateCardMaxWidth = 440.dp

/** How often an offline card asks whether the connection is back. */
private const val OfflineProbeIntervalMs = 15_000L

/** Places a [RedesignMessageTile] as a page's state card: 440 dp wide, centred across [modifier]. */
@Composable
internal fun RedesignStatePlace(modifier: Modifier = Modifier, card: @Composable (Modifier) -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        card(Modifier.widthIn(max = RedesignStateCardMaxWidth))
    }
}

/** Asks whether the connection is there; the answer arrives in [NetworkStatusRepository]. Tests replace it. */
internal val LocalConnectionCheck = staticCompositionLocalOf<() -> Unit> {
    { NetworkStatusRepository.requestRefresh(force = true) }
}

/**
 * Asks for the connection again while an offline card is on screen. The app otherwise only checks
 * when its window comes to the front, so "loads when you're back online" would wait for that.
 */
@Composable
internal fun ProbeConnectionWhileShown() {
    val check by rememberUpdatedState(LocalConnectionCheck.current)
    val active = LocalScreenActive.current
    LaunchedEffect(active) {
        while (active) {
            delay(OfflineProbeIntervalMs)
            check()
        }
    }
}

/**
 * The redesign's offline card. With no internet it has no button: the page loads by itself when the
 * connection returns. With internet but no answer from Nuvio's servers it keeps Retry.
 */
@Composable
internal fun RedesignOfflineTile(
    condition: NetworkCondition,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    compact: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    tag: String = "offline-state",
) {
    ProbeConnectionWhileShown()
    val serversDown = condition == NetworkCondition.ServersUnreachable
    RedesignMessageTile(
        title = stringResource(if (serversDown) Res.string.network_cannot_reach_servers else Res.string.home_state_offline_title),
        message = stringResource(if (serversDown) Res.string.details_servers_unreachable else Res.string.state_offline_message),
        icon = if (serversDown) Icons.Rounded.CloudOff else Icons.Rounded.WifiOff,
        actionLabel = stringResource(Res.string.action_retry).takeIf { serversDown && onRetry != null },
        onAction = onRetry.takeIf { serversDown },
        secondaryLabel = secondaryLabel,
        onSecondary = onSecondary,
        compact = compact,
        modifier = modifier,
        tag = tag,
    )
}

/**
 * The one card for "this could not load", on every desktop page: the offline card while there is no
 * connection, otherwise [title], [message] and Retry. [message] must be written for the user, never a
 * server's own text; leave it out when there is nothing better to say than "try again".
 *
 * [onRetry] also runs once when the connection returns. A page that already reloads itself then
 * passes [reloadsItself], so it does not load twice.
 */
@Composable
internal fun RedesignLoadProblem(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(Res.string.state_load_failed_title),
    message: String = stringResource(Res.string.state_load_failed_message),
    icon: ImageVector = Icons.Rounded.WarningAmber,
    compact: Boolean = false,
    reloadsItself: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    tag: String = "load-problem",
) {
    val network by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val retry by rememberUpdatedState(onRetry)
    val check by rememberUpdatedState(LocalConnectionCheck.current)
    // Saved, so a card that scrolled out of a lazy list while offline still loads its page.
    var wasOffline by rememberSaveable { mutableStateOf(false) }
    // The last check may be from before the connection dropped: ask now, so the card can say so.
    LaunchedEffect(Unit) { if (!network.isOfflineLike) check() }
    LaunchedEffect(network.condition) {
        when {
            network.isOfflineLike -> wasOffline = true
            network.isOnline && wasOffline -> {
                wasOffline = false
                if (!reloadsItself) retry()
            }
        }
    }
    val card: @Composable (Modifier) -> Unit = { cardModifier ->
        if (network.isOfflineLike) {
            RedesignOfflineTile(
                condition = network.condition,
                modifier = cardModifier,
                onRetry = {
                    check()
                    retry()
                },
                compact = compact,
                secondaryLabel = secondaryLabel,
                onSecondary = onSecondary,
                tag = "$tag-offline",
            )
        } else {
            RedesignMessageTile(
                title = title,
                message = message,
                icon = icon,
                actionLabel = stringResource(Res.string.action_retry),
                onAction = {
                    check()
                    retry()
                },
                secondaryLabel = secondaryLabel,
                onSecondary = onSecondary,
                compact = compact,
                modifier = cardModifier,
                tag = tag,
            )
        }
    }
    if (compact) card(modifier) else RedesignStatePlace(modifier, card)
}
