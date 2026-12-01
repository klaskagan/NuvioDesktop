package com.nuvio.app.features.settings.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMessageTile
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.search.SearchHistoryRepository
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.search.StreamingCountryDialog
import com.nuvio.app.features.search.label
import com.nuvio.app.features.search.rememberStreamingCountryPicker
import com.nuvio.app.features.servers.ServerCapability
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerFailure
import com.nuvio.app.features.servers.ServerProvider
import com.nuvio.app.features.servers.ServerProviders
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.message
import com.nuvio.app.features.servers.plex.PlexProvider
import com.nuvio.app.features.servers.serverFailure
import com.nuvio.app.features.servers.silo.SiloProvider
import com.nuvio.app.features.servers.supports
import com.nuvio.app.features.settings.MediaServerSelection
import com.nuvio.app.features.settings.ServerSignInRequest
import com.nuvio.app.features.settings.ServerSignInSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Catalogs & discovery in the desktop redesign (design doc Pages → Content). It owns
 * Collections (Your collections opens today's Collections screen, New opens its editor on a new
 * collection) and Search's rows: recent searches, hiding unplayable results and the streaming
 * country, whose picker is today's dialog. The old Sources links are rail pages now, and Go3 sits
 * on Integrations.
 */
@Composable
internal fun DesktopCatalogsSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onCollectionsClick: () -> Unit,
    onNewCollectionClick: (() -> Unit)?,
) {
    val recentSearches by remember { SearchHistoryRepository.ensureLoaded(); SearchHistoryRepository.enabled }.collectAsStateWithLifecycle()
    val hideUnplayable by remember { SearchRepository.ensurePreferencesLoaded(); SearchRepository.hideUnplayable }.collectAsStateWithLifecycle()
    val collections by remember { CollectionRepository.initialize(); CollectionRepository.collections }.collectAsStateWithLifecycle()
    val country = rememberStreamingCountryPicker()

    val sCollections = stringResource(Res.string.settings_catalogs_section_collections)
    val sYours = stringResource(Res.string.settings_catalogs_your_collections)
    val sYoursDescription = stringResource(Res.string.settings_catalogs_your_collections_description)
    val sNewCollection = stringResource(Res.string.settings_catalogs_new_collection)
    val sNew = stringResource(Res.string.settings_catalogs_new)
    val sSearch = stringResource(Res.string.settings_catalogs_section_search)
    val sRecent = stringResource(Res.string.settings_content_discovery_recent_searches)
    val sRecentDescription = stringResource(Res.string.settings_content_discovery_recent_searches_description)
    val sHide = stringResource(Res.string.settings_content_discovery_hide_unplayable)
    val sHideDescription = stringResource(Res.string.settings_content_discovery_hide_unplayable_description)
    val sCountry = stringResource(Res.string.search_streaming_country)
    val sAutomatic = stringResource(Res.string.search_country_automatic)
    val countryLabel = country.label(sAutomatic)

    val sections = listOf(
        DesktopSettingsSection("collections", sCollections) {
            SettingsRow(sYours, description = sYoursDescription, first = true, onClick = onCollectionsClick, tag = "catalogs_your_collections") {
                ChevronValue(collections.size.toString())
            }
            if (onNewCollectionClick != null) {
                SettingsRow(sNewCollection) {
                    RedesignPillButton(sNew, onNewCollectionClick, leading = Icons.Rounded.Add, modifier = Modifier.testTag("catalogs_new_collection"))
                }
            }
        },
        DesktopSettingsSection("search", sSearch) {
            SettingsToggleRow(sRecent, recentSearches, SearchHistoryRepository::setEnabled, description = sRecentDescription, first = true, tag = "catalogs_recent_searches")
            SettingsToggleRow(sHide, hideUnplayable, SearchRepository::setHideUnplayable, description = sHideDescription, tag = "catalogs_hide_unplayable")
            SettingsRow(sCountry) {
                SettingsValueButton(countryLabel, { country.open = true }, tag = "catalogs_streaming_country")
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_catalogs),
        description = stringResource(Res.string.settings_dest_catalogs_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )
    StreamingCountryDialog(country, sCountry, sAutomatic)
}

/** A value and a chevron after a row that opens something (`nav("4")`). */
@Composable
internal fun ChevronValue(value: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (value != null) Text(value, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(18.dp))
    }
}

/** Media server texts resolved in the page's composition (rows compose inside its lazy list). */
private class ServerTexts(
    val signedInPattern: String,
    val disabled: String,
    val auth: String,
    val unreachable: String,
) {
    fun identity(connection: ServerConnection): String = signedInPattern
        .replace("\u0000", ServerRepository.provider(connection)?.displayName ?: connection.providerId)
        .replace("\u0001", connection.userName)

    fun status(connection: ServerConnection, failure: ServerFailure?): String? = when {
        !connection.enabled -> disabled
        failure == ServerFailure.AUTH_REQUIRED -> auth
        failure == ServerFailure.UNREACHABLE -> unreachable
        else -> null
    }

    fun line(connection: ServerConnection, failure: ServerFailure?): String =
        listOfNotNull(identity(connection), status(connection, failure)).joinToString(" · ")
}

@Composable
private fun rememberServerTexts() = ServerTexts(
    signedInPattern = stringResource(Res.string.servers_signed_in_as, "\u0000", "\u0001"),
    disabled = stringResource(Res.string.servers_status_disabled),
    auth = stringResource(Res.string.servers_status_auth),
    unreachable = stringResource(Res.string.servers_status_unreachable),
)

@Composable
private fun rememberProviderLogos(): Map<String, Painter> = mapOf(
    "jellyfin" to painterResource(Res.drawable.jellyfin_logo),
    "emby" to painterResource(Res.drawable.emby_logo),
    PlexProvider.ID to painterResource(Res.drawable.plex_logo),
    SiloProvider.ID to painterResource(Res.drawable.silo_logo),
)

@Composable
private fun ProviderLogo(painter: Painter?) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        if (painter != null) {
            androidx.compose.foundation.Image(painter, contentDescription = null, modifier = Modifier.size(22.dp))
        } else {
            Icon(Icons.Rounded.Dns, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * Settings → Media servers in the desktop redesign (design doc Pages → Content → "Media servers",
 * States → "Empty: Media servers"). Servers list each connection with its provider logo, user and
 * status. One that needs signing in again offers Sign in again on its row. A row opens the server's
 * sub-page. Add a server lists every provider with today's sign-in flows. With no servers, the
 * shared empty tile says what's missing above the providers.
 */
@Composable
internal fun DesktopMediaServersSettingsPage(
    eyebrow: String,
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onServerClick: () -> Unit,
) {
    val uiState by remember { ServerRepository.ensureLoaded(); ServerRepository.uiState }.collectAsStateWithLifecycle()
    var signIn by remember { mutableStateOf<ServerSignInRequest?>(null) }
    val texts = rememberServerTexts()
    val logos = rememberProviderLogos()
    fun open(connection: ServerConnection) {
        MediaServerSelection.connectionId = connection.id
        onServerClick()
    }

    val sServers = stringResource(Res.string.settings_servers_section_servers)
    val sAdd = stringResource(Res.string.settings_servers_section_add)
    val sEmptyTitle = stringResource(Res.string.settings_servers_empty_title)
    val sEmptyLine = stringResource(Res.string.settings_servers_empty_line)
    val sSignInAgain = stringResource(Res.string.servers_sign_in_again)
    val sSignIn = stringResource(Res.string.settings_servers_sign_in)
    val sAddButton = stringResource(Res.string.settings_servers_add)
    val plexDescription = stringResource(Res.string.plex_add_description)
    val siloDescription = stringResource(Res.string.silo_add_description)
    val genericPattern = stringResource(Res.string.servers_add_description, "\u0000")
    fun ServerProvider.addDescription() = when (id) {
        PlexProvider.ID -> plexDescription
        SiloProvider.ID -> siloDescription
        else -> genericPattern.replace("\u0000", displayName)
    }
    val providers = ServerProviders.registered

    val sections = listOf(
        DesktopSettingsSection("servers", sServers, grouped = uiState.connections.isNotEmpty()) {
            if (uiState.connections.isEmpty()) {
                RedesignMessageTile(sEmptyTitle, sEmptyLine, icon = Icons.Rounded.Dns, tag = "servers_empty")
            }
            uiState.connections.forEachIndexed { index, connection ->
                val failure = uiState.failures[connection.id]
                val provider = ServerRepository.provider(connection)
                ServerRow(
                    logo = logos[connection.providerId],
                    title = connection.name,
                    description = texts.line(connection, failure),
                    first = index == 0,
                    onClick = { open(connection) },
                    tag = "server_row_$index",
                ) {
                    if (failure == ServerFailure.AUTH_REQUIRED && provider != null) {
                        SettingsButton(sSignInAgain, {
                            signIn = ServerSignInRequest(provider, address = connection.address, username = connection.userName)
                        }, tag = "server_reauth_$index")
                    }
                    ChevronValue(null)
                }
            }
        },
        DesktopSettingsSection("add", sAdd) {
            providers.forEachIndexed { index, provider ->
                val accountSignIn = provider.id == PlexProvider.ID || provider.id == SiloProvider.ID
                ServerRow(
                    logo = logos[provider.id],
                    title = provider.displayName,
                    description = provider.addDescription(),
                    first = index == 0,
                    tag = "server_add_${provider.id}",
                ) {
                    SettingsButton(if (accountSignIn) sSignIn else sAddButton, { signIn = ServerSignInRequest(provider) }, tag = "server_add_button_${provider.id}")
                }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = eyebrow,
        title = stringResource(Res.string.settings_dest_media_servers),
        description = stringResource(Res.string.settings_dest_media_servers_description),
        sections = sections,
        topInset = topInset,
        scrollToTopRequests = scrollToTopRequests,
    )

    signIn?.let { request ->
        ServerSignInSheet(
            request = request,
            onConnected = { connection ->
                signIn = null
                open(connection)
            },
            onDismiss = { signIn = null },
            dialog = true,
        )
    }
}

/** A settings row led by a provider logo. */
@Composable
private fun ServerRow(
    logo: Painter?,
    title: String,
    description: String?,
    first: Boolean,
    onClick: (() -> Unit)? = null,
    tag: String? = null,
    control: @Composable () -> Unit,
) {
    SettingsRow(title, description = description, first = first, onClick = onClick, tag = tag, leading = { ProviderLogo(logo) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { control() }
    }
}

/**
 * A media server's own sub-page (design doc Editors → "Media server"): Back to Media servers above
 * its name, the server's switches (Use addon metadata and Import watch progress only where the
 * provider supports them, collapsing while the server is off), its libraries with Refresh, Sign in
 * again, and Remove under Danger zone with today's confirmation.
 */
@Composable
internal fun DesktopMediaServerSettingsPage(
    topInset: Dp,
    scrollToTopRequests: Flow<Unit>,
    onBack: () -> Unit,
) {
    val uiState by remember { ServerRepository.ensureLoaded(); ServerRepository.uiState }.collectAsStateWithLifecycle()
    val connection = uiState.connections.firstOrNull { it.id == MediaServerSelection.connectionId }
    if (connection == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val failure = uiState.failures[connection.id]
    val provider = ServerRepository.provider(connection)
    val providerName = provider?.displayName ?: connection.providerId
    val scope = rememberCoroutineScope()
    var refreshing by remember(connection.id) { mutableStateOf(false) }
    var signIn by remember { mutableStateOf<ServerSignInRequest?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    val texts = rememberServerTexts()

    val sServer = stringResource(Res.string.settings_servers_section_server)
    val sEnabled = stringResource(Res.string.servers_enabled)
    val sEnabledDescription = stringResource(Res.string.servers_enabled_description)
    val sMetadata = stringResource(Res.string.servers_catalog_metadata)
    val sMetadataDescription = stringResource(Res.string.servers_catalog_metadata_description, providerName)
    val sImport = stringResource(Res.string.servers_import_watch_state)
    val sImportDescription = stringResource(Res.string.servers_import_watch_state_description, providerName)
    val sLibraries = stringResource(Res.string.settings_servers_section_libraries)
    val sLibrariesDescription = stringResource(
        if (connection.libraries.isEmpty()) Res.string.servers_no_libraries else Res.string.servers_libraries_description,
    )
    val sRefreshRow = stringResource(Res.string.servers_refresh_libraries)
    val sRefresh = stringResource(Res.string.settings_servers_refresh)
    val sRefreshing = stringResource(Res.string.addons_badge_refreshing)
    val sReauthRow = stringResource(Res.string.settings_servers_reauth_row)
    val sSignIn = stringResource(Res.string.settings_servers_sign_in)
    val sDanger = stringResource(Res.string.settings_account_section_danger)
    val sRemove = stringResource(Res.string.servers_remove)
    val sRemoveDescription = stringResource(Res.string.settings_servers_remove_description)
    val sRemoveButton = stringResource(Res.string.settings_servers_remove_button)
    val supportsMetadata = provider?.supports(ServerCapability.EXTERNAL_ID_LOOKUP) == true
    val supportsImport = provider?.supports(ServerCapability.USER_STATE_READ) == true

    val sections = listOf(
        DesktopSettingsSection("server", sServer) {
            SettingsToggleRow(sEnabled, connection.enabled, { ServerRepository.setEnabled(connection.id, it) }, description = sEnabledDescription, first = true, tag = "server_enabled")
            SettingsDependentRows(connection.enabled) {
                if (supportsMetadata) {
                    SettingsToggleRow(sMetadata, connection.useCatalogMetadata, { ServerRepository.setCatalogMetadata(connection.id, it) }, description = sMetadataDescription, tag = "server_metadata")
                }
                if (supportsImport) {
                    SettingsToggleRow(sImport, connection.importWatchState, { ServerRepository.setImportWatchState(connection.id, it) }, description = sImportDescription, tag = "server_import")
                }
            }
            SettingsRow(sReauthRow) {
                SettingsButton(sSignIn, {
                    signIn = provider?.let { ServerSignInRequest(it, address = connection.address, username = connection.userName) }
                }, tag = "server_sign_in_again")
            }
        },
        DesktopSettingsSection("libraries", sLibraries, description = sLibrariesDescription) {
            connection.libraries.forEachIndexed { index, library ->
                SettingsToggleRow(
                    library.name, library.selected,
                    { ServerRepository.setLibrarySelected(connection.id, library.id, it) },
                    first = index == 0, enabled = connection.enabled, tag = "server_library_$index",
                )
            }
            SettingsRow(sRefreshRow, description = if (refreshing) sRefreshing else null, first = connection.libraries.isEmpty(), enabled = connection.enabled) {
                SettingsButton(sRefresh, {
                    if (refreshing || !connection.enabled) return@SettingsButton
                    refreshing = true
                    scope.launch {
                        runCatching { ServerRepository.refreshLibraries(connection.id) }
                            .onFailure { if (it is CancellationException) throw it }
                            .onFailure { NuvioToastController.show(getString(it.serverFailure().message())) }
                        refreshing = false
                    }
                }, tag = "server_refresh")
            }
        },
        DesktopSettingsSection("danger", sDanger) {
            SettingsRow(sRemove, description = sRemoveDescription, first = true) {
                DangerPillButton(sRemoveButton, tag = "server_remove") { confirmRemove = true }
            }
        },
    )

    DesktopSettingsPageLayout(
        eyebrow = stringResource(Res.string.settings_dest_media_servers),
        title = connection.name,
        description = listOf(texts.line(connection, failure), connection.address).joinToString(" · "),
        sections = sections,
        topInset = topInset,
        onBack = onBack,
        scrollToTopRequests = scrollToTopRequests,
    )

    NuvioStatusModal(
        title = stringResource(Res.string.servers_remove_confirm_title),
        message = stringResource(Res.string.servers_remove_confirm_message, connection.name),
        isVisible = confirmRemove,
        confirmText = sRemove,
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            confirmRemove = false
            ServerRepository.remove(connection.id)
        },
        onDismiss = { confirmRemove = false },
    )

    signIn?.let { request ->
        ServerSignInSheet(
            request = request,
            onConnected = { connected ->
                signIn = null
                MediaServerSelection.connectionId = connected.id
            },
            onDismiss = { signIn = null },
            dialog = true,
        )
    }
}
