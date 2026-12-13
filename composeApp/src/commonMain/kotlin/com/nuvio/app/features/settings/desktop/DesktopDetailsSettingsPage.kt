package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.build.TrailerPlaybackMode
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.details.EpisodeRatingsVisibility
import com.nuvio.app.features.details.detailBoardPreviewTabs
import com.nuvio.app.features.details.detailBoardTabLabel
import com.nuvio.app.features.details.MetaEpisodeCardStyle
import com.nuvio.app.features.details.MetaScreenBackgroundMode
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.settings.MetaSectionReorderableList
import com.nuvio.app.features.settings.descriptionRes
import com.nuvio.app.features.settings.labelRes
import com.nuvio.app.features.settings.visibleMetaSectionSettingsItems
import com.nuvio.app.features.shuffle.EpisodeShuffleRepository
import com.nuvio.app.features.trailer.TrailerPlayerBackend
import com.nuvio.app.features.trailer.YouTubeEmbed
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.supportsPosterNavigationMotion
import kotlinx.coroutines.flow.Flow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Details page in the desktop redesign (design doc Pages → Look → "Details page"). Every
 * row of today's Detail Page settings in four sections: Appearance, Episodes, Trailers and
 * Sections. Tabs and order opens today's section list (drag to reorder, show or hide, tab groups)
 * as a sub-page with Back. The live preview is the Details board with your Continue Watching title.
 */
@Composable
internal fun DesktopDetailsSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
) {
    val meta by remember { MetaScreenSettingsRepository.ensureLoaded(); MetaScreenSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val shuffle by remember { EpisodeShuffleRepository.ensureLoaded(); EpisodeShuffleRepository.uiState }.collectAsStateWithLifecycle()
    var editingSections by rememberSaveable { mutableStateOf(false) }
    val trailersInApp = AppFeaturePolicy.trailerPlaybackMode == TrailerPlaybackMode.IN_APP
    val showHeroTrailer = AppFeaturePolicy.heroTrailerPlaybackSupported && trailersInApp
    val showTrailerPlayer = YouTubeEmbed.supported && trailersInApp

    val backgroundLabels = MetaScreenBackgroundMode.entries.associateWith { stringResource(it.labelRes) }
    val sBackgroundDescription = stringResource(meta.backgroundMode.descriptionRes)
    val cardLabels = MetaEpisodeCardStyle.entries.associateWith { stringResource(it.labelRes) }
    val sCardDescription = stringResource(meta.episodeCardStyle.descriptionRes)
    val ratingLabels = mapOf(
        EpisodeRatingsVisibility.SHOW_ALL to stringResource(Res.string.layout_ratings_show),
        EpisodeRatingsVisibility.HIDE_EPISODES to stringResource(Res.string.layout_ratings_hide),
        EpisodeRatingsVisibility.HIDE_UNWATCHED_EPISODES to stringResource(Res.string.layout_ratings_hide_unwatched),
    )
    val playerLabels = mapOf(
        TrailerPlayerBackend.YouTube to stringResource(Res.string.settings_trailer_player_youtube),
        TrailerPlayerBackend.Native to stringResource(Res.string.settings_trailer_player_native),
    )
    val sAppearance = stringResource(Res.string.settings_details_section_appearance)
    val sBackground = stringResource(Res.string.settings_details_background)
    val sPosterTransition = stringResource(Res.string.settings_details_poster_transition)
    val sPosterTransitionDescription = stringResource(Res.string.settings_meta_poster_transition_description)
    val sTabLayout = stringResource(Res.string.settings_details_grouped_tabs)
    val sTabLayoutDescription = stringResource(Res.string.settings_meta_tab_layout_description)
    val sEpisodes = stringResource(Res.string.settings_details_section_episodes)
    val sCards = stringResource(Res.string.settings_details_episode_cards)
    val sBlur = stringResource(Res.string.settings_details_blur_unwatched)
    val sBlurDescription = stringResource(Res.string.settings_details_blur_unwatched_description)
    val sRatings = stringResource(Res.string.settings_details_episode_ratings)
    val sRatingsDescription = stringResource(Res.string.layout_episode_ratings_sub)
    val sShuffle = stringResource(Res.string.settings_details_shuffle)
    val sShuffleDescription = stringResource(Res.string.layout_random_episode_sub)
    val sShuffleFailed = stringResource(Res.string.shuffle_save_failed)
    val sTrailers = stringResource(Res.string.settings_details_section_trailers)
    val sHeroTrailer = stringResource(Res.string.settings_details_hero_trailer)
    val sHeroTrailerDescription = stringResource(Res.string.settings_meta_hero_trailer_playback_description)
    val sPlayer = stringResource(Res.string.settings_details_trailer_player)
    val sPlayerDescription = stringResource(Res.string.settings_trailer_player_description)
    val sSections = stringResource(Res.string.settings_details_section_sections)
    val sTabsOrder = stringResource(Res.string.settings_details_tabs_order)
    val sTabsOrderDescription = stringResource(Res.string.settings_details_tabs_order_description)
    val sEdit = stringResource(Res.string.settings_home_edit)
    val sOverall = stringResource(Res.string.settings_details_overall_ratings)
    val sOverallDescription = stringResource(
        if (meta.showOverallRatings) Res.string.layout_overall_ratings_sub_on else Res.string.layout_overall_ratings_sub_off,
    )
    val sResetSections = stringResource(Res.string.settings_details_reset_sections)
    val sReset = stringResource(Res.string.settings_redesign_reset)

    val preview: @Composable (Dp) -> Unit = { height ->
        DetailsLivePreview(
            background = meta.backgroundMode,
            cards = meta.episodeCardStyle,
            blurUnwatched = meta.blurUnwatchedEpisodes,
            tabs = detailBoardPreviewTabs(meta.items).map { it.name to detailBoardTabLabel(it, meta.items) },
            height = height,
        )
    }

    val sections = buildList {
        add(DesktopSettingsSection("appearance", sAppearance) {
            SettingsRow(sBackground, description = sBackgroundDescription, first = true) {
                SettingsSegmented(backgroundLabels.keys.toList(), meta.backgroundMode, { backgroundLabels.getValue(it) }, MetaScreenSettingsRepository::setBackgroundMode, tag = "details_background")
            }
            if (supportsPosterNavigationMotion) {
                SettingsToggleRow(sPosterTransition, meta.posterTransitionEnabled, MetaScreenSettingsRepository::setPosterTransitionEnabled, description = sPosterTransitionDescription)
            }
            SettingsToggleRow(sTabLayout, meta.tabLayout, { MetaScreenSettingsRepository.setTabLayout(it) }, description = sTabLayoutDescription, tag = "details_tab_layout")
        })
        add(DesktopSettingsSection("episodes", sEpisodes) {
            SettingsRow(sCards, description = sCardDescription, first = true) {
                SettingsSegmented(cardLabels.keys.toList(), meta.episodeCardStyle, { cardLabels.getValue(it) }, MetaScreenSettingsRepository::setEpisodeCardStyle, tag = "details_episode_cards")
            }
            SettingsToggleRow(sBlur, meta.blurUnwatchedEpisodes, { MetaScreenSettingsRepository.setBlurUnwatchedEpisodes(it) }, description = sBlurDescription, tag = "details_blur")
            SettingsRow(sRatings, description = sRatingsDescription) {
                SettingsSegmented(ratingLabels.keys.toList(), meta.episodeRatingsVisibility, { ratingLabels.getValue(it) }, MetaScreenSettingsRepository::setEpisodeRatingsVisibility, tag = "details_episode_ratings")
            }
            SettingsToggleRow(sShuffle, shuffle.available, { if (!EpisodeShuffleRepository.setAvailable(it)) NuvioToastController.show(sShuffleFailed) }, description = sShuffleDescription)
        })
        if (showHeroTrailer || showTrailerPlayer) {
            add(DesktopSettingsSection("trailers", sTrailers) {
                if (showHeroTrailer) {
                    SettingsToggleRow(sHeroTrailer, meta.heroTrailerPlayback, { MetaScreenSettingsRepository.setHeroTrailerPlayback(it) }, description = sHeroTrailerDescription, first = true)
                }
                if (showTrailerPlayer) {
                    SettingsRow(sPlayer, description = sPlayerDescription, first = !showHeroTrailer) {
                        SettingsSegmented(playerLabels.keys.toList(), meta.trailerPlayerBackend, { playerLabels.getValue(it) }, MetaScreenSettingsRepository::setTrailerPlayerBackend, tag = "details_trailer_player")
                    }
                }
            })
        }
        add(DesktopSettingsSection("sections", sSections) {
            SettingsRow(sTabsOrder, description = sTabsOrderDescription, first = true, onClick = { editingSections = true }, tag = "details_tabs_order") {
                Text(sEdit, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
            }
            SettingsToggleRow(sOverall, meta.showOverallRatings, MetaScreenSettingsRepository::setShowOverallRatings, description = sOverallDescription)
            SettingsRow(sResetSections) { SettingsButton(sReset, MetaScreenSettingsRepository::resetToDefaults, tag = "details_reset_sections") }
        })
    }

    AnimatedContent(
        targetState = editingSections,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "details_settings_editor",
    ) { editing ->
        if (editing) {
            DesktopSettingsPageLayout(
                eyebrow = stringResource(Res.string.settings_dest_details),
                title = sTabsOrder,
                description = sTabsOrderDescription,
                sections = listOf(
                    DesktopSettingsSection("tabs", sSections, grouped = false) {
                        MetaSectionReorderableList(
                            items = meta.items.visibleMetaSectionSettingsItems(),
                            isTablet = true,
                            tabLayout = meta.tabLayout,
                        )
                    },
                ),
                topInset = topInset,
                onBack = { editingSections = false },
                preview = preview,
            )
        } else {
            DesktopSettingsPageLayout(
                eyebrow = eyebrow,
                title = stringResource(Res.string.settings_dest_details),
                description = stringResource(Res.string.settings_dest_details_description),
                sections = sections,
                topInset = topInset,
                scrollToTopRequests = scrollToTopRequests,
                preview = preview,
            )
        }
    }
}

/**
 * The Details board in miniature, with your newest Continue Watching title: its backdrop (or a
 * plain or tinted page for Normal and Dominant color), logo, a Resume button, the board's tabs in
 * their order, and episode stills as cards or a list, one blurred when unwatched ones are.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsLivePreview(
    background: MetaScreenBackgroundMode,
    cards: MetaEpisodeCardStyle,
    blurUnwatched: Boolean,
    tabs: List<Pair<String, String>>,
    height: Dp,
) {
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    var art by remember { mutableStateOf<Triple<String?, String?, List<String>>?>(null) }
    if (art == null) {
        val entries = progress.entries.sortedByDescending { it.lastUpdatedEpochMs }
        val hero = entries.firstOrNull { !it.background.isNullOrBlank() }
        art = Triple(
            hero?.background, hero?.logo?.takeIf { it.isNotBlank() },
            entries.mapNotNull { it.episodeThumbnail?.takeIf { t -> t.isNotBlank() } }.distinct().take(3),
        )
    }
    val (backdrop, logo, stills) = art ?: Triple(null, null, emptyList())
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape).background(Color(0xFF0B0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .testTag("details_live_preview")
            .semantics { stateDescription = "background=$background cards=$cards blur=$blurUnwatched tabs=${tabs.joinToString("|") { it.first }}" },
    ) {
        Crossfade(background, animationSpec = tween(160), label = "details_preview_background") { mode ->
            Box(Modifier.fillMaxSize()) {
                when (mode) {
                    MetaScreenBackgroundMode.Normal -> Box(Modifier.fillMaxSize().background(Color(0xFF111215)))
                    MetaScreenBackgroundMode.DominantColor -> Box(
                        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A3326), Color(0xFF111215)))),
                    )
                    else -> {
                        Image(
                            painterResource(Res.drawable.seasonal_adventure_background), contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        )
                        backdrop?.let { NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.82f), 0.75f to Color.Black.copy(alpha = 0.25f))))
            }
        }
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Box(Modifier.width(130.dp).height(38.dp)) {
                logo?.let {
                    NuvioAsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.fillMaxSize())
                }
            }
            Box(
                Modifier.padding(top = 12.dp).clip(RoundedCornerShape(999.dp)).background(Color(0xFFF5F6F7))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(stringResource(Res.string.settings_details_preview_resume), style = redesignText(11.sp, FontWeight.SemiBold, Color(0xFF0B0C0E)))
            }
            Box(Modifier.weight(1f))
            // The board's own tabs, in its order; a change of tabs crossfades like the rest of the preview.
            Crossfade(tabs, animationSpec = tween(160), label = "details_preview_tabs", modifier = Modifier.padding(bottom = 10.dp)) { shown ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    shown.forEachIndexed { index, (_, label) ->
                        Text(
                            label, maxLines = 1,
                            style = redesignText(11.5.sp, if (index == 0) FontWeight.Bold else FontWeight.Medium, if (index == 0) RedesignColors.textPrimary else RedesignColors.textSecondary),
                        )
                    }
                }
            }
            Crossfade(cards, animationSpec = tween(160), label = "details_preview_cards") { style ->
                if (style == MetaEpisodeCardStyle.List) {
                    // List: a still beside the episode's number, title and a line of overview.
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(2) { index ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                EpisodeStill(stills.getOrNull(index), blur = blurUnwatched && index == 1, Modifier.width(64.dp).aspectRatio(16f / 9f))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.fillMaxWidth(0.55f).height(6.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.55f)))
                                    Box(Modifier.fillMaxWidth(0.85f).height(5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f)))
                                    Box(Modifier.fillMaxWidth(0.7f).height(5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f)))
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { index -> EpisodeStill(stills.getOrNull(index), blur = blurUnwatched && index == 2, Modifier.weight(1f).aspectRatio(16f / 9f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeStill(url: String?, blur: Boolean, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.10f))) {
        url?.let {
            NuvioAsyncImage(
                model = it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (blur) Modifier.blur(5.dp) else Modifier),
            )
        }
    }
}
