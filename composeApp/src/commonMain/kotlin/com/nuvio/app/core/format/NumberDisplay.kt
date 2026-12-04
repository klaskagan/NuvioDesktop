package com.nuvio.app.core.format

/** 12,345 in English, 12 345 in Russian and Lithuanian. */
internal expect fun formatGroupedNumber(value: Long, localeTag: String): String

/** A number with exactly [fractionDigits] decimals in the locale's own notation (7.5, 7,5). */
internal expect fun formatDecimalNumber(value: Double, fractionDigits: Int, localeTag: String): String
