package com.nuvio.app.features.go3

import com.nuvio.app.features.settings.AppLanguage

/**
 * The language Go3's catalogue text (titles, rows, genres) is asked for. Go3 Lithuania offers
 * Lithuanian, English and Russian. It follows Nuvio's language; on "Device language" it follows the
 * computer's, so a Lithuanian Mac gets Lithuanian. Any language Go3 doesn't have gets English.
 */
internal object Go3Language {
    fun of(app: AppLanguage, deviceLanguage: String?): String {
        val code = if (app == AppLanguage.DEVICE) deviceLanguage.orEmpty() else app.code
        return when (code.substringBefore('-').substringBefore('_').lowercase()) {
            "lt" -> "LT"
            "ru" -> "RU"
            else -> "EN"
        }
    }
}
