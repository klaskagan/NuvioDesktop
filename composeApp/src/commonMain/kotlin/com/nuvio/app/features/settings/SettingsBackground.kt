package com.nuvio.app.features.settings

import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_background_app
import nuvio.composeapp.generated.resources.settings_background_black
import org.jetbrains.compose.resources.StringResource

/**
 * What desktop Settings sits on (Settings → Navigation & background). Black by default: the plain
 * theme background of the Watch party screen, which the user preferred to the backdrop (1 Dec 2026).
 */
enum class SettingsBackground(val labelRes: StringResource) {
    /** The plain theme background, like the Watch party screen. */
    Black(Res.string.settings_background_black),

    /** The app's backdrop (the Background choice), as on Home and Search. */
    App(Res.string.settings_background_app),
    ;

    companion object {
        val Default = Black

        fun fromName(name: String?): SettingsBackground =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Default
    }
}
