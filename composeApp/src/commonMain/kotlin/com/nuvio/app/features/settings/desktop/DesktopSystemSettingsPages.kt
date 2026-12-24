package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.build.AppVersionPolicy
import com.nuvio.app.features.settings.MemberBrandWordmark
import com.nuvio.app.features.settings.PRIVACY_POLICY_URL
import com.nuvio.app.features.settings.updateChannelLabel
import com.nuvio.app.features.updater.AppUpdaterPlatform
import com.nuvio.app.features.updater.UpdateChannel
import com.nuvio.app.features.updater.UpdatePreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.DesktopRendererSettings
import com.nuvio.app.features.settings.SentrySettingsDialog
import com.nuvio.app.features.settings.SentrySettingsPlatform
import com.nuvio.app.features.settings.SentrySettingsRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentCache
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Notifications in the desktop redesign (design doc Pages → System → "Notifications"):
 * one group with New episode alerts, how many are scheduled on this device, and Send a test
 * notification. When system notifications are off for Nuvio, a warning row sits above. The test's
 * status or error replaces the row's description.
 */
@Composable
internal fun DesktopNotificationsSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val uiState by remember {
        EpisodeReleaseNotificationsRepository.ensureLoaded()
        EpisodeReleaseNotificationsRepository.uiState
    }.collectAsStateWithLifecycle()
    val sAlerts = stringResource(Res.string.settings_notifications_new_episode_alerts)
    val sAlertsDescription = stringResource(Res.string.settings_notifications_new_episode_alerts_description)
    val sScheduled = stringResource(Res.string.settings_notifications_scheduled_row)
    val sScheduledValue = if (uiState.isEnabled) {
        stringResource(Res.string.settings_notifications_scheduled_value, uiState.scheduledCount)
    } else {
        stringResource(Res.string.settings_notifications_scheduled_off)
    }
    val sScheduledDescription = if (uiState.isEnabled) null else stringResource(Res.string.settings_notifications_disabled_in_app)
    val sTest = stringResource(Res.string.settings_notifications_test_row)
    val sTestDescription = uiState.testTargetTitle?.let { stringResource(Res.string.settings_notifications_test_for_title, it) }
        ?: stringResource(Res.string.settings_notifications_test_requires_saved_show)
    val sTestButton = stringResource(
        if (uiState.isSendingTest) Res.string.settings_notifications_test_sending else Res.string.settings_notifications_test_button,
    )
    val sPermission = stringResource(Res.string.settings_notifications_permission_disabled)
    val sNotifications = stringResource(Res.string.settings_dest_notifications)
    val canTest = !uiState.isSendingTest && !uiState.isLoading && uiState.testTargetTitle != null
    val testMessage = uiState.errorMessage ?: uiState.statusMessage

    val sections = listOf(
        DesktopSettingsSection("alerts", sNotifications) {
            if (!uiState.permissionGranted) {
                SettingsRow(sPermission, first = true, tag = "notifications_permission_warning") {}
            }
            SettingsToggleRow(
                sAlerts, uiState.isEnabled, EpisodeReleaseNotificationsRepository::setEnabled,
                description = sAlertsDescription, first = uiState.permissionGranted, enabled = !uiState.isLoading,
                tag = "notifications_enabled",
            )
            SettingsRow(sScheduled, description = sScheduledDescription, tag = "notifications_scheduled") {
                SettingsValueText(sScheduledValue)
            }
            SettingsRow(sTest, description = testMessage ?: sTestDescription, enabled = canTest || uiState.isSendingTest, tag = "notifications_test") {
                SettingsButton(sTestButton, { if (canTest) EpisodeReleaseNotificationsRepository.sendTestNotification() }, tag = "notifications_test_button", busy = uiState.isSendingTest)
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = sNotifications,
        description = stringResource(Res.string.settings_dest_notifications_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}

/**
 * Settings → Advanced in the desktop redesign (design doc Pages → System → "Advanced"): crash
 * reports, the OpenGL renderer (Windows) and Clear Continue Watching cache in one unnamed group
 * instead of three one-row sections. Crash reports still ask before changing. Paired TVs has its
 * own rail page, so Advanced no longer links it.
 */
@Composable
internal fun DesktopAdvancedSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val sentrySupported = SentrySettingsRepository.isSupported
    val sentryEnabled by remember {
        SentrySettingsRepository.ensureLoaded()
        SentrySettingsRepository.enabled
    }.collectAsStateWithLifecycle()
    var confirmSentry by rememberSaveable { mutableStateOf(false) }
    val rendererSupported = DesktopRendererSettings.isSupported
    val rendererExternal = remember { DesktopRendererSettings.isExternallyControlled }
    var useOpenGl by remember { mutableStateOf(DesktopRendererSettings.useOpenGl) }
    val scope = rememberCoroutineScope()
    var cleared by rememberSaveable { mutableStateOf(false) }

    val sAdvanced = stringResource(Res.string.settings_dest_advanced)
    val sCrash = stringResource(Res.string.settings_advanced_crash_reports)
    val sCrashDescription = stringResource(
        if (SentrySettingsPlatform.usesDesktopCopy) Res.string.settings_advanced_sentry_reports_subtitle_desktop
        else Res.string.settings_advanced_sentry_reports_subtitle,
    )
    val sOpenGl = stringResource(Res.string.settings_advanced_opengl_renderer)
    val sOpenGlDescription = stringResource(
        if (rendererExternal) Res.string.settings_advanced_opengl_renderer_external_description
        else Res.string.settings_advanced_opengl_renderer_description,
    )
    val sClear = stringResource(Res.string.settings_advanced_clear_cw_cache_title)
    val sClearDescription = stringResource(
        if (cleared) Res.string.settings_advanced_clear_cw_cache_done else Res.string.settings_advanced_clear_cw_cache_subtitle,
    )
    val sClearButton = stringResource(Res.string.settings_advanced_clear_button)

    val sections = listOf(
        DesktopSettingsSection("advanced", sAdvanced) {
            if (sentrySupported) {
                // The switch doesn't flip on click: the dialog explains what's sent and confirms.
                SettingsToggleRow(sCrash, sentryEnabled, { confirmSentry = true }, description = sCrashDescription, first = true, tag = "advanced_crash_reports")
            }
            if (rendererSupported) {
                SettingsToggleRow(
                    sOpenGl, useOpenGl,
                    { enabled -> DesktopRendererSettings.setUseOpenGl(enabled); useOpenGl = enabled },
                    description = sOpenGlDescription, first = !sentrySupported, enabled = !rendererExternal, tag = "advanced_opengl",
                )
            }
            SettingsRow(sClear, description = sClearDescription, first = !sentrySupported && !rendererSupported, tag = "advanced_clear_cw") {
                SettingsButton(sClearButton, {
                    if (!cleared) {
                        ContinueWatchingEnrichmentCache.clearAll(ProfileRepository.activeProfileId)
                        cleared = true
                        scope.launch {
                            WatchProgressRepository.clearLocalAndForceSnapshotRefreshFromServer(ProfileRepository.activeProfileId)
                        }
                    }
                }, tag = "advanced_clear_cw_button")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = sAdvanced,
        description = stringResource(advancedDestinationDescriptionRes()),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    if (confirmSentry) {
        SentrySettingsDialog(
            enabled = sentryEnabled,
            onConfirm = { SentrySettingsRepository.setEnabled(!sentryEnabled) },
            onDismiss = { confirmSentry = false },
        )
    }
}

/** A plain value at the end of a row (no chevron): a count or a state. */
@Composable
private fun SettingsValueText(value: String) {
    Text(value, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
}

/**
 * Settings → About in the desktop redesign (design doc Pages → System → "About"): the version with
 * Check now, the update channel as a segmented control (moved here from its dialog, the chosen
 * channel's description underneath), Credits (Supporters and contributors, Privacy policy, Licenses
 * and attribution), Developer (the update banner test, development builds only) and today's footer
 * with Made with ❤ at the bottom of this page only. Check for updates automatically turns the launch
 * check and its banner off. Not built: release notes, which the app doesn't have.
 */
@Composable
internal fun DesktopAboutSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onSupportersContributorsClick: () -> Unit,
    onLicensesAttributionsClick: () -> Unit,
    onCheckForUpdatesClick: (() -> Unit)?,
    onTestUpdateBannerClick: (() -> Unit)?,
    showSupportersContributorsPage: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val channel by UpdatePreferences.shared.channel.collectAsState()
    val autoCheck by UpdatePreferences.shared.autoCheck.collectAsState()
    val showChannel = onCheckForUpdatesClick != null && !AppUpdaterPlatform.hasSingleUpdateChannel
    val channels = UpdateChannel.entries.filter { it != UpdateChannel.ALL_RELEASES }
    val channelLabels = channels.associateWith { updateChannelLabel(it) }
    val sChannelDescription = stringResource(
        when (channel) {
            UpdateChannel.STABLE -> Res.string.updates_channel_stable_description
            UpdateChannel.BETA -> Res.string.updates_channel_beta_description
            UpdateChannel.ALL_RELEASES -> Res.string.updates_channel_all_releases_description
        },
    )
    val sVersionSection = stringResource(Res.string.settings_about_section_version)
    val sVersion = stringResource(Res.string.settings_about_version_title, AppVersionPolicy.displayVersionName, AppVersionPolicy.displayVersionCode)
    val sBasedOn = AppVersionPolicy.basedOnVersionName?.let { stringResource(Res.string.compose_about_based_on_version_format, it) }
    // A build without the in-app updater (fork builds, NUVIO-BUG-150) says so under the version,
    // like the Overview's About tile, so the page's "updates" search hit lands on something true.
    val sUpdatesOff = if (onCheckForUpdatesClick == null) stringResource(Res.string.updates_not_available) else null
    val sVersionDescription = listOfNotNull(sBasedOn, sUpdatesOff).joinToString("\n").ifEmpty { null }
    val sCheckNow = stringResource(Res.string.settings_about_check_now)
    val sChannel = stringResource(Res.string.updates_channel_title)
    val sAutoCheck = stringResource(Res.string.settings_about_auto_check_title)
    val sAutoCheckDescription = stringResource(Res.string.settings_about_auto_check_description)
    val sCredits = stringResource(Res.string.settings_about_section_credits)
    val sSupporters = stringResource(Res.string.compose_settings_page_supporters_contributors)
    val sSupportersDescription = stringResource(Res.string.about_supporters_contributors_subtitle)
    val sPrivacy = stringResource(Res.string.compose_settings_page_privacy_policy)
    val sPrivacyDescription = stringResource(Res.string.compose_settings_root_privacy_policy_description)
    val sLicenses = stringResource(Res.string.compose_settings_page_licenses_attributions)
    val sLicensesDescription = stringResource(Res.string.about_licenses_attributions_subtitle)
    val sDeveloper = stringResource(Res.string.settings_about_section_developer)
    val sBanner = stringResource(Res.string.updates_debug_test_title)
    val sBannerDescription = stringResource(Res.string.updates_debug_test_description)
    val sShow = stringResource(Res.string.settings_about_show)
    val sMadeWith = stringResource(Res.string.compose_about_made_with)

    val sections = buildList {
        add(DesktopSettingsSection("version", sVersionSection) {
            SettingsRow(sVersion, description = sVersionDescription, first = true, tag = "about_version") {
                if (onCheckForUpdatesClick != null) SettingsButton(sCheckNow, onCheckForUpdatesClick, tag = "about_check_updates")
            }
            if (showChannel) {
                SettingsRow(sChannel, description = sChannelDescription, tag = "about_channel") {
                    SettingsSegmented(channels, channel, { channelLabels.getValue(it) }, UpdatePreferences.shared::setChannel, tag = "about_channel")
                }
            }
            if (onCheckForUpdatesClick != null) {
                SettingsToggleRow(sAutoCheck, autoCheck, UpdatePreferences.shared::setAutoCheck,
                    description = sAutoCheckDescription, tag = "about_auto_check")
            }
        })
        add(DesktopSettingsSection("credits", sCredits) {
            if (showSupportersContributorsPage) {
                SettingsRow(sSupporters, description = sSupportersDescription, first = true, onClick = onSupportersContributorsClick, tag = "about_supporters") { ChevronValue(null) }
            }
            SettingsRow(sPrivacy, description = sPrivacyDescription, first = !showSupportersContributorsPage,
                onClick = { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } }, tag = "about_privacy") { ChevronValue(null) }
            SettingsRow(sLicenses, description = sLicensesDescription, onClick = onLicensesAttributionsClick, tag = "about_licenses") { ChevronValue(null) }
        })
        if (onTestUpdateBannerClick != null) {
            add(DesktopSettingsSection("developer", sDeveloper) {
                SettingsRow(sBanner, description = sBannerDescription, first = true) {
                    SettingsButton(sShow, onTestUpdateBannerClick, tag = "about_test_banner")
                }
            })
        }
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_about),
        description = stringResource(Res.string.settings_dest_about_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
        legacyItems = {
            item(key = "about_footer") {
                Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MemberBrandWordmark(height = 30.dp)
                    Text(sMadeWith, style = redesignText(12.5.sp, color = RedesignColors.textMuted), modifier = Modifier.padding(top = 10.dp))
                }
            }
        },
    )
}
