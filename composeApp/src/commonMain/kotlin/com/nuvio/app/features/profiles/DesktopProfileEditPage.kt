package com.nuvio.app.features.profiles

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignDanger
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignTileShape
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.settings.desktop.DangerPillButton
import com.nuvio.app.features.settings.desktop.DesktopSettingsPageLayout
import com.nuvio.app.features.settings.desktop.DesktopSettingsSection
import com.nuvio.app.features.settings.desktop.SettingsButton
import com.nuvio.app.features.settings.desktop.SettingsRow
import com.nuvio.app.features.settings.desktop.SettingsTextField
import com.nuvio.app.features.settings.desktop.SettingsToggleRow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The macOS title bar, drawn over the page: the scrolling area starts under its window buttons. */
private val WindowTitleBarHeight = 28.dp

/**
 * Add and Edit profile on desktop (NUVIO-BUG-108): Settings' own page layout and rows, as Settings →
 * Profiles that opens it. The avatar catalog is long, so the save button sits in a bar under the page
 * instead of after the last avatar. [ProfileEditScreen] owns the form's state and saving.
 */
@Composable
internal fun DesktopProfileEditPage(
    isNew: Boolean,
    /** The profile as the form has it now: its name, avatar and add-on choice. */
    preview: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    selectedAvatar: AvatarCatalogItem?,
    avatarUrl: String,
    avatarUrlIsInvalid: Boolean,
    isSaving: Boolean,
    canSave: Boolean,
    canDelete: Boolean,
    onNameChange: (String) -> Unit,
    onUsesPrimaryAddonsChange: (Boolean) -> Unit,
    onAvatarSelected: (AvatarCatalogItem) -> Unit,
    onAvatarUrlChange: (String) -> Unit,
    /** Null when the account can't choose a profile background. */
    backgroundPicker: (@Composable () -> Unit)?,
    onSetPin: () -> Unit,
    onClearPin: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = RedesignTypography {
    // Lazy items can't load strings themselves (see DesktopSettingsPageLayout).
    val sProfile = stringResource(Res.string.compose_nav_profile)
    val sName = stringResource(Res.string.profile_name_placeholder)
    val sPrimary = stringResource(Res.string.profile_use_primary_addons)
    val sPrimaryLine = stringResource(Res.string.profile_use_primary_addons_description)
    val sAvatar = stringResource(Res.string.profile_choose_avatar)
    val sAvatarLine = when {
        preview.avatarUrl != null -> stringResource(Res.string.profile_custom_avatar_selected)
        selectedAvatar != null -> stringResource(Res.string.profile_avatar_selected, selectedAvatar.displayName)
        avatars.isEmpty() -> stringResource(Res.string.profile_loading_avatars)
        else -> stringResource(Res.string.profile_select_avatar)
    }
    val sUrl = stringResource(Res.string.profile_custom_avatar_url)
    val sUrlLine = stringResource(Res.string.profile_custom_avatar_url_description)
    val sUrlHint = stringResource(Res.string.profile_custom_avatar_url_placeholder)
    val sUrlInvalid = stringResource(Res.string.profile_avatar_url_invalid)
    val sBackground = stringResource(Res.string.profile_choose_background)
    val sBackgroundLine = stringResource(Res.string.profile_background_member_note)
    val sSecurity = stringResource(Res.string.profile_security)
    val sPinLine = stringResource(if (preview.pinEnabled) Res.string.profile_security_pin_enabled else Res.string.profile_security_pin_disabled)
    val sPinAction = stringResource(if (preview.pinEnabled) Res.string.profile_remove_pin_lock else Res.string.profile_set_pin_lock)
    val sDanger = stringResource(Res.string.settings_account_section_danger)
    val sDelete = stringResource(Res.string.profile_delete_title)
    val sShownName = preview.name.ifBlank { stringResource(if (isNew) Res.string.profile_new else Res.string.profile_unnamed) }

    val sections = buildList {
        add(DesktopSettingsSection("profile", sProfile) {
            SettingsRow(sName, first = true) {
                SettingsTextField(preview.name, onNameChange, sName, Modifier.width(300.dp), tag = "profile_edit_name")
            }
            SettingsToggleRow(sPrimary, preview.usesPrimaryAddons, onUsesPrimaryAddonsChange, description = sPrimaryLine, tag = "profile_edit_primary_addons")
        })
        add(DesktopSettingsSection("avatar", sAvatar, description = sAvatarLine) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                Text(sUrl, style = redesignText(14.5.sp, FontWeight.Medium))
                Text(
                    sUrlLine,
                    style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                SettingsTextField(avatarUrl, onAvatarUrlChange, sUrlHint, Modifier.fillMaxWidth(), tag = "profile_edit_avatar_url")
                AnimatedVisibility(
                    avatarUrlIsInvalid,
                    enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(160)) + shrinkVertically(tween(200)),
                ) {
                    Text(sUrlInvalid, style = redesignText(12.5.sp, color = RedesignDanger), modifier = Modifier.padding(top = 8.dp))
                }
                AnimatedVisibility(avatars.isNotEmpty(), enter = fadeIn(tween(240)) + expandVertically(tween(240))) {
                    AvatarPicker(avatars, selectedAvatar?.id, onAvatarSelected, Modifier.padding(top = 18.dp))
                }
            }
        })
        if (backgroundPicker != null) {
            add(DesktopSettingsSection("background", sBackground, description = sBackgroundLine) {
                Box(Modifier.fillMaxWidth().padding(18.dp)) { backgroundPicker() }
            })
        }
        if (!isNew) {
            add(DesktopSettingsSection("security", sSecurity) {
                SettingsRow(sPinLine, first = true) {
                    SettingsButton(sPinAction, if (preview.pinEnabled) onClearPin else onSetPin, tag = "profile_edit_pin")
                }
            })
        }
        if (canDelete) {
            add(DesktopSettingsSection("danger", sDanger) {
                SettingsRow(sDelete, first = true) { DangerPillButton(sDelete, tag = "profile_edit_delete", onClick = onDelete) }
            })
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).testTag("profile_edit_page")) {
        DesktopSettingsPageLayout(
            eyebrow = stringResource(Res.string.settings_dest_profiles),
            title = stringResource(if (isNew) Res.string.profile_edit_add_title else Res.string.profile_edit_edit_title),
            description = stringResource(Res.string.settings_profile_edit_description),
            sections = sections,
            topInset = WindowTitleBarHeight,
            modifier = Modifier.weight(1f),
            preview = { height -> ProfilePreview(preview, avatars, sShownName, height) },
            onBack = onBack,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(RedesignColors.hairline))
        Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RedesignPillButton(
                label = stringResource(
                    when {
                        isSaving -> Res.string.profile_saving
                        isNew -> Res.string.profile_create_profile
                        else -> Res.string.collections_editor_save_changes
                    },
                ),
                onClick = onSave,
                primary = true,
                enabled = canSave,
                loading = isSaving,
                modifier = Modifier.testTag("profile_edit_save"),
            )
        }
    }
}

/** The profile as the profile picker shows it: its avatar with the name under it. */
@Composable
private fun ProfilePreview(profile: NuvioProfile, avatars: List<AvatarCatalogItem>, name: String, height: Dp) {
    val avatarSize = (height.value * 0.5f).toInt().coerceAtMost(148)
    Column(
        Modifier.fillMaxWidth().height(height).clip(RedesignTileShape).background(RedesignColors.fill)
            .border(1.dp, RedesignColors.hairline, RedesignTileShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Crossfade(profile.avatarId to profile.avatarUrl, animationSpec = tween(220), label = "profile_preview_avatar") { (id, url) ->
            ActiveProfileMiniAvatar(profile.copy(avatarId = id, avatarUrl = url), avatars, selected = false, size = avatarSize)
        }
        Text(
            name,
            style = redesignText(16.sp, FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
        )
    }
}
