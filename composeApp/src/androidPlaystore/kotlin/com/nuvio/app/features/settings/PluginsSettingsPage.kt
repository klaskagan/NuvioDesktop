package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.Flow

internal actual fun LazyListScope.pluginsSettingsContent() = Unit

@Composable
internal actual fun DesktopPluginsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) = Unit
