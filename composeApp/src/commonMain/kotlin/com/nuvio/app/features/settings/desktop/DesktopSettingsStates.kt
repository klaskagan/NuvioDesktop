package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.player.skip.KeyCheckResult
import com.nuvio.app.features.tracking.TrackingProviderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.home_state_offline_title
import nuvio.composeapp.generated.resources.settings_state_key_rejected
import nuvio.composeapp.generated.resources.settings_state_key_unreachable
import nuvio.composeapp.generated.resources.settings_state_offline_message
import org.jetbrains.compose.resources.stringResource

/** The design's notice color (`#f1cf86`): a load error's icon, the offline banner, failed preview tiles. */
internal val SettingsNoticeColor = Color(0xFFF1CF86)
/** The design's rejected-value color (`#f3a2a2`): the line under a key's title and its field's outline. */
internal val SettingsErrorColor = Color(0xFFF3A2A2)

private const val OfflineProbeMillis = 10_000L

/**
 * One notice inside a settings group (design doc States): an amber icon, what happened, and
 * optionally the white action that fixes it. The first row of a section that failed to load, and
 * the whole of the Services pages' offline banner.
 */
@Composable
internal fun SettingsNoticeRow(
    title: String,
    message: String,
    tag: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionLoading: Boolean = false,
    onAction: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().testTag(tag).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = SettingsNoticeColor, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(title, style = redesignText(14.5.sp, FontWeight.Medium))
            Text(
                message,
                style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (actionLabel != null) {
            RedesignPillButton(actionLabel, onAction, Modifier.testTag("${tag}_action"), primary = true, loading = actionLoading)
        }
    }
}

/**
 * True while there is no internet. An unreachable Nuvio server is not offline here: Trakt, Simkl
 * and the other services still answer, so their actions stay.
 */
@Composable
internal fun rememberServicesOffline(): Boolean {
    val status by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val offline = status.condition == NetworkCondition.NoInternet
    LaunchedEffect(offline) {
        // The banner promises an update when the connection returns, so look for it while it shows.
        while (offline) {
            delay(OfflineProbeMillis)
            NetworkStatusRepository.requestRefresh(force = true)
        }
    }
    return offline
}

/** The one banner at the top of a Services page while offline (design "Offline: Services"). */
@Composable
internal fun ServicesOfflineBanner(offline: Boolean) {
    AnimatedVisibility(
        visible = offline,
        enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(260)),
        exit = shrinkVertically(tween(260, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
    ) {
        SettingsRowGroup(Modifier.padding(top = 20.dp)) {
            SettingsNoticeRow(
                title = stringResource(Res.string.home_state_offline_title),
                message = stringResource(Res.string.settings_state_offline_message),
                tag = "settings_offline_banner",
            )
        }
    }
}

/** What the Tracking page knows about its accounts right now, read by its cards and pickers. */
internal data class TrackingPageStatus(
    val offline: Boolean = false,
    /** Connected accounts whose details are still on their way: their values draw as skeletons. */
    val loading: Set<TrackingProviderId> = emptySet(),
)

internal val LocalTrackingPageStatus = compositionLocalOf { TrackingPageStatus() }

/**
 * A key that is checked with its service before it is saved (design "Saving: API key"). The field
 * stays editable: typing drops the running check, so an old answer never lands on a newer key.
 */
@Stable
internal class KeySaveState(private val scope: CoroutineScope) {
    var checking by mutableStateOf(false)
        private set
    var failure by mutableStateOf<KeyCheckResult?>(null)
        private set
    private var job: Job? = null

    fun reset() {
        job?.cancel()
        job = null
        checking = false
        failure = null
    }

    fun submit(key: String, check: suspend (String) -> KeyCheckResult, save: (String) -> Unit) {
        if (checking) return
        failure = null
        // Clearing a key needs no check.
        if (key.isBlank()) {
            save("")
            return
        }
        checking = true
        job = scope.launch {
            val result = try {
                check(key)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                KeyCheckResult.Unreachable
            }
            checking = false
            if (result == KeyCheckResult.Valid) save(key) else failure = result
        }
    }
}

@Composable
internal fun rememberKeySaveState(): KeySaveState {
    val scope = rememberCoroutineScope()
    return remember { KeySaveState(scope) }
}

/** What to do about a key that wasn't saved, or null. [site] is where the key comes from. */
@Composable
internal fun KeySaveState.failureText(site: String): String? {
    val rejected = stringResource(Res.string.settings_state_key_rejected, site)
    val unreachable = stringResource(Res.string.settings_state_key_unreachable, site)
    return when (failure) {
        KeyCheckResult.Rejected -> rejected
        KeyCheckResult.Unreachable -> unreachable
        else -> null
    }
}

/** A key's title row: its description, replaced by [error] in the error color when the save failed. */
@Composable
internal fun SettingsKeyRow(title: String, description: String, error: String?, first: Boolean = false, tag: String? = null) {
    SettingsRow(
        title, first = first, tag = tag,
        descriptionContent = {
            AnimatedContent(
                targetState = error,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                label = "settings_key_error",
            ) { shown ->
                Text(
                    shown ?: description,
                    style = redesignText(12.5.sp, color = if (shown != null) SettingsErrorColor else RedesignColors.textMuted, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 2.dp).semantics { if (shown != null) liveRegion = LiveRegionMode.Polite },
                )
            }
        },
    )
}
