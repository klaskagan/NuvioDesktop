package com.nuvio.app.features.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.settings.desktop.SettingsTextField
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import org.jetbrains.compose.resources.stringResource

/**
 * True inside a sign-in flow drawn as the Settings redesign's centred dialog (desktop). The shared
 * sign-in parts read it to draw the redesign's type, pills, fields and rows instead of the sheet's.
 */
internal val LocalSignInDialog = staticCompositionLocalOf { false }

/** The dialog's Cancel, which the footer of every step shows next to its main action. */
private val LocalSignInCancel = staticCompositionLocalOf<SignInAction?> { null }

/**
 * Where a server sign-in flow is shown: today's bottom sheet (phones and tablets) or, on desktop
 * Settings, the redesign's centred dialog. [close] runs the exit animation of either, then [then].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
internal class SignInHost(val dialog: Boolean, val sheetState: SheetState) {
    internal val shown = MutableTransitionState(false)

    suspend fun close(then: () -> Unit) {
        if (!dialog) {
            dismissNuvioBottomSheet(sheetState, then)
            return
        }
        shown.targetState = false
        snapshotFlow { shown.isIdle && !shown.currentState }.first { it }
        then()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberSignInHost(dialog: Boolean): SignInHost {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    return remember(dialog, sheetState) { SignInHost(dialog, sheetState) }
}

/**
 * The sign-in surface. As a dialog it follows the design's "Sign-in" frames: 460 dp (520 for a
 * list of servers), 22 dp corners, the near-black panel with a hairline, 26 dp padding. It fades
 * and settles in, its height animates between steps, and Esc or a click outside closes it unless
 * the flow is busy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerSignInContainer(
    host: SignInHost,
    busy: Boolean,
    onDismiss: () -> Unit,
    wide: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    if (!host.dialog) {
        NuvioModalBottomSheet(
            onDismissRequest = { if (!busy) onDismiss() },
            sheetState = host.sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = tokens.spacing.sheetPadding,
                        end = tokens.spacing.sheetPadding,
                        bottom = tokens.spacing.sheetPadding,
                    ),
                content = content,
            )
        }
        return
    }

    com.nuvio.app.navigation.BlockDesktopHistoryGestures()
    val scope = rememberCoroutineScope()
    fun dismiss() {
        if (!busy && host.shown.targetState) scope.launch { host.close(onDismiss) }
    }
    LaunchedEffect(host) { host.shown.targetState = true }
    val transition = rememberTransition(host.shown, label = "sign_in_dialog")
    val alpha by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "sign_in_alpha") { if (it) 1f else 0f }
    val scale by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "sign_in_scale") { if (it) 1f else 0.96f }
    val cancelLabel = stringResource(Res.string.action_cancel)

    BasicAlertDialog(
        onDismissRequest = ::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(if (wide) 520.dp else 460.dp)
                .heightIn(max = 720.dp)
                .graphicsLayer {
                    this.alpha = alpha
                    scaleX = scale
                    scaleY = scale
                }
                .background(SignInDialogFill, SignInDialogShape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), SignInDialogShape)
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(220))
                .padding(26.dp)
                .testTag("server_sign_in_dialog"),
        ) {
            CompositionLocalProvider(
                LocalSignInDialog provides true,
                LocalSignInCancel provides SignInAction(cancelLabel, enabled = !busy, tag = "server_sign_in_cancel", onClick = ::dismiss),
            ) {
                content()
            }
        }
    }
}

private val SignInDialogShape = RoundedCornerShape(22.dp)
private val SignInDialogFill = Color(0xF7141519)

/** Switches between a flow's steps. In the dialog the old step fades out and the new one in. */
@Composable
internal fun <S> SignInSteps(step: S, content: @Composable ColumnScope.(S) -> Unit) {
    if (!LocalSignInDialog.current) {
        Column { content(step) }
        return
    }
    AnimatedContent(
        targetState = step,
        transitionSpec = {
            fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
        },
        label = "sign_in_step",
    ) { shown ->
        Column(Modifier.fillMaxWidth()) { content(shown) }
    }
}

internal class SignInAction(
    val label: String,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val tag: String? = null,
    val onClick: () -> Unit,
)

/**
 * A step's buttons. In the sheet: the main action full width, then text buttons. In the dialog:
 * the design's footer, other routes as pills on the left, Cancel and the white main pill on the right.
 */
@Composable
internal fun SignInActions(primary: SignInAction? = null, secondary: List<SignInAction> = emptyList()) {
    if (!LocalSignInDialog.current) {
        primary?.let { SignInPrimaryButton(it.label, enabled = it.enabled, loading = it.loading, onClick = it.onClick) }
        secondary.forEach { SignInTextButton(it.label, enabled = it.enabled, onClick = it.onClick) }
        return
    }
    val cancel = LocalSignInCancel.current
    Spacer(Modifier.height(20.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        secondary.forEach { SignInDialogButton(it) }
        Spacer(Modifier.weight(1f))
        cancel?.let { SignInDialogButton(it) }
        primary?.let { SignInDialogButton(it, primary = true) }
    }
}

@Composable
internal fun SignInDialogButton(action: SignInAction, primary: Boolean = false, modifier: Modifier = Modifier) {
    RedesignPillButton(
        label = action.label,
        onClick = action.onClick,
        primary = primary,
        enabled = action.enabled,
        loading = action.loading,
        modifier = modifier.then(action.tag?.let { Modifier.testTag(it) } ?: Modifier),
    )
}

/**
 * A sign-in field: today's outlined field in the sheet, the redesign's [SettingsTextField] in the
 * dialog (no floating label there, so [label] becomes the placeholder unless [placeholder] is set).
 */
@Composable
internal fun SignInTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    secret: Boolean = false,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    tag: String? = null,
) {
    val tokens = MaterialTheme.nuvio
    if (LocalSignInDialog.current) {
        SettingsTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder ?: label,
            modifier = modifier.fillMaxWidth(),
            secret = secret,
            enabled = enabled,
            onSubmit = onImeAction,
            focusRequester = focusRequester,
            keyboardType = keyboardType.takeIf { it != KeyboardType.Text },
            tag = tag,
        )
        return
    }
    val actions = if (onImeAction == null) {
        KeyboardActions.Default
    } else {
        KeyboardActions(onDone = { onImeAction() }, onGo = { onImeAction() })
    }
    if (secret) {
        SettingsSecretTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = modifier.fillMaxWidth(),
            isError = isError,
            enabled = enabled,
            shape = tokens.shapes.button,
            colors = sheetFieldColors(),
            imeAction = imeAction,
            keyboardActions = actions,
        )
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        keyboardActions = actions,
        shape = tokens.shapes.button,
        colors = sheetFieldColors(),
    )
}
