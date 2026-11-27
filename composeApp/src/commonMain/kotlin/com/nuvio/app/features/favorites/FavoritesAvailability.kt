package com.nuvio.app.features.favorites

import androidx.compose.runtime.compositionLocalOf

/** True while a favorites source exists (Settings → Tracking → Favorites); the ♥ Favorites destination shows only then. */
val LocalFavoritesAvailable = compositionLocalOf { false }
