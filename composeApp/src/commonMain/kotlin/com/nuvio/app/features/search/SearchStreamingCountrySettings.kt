package com.nuvio.app.features.search

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogOption
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.features.settings.SettingsNavigationRow
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.search_country_automatic
import nuvio.composeapp.generated.resources.search_discovery_retry
import nuvio.composeapp.generated.resources.search_streaming_country
import org.jetbrains.compose.resources.stringResource

/** The streaming-country picker: its regions load once the dialog opens or a country is set. */
internal class StreamingCountryPicker {
    var open by mutableStateOf(false)
    var regions by mutableStateOf<Map<String, String>?>(null)
    var failed by mutableStateOf(false)
    var attempt by mutableStateOf(0)
}

@Composable
internal fun rememberStreamingCountryPicker(): StreamingCountryPicker {
    val picker = remember { StreamingCountryPicker() }
    val selected by SearchStreamingCountry.override.collectAsStateWithLifecycle()
    LaunchedEffect(picker.open, selected, picker.attempt) {
        if ((!picker.open && selected == null) || picker.regions != null) return@LaunchedEffect
        picker.failed = false
        try {
            picker.regions = SearchStreamingCountry.regions()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            picker.failed = true
        }
    }
    return picker
}

/** The selected country's name, or [automatic]. */
@Composable
internal fun StreamingCountryPicker.label(automatic: String): String {
    val selected by SearchStreamingCountry.override.collectAsStateWithLifecycle()
    return selected?.let { regions?.get(it) ?: it } ?: automatic
}

@Composable
internal fun StreamingCountryDialog(picker: StreamingCountryPicker, title: String, automatic: String) {
    if (!picker.open) return
    val selected by SearchStreamingCountry.override.collectAsStateWithLifecycle()
    DialogSurface(title = title, onDismissRequest = { picker.open = false }) {
        DialogOption(text = automatic, selected = selected == null, onClick = {
            SearchStreamingCountry.set(null)
            picker.open = false
        })
        val countries = picker.regions
        when {
            countries != null -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(countries.entries.sortedBy { it.value }, key = { it.key }) { (code, name) ->
                    DialogOption(text = name, selected = selected == code, onClick = {
                        SearchStreamingCountry.set(code)
                        picker.open = false
                    })
                }
            }
            picker.failed -> TextButton(onClick = { picker.attempt++ }) { Text(stringResource(Res.string.search_discovery_retry)) }
            else -> NuvioLoadingIndicator()
        }
    }
}

@Composable
internal fun SearchStreamingCountrySettings(isTablet: Boolean) {
    val picker = rememberStreamingCountryPicker()
    val title = stringResource(Res.string.search_streaming_country)
    val automatic = stringResource(Res.string.search_country_automatic)
    SettingsNavigationRow(
        title = title,
        description = picker.label(automatic),
        isTablet = isTablet,
        onClick = { picker.open = true },
    )
    StreamingCountryDialog(picker, title, automatic)
}
