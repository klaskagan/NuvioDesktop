package com.nuvio.app.core.ui

import android.os.Build
import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.network.NetworkClient
import coil3.network.ktor3.asNetworkClient
import io.ktor.client.HttpClient

internal actual fun ImageLoader.Builder.configurePlatformImageLoader(): ImageLoader.Builder =
    components {
        if (Build.VERSION.SDK_INT >= 28) {
            add(AnimatedImageDecoder.Factory())
        } else {
            add(GifDecoder.Factory())
        }
    }

internal actual fun ComponentRegistry.Builder.addPlatformDecoders() = Unit

internal actual fun platformImageNetworkClient(): NetworkClient = HttpClient().asNetworkClient()

internal actual val platformProvidesImageLoader: Boolean = true