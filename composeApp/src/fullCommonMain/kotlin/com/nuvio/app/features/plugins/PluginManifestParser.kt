package com.nuvio.app.features.plugins

import com.nuvio.app.core.i18n.userArgumentError
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.plugins_manifest_name_missing
import nuvio.composeapp.generated.resources.plugins_manifest_no_providers
import nuvio.composeapp.generated.resources.plugins_manifest_version_missing
import org.jetbrains.compose.resources.getString

internal object PluginManifestParser {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun parse(payload: String): PluginManifest {
        val manifest = json.decodeFromString<PluginManifest>(payload)
        if (manifest.name.isBlank()) {
            userArgumentError(runBlocking { getString(Res.string.plugins_manifest_name_missing) })
        }
        if (manifest.version.isBlank()) {
            userArgumentError(runBlocking { getString(Res.string.plugins_manifest_version_missing) })
        }
        if (manifest.scrapers.isEmpty()) {
            userArgumentError(runBlocking { getString(Res.string.plugins_manifest_no_providers) })
        }
        return manifest
    }
}
