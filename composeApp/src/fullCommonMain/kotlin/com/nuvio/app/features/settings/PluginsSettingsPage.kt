package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import com.nuvio.app.features.plugins.PluginsSettingsPageContent

internal actual fun LazyListScope.pluginsSettingsContent() {
    item {
        PluginsSettingsPageContent(
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Desktop only (it has its own actual): mobile keeps today's Plugins page. */
@androidx.compose.runtime.Composable
internal actual fun DesktopPluginsSettingsPage(
    eyebrow: String,
    topInset: androidx.compose.ui.unit.Dp,
    scrollToTopRequests: kotlinx.coroutines.flow.Flow<Unit>,
) = Unit
