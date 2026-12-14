package com.nuvio.app.features.addons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.addons_link_confirm_message
import nuvio.composeapp.generated.resources.addons_link_confirm_title
import nuvio.composeapp.generated.resources.addons_link_from_host
import nuvio.composeapp.generated.resources.addons_link_provides
import nuvio.composeapp.generated.resources.addons_modal_checking_message
import nuvio.composeapp.generated.resources.addons_modal_checking_title
import nuvio.composeapp.generated.resources.addons_modal_failure_title
import nuvio.composeapp.generated.resources.settings_addons_install
import org.jetbrains.compose.resources.stringResource

/** What an addon link (`stremio://…`, `nuvio://<host>/…`) shows while it waits for the user. */
internal sealed interface AddonLinkInstallState {
    val requestId: Long
    val linkUrl: String

    data class Loading(override val requestId: Long, override val linkUrl: String) : AddonLinkInstallState

    data class Ready(
        override val requestId: Long,
        override val linkUrl: String,
        val manifestUrl: String,
        val manifest: AddonManifest,
    ) : AddonLinkInstallState

    data class Failed(override val requestId: Long, override val linkUrl: String, val message: String) : AddonLinkInstallState
}

/**
 * An addon link never installs by itself (NUVIO-BUG-147). [open] fetches the manifest for a
 * confirmation dialog, and only [confirm] (the dialog's Install) installs and syncs it. A newer link
 * replaces an older one, and an answer for a link that was replaced or dismissed is dropped.
 * Leaving the Addons page (the last [AddonLinkInstallHost]) or switching profile drops the request.
 * [open] and [dismiss] run on the UI thread.
 */
internal object AddonLinkInstall {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<AddonLinkInstallState?>(null)
    val state: StateFlow<AddonLinkInstallState?> = _state.asStateFlow()
    private var nextRequestId = 0L
    private var previewJob: Job? = null

    fun open(linkUrl: String) {
        previewJob?.cancel()
        val requestId = ++nextRequestId
        _state.value = AddonLinkInstallState.Loading(requestId, linkUrl)
        previewJob = scope.launch {
            val next = when (val preview = AddonRepository.previewAddon(linkUrl)) {
                is AddonPreviewResult.Ready ->
                    AddonLinkInstallState.Ready(requestId, linkUrl, preview.manifestUrl, preview.manifest)
                is AddonPreviewResult.Error -> AddonLinkInstallState.Failed(requestId, linkUrl, preview.message)
            }
            _state.update { current -> if (current?.requestId == requestId) next else current }
        }
    }

    fun dismiss(requestId: Long) {
        if (_state.value?.requestId != requestId) return
        previewJob?.cancel()
        _state.value = null
    }

    // Addons pages showing the dialog. A page transition keeps the leaving page composed beside the
    // entering one (two hosts for a moment), and the link handler opens a request before any page
    // is composed, so only the drop from one host to none ends a request: the user left Addons.
    private var attachedHosts = 0

    fun hostAttached() {
        attachedHosts++
    }

    fun hostDetached() {
        attachedHosts = (attachedHosts - 1).coerceAtLeast(0)
        if (attachedHosts == 0) clear()
    }

    /** A profile switch or sign-out closes the dialog: its addon was meant for the old profile. */
    fun clear() {
        previewJob?.cancel()
        _state.value = null
    }

    /** Installs the addon the dialog shows. Null when that dialog is no longer the current one. */
    suspend fun confirm(requestId: Long): AddAddonResult? {
        val ready = _state.value as? AddonLinkInstallState.Ready ?: return null
        if (ready.requestId != requestId) return null
        _state.value = null
        return AddonRepository.installPreviewed(ready.manifestUrl, ready.manifest)
    }
}

/**
 * The addon link's confirmation, on the Addons page. Built from the same dialog parts as the
 * tracking consent dialog: Checking while the manifest loads, then the addon's name, host, version,
 * description and what it provides with Cancel and Install, or the failure with Close. Cancel, Esc
 * and a click outside install nothing. The full link URL shows under the host. [onResult] gets the install's result, as the URL field's
 * Install does.
 */
@Composable
internal fun AddonLinkInstallHost(onResult: (AddAddonResult) -> Unit) {
    // The page's scope, not the dialog's: Install closes the dialog before the install finishes.
    val scope = rememberCoroutineScope()
    // Leaving the Addons page drops a pending confirmation, so it never comes back detached from
    // the link that asked for it.
    DisposableEffect(Unit) {
        AddonLinkInstall.hostAttached()
        onDispose { AddonLinkInstall.hostDetached() }
    }
    val state by AddonLinkInstall.state.collectAsState()
    val current = state ?: return
    val tokens = MaterialTheme.nuvio
    val dismiss = { AddonLinkInstall.dismiss(current.requestId) }
    val ready = current as? AddonLinkInstallState.Ready
    // Checking → the addon (or Failed) grows and fades in place instead of popping.
    var shownReady by remember { mutableStateOf<AddonLinkInstallState.Ready?>(null) }
    if (ready != null) shownReady = ready
    // The window's Esc dispatcher runs before the dialog sees the key: claim it, or Esc navigates
    // Back under the open dialog ("Esc closes the innermost open layer").
    OverlayEscapeHandler(onEscape = dismiss)
    DialogSurface(
        onDismissRequest = dismiss,
        modifier = Modifier.animateContentSize().testTag("addon_link_dialog"),
        title = when (current) {
            is AddonLinkInstallState.Loading -> stringResource(Res.string.addons_modal_checking_title)
            is AddonLinkInstallState.Ready -> stringResource(Res.string.addons_link_confirm_title)
            is AddonLinkInstallState.Failed -> stringResource(Res.string.addons_modal_failure_title)
        },
        message = when (current) {
            is AddonLinkInstallState.Loading -> stringResource(Res.string.addons_modal_checking_message)
            is AddonLinkInstallState.Ready -> stringResource(Res.string.addons_link_confirm_message, current.manifest.name)
            is AddonLinkInstallState.Failed -> current.message
        },
    ) {
        AnimatedVisibility(
            visible = ready != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            // Only this request's addon: a newer link's Checking never shows the replaced one.
            val shown = ready ?: shownReady?.takeIf { it.requestId == current.requestId } ?: return@AnimatedVisibility
            val manifest = shown.manifest
            Column(
                modifier = Modifier
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = listOf(manifest.name, manifest.version).filter(String::isNotBlank).joinToString("  ·  "),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = stringResource(Res.string.addons_link_from_host, shown.manifestUrl.displayHost()),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    modifier = Modifier.testTag("addon_link_host"),
                )
                Text(
                    text = shown.manifestUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    modifier = Modifier.testTag("addon_link_url"),
                )
                manifest.description.takeIf(String::isNotBlank)?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textSecondary,
                        modifier = Modifier.padding(top = NuvioTokens.Space.s8),
                    )
                }
                val resources = manifest.resources.map { it.name }.distinct().joinToString(", ")
                val types = manifest.types.joinToString(" / ") { it.replaceFirstChar(Char::uppercase) }
                if (resources.isNotBlank() && types.isNotBlank()) {
                    Text(
                        text = stringResource(Res.string.addons_link_provides, resources, types),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                        modifier = Modifier.padding(top = NuvioTokens.Space.s8).testTag("addon_link_provides"),
                    )
                }
            }
        }
        DialogButtons {
            if (current is AddonLinkInstallState.Failed) {
                DialogButton(
                    text = stringResource(Res.string.action_close),
                    onClick = dismiss,
                    style = DialogButtonStyle.Primary,
                    modifier = Modifier.testTag("addon_link_cancel"),
                )
            } else {
                DialogButton(
                    text = stringResource(Res.string.action_cancel),
                    onClick = dismiss,
                    modifier = Modifier.testTag("addon_link_cancel"),
                )
                DialogButton(
                    text = stringResource(Res.string.settings_addons_install),
                    onClick = {
                        val requestId = current.requestId
                        scope.launch { AddonLinkInstall.confirm(requestId)?.let(onResult) }
                    },
                    style = DialogButtonStyle.Primary,
                    enabled = ready != null,
                    loading = current is AddonLinkInstallState.Loading,
                    modifier = Modifier.testTag("addon_link_install"),
                )
            }
        }
    }
}

private fun String.displayHost(): String = runCatching {
    val url = Url(this)
    if (url.port == url.protocol.defaultPort) url.host else "${url.host}:${url.port}"
}.getOrDefault(this)
