package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerException
import com.nuvio.app.features.servers.ServerFailure
import com.nuvio.app.features.servers.ServerProvider
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.plex.PlexProvider
import com.nuvio.app.features.servers.silo.SiloProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.servers_address
import nuvio.composeapp.generated.resources.servers_address_hint
import nuvio.composeapp.generated.resources.servers_connect
import nuvio.composeapp.generated.resources.servers_connecting
import nuvio.composeapp.generated.resources.servers_error_address
import nuvio.composeapp.generated.resources.servers_error_auth
import nuvio.composeapp.generated.resources.servers_error_failed
import nuvio.composeapp.generated.resources.servers_error_forbidden
import nuvio.composeapp.generated.resources.servers_error_unreachable
import nuvio.composeapp.generated.resources.servers_error_unsupported
import nuvio.composeapp.generated.resources.servers_failure_remote_playback
import nuvio.composeapp.generated.resources.servers_password
import nuvio.composeapp.generated.resources.servers_sign_in_subtitle
import nuvio.composeapp.generated.resources.servers_sign_in_title
import nuvio.composeapp.generated.resources.servers_username
import org.jetbrains.compose.resources.stringResource

internal data class ServerSignInRequest(
    val provider: ServerProvider,
    val address: String = "",
    val username: String = "",
)

/**
 * Signs in to a media server. [dialog] draws it as the Settings redesign's centred dialog (desktop
 * Settings, the design's "Sign-in" frames). Otherwise it is today's bottom sheet.
 */
@Composable
internal fun ServerSignInSheet(
    request: ServerSignInRequest,
    onConnected: (ServerConnection) -> Unit,
    onDismiss: () -> Unit,
    dialog: Boolean = false,
) {
    when (val provider = request.provider) {
        is PlexProvider -> {
            PlexSignInSheet(provider = provider, onConnected = onConnected, onDismiss = onDismiss, dialog = dialog)
            return
        }
        is SiloProvider -> {
            SiloSignInSheet(provider = provider, address = request.address, onConnected = onConnected, onDismiss = onDismiss, dialog = dialog)
            return
        }
        else -> Unit
    }
    val tokens = MaterialTheme.nuvio
    val scope = rememberCoroutineScope()
    val host = rememberSignInHost(dialog)
    var address by rememberSaveable { mutableStateOf(request.address) }
    var username by rememberSaveable { mutableStateOf(request.username) }
    var password by remember { mutableStateOf("") }
    var connecting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<ServerFailure?>(null) }
    val canConnect = !connecting && address.isNotBlank() && username.isNotBlank()

    fun connect() {
        if (!canConnect) return
        connecting = true
        error = null
        scope.launch {
            try {
                val connection = ServerRepository.connect(request.provider, address, username.trim(), password)
                password = ""
                host.close { onConnected(connection) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ServerException) {
                error = failure.failure
            } catch (_: Exception) {
                error = ServerFailure.FAILED
            } finally {
                connecting = false
            }
        }
    }

    ServerSignInContainer(host = host, busy = connecting, onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(Res.string.servers_sign_in_title, request.provider.displayName),
            subtitle = stringResource(Res.string.servers_sign_in_subtitle, request.provider.displayName),
        )
        Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
        val addressFocus = remember { FocusRequester() }
        if (dialog) LaunchedEffect(Unit) { runCatching { addressFocus.requestFocus() } }
        Column(verticalArrangement = Arrangement.spacedBy(if (dialog) NuvioTokens.Space.s10 else NuvioTokens.Space.s12)) {
            SignInTextField(
                value = address,
                onValueChange = {
                    address = it
                    error = null
                },
                label = stringResource(Res.string.servers_address),
                placeholder = stringResource(Res.string.servers_address_hint),
                enabled = !connecting,
                keyboardType = KeyboardType.Uri,
                focusRequester = addressFocus,
                tag = "server_sign_in_address",
            )
            SignInTextField(
                value = username,
                onValueChange = {
                    username = it
                    error = null
                },
                label = stringResource(Res.string.servers_username),
                enabled = !connecting,
                tag = "server_sign_in_username",
            )
            SignInTextField(
                value = password,
                onValueChange = {
                    password = it
                    error = null
                },
                label = stringResource(Res.string.servers_password),
                enabled = !connecting,
                secret = true,
                imeAction = ImeAction.Done,
                onImeAction = ::connect,
                tag = "server_sign_in_password",
            )
        }
        if (dialog) {
            SignInErrorText(error?.signInMessage(request.provider))
            SignInActions(
                primary = SignInAction(
                    label = stringResource(if (connecting) Res.string.servers_connecting else Res.string.servers_connect),
                    enabled = canConnect,
                    loading = connecting,
                    tag = "server_sign_in_connect",
                    onClick = ::connect,
                ),
            )
            return@ServerSignInContainer
        }
        error?.let { failure ->
            Spacer(modifier = Modifier.height(NuvioTokens.Space.s10))
            Text(
                text = failure.signInMessage(request.provider),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.danger,
            )
        }
        Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
        Button(
            onClick = ::connect,
            modifier = Modifier
                .fillMaxWidth()
                .height(NuvioTokens.Space.s56),
            enabled = canConnect,
            shape = tokens.shapes.button,
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.colors.accent,
                contentColor = tokens.colors.onAccent,
            ),
        ) {
            if (connecting) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NuvioLoadingIndicator(
                        modifier = Modifier.size(tokens.icons.sm),
                        color = tokens.colors.onAccent,
                    )
                    Text(stringResource(Res.string.servers_connecting))
                }
            } else {
                Text(stringResource(Res.string.servers_connect))
            }
        }
    }
}

@Composable
internal fun SheetHeader(title: String, subtitle: String) {
    val tokens = MaterialTheme.nuvio
    if (LocalSignInDialog.current) {
        Text(title, style = redesignText(20.sp, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(subtitle, style = redesignText(14.sp, color = RedesignColors.textSecondary, lineHeight = 20.sp))
        }
        return
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = tokens.colors.textPrimary,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s4))
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.colors.textSecondary,
    )
}

@Composable
internal fun sheetFieldColors(): TextFieldColors {
    val colors = MaterialTheme.nuvio.colors
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.borderFocus,
        unfocusedBorderColor = colors.borderDefault,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.textSecondary,
        unfocusedLabelColor = colors.textMuted,
        cursorColor = colors.accent,
    )
}

@Composable
internal fun ServerFailure.signInMessage(provider: ServerProvider): String = when (this) {
    ServerFailure.AUTH_REQUIRED -> stringResource(Res.string.servers_error_auth)
    ServerFailure.NOT_FOUND -> stringResource(Res.string.servers_error_address)
    ServerFailure.UNREACHABLE -> stringResource(Res.string.servers_error_unreachable)
    ServerFailure.UNSUPPORTED -> stringResource(Res.string.servers_error_unsupported, provider.displayName, provider.minimumVersion)
    ServerFailure.FORBIDDEN -> stringResource(Res.string.servers_error_forbidden)
    ServerFailure.REMOTE_PLAYBACK_BLOCKED -> stringResource(Res.string.servers_failure_remote_playback)
    ServerFailure.INCOMPLETE,
    ServerFailure.FAILED -> stringResource(Res.string.servers_error_failed)
}
