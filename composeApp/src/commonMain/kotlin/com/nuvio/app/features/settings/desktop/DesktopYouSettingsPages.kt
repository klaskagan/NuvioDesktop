package com.nuvio.app.features.settings.desktop

import com.nuvio.app.core.i18n.userMessage
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.format.formatLocalDateTime
import com.nuvio.app.core.sync.SyncManager
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignDanger
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.party.formatPartyCode
import com.nuvio.app.features.party.JoinContent
import com.nuvio.app.features.profiles.ActiveProfileMiniAvatar
import com.nuvio.app.features.profiles.AvatarCatalogItem
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.MAX_PROFILES
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.PinEntryDialog
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Account & sync in the desktop redesign (design doc Pages → You → "Account & sync",
 * and "Confirm: Delete account" under States). The account row carries Sign out, Nuvio Sync carries
 * Sync now next to the last sync time, and Delete account sits apart under Danger zone. Sign out
 * and Delete keep today's confirmations and the deletion error line. The email is never truncated.
 */
@Composable
internal fun DesktopAccountSettingsPage(eyebrow: String, topInset: Dp, scrollToTopRequests: Flow<Unit>) {
    val auth by AuthRepository.state.collectAsStateWithLifecycle()
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val lastSyncs by SyncManager.lastFullSyncAtMs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    // Ticks once a minute so "synced N min ago" stays true while the page is open.
    var now by remember { mutableLongStateOf(EpisodeReleaseDatePlatform.nowEpochMs()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = EpisodeReleaseDatePlatform.nowEpochMs()
        }
    }

    val authenticated = auth as? AuthState.Authenticated
    val signedIn = authenticated != null && !authenticated.isAnonymous
    val canDelete = AppFeaturePolicy.accountDeletionEnabled && authenticated != null
    val activeProfileId = profiles.activeProfile?.profileIndex
    val lastSync = activeProfileId?.let { lastSyncs[it] }

    val sAccountSection = stringResource(Res.string.settings_account_section)
    val sAccount = stringResource(Res.string.settings_account_row_title)
    val accountLine = when {
        authenticated == null -> stringResource(Res.string.settings_account_not_signed_in)
        authenticated.isAnonymous -> stringResource(Res.string.settings_account_anonymous_line)
        else -> authenticated.email?.let { stringResource(Res.string.settings_account_signed_in_as, it) }
            ?: stringResource(Res.string.settings_account_status_signed_in)
    }
    val sSignOut = stringResource(Res.string.settings_account_sign_out_button)
    val sSync = stringResource(Res.string.settings_account_sync)
    val syncLine = when {
        !signedIn -> stringResource(Res.string.settings_account_sync_signed_out)
        lastSync == null -> stringResource(Res.string.settings_account_sync_line)
        now - lastSync < 60_000 -> stringResource(Res.string.settings_account_synced_just_now)
        now - lastSync < 60 * 60_000 -> stringResource(Res.string.settings_account_synced_minutes, ((now - lastSync) / 60_000).toInt())
        else -> stringResource(Res.string.settings_account_synced_at, formatLocalDateTime(lastSync))
    }
    val sSyncNow = stringResource(Res.string.settings_account_sync_now)
    val sSyncing = stringResource(Res.string.settings_account_syncing)
    val sDanger = stringResource(Res.string.settings_account_section_danger)
    val sDelete = stringResource(Res.string.settings_account_delete_row)
    val sDeleteLine = stringResource(Res.string.settings_account_delete_row_description)
    val deleteFallback = stringResource(Res.string.auth_account_deletion_failed)

    val sections = buildList {
        add(
            DesktopSettingsSection("account", sAccountSection) {
                SettingsRow(sAccount, description = accountLine, first = true, tag = "account_row") {
                    if (authenticated != null) SettingsButton(sSignOut, { confirmSignOut = true }, tag = "account_sign_out")
                }
                SettingsRow(sSync, description = syncLine, enabled = signedIn, tag = "account_sync") {
                    if (signedIn) {
                        RedesignPillButton(
                            label = if (syncing) sSyncing else sSyncNow,
                            leading = Icons.Rounded.Sync,
                            onClick = {
                                val profileId = activeProfileId ?: return@RedesignPillButton
                                if (syncing) return@RedesignPillButton
                                val job = SyncManager.syncNow(profileId) ?: return@RedesignPillButton
                                syncing = true
                                scope.launch {
                                    runCatching { job.join() }
                                    syncing = false
                                    now = EpisodeReleaseDatePlatform.nowEpochMs()
                                }
                            },
                            modifier = Modifier.testTag("account_sync_now"),
                        )
                    }
                }
            },
        )
        if (canDelete) {
            add(
                DesktopSettingsSection("danger", sDanger) {
                    SettingsRow(sDelete, description = deleteError ?: sDeleteLine, first = true, tag = "account_delete") {
                        DangerPillButton(sDelete, tag = "account_delete_button") {
                            deleteError = null
                            confirmDelete = true
                        }
                    }
                },
            )
        }
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_account),
        description = stringResource(Res.string.settings_dest_account_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    NuvioStatusModal(
        title = stringResource(Res.string.settings_account_sign_out_confirm_title),
        message = stringResource(Res.string.settings_account_sign_out_confirm_message),
        isVisible = confirmSignOut,
        confirmText = sSignOut,
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            confirmSignOut = false
            scope.launch { AuthRepository.signOut() }
        },
        onDismiss = { confirmSignOut = false },
    )
    NuvioStatusModal(
        title = stringResource(Res.string.settings_account_delete_confirm_title),
        message = stringResource(Res.string.settings_account_delete_confirm_message),
        isVisible = confirmDelete,
        isBusy = deleting,
        destructive = true,
        confirmText = sDelete,
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            if (deleting) return@NuvioStatusModal
            deleting = true
            scope.launch {
                val result = AuthRepository.deleteAccount()
                deleting = false
                confirmDelete = false
                deleteError = if (result.isSuccess) null
                    else AuthRepository.error.value ?: result.exceptionOrNull()?.userMessage() ?: deleteFallback
            }
        },
        onDismiss = { if (!deleting) confirmDelete = false },
    )
}

/** The design's red outline pill for destructive actions (Delete account). */
@Composable
internal fun DangerPillButton(label: String, tag: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    Box(
        Modifier
            .settingsFocusRing(focused, 20.dp)
            .clip(CircleShape)
            .background(RedesignDanger.copy(alpha = if (hovered) 0.22f else 0.14f))
            .border(1.dp, RedesignDanger.copy(alpha = 0.45f), CircleShape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = redesignText(13.5.sp, FontWeight.SemiBold, color = RedesignDanger))
    }
}

/**
 * Settings → Profiles in the desktop redesign (design doc Pages → You → "Profiles"): the profile
 * picker's avatars (clicking one switches profile through the same route as the top bar's switcher,
 * with its PIN entry for locked profiles), Add profile and Edit profiles (today's picker and
 * editor), and Open the last profile, moved here from Advanced. PINs stay per profile as today,
 * so the design's "Lock profiles with a PIN" switch is a hint, not a setting.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopProfilesSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onProfileSelected: ((NuvioProfile) -> Unit)?,
    onManageProfiles: (() -> Unit)?,
    /** Opens the add form directly (NUVIO-BUG-78); falls back to the manage picker when not given. */
    onAddProfile: (() -> Unit)? = onManageProfiles,
) {
    val state by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { AvatarRepository.fetchAvatars() } }
    var pinProfile by remember { mutableStateOf<NuvioProfile?>(null) }
    val active = state.activeProfile

    val sWho = stringResource(Res.string.settings_profiles_section_who)
    val sAdd = stringResource(Res.string.settings_profiles_add)
    val sEdit = stringResource(Res.string.settings_profiles_edit)
    val sPinHint = stringResource(Res.string.settings_profiles_pin_hint)
    val sOpens = stringResource(Res.string.settings_profiles_section_opens)
    val sOpenLast = stringResource(Res.string.settings_profiles_open_last)
    val sOpenLastLine = stringResource(Res.string.settings_profiles_open_last_description)
    val numbered = state.profiles.associate { it.profileIndex to stringResource(Res.string.profile_label_number, it.profileIndex) }

    fun choose(profile: NuvioProfile) {
        if (profile.profileIndex == active?.profileIndex || onProfileSelected == null) return
        if (profile.pinEnabled) pinProfile = profile else onProfileSelected(profile)
    }

    val sections = listOf(
        DesktopSettingsSection("who", sWho) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    FlowRow(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        state.profiles.forEach { profile ->
                            ProfileAvatarButton(
                                profile = profile,
                                avatars = avatars,
                                name = profile.name.ifBlank { numbered[profile.profileIndex].orEmpty() },
                                selected = profile.profileIndex == active?.profileIndex,
                                onClick = { choose(profile) },
                            )
                        }
                        if (state.profiles.size < MAX_PROFILES && onAddProfile != null) {
                            AddProfileButton(sAdd, onAddProfile)
                        }
                    }
                    if (onManageProfiles != null) {
                        Box(Modifier.padding(start = 16.dp, bottom = 22.dp)) {
                            SettingsButton(sEdit, onManageProfiles, tag = "profiles_edit")
                        }
                    }
                }
                if (state.profiles.any { it.pinEnabled }) {
                    Text(sPinHint, style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp), modifier = Modifier.padding(top = 16.dp))
                }
            }
        },
        DesktopSettingsSection("opens", sOpens) {
            SettingsToggleRow(
                sOpenLast, state.rememberLastProfileEnabled, ProfileRepository::setRememberLastProfileEnabled,
                description = sOpenLastLine, first = true, tag = "profiles_open_last",
            )
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_profiles),
        description = stringResource(Res.string.settings_dest_profiles_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    pinProfile?.let { profile ->
        PinEntryDialog(
            profileName = profile.name,
            onVerify = { pin -> ProfileRepository.verifyPin(profile.profileIndex, pin) },
            onDismiss = { pinProfile = null },
            onVerified = {
                pinProfile = null
                onProfileSelected?.invoke(profile)
            },
        )
    }
}

private val AvatarSize = 74.dp

@Composable
private fun ProfileAvatarButton(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by animateFloatAsState(if (hovered && !selected) 1.04f else 1f, tween(160), label = "profile_avatar_lift")
    Column(
        Modifier
            .width(AvatarSize + 12.dp)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("profiles_avatar_${profile.profileIndex}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(AvatarSize + 10.dp)
                .graphicsLayer { scaleX = lift; scaleY = lift }
                .settingsFocusRing(focused, 50.dp)
                .then(if (selected) Modifier.border(2.dp, RedesignColors.textPrimary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            ActiveProfileMiniAvatar(profile, avatars, selected = false, size = AvatarSize.value.toInt())
            if (profile.pinEnabled) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(2.dp).size(22.dp).clip(CircleShape)
                        .background(Color(0xFF141519)).border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(12.dp))
                }
            }
        }
        Text(
            name,
            style = redesignText(13.sp, if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) RedesignColors.textPrimary else RedesignColors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun AddProfileButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val line = Color.White.copy(alpha = if (hovered) 0.45f else 0.25f)
    Column(
        Modifier
            .width(AvatarSize + 12.dp)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("profiles_add"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(AvatarSize + 10.dp).settingsFocusRing(focused, 50.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(AvatarSize).drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawCircle(
                        line,
                        radius = size.minDimension / 2 - stroke / 2,
                        center = Offset(size.width / 2, size.height / 2),
                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                    )
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(22.dp))
            }
        }
        Text(label, style = redesignText(13.sp, color = RedesignColors.textMuted), maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Settings → Watch party in the desktop redesign (design doc Pages → You → "Watch party"). The join
 * form is today's party screen's own (`JoinContent`: avatars, six code slots, preview, Join, the
 * experimental note and the host hint), kept at the user's request (1 Dec 2026). A successful join
 * opens today's party lobby. While in a party, its code and title show with Open above it. The
 * design's reaction and chat switches have no setting behind them yet (tracker gap).
 */
@Composable
internal fun DesktopWatchPartySettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onOpenParty: (code: String) -> Unit,
) {
    val party by PartyRepository.state.collectAsStateWithLifecycle()
    val current = party.party

    val sCurrentSection = stringResource(Res.string.settings_party_section_together)
    val sCurrent = stringResource(Res.string.settings_party_current)
    val currentLine = current?.let {
        stringResource(Res.string.settings_party_current_line, formatPartyCode(it.code), it.media.title.ifBlank { formatPartyCode(it.code) })
    }
    val sOpen = stringResource(Res.string.settings_party_open)
    val sJoin = stringResource(Res.string.settings_party_join)

    val sections = buildList {
        if (current != null && currentLine != null) {
            add(
                DesktopSettingsSection("current", sCurrentSection) {
                    SettingsRow(sCurrent, description = currentLine, first = true, tag = "party_current") {
                        RedesignPillButton(label = sOpen, onClick = { onOpenParty("") }, primary = true, modifier = Modifier.testTag("party_open"))
                    }
                },
            )
        }
        add(
            DesktopSettingsSection("join", sJoin, grouped = false) {
                Box(Modifier.fillMaxWidth().testTag("party_join"), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                        JoinContent(initialCode = "", onJoined = { onOpenParty("") })
                    }
                }
            },
        )
    }

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_watch_party),
        description = stringResource(Res.string.settings_dest_watch_party_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
}
