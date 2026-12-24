package com.nuvio.app.core.ui

import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.network.NetworkClient
import coil3.network.ktor3.asNetworkClient
import io.ktor.client.HttpClient

internal actual fun ImageLoader.Builder.configurePlatformImageLoader(): ImageLoader.Builder = this

internal actual fun ComponentRegistry.Builder.addPlatformDecoders() = Unit

internal actual fun platformImageNetworkClient(): NetworkClient = HttpClient().asNetworkClient()

internal actual val platformProvidesImageLoader: Boolean = false