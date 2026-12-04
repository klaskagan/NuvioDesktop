package com.nuvio.app.core.format

import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle

internal actual fun formatGroupedNumber(value: Long, localeTag: String): String =
    NSNumberFormatter().apply {
        locale = NSLocale(localeIdentifier = localeTag)
        numberStyle = NSNumberFormatterDecimalStyle
        maximumFractionDigits = 0u
    }.stringFromNumber(NSNumber(longLong = value)) ?: value.toString()

internal actual fun formatDecimalNumber(value: Double, fractionDigits: Int, localeTag: String): String =
    NSNumberFormatter().apply {
        locale = NSLocale(localeIdentifier = localeTag)
        numberStyle = NSNumberFormatterDecimalStyle
        minimumFractionDigits = fractionDigits.toULong()
        maximumFractionDigits = fractionDigits.toULong()
    }.stringFromNumber(NSNumber(double = value)) ?: value.toString()
