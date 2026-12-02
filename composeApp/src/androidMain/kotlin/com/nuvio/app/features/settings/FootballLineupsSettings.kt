package com.nuvio.app.features.settings
import androidx.compose.runtime.Composable
@Composable
internal actual fun FootballLineupsSettings(isTablet: Boolean) = Unit

internal actual object FootballLineupsKey {
    actual val isSupported: Boolean = false
    actual fun read(): String = ""
    actual fun save(key: String) = Unit
    actual suspend fun validate(key: String): Boolean = false
}
