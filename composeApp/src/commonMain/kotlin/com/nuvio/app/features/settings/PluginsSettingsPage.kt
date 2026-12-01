package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.Flow

internal expect fun LazyListScope.pluginsSettingsContent()

/**
 * Settings → Plugins in the desktop redesign. Only desktop draws it: the plugin runtime and its
 * provider settings dialog live in the desktop and full source sets.
 */
@Composable
internal expect fun DesktopPluginsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>)
