package com.nuvio.app.core.format

import java.text.NumberFormat
import java.util.Locale

internal actual fun formatGroupedNumber(value: Long, localeTag: String): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag(localeTag)).format(value)

internal actual fun formatDecimalNumber(value: Double, fractionDigits: Int, localeTag: String): String =
    NumberFormat.getNumberInstance(Locale.forLanguageTag(localeTag)).apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
        isGroupingUsed = true
    }.format(value)
