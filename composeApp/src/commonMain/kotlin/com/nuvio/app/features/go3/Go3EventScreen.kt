package com.nuvio.app.features.go3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.Go3Playback
import com.nuvio.app.core.ui.isFullscreenActionActive
import com.nuvio.app.core.ui.FullscreenActionButton
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.components.DesktopDetailBackdrop
import com.nuvio.app.features.details.components.DetailActionButtons
import com.nuvio.app.navigation.LocalNativeNavigationBarHidden
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.go3_event_checking
import nuvio.composeapp.generated.resources.go3_event_not_loaded
import nuvio.composeapp.generated.resources.go3_event_player_failed
import nuvio.composeapp.generated.resources.go3_event_refresh_failed
import nuvio.composeapp.generated.resources.go3_event_retry
import nuvio.composeapp.generated.resources.go3_event_unavailable
import nuvio.composeapp.generated.resources.go3_event_upcoming
import nuvio.composeapp.generated.resources.go3_event_watch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Uses the same backdrop, primary action and circular back control as desktop details. */
@Composable
fun Go3EventScreen(id: String, onBack: () -> Unit) {
    val fullscreen=isFullscreenActionActive()
    val loader = Go3Catalog.programmeLoader
    var event by remember(id) { mutableStateOf(Go3Catalog.find(id)) }
    var loading by remember(id) { mutableStateOf(loader != null) }
    var refreshFailed by remember(id) { mutableStateOf(false) }
    var retry by remember(id) { mutableIntStateOf(0) }
    var error by remember(id) { mutableStateOf<StringResource?>(null) }
    LaunchedEffect(id, retry) {
        if (loader == null) return@LaunchedEffect
        try {
            val refreshed = loader(id)
            event = refreshed.copy(artwork = refreshed.artwork ?: event?.artwork)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            refreshFailed = true
            error = Res.string.go3_event_refresh_failed
        } finally {
            loading = false
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.background)) {
        val inset=desktopPageHorizontalPaddingForWidth(maxWidth.value)
        val meta=remember(event) {MetaDetails(id=id,type="sport",name=event?.title ?: "Go3",background=event?.artwork,poster=event?.artwork)}
        DesktopDetailBackdrop(meta = meta, viewportHeight = maxHeight, modifier = Modifier.testTag("go3-detail-backdrop"))
        Column(Modifier.align(Alignment.CenterStart).widthIn(max=820.dp).fillMaxWidth()
            .padding(horizontal=inset,vertical=104.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(24.dp)) {
            Text(event?.title ?: "Go3",style=MaterialTheme.typography.displayLarge.copy(
                fontSize=NuvioTokens.Type.displayMd,lineHeight=NuvioTokens.LineHeight.displayMd,
                fontWeight=FontWeight.ExtraBold,letterSpacing=NuvioTokens.LetterSpacing.none),
                color=MaterialTheme.colorScheme.onBackground)
            Text(event?.schedule ?: stringResource(Res.string.go3_event_not_loaded),
                style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurface)
            DetailActionButtons(
                playLabel = when {
                    loading -> stringResource(Res.string.go3_event_checking)
                    refreshFailed -> stringResource(Res.string.go3_event_retry)
                    event?.state == "upcoming" -> stringResource(Res.string.go3_event_upcoming)
                    event?.playable == true -> stringResource(Res.string.go3_event_watch)
                    else -> stringResource(Res.string.go3_event_unavailable)
                },
                playEnabled = !loading && (refreshFailed || event?.playable == true),
                onPlayClick = {
                    if (refreshFailed) {
                        loading = true
                        refreshFailed = false
                        error = null
                        retry++
                    } else {
                        event?.takeIf { it.playable }?.let {
                            if (Go3Playback.open?.invoke(Go3Playback.Request(it.url, it.title, fullscreen)) != true) {
                                error = Res.string.go3_event_player_failed
                            }
                        }
                    }
                },
            )
            error?.let {Text(stringResource(it),color=MaterialTheme.colorScheme.error)}
        }
        FullscreenActionButton(modifier=Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top=32.dp,end=inset),
            buttonSize=48.dp,iconSize=24.dp,containerColor=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=0.82f),
            contentColor=MaterialTheme.colorScheme.onSurface)
        // This provider route owns its header; do not let native-nav suppression hide it.
        CompositionLocalProvider(LocalNativeNavigationBarHidden provides true) {
            NuvioBackButton(onClick=onBack,modifier=Modifier.statusBarsPadding().padding(start=inset,top=32.dp),
                containerColor=Color.Black.copy(alpha=0.34f),showContainerOnDesktop=true,
                contentColor=MaterialTheme.colorScheme.onBackground,buttonSize=48.dp,iconSize=24.dp)
        }
    }
}
