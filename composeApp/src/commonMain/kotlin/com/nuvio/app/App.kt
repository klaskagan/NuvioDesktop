package com.nuvio.app

import com.nuvio.app.controller.ProvideControllerLabels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.nuvio.app.core.poster.CustomPosterFallbackInterceptor
import com.nuvio.app.core.ui.NativeProfileSwitcherController
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvioTrackFocusPresence
import com.nuvio.app.core.ui.PlatformKeyboardNavigationHost
import com.nuvio.app.core.ui.addPlatformDecoders
import com.nuvio.app.core.ui.configurePlatformImageLoader
import com.nuvio.app.core.ui.desktopUiScaleForWindow
import com.nuvio.app.core.ui.platformProvidesImageLoader
import com.nuvio.app.features.servers.plex.PlexArtworkInterceptor
import com.nuvio.app.features.servers.silo.SiloArtworkInterceptor
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.navigation.AppRoute
import com.nuvio.app.navigation.TabsRoute

fun disposeRoute(route: AppRoute) {
    disposeRouteResources(route)
}

@OptIn(ExperimentalCoilApi::class)
@Composable
@Preview
fun App(
    initialTab: AppScreenTab = AppScreenTab.Home,
    initialRoute: AppRoute = TabsRoute,
    useNativeNavigation: Boolean = false,
    useNativeTabBar: Boolean = false,
    useTabletFloatingTabBar: Boolean = false,
    ownsAppRuntime: Boolean = true,
    bypassAppGate: Boolean = false,
    onNavigate: ((AppRoute, launchSingleTop: Boolean) -> Unit)? = null,
    onGoBack: (() -> Unit)? = null,
    onReplace: ((AppRoute) -> Unit)? = null,
    onActivate: ((AppScreenTab) -> Unit)? = null,
    onAppReady: ((Boolean) -> Unit)? = null,
    onTabTitles: ((home: String, search: String, library: String, profile: String, switchProfile: String, addProfile: String) -> Unit)? = null,
    nativeProfileSwitcherController: NativeProfileSwitcherController? = null,
    appGateController: AppGateController? = null,
) {
    AppEnvironment {
        AppGate(
            initialTab = initialTab,
            initialRoute = initialRoute,
            useNativeNavigation = useNativeNavigation,
            useNativeTabBar = useNativeTabBar,
            useTabletFloatingTabBar = useTabletFloatingTabBar,
            ownsAppRuntime = ownsAppRuntime,
            bypassAppGate = bypassAppGate,
            renderMainContent = true,
            onNavigate = onNavigate,
            onGoBack = onGoBack,
            onReplace = onReplace,
            onActivate = onActivate,
            onAppReady = onAppReady,
            onMainContentMountChanged = null,
            onMainContentVisibleChanged = null,
            onTabTitles = onTabTitles,
            nativeProfileSwitcherController = nativeProfileSwitcherController,
            appGateController = appGateController,
        )
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun AppEnvironment(content: @Composable () -> Unit) {
    if (!platformProvidesImageLoader) {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .crossfade(true)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .components {
                    add(CustomPosterFallbackInterceptor())
                    add(PlexArtworkInterceptor())
                    add(SiloArtworkInterceptor())
                    add(com.nuvio.app.features.tmdb.TmdbSvgLogoInterceptor())
                    addPlatformDecoders()
                    add(SvgDecoder.Factory())
                    add(
                        com.nuvio.app.core.ui.imageNetworkFetcherFactory(
                            cacheStrategy = {
                                if (isDesktop) {
                                    com.nuvio.app.core.ui.ShowCachedImageFirstStrategy { coil3.SingletonImageLoader.get(it.context) }
                                } else {
                                    com.nuvio.app.core.ui.TraktImageCacheStrategy()
                                }
                            },
                        ),
                    )
                }
                .configurePlatformImageLoader()
                .build()
        }
    }
    val selectedTheme by remember {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.selectedTheme
    }.collectAsStateWithLifecycle()
    val amoledEnabled by remember {
        ThemeSettingsRepository.amoledEnabled
    }.collectAsStateWithLifecycle()

    val customThemeColors by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().nuvioTrackFocusPresence()) {
        NuvioTheme(
            appTheme = selectedTheme,
            amoled = amoledEnabled,
            customThemeColors = customThemeColors,
            desktopUiScale = desktopUiScaleForWindow(maxWidth.value, maxHeight.value),
        ) {
            PlatformKeyboardNavigationHost()
            ProvideLanguageAwareResources { ProvideControllerLabels(content) }
        }
    }
}

/**
 * Compose resources read the locale only when a string recomposes, so after a language change any
 * screen that didn't happen to recompose (the Settings rail, the update banner) kept the old
 * language until it was rebuilt (NUVIO-BUG-96). The resource environment also reads LocalDensity,
 * so a fresh, equal-valued density per language recomposes every string at once without
 * resetting navigation or other remembered state.
 */
@Composable
private fun ProvideLanguageAwareResources(content: @Composable () -> Unit) {
    val language by ThemeSettingsRepository.selectedAppLanguage.collectAsStateWithLifecycle()
    val base = androidx.compose.ui.platform.LocalDensity.current
    val density = remember(language, base) { LanguageDensity(base) }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides density,
        content = content,
    )
}

/** The same density under a new identity, so providing it invalidates its readers. */
private class LanguageDensity(base: androidx.compose.ui.unit.Density) : androidx.compose.ui.unit.Density by base
