package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.message
import com.nuvio.app.features.servers.silo.SiloProfile
import com.nuvio.app.features.servers.silo.SiloProvider
import com.nuvio.app.features.servers.silo.SiloSignInProblem
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.action_continue
import nuvio.composeapp.generated.resources.action_retry
import nuvio.composeapp.generated.resources.servers_address
import nuvio.composeapp.generated.resources.servers_connect
import nuvio.composeapp.generated.resources.servers_has_pin
import nuvio.composeapp.generated.resources.servers_password
import nuvio.composeapp.generated.resources.servers_sign_in_title
import nuvio.composeapp.generated.resources.servers_signing_in
import nuvio.composeapp.generated.resources.servers_username
import nuvio.composeapp.generated.resources.silo_address_hint
import nuvio.composeapp.generated.resources.silo_address_subtitle
import nuvio.composeapp.generated.resources.silo_approve_in_browser
import nuvio.composeapp.generated.resources.silo_code_denied
import nuvio.composeapp.generated.resources.silo_code_expired
import nuvio.composeapp.generated.resources.silo_code_instructions
import nuvio.composeapp.generated.resources.silo_code_starting
import nuvio.composeapp.generated.resources.silo_code_subtitle
import nuvio.composeapp.generated.resources.silo_code_unavailable
import nuvio.composeapp.generated.resources.silo_code_waiting
import nuvio.composeapp.generated.resources.silo_error_not_silo
import nuvio.composeapp.generated.resources.silo_error_password_off
import nuvio.composeapp.generated.resources.silo_error_temporary_password
import nuvio.composeapp.generated.resources.silo_error_too_many_tries
import nuvio.composeapp.generated.resources.silo_finding
import nuvio.composeapp.generated.resources.silo_new_code
import nuvio.composeapp.generated.resources.silo_password_subtitle
import nuvio.composeapp.generated.resources.silo_profile_kids
import nuvio.composeapp.generated.resources.silo_profiles_title
import nuvio.composeapp.generated.resources.silo_use_code
import nuvio.composeapp.generated.resources.silo_use_password
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SiloSignInSheet(
    provider: SiloProvider,
    address: String,
    onConnected: (ServerConnection) -> Unit,
    onDismiss: () -> Unit,
    dialog: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val host = rememberSignInHost(dialog)
    val flow = remember(provider) {
        SiloSignInFlow(provider, scope, onConnected = { connection ->
            scope.launch { host.close { onConnected(connection) } }
        })
    }
    val state by flow.state.collectAsStateWithLifecycle()

    LaunchedEffect(flow) { flow.start() }
    DisposableEffect(flow) { onDispose { flow.stop() } }

    ServerSignInContainer(
        host = host,
        busy = state.busy,
        onDismiss = {
            flow.close()
            onDismiss()
        },
    ) {
        // Address and Finding are one step on screen: the field stays while the server is looked up.
        val shownStep = if (state.step == SiloSignInStep.FINDING) SiloSignInStep.ADDRESS else state.step
        SignInSteps(shownStep) { step ->
            when (step) {
                SiloSignInStep.ADDRESS, SiloSignInStep.FINDING -> AddressStep(state, flow, address)
                SiloSignInStep.CODE -> CodeStep(state, flow)
                SiloSignInStep.PASSWORD -> PasswordStep(state, flow)
                SiloSignInStep.PROFILES -> ProfilesStep(state, flow)
                SiloSignInStep.PIN -> PinStep(state, flow)
                SiloSignInStep.SIGNING_IN -> {
                    SheetHeader(title = stringResource(Res.string.servers_sign_in_title, serverName(state)), subtitle = "")
                    Spacer(modifier = Modifier.height(NuvioTokens.Space.s16))
                    SignInStatusLine(stringResource(Res.string.servers_signing_in), loading = true)
                    if (LocalSignInDialog.current) SignInActions()
                }
                SiloSignInStep.FAILED -> {
                    SheetHeader(title = stringResource(Res.string.servers_sign_in_title, serverName(state)), subtitle = "")
                    ErrorLine(state)
                    if (!LocalSignInDialog.current) Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
                    SignInActions(primary = SignInAction(stringResource(Res.string.action_retry)) { flow.backToAddress() })
                }
            }
        }
    }
}

@Composable
private fun serverName(state: SiloSignInState): String = state.server?.name ?: "Silo"

@Composable
private fun AddressStep(state: SiloSignInState, flow: SiloSignInFlow, initial: String) {
    var address by rememberSaveable { mutableStateOf(initial) }
    val finding = state.step == SiloSignInStep.FINDING
    val dialog = LocalSignInDialog.current
    val focus = remember { FocusRequester() }
    if (dialog) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    SheetHeader(
        title = stringResource(Res.string.servers_sign_in_title, "Silo"),
        subtitle = stringResource(Res.string.silo_address_subtitle),
    )
    Spacer(modifier = Modifier.height(if (dialog) 16.dp else NuvioTokens.Space.s20))
    SignInTextField(
        value = address,
        onValueChange = { address = it },
        label = stringResource(Res.string.servers_address),
        placeholder = stringResource(Res.string.silo_address_hint),
        enabled = !finding,
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Go,
        onImeAction = { if (address.isNotBlank()) flow.find(address) },
        focusRequester = focus,
        tag = "server_sign_in_address",
    )
    ErrorLine(state)
    if (!dialog) Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
    SignInActions(
        primary = SignInAction(
            label = stringResource(if (finding) Res.string.silo_finding else Res.string.action_continue),
            enabled = address.isNotBlank() && !finding,
            loading = finding,
            tag = "server_sign_in_continue",
        ) { flow.find(address) },
    )
}

@Composable
private fun CodeStep(state: SiloSignInState, flow: SiloSignInFlow) {
    val tokens = MaterialTheme.nuvio
    val uriHandler = LocalUriHandler.current
    val server = state.server ?: return
    SheetHeader(
        title = stringResource(Res.string.servers_sign_in_title, server.name),
        subtitle = stringResource(Res.string.silo_code_subtitle, server.name),
    )
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
    val code = state.code
    when {
        state.codePhase == SiloCodePhase.STARTING -> SignInStatusLine(stringResource(Res.string.silo_code_starting), loading = true)
        state.codePhase == SiloCodePhase.UNAVAILABLE -> SignInStatusLine(stringResource(Res.string.silo_code_unavailable), error = true)
        state.codePhase == SiloCodePhase.EXPIRED || state.codePhase == SiloCodePhase.DENIED -> {
            SignInStatusLine(
                stringResource(
                    if (state.codePhase == SiloCodePhase.DENIED) Res.string.silo_code_denied else Res.string.silo_code_expired,
                ),
                error = true,
            )
            Spacer(modifier = Modifier.height(NuvioTokens.Space.s16))
            SignInPrimaryButton(stringResource(Res.string.silo_new_code)) { flow.newCode() }
        }
        code != null && LocalSignInDialog.current -> {
            // The "Silo: sign in" frame: instructions, the code box, then Approve in browser in the footer.
            Text(
                text = stringResource(Res.string.silo_code_instructions, code.link),
                style = redesignText(13.5.sp, color = RedesignColors.textSecondary, lineHeight = 19.sp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            SignInCodeCard(
                shownCode = code.shownCode,
                copyText = code.userCode,
                waiting = stringResource(Res.string.silo_code_waiting),
            )
        }
        code != null -> {
            SignInPrimaryButton(stringResource(Res.string.silo_approve_in_browser)) {
                runCatching { uriHandler.openUri(code.linkWithCode) }
            }
            Spacer(modifier = Modifier.height(NuvioTokens.Space.s16))
            Text(
                text = stringResource(Res.string.silo_code_instructions, code.link),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(NuvioTokens.Space.s12))
            SignInCodeCard(
                shownCode = code.shownCode,
                copyText = code.userCode,
                waiting = stringResource(Res.string.silo_code_waiting),
            )
        }
    }
    ErrorLine(state)
    if (LocalSignInDialog.current) {
        SignInActions(
            primary = code?.takeIf { state.codePhase == SiloCodePhase.WAITING }?.let {
                SignInAction(stringResource(Res.string.silo_approve_in_browser), tag = "silo_approve_in_browser") {
                    runCatching { uriHandler.openUri(it.linkWithCode) }
                }
            },
            secondary = listOfNotNull(
                SignInAction(stringResource(Res.string.action_back), enabled = !state.busy) { flow.backToAddress() },
                SignInAction(stringResource(Res.string.silo_use_password), enabled = !state.busy, tag = "silo_use_password") { flow.usePassword() }
                    .takeIf { server.passwordSignIn },
            ),
        )
        return
    }
    if (server.passwordSignIn) {
        SignInTextButton(stringResource(Res.string.silo_use_password), enabled = !state.busy) { flow.usePassword() }
    }
    SignInTextButton(stringResource(Res.string.action_back), enabled = !state.busy) { flow.backToAddress() }
}

@Composable
private fun PasswordStep(state: SiloSignInState, flow: SiloSignInFlow) {
    val server = state.server ?: return
    val dialog = LocalSignInDialog.current
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    fun submit() {
        if (username.isBlank() || password.isEmpty() || state.busy) return
        flow.signInWithPassword(username.trim(), password)
        password = ""
    }
    val focus = remember { FocusRequester() }
    if (dialog) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    SheetHeader(
        title = stringResource(Res.string.servers_sign_in_title, server.name),
        subtitle = stringResource(Res.string.silo_password_subtitle, server.name),
    )
    Spacer(modifier = Modifier.height(if (dialog) 16.dp else NuvioTokens.Space.s20))
    Column(verticalArrangement = Arrangement.spacedBy(if (dialog) 10.dp else NuvioTokens.Space.s12)) {
        SignInTextField(
            value = username,
            onValueChange = { username = it },
            label = stringResource(Res.string.servers_username),
            enabled = !state.busy,
            focusRequester = focus,
            tag = "server_sign_in_username",
        )
        SignInTextField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(Res.string.servers_password),
            enabled = !state.busy,
            secret = true,
            imeAction = ImeAction.Done,
            onImeAction = ::submit,
            tag = "server_sign_in_password",
        )
    }
    ErrorLine(state)
    if (!dialog) Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
    SignInActions(
        primary = SignInAction(
            label = stringResource(Res.string.servers_connect),
            enabled = username.isNotBlank() && password.isNotEmpty() && !state.busy,
            loading = state.busy,
            tag = "server_sign_in_connect",
            onClick = ::submit,
        ),
        secondary = if (dialog) {
            listOfNotNull(
                SignInAction(stringResource(Res.string.action_back), enabled = !state.busy) { flow.backToAddress() },
                SignInAction(stringResource(Res.string.silo_use_code), enabled = !state.busy) { flow.useCode() }.takeIf { server.codeSignIn },
            )
        } else {
            listOfNotNull(
                SignInAction(stringResource(Res.string.silo_use_code), enabled = !state.busy) { flow.useCode() }.takeIf { server.codeSignIn },
                SignInAction(stringResource(Res.string.action_back), enabled = !state.busy) { flow.backToAddress() },
            )
        },
    )
}

@Composable
private fun ProfilesStep(state: SiloSignInState, flow: SiloSignInFlow) {
    SheetHeader(title = stringResource(Res.string.silo_profiles_title), subtitle = serverName(state))
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s16))
    SignInPicker(
        items = state.profiles,
        icon = Icons.Rounded.Person,
        title = { it.name },
        description = { it.describe() },
        enabled = { !state.busy },
        onPick = flow::pickProfile,
    )
    ErrorLine(state)
    if (LocalSignInDialog.current) SignInActions()
}

@Composable
private fun PinStep(state: SiloSignInState, flow: SiloSignInFlow) {
    val profile = state.pinFor ?: return
    SignInPinStep(
        name = profile.name,
        subtitle = serverName(state),
        key = profile.id,
        maxLength = MAX_PIN_LENGTH,
        wrong = state.pinWrong,
        busy = state.busy,
        onSubmit = flow::submitPin,
        onBack = if (state.profiles.size > 1) flow::backToProfiles else null,
        error = { ErrorLine(state) },
    )
}

@Composable
private fun ErrorLine(state: SiloSignInState) {
    SignInErrorText(
        when (state.problem) {
            SiloSignInProblem.NOT_SILO -> stringResource(Res.string.silo_error_not_silo)
            SiloSignInProblem.TEMPORARY_PASSWORD -> stringResource(Res.string.silo_error_temporary_password)
            SiloSignInProblem.PASSWORD_SIGN_IN_OFF -> stringResource(Res.string.silo_error_password_off)
            SiloSignInProblem.TOO_MANY_TRIES -> stringResource(Res.string.silo_error_too_many_tries)
            null -> state.error?.let { stringResource(it.message()) }
        },
    )
}

@Composable
private fun SiloProfile.describe(): String = listOfNotNull(
    stringResource(Res.string.silo_profile_kids).takeIf { isChild },
    stringResource(Res.string.servers_has_pin).takeIf { hasPin },
).joinToString(" · ")

private const val MAX_PIN_LENGTH = 8
