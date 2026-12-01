package com.nuvio.app.features.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.desktop.SettingsRow
import com.nuvio.app.features.settings.desktop.SettingsRowGroup
import nuvio.composeapp.generated.resources.servers_choose
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.servers_code_copied
import nuvio.composeapp.generated.resources.servers_connect
import nuvio.composeapp.generated.resources.servers_pin_hint
import nuvio.composeapp.generated.resources.servers_pin_title
import nuvio.composeapp.generated.resources.servers_pin_wrong
import org.jetbrains.compose.resources.stringResource

/** The sign-in code in a card that copies [copyText] when tapped, then the waiting line (or "Code copied"). */
@Composable
internal fun SignInCodeCard(shownCode: String, copyText: String, waiting: String, letterSpacing: TextUnit = 4.sp) {
    val tokens = MaterialTheme.nuvio
    val clipboard = LocalClipboardManager.current
    var copied by remember(copyText) { mutableStateOf(false) }
    if (LocalSignInDialog.current) {
        // The design's code box: 30 sp bold, wide tracking, on a faint 14 dp panel. Click copies.
        Text(
            text = shownCode,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .clickable(role = Role.Button) {
                    clipboard.setText(AnnotatedString(copyText))
                    copied = true
                }
                .padding(vertical = 14.dp)
                .testTag("server_sign_in_code"),
            style = redesignText(30.sp, FontWeight.Bold),
            letterSpacing = 6.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SignInStatusLine(if (copied) stringResource(Res.string.servers_code_copied) else waiting, loading = !copied)
        return
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                clipboard.setText(AnnotatedString(copyText))
                copied = true
            },
        shape = tokens.shapes.card,
        color = tokens.colors.surfaceCard,
    ) {
        Text(
            text = shownCode,
            modifier = Modifier.padding(vertical = NuvioTokens.Space.s20),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = letterSpacing,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s12))
    SignInStatusLine(if (copied) stringResource(Res.string.servers_code_copied) else waiting, loading = !copied)
}

/** A list to pick one entry from: servers, users or profiles. */
@Composable
internal fun <T> SignInPicker(
    items: List<T>,
    icon: ImageVector,
    title: (T) -> String,
    description: @Composable (T) -> String,
    enabled: (T) -> Boolean,
    onPick: (T) -> Unit,
) {
    if (LocalSignInDialog.current) {
        // The design's server list: a row per entry with how it can be reached, and Choose on the
        // ones that can be picked (the first one white). Unreachable entries stay, dimmed, without it.
        val choose = stringResource(Res.string.servers_choose)
        val firstEnabled = items.firstOrNull(enabled)
        SettingsRowGroup {
            items.forEachIndexed { index, item ->
                val canPick = enabled(item)
                SettingsRow(
                    title = title(item),
                    description = description(item).takeIf { it.isNotBlank() },
                    first = index == 0,
                    enabled = canPick,
                    onClick = { onPick(item) },
                    role = Role.Button,
                    tag = "server_sign_in_pick_$index",
                    leading = {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(18.dp)) }
                    },
                ) {
                    if (canPick) RedesignPillButton(label = choose, onClick = { onPick(item) }, primary = item == firstEnabled)
                }
            }
        }
        return
    }
    SettingsGroup(isTablet = false) {
        items.forEachIndexed { index, item ->
            if (index > 0) SettingsGroupDivider(isTablet = false)
            SettingsNavigationRow(
                title = title(item),
                description = description(item),
                icon = icon,
                enabled = enabled(item),
                isTablet = false,
                onClick = { onPick(item) },
            )
        }
    }
}

/** The PIN step for a user or profile; [onBack] is left out when there is nothing to go back to. */
@Composable
internal fun SignInPinStep(
    name: String,
    subtitle: String,
    key: Any?,
    maxLength: Int,
    wrong: Boolean,
    busy: Boolean,
    onSubmit: (String) -> Unit,
    onBack: (() -> Unit)?,
    error: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    var pin by remember(key) { mutableStateOf("") }
    SheetHeader(title = stringResource(Res.string.servers_pin_title, name), subtitle = subtitle)
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
    if (LocalSignInDialog.current) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(key) { runCatching { focus.requestFocus() } }
        SignInTextField(
            value = pin,
            onValueChange = { value -> pin = value.filter(Char::isDigit).take(maxLength) },
            label = stringResource(Res.string.servers_pin_hint),
            secret = true,
            enabled = !busy,
            onImeAction = { if (pin.isNotBlank()) onSubmit(pin) },
            focusRequester = focus,
            tag = "server_sign_in_pin",
        )
        if (wrong) SignInErrorText(stringResource(Res.string.servers_pin_wrong))
        error()
        SignInActions(
            primary = SignInAction(stringResource(Res.string.servers_connect), enabled = pin.isNotBlank() && !busy, loading = busy) { onSubmit(pin) },
            secondary = listOfNotNull(onBack?.let { back -> SignInAction(stringResource(Res.string.action_back), enabled = !busy, onClick = back) }),
        )
        return
    }
    SettingsSecretTextField(
        value = pin,
        onValueChange = { value -> pin = value.filter(Char::isDigit).take(maxLength) },
        label = stringResource(Res.string.servers_pin_hint),
        modifier = Modifier.fillMaxWidth(),
        isError = wrong,
        enabled = !busy,
        shape = tokens.shapes.button,
        colors = sheetFieldColors(),
        imeAction = ImeAction.Done,
        keyboardActions = KeyboardActions(onDone = { onSubmit(pin) }),
    )
    if (wrong) SignInErrorText(stringResource(Res.string.servers_pin_wrong))
    error()
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s20))
    SignInPrimaryButton(
        text = stringResource(Res.string.servers_connect),
        enabled = pin.isNotBlank() && !busy,
        loading = busy,
    ) { onSubmit(pin) }
    if (onBack != null) SignInTextButton(stringResource(Res.string.action_back), enabled = !busy, onClick = onBack)
}

@Composable
internal fun SignInStatusLine(text: String, loading: Boolean = false, error: Boolean = false) {
    val tokens = MaterialTheme.nuvio
    if (LocalSignInDialog.current) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loading) NuvioLoadingIndicator(modifier = Modifier.size(12.dp), color = RedesignColors.textMuted, size = 12.dp)
            Text(
                text = text,
                style = redesignText(12.5.sp, color = if (error) SignInDialogError else RedesignColors.textMuted, lineHeight = 17.sp),
                modifier = Modifier.testTag("server_sign_in_status"),
            )
        }
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) NuvioLoadingIndicator(modifier = Modifier.size(tokens.icons.sm))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) tokens.colors.danger else tokens.colors.textSecondary,
        )
    }
}

@Composable
internal fun SignInErrorText(text: String?) {
    text ?: return
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s10))
    if (LocalSignInDialog.current) {
        Text(text = text, style = redesignText(12.5.sp, color = SignInDialogError, lineHeight = 17.sp), modifier = Modifier.testTag("server_sign_in_error"))
        return
    }
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.danger)
}

/** The design's light error red, readable on the dialog's near-black panel. */
internal val SignInDialogError = Color(0xFFF3A2A2)

@Composable
internal fun SignInPrimaryButton(text: String, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    val tokens = MaterialTheme.nuvio
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(NuvioTokens.Space.s56),
        enabled = enabled,
        shape = tokens.shapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = tokens.colors.accent,
            contentColor = tokens.colors.onAccent,
        ),
    ) {
        if (loading) {
            NuvioLoadingIndicator(modifier = Modifier.size(tokens.icons.sm), color = tokens.colors.onAccent)
        } else {
            Text(text)
        }
    }
}

@Composable
internal fun SignInTextButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Spacer(modifier = Modifier.height(NuvioTokens.Space.s8))
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(text = text, color = MaterialTheme.nuvio.colors.accent)
    }
}
