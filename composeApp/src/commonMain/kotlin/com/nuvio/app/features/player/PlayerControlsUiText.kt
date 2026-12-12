package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_reload
import nuvio.composeapp.generated.resources.player_ui_audio_amp_subtitles
import nuvio.composeapp.generated.resources.player_ui_audio_and_subtitles
import nuvio.composeapp.generated.resources.player_ui_back_10_seconds
import nuvio.composeapp.generated.resources.player_ui_back_to_audio_and_subtitles
import nuvio.composeapp.generated.resources.player_ui_buffering
import nuvio.composeapp.generated.resources.player_ui_cancel
import nuvio.composeapp.generated.resources.player_ui_chapters
import nuvio.composeapp.generated.resources.player_ui_check_intro_times
import nuvio.composeapp.generated.resources.player_ui_close
import nuvio.composeapp.generated.resources.player_ui_continue_on_tv
import nuvio.composeapp.generated.resources.player_ui_darker_shadow
import nuvio.composeapp.generated.resources.player_ui_enter_fullscreen
import nuvio.composeapp.generated.resources.player_ui_episodes
import nuvio.composeapp.generated.resources.player_ui_exit_fullscreen
import nuvio.composeapp.generated.resources.player_ui_font
import nuvio.composeapp.generated.resources.player_ui_forward_10_seconds
import nuvio.composeapp.generated.resources.player_ui_hide
import nuvio.composeapp.generated.resources.player_opening_step_find
import nuvio.composeapp.generated.resources.player_opening_step_connect
import nuvio.composeapp.generated.resources.player_opening_step_buffer
import nuvio.composeapp.generated.resources.player_ui_audio_title
import nuvio.composeapp.generated.resources.player_ui_addon_tag
import nuvio.composeapp.generated.resources.player_ui_loading_subtitles
import nuvio.composeapp.generated.resources.player_ui_sync_automatically
import nuvio.composeapp.generated.resources.player_ui_pick_heard_line
import nuvio.composeapp.generated.resources.player_ui_subtitle_sample
import nuvio.composeapp.generated.resources.player_ui_subtitle_style
import nuvio.composeapp.generated.resources.player_ui_size
import nuvio.composeapp.generated.resources.player_ui_text_colour
import nuvio.composeapp.generated.resources.player_ui_opacity
import nuvio.composeapp.generated.resources.player_ui_background
import nuvio.composeapp.generated.resources.player_ui_outline_colour
import nuvio.composeapp.generated.resources.player_ui_shadow
import nuvio.composeapp.generated.resources.player_ui_position
import nuvio.composeapp.generated.resources.player_ui_reset_to_default
import nuvio.composeapp.generated.resources.player_ui_subtitles
import nuvio.composeapp.generated.resources.player_ui_subtitle_delay
import nuvio.composeapp.generated.resources.player_ui_other_quality
import nuvio.composeapp.generated.resources.player_ui_chapter
import nuvio.composeapp.generated.resources.player_ui_up_next_for_you
import nuvio.composeapp.generated.resources.player_ui_tv_from_time
import nuvio.composeapp.generated.resources.player_ui_tv_no_devices
import nuvio.composeapp.generated.resources.player_ui_tv_send_to
import nuvio.composeapp.generated.resources.player_ui_tv_send
import nuvio.composeapp.generated.resources.player_ui_tv_resume_here
import nuvio.composeapp.generated.resources.player_ui_higher
import nuvio.composeapp.generated.resources.player_ui_larger
import nuvio.composeapp.generated.resources.player_ui_larger_shadow
import nuvio.composeapp.generated.resources.player_ui_less_opaque
import nuvio.composeapp.generated.resources.player_ui_lighter_shadow
import nuvio.composeapp.generated.resources.player_ui_lineups
import nuvio.composeapp.generated.resources.player_ui_loading_quality
import nuvio.composeapp.generated.resources.player_ui_lower
import nuvio.composeapp.generated.resources.player_ui_mark_intro_or_recap
import nuvio.composeapp.generated.resources.player_ui_more_opaque
import nuvio.composeapp.generated.resources.player_ui_mute
import nuvio.composeapp.generated.resources.player_ui_next_recommendations
import nuvio.composeapp.generated.resources.player_ui_expand_recommendations
import nuvio.composeapp.generated.resources.player_ui_collapse_recommendations
import nuvio.composeapp.generated.resources.player_ui_opening_player
import nuvio.composeapp.generated.resources.player_ui_parental_guide
import nuvio.composeapp.generated.resources.player_ui_picture
import nuvio.composeapp.generated.resources.player_ui_playback_metadata
import nuvio.composeapp.generated.resources.player_ui_playback_progress
import nuvio.composeapp.generated.resources.player_ui_playback_quality
import nuvio.composeapp.generated.resources.player_ui_player_actions
import nuvio.composeapp.generated.resources.player_ui_previous_recommendations
import nuvio.composeapp.generated.resources.player_ui_quality
import nuvio.composeapp.generated.resources.player_ui_quieter_loud_scenes_clearer_dialogue
import nuvio.composeapp.generated.resources.player_ui_reset_delay
import nuvio.composeapp.generated.resources.player_ui_seek
import nuvio.composeapp.generated.resources.player_ui_settings
import nuvio.composeapp.generated.resources.player_ui_show_subtitles_0_1_s_earlier
import nuvio.composeapp.generated.resources.player_ui_show_subtitles_0_1_s_later
import nuvio.composeapp.generated.resources.player_ui_smaller
import nuvio.composeapp.generated.resources.player_ui_smaller_shadow
import nuvio.composeapp.generated.resources.player_ui_sources
import nuvio.composeapp.generated.resources.player_ui_speed
import nuvio.composeapp.generated.resources.player_ui_starting_playback
import nuvio.composeapp.generated.resources.player_ui_submit_timestamps
import nuvio.composeapp.generated.resources.player_ui_toggle_between_total_and_remaining_time
import nuvio.composeapp.generated.resources.player_ui_track_n
import nuvio.composeapp.generated.resources.player_ui_unmute
import nuvio.composeapp.generated.resources.player_ui_volume
import nuvio.composeapp.generated.resources.player_ui_volume_boosted
import nuvio.composeapp.generated.resources.player_ui_watch_party
import nuvio.composeapp.generated.resources.player_ui_sleep_timer
import nuvio.composeapp.generated.resources.player_ui_sleep_off
import nuvio.composeapp.generated.resources.player_ui_sleep_end_of_episode
import nuvio.composeapp.generated.resources.player_ui_sleep_end_of_film
import nuvio.composeapp.generated.resources.player_ui_sleep_chip_episode
import nuvio.composeapp.generated.resources.player_ui_sleep_chip_film
import nuvio.composeapp.generated.resources.player_ui_sleep_minutes
import nuvio.composeapp.generated.resources.player_ui_sleep_left
import nuvio.composeapp.generated.resources.player_ui_sleep_note
import nuvio.composeapp.generated.resources.player_ui_sleep_pausing_in
import nuvio.composeapp.generated.resources.player_ui_sleep_fading
import nuvio.composeapp.generated.resources.player_ui_keep_watching
import nuvio.composeapp.generated.resources.player_ui_sleep_plus_15
import nuvio.composeapp.generated.resources.player_ui_sleep_paused
import nuvio.composeapp.generated.resources.player_ui_sleep_paused_text
import nuvio.composeapp.generated.resources.player_ui_resume
import nuvio.composeapp.generated.resources.player_ui_stop
import org.jetbrains.compose.resources.stringResource

/**
 * Words for the desktop HTML player controls that have no field of their own in [PlayerControlsState]:
 * static text tagged `data-i18n`, `data-i18n-aria`, `data-i18n-title` or `data-i18n-tip` in
 * `player-ui/controls.html`, and the few labels `controls.js` builds itself (read there with `t(key, fallback)`).
 * A `%1$s` stays in the text: JavaScript replaces it.
 */
@Composable
internal fun playerControlsUiText(): Map<String, String> = mapOf(
    "player_ui_sleep_timer" to stringResource(Res.string.player_ui_sleep_timer),
    "player_ui_sleep_off" to stringResource(Res.string.player_ui_sleep_off),
    "player_ui_sleep_end_of_episode" to stringResource(Res.string.player_ui_sleep_end_of_episode),
    "player_ui_sleep_end_of_film" to stringResource(Res.string.player_ui_sleep_end_of_film),
    "player_ui_sleep_chip_episode" to stringResource(Res.string.player_ui_sleep_chip_episode),
    "player_ui_sleep_chip_film" to stringResource(Res.string.player_ui_sleep_chip_film),
    "player_ui_sleep_minutes" to stringResource(Res.string.player_ui_sleep_minutes),
    "player_ui_sleep_left" to stringResource(Res.string.player_ui_sleep_left),
    "player_ui_sleep_note" to stringResource(Res.string.player_ui_sleep_note),
    "player_ui_sleep_pausing_in" to stringResource(Res.string.player_ui_sleep_pausing_in),
    "player_ui_sleep_fading" to stringResource(Res.string.player_ui_sleep_fading),
    "player_ui_keep_watching" to stringResource(Res.string.player_ui_keep_watching),
    "player_ui_sleep_plus_15" to stringResource(Res.string.player_ui_sleep_plus_15),
    "player_ui_sleep_paused" to stringResource(Res.string.player_ui_sleep_paused),
    "player_ui_sleep_paused_text" to stringResource(Res.string.player_ui_sleep_paused_text),
    "player_ui_resume" to stringResource(Res.string.player_ui_resume),
    "player_ui_stop" to stringResource(Res.string.player_ui_stop),
    "compose_player_reload" to stringResource(Res.string.compose_player_reload),
    "player_ui_opening_player" to stringResource(Res.string.player_ui_opening_player),
    "player_ui_player_actions" to stringResource(Res.string.player_ui_player_actions),
    "player_ui_starting_playback" to stringResource(Res.string.player_ui_starting_playback),
    "player_ui_watch_party" to stringResource(Res.string.player_ui_watch_party),
    "player_ui_lineups" to stringResource(Res.string.player_ui_lineups),
    "player_ui_parental_guide" to stringResource(Res.string.player_ui_parental_guide),
    "player_ui_buffering" to stringResource(Res.string.player_ui_buffering),
    "player_ui_previous_recommendations" to stringResource(Res.string.player_ui_previous_recommendations),
    "player_ui_next_recommendations" to stringResource(Res.string.player_ui_next_recommendations),
    "player_ui_expand_recommendations" to stringResource(Res.string.player_ui_expand_recommendations),
    "player_ui_collapse_recommendations" to stringResource(Res.string.player_ui_collapse_recommendations),
    "player_ui_playback_progress" to stringResource(Res.string.player_ui_playback_progress),
    "player_ui_playback_metadata" to stringResource(Res.string.player_ui_playback_metadata),
    "player_ui_seek" to stringResource(Res.string.player_ui_seek),
    "player_ui_toggle_between_total_and_remaining_time" to stringResource(Res.string.player_ui_toggle_between_total_and_remaining_time),
    "player_ui_back_10_seconds" to stringResource(Res.string.player_ui_back_10_seconds),
    "player_ui_forward_10_seconds" to stringResource(Res.string.player_ui_forward_10_seconds),
    "player_ui_volume" to stringResource(Res.string.player_ui_volume),
    "player_ui_audio_amp_subtitles" to stringResource(Res.string.player_ui_audio_amp_subtitles),
    "player_ui_settings" to stringResource(Res.string.player_ui_settings),
    "player_ui_playback_quality" to stringResource(Res.string.player_ui_playback_quality),
    "player_ui_quality" to stringResource(Res.string.player_ui_quality),
    "player_ui_speed" to stringResource(Res.string.player_ui_speed),
    "player_ui_picture" to stringResource(Res.string.player_ui_picture),
    "player_ui_quieter_loud_scenes_clearer_dialogue" to stringResource(Res.string.player_ui_quieter_loud_scenes_clearer_dialogue),
    "player_ui_mark_intro_or_recap" to stringResource(Res.string.player_ui_mark_intro_or_recap),
    "player_ui_continue_on_tv" to stringResource(Res.string.player_ui_continue_on_tv),
    "player_ui_audio_and_subtitles" to stringResource(Res.string.player_ui_audio_and_subtitles),
    "player_ui_show_subtitles_0_1_s_earlier" to stringResource(Res.string.player_ui_show_subtitles_0_1_s_earlier),
    "player_ui_reset_delay" to stringResource(Res.string.player_ui_reset_delay),
    "player_ui_show_subtitles_0_1_s_later" to stringResource(Res.string.player_ui_show_subtitles_0_1_s_later),
    "player_ui_back_to_audio_and_subtitles" to stringResource(Res.string.player_ui_back_to_audio_and_subtitles),
    "player_ui_close" to stringResource(Res.string.player_ui_close),
    "player_ui_hide" to stringResource(Res.string.player_ui_hide),
    "player_opening_step_find" to stringResource(Res.string.player_opening_step_find),
    "player_opening_step_connect" to stringResource(Res.string.player_opening_step_connect),
    "player_opening_step_buffer" to stringResource(Res.string.player_opening_step_buffer),
    "player_ui_audio_title" to stringResource(Res.string.player_ui_audio_title),
    "player_ui_addon_tag" to stringResource(Res.string.player_ui_addon_tag),
    "player_ui_loading_subtitles" to stringResource(Res.string.player_ui_loading_subtitles),
    "player_ui_sync_automatically" to stringResource(Res.string.player_ui_sync_automatically),
    "player_ui_pick_heard_line" to stringResource(Res.string.player_ui_pick_heard_line),
    "player_ui_subtitle_sample" to stringResource(Res.string.player_ui_subtitle_sample),
    "player_ui_subtitle_style" to stringResource(Res.string.player_ui_subtitle_style),
    "player_ui_size" to stringResource(Res.string.player_ui_size),
    "player_ui_text_colour" to stringResource(Res.string.player_ui_text_colour),
    "player_ui_opacity" to stringResource(Res.string.player_ui_opacity),
    "player_ui_background" to stringResource(Res.string.player_ui_background),
    "player_ui_outline_colour" to stringResource(Res.string.player_ui_outline_colour),
    "player_ui_shadow" to stringResource(Res.string.player_ui_shadow),
    "player_ui_position" to stringResource(Res.string.player_ui_position),
    "player_ui_reset_to_default" to stringResource(Res.string.player_ui_reset_to_default),
    "player_ui_subtitles" to stringResource(Res.string.player_ui_subtitles),
    "player_ui_subtitle_delay" to stringResource(Res.string.player_ui_subtitle_delay),
    "player_ui_other_quality" to stringResource(Res.string.player_ui_other_quality),
    "player_ui_chapter" to stringResource(Res.string.player_ui_chapter),
    "player_ui_up_next_for_you" to stringResource(Res.string.player_ui_up_next_for_you),
    "player_ui_tv_from_time" to stringResource(Res.string.player_ui_tv_from_time),
    "player_ui_tv_no_devices" to stringResource(Res.string.player_ui_tv_no_devices),
    "player_ui_tv_send_to" to stringResource(Res.string.player_ui_tv_send_to),
    "player_ui_tv_send" to stringResource(Res.string.player_ui_tv_send),
    "player_ui_tv_resume_here" to stringResource(Res.string.player_ui_tv_resume_here),
    "player_ui_smaller" to stringResource(Res.string.player_ui_smaller),
    "player_ui_larger" to stringResource(Res.string.player_ui_larger),
    "player_ui_less_opaque" to stringResource(Res.string.player_ui_less_opaque),
    "player_ui_more_opaque" to stringResource(Res.string.player_ui_more_opaque),
    "player_ui_lighter_shadow" to stringResource(Res.string.player_ui_lighter_shadow),
    "player_ui_darker_shadow" to stringResource(Res.string.player_ui_darker_shadow),
    "player_ui_smaller_shadow" to stringResource(Res.string.player_ui_smaller_shadow),
    "player_ui_larger_shadow" to stringResource(Res.string.player_ui_larger_shadow),
    "player_ui_lower" to stringResource(Res.string.player_ui_lower),
    "player_ui_higher" to stringResource(Res.string.player_ui_higher),
    "player_ui_sources" to stringResource(Res.string.player_ui_sources),
    "player_ui_font" to stringResource(Res.string.player_ui_font),
    "player_ui_chapters" to stringResource(Res.string.player_ui_chapters),
    "player_ui_episodes" to stringResource(Res.string.player_ui_episodes),
    "player_ui_submit_timestamps" to stringResource(Res.string.player_ui_submit_timestamps),
    "player_ui_cancel" to stringResource(Res.string.player_ui_cancel),
    "player_ui_enter_fullscreen" to stringResource(Res.string.player_ui_enter_fullscreen),
    "player_ui_exit_fullscreen" to stringResource(Res.string.player_ui_exit_fullscreen),
    "player_ui_mute" to stringResource(Res.string.player_ui_mute),
    "player_ui_unmute" to stringResource(Res.string.player_ui_unmute),
    "player_ui_volume_boosted" to stringResource(Res.string.player_ui_volume_boosted, "%1\$s"),
    "player_ui_track_n" to stringResource(Res.string.player_ui_track_n, "%1\$s"),
    "player_ui_loading_quality" to stringResource(Res.string.player_ui_loading_quality, "%1\$s"),
    "player_ui_check_intro_times" to stringResource(Res.string.player_ui_check_intro_times),
)
