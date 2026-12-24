package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.material3.*
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.features.go3.Go3Catalog
import com.nuvio.app.core.i18n.resolve
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.go3_settings_reset_description_legacy
import nuvio.composeapp.generated.resources.go3_settings_sign_in
import nuvio.composeapp.generated.resources.go3_settings_sign_in_description
import nuvio.composeapp.generated.resources.settings_integrations_go3_reset
import nuvio.composeapp.generated.resources.settings_integrations_go3_reset_button
import nuvio.composeapp.generated.resources.settings_integrations_go3_reset_message
import nuvio.composeapp.generated.resources.settings_integrations_go3_reset_title
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.go3SettingsContent(isTablet: Boolean) {
    item {
        val status by Go3Catalog.status.collectAsState()
        var confirmReset by remember {mutableStateOf(false)}
        SettingsSection(title="Go3",isTablet=isTablet) {
            SettingsGroup(isTablet=isTablet) {
                SettingsNavigationRow(title=stringResource(Res.string.go3_settings_sign_in),description=stringResource(Res.string.go3_settings_sign_in_description,status.resolve()),isTablet=isTablet,onClick={Go3Catalog.action("signin")})
                SettingsGroupDivider(isTablet=isTablet)
                SettingsNavigationRow(title=stringResource(Res.string.settings_integrations_go3_reset),description=stringResource(Res.string.go3_settings_reset_description_legacy),isTablet=isTablet,onClick={confirmReset=true})
            }
        }
        NuvioStatusModal(
            title = stringResource(Res.string.settings_integrations_go3_reset_title),
            message = stringResource(Res.string.settings_integrations_go3_reset_message),
            isVisible = confirmReset,
            destructive = true,
            confirmText = stringResource(Res.string.settings_integrations_go3_reset_button),
            dismissText = stringResource(Res.string.action_cancel),
            onConfirm = {
                confirmReset = false
                Go3Catalog.action("signout")
            },
            onDismiss = { confirmReset = false },
        )
    }
}
