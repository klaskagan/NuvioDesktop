package com.nuvio.app.controller

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.action_delete
import nuvio.composeapp.generated.resources.controller_hint_addon_filter
import nuvio.composeapp.generated.resources.controller_hint_audio
import nuvio.composeapp.generated.resources.controller_hint_clear_search
import nuvio.composeapp.generated.resources.controller_hint_close_keyboard
import nuvio.composeapp.generated.resources.controller_hint_content
import nuvio.composeapp.generated.resources.controller_hint_episodes_info
import nuvio.composeapp.generated.resources.controller_hint_exit
import nuvio.composeapp.generated.resources.controller_hint_exit_player
import nuvio.composeapp.generated.resources.controller_hint_focus_search
import nuvio.composeapp.generated.resources.controller_hint_home
import nuvio.composeapp.generated.resources.controller_hint_menu
import nuvio.composeapp.generated.resources.controller_hint_navigation
import nuvio.composeapp.generated.resources.controller_hint_options
import nuvio.composeapp.generated.resources.controller_hint_reload
import nuvio.composeapp.generated.resources.controller_hint_search
import nuvio.composeapp.generated.resources.controller_hint_season
import nuvio.composeapp.generated.resources.controller_hint_seek
import nuvio.composeapp.generated.resources.controller_hint_subtitles
import nuvio.composeapp.generated.resources.controller_hint_switch_folder
import nuvio.composeapp.generated.resources.controller_hint_tabs
import org.jetbrains.compose.resources.stringResource

/**
 * The game controller hint bar's words, resolved once at the app root ([ProvideControllerLabels]
 * in `AppEnvironment`). Focus targets register their labels from inside lazy rows, where a first
 * blocking string load can stall, so they read these instead of calling `stringResource`.
 */
@Immutable
data class ControllerLabels(
    val back: String,
    val home: String,
    val exit: String,
    val exitPlayer: String,
    val close: String,
    val closeKeyboard: String,
    val cancel: String,
    val delete: String,
    val tabs: String,
    val content: String,
    val search: String,
    val navigation: String,
    val clearSearch: String,
    val focusSearch: String,
    val menu: String,
    val switchFolder: String,
    val season: String,
    val options: String,
    val reload: String,
    val addonFilter: String,
    val seek: String,
    val audio: String,
    val subtitles: String,
    val episodesInfo: String,
)

private val LocalControllerLabels = staticCompositionLocalOf<ControllerLabels?> { null }

@Composable
fun ProvideControllerLabels(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalControllerLabels provides resolveControllerLabels(), content = content)
}

/** The labels from [ProvideControllerLabels], or resolved here when a test renders without the app root. */
@Composable
fun controllerLabels(): ControllerLabels = LocalControllerLabels.current ?: resolveControllerLabels()

@Composable
private fun resolveControllerLabels() = ControllerLabels(
    back = stringResource(Res.string.action_back),
    home = stringResource(Res.string.controller_hint_home),
    exit = stringResource(Res.string.controller_hint_exit),
    exitPlayer = stringResource(Res.string.controller_hint_exit_player),
    close = stringResource(Res.string.action_close),
    closeKeyboard = stringResource(Res.string.controller_hint_close_keyboard),
    cancel = stringResource(Res.string.action_cancel),
    delete = stringResource(Res.string.action_delete),
    tabs = stringResource(Res.string.controller_hint_tabs),
    content = stringResource(Res.string.controller_hint_content),
    search = stringResource(Res.string.controller_hint_search),
    navigation = stringResource(Res.string.controller_hint_navigation),
    clearSearch = stringResource(Res.string.controller_hint_clear_search),
    focusSearch = stringResource(Res.string.controller_hint_focus_search),
    menu = stringResource(Res.string.controller_hint_menu),
    switchFolder = stringResource(Res.string.controller_hint_switch_folder),
    season = stringResource(Res.string.controller_hint_season),
    options = stringResource(Res.string.controller_hint_options),
    reload = stringResource(Res.string.controller_hint_reload),
    addonFilter = stringResource(Res.string.controller_hint_addon_filter),
    seek = stringResource(Res.string.controller_hint_seek),
    audio = stringResource(Res.string.controller_hint_audio),
    subtitles = stringResource(Res.string.controller_hint_subtitles),
    episodesInfo = stringResource(Res.string.controller_hint_episodes_info),
)
