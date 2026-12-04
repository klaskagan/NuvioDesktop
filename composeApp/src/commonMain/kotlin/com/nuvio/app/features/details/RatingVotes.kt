package com.nuvio.app.features.details

import kotlin.math.roundToLong

/**
 * Compact vote count, such as 1.2k. The patterns put the number (%1$s) and the unit in the
 * language's order, the decimal separator follows the locale. Defaults are English.
 */
internal fun formatRatingVotes(
    votes: Long?,
    thousands: String = "%1\$sk",
    millions: String = "%1\$sm",
    billions: String = "%1\$sb",
    decimalSeparator: Char = '.',
): String? {
    if (votes == null || votes <= 0) return null
    if (votes < 1_000) return votes.toString()
    val divisor = when {
        votes < 999_500 -> 1_000L
        votes < 999_500_000 -> 1_000_000L
        else -> 1_000_000_000L
    }
    val pattern = when (divisor) {
        1_000L -> thousands
        1_000_000L -> millions
        else -> billions
    }
    val tenths = (votes.toDouble() / divisor * 10).roundToLong()
    val number = if (tenths < 100 && tenths % 10 != 0L) {
        "${tenths / 10}$decimalSeparator${tenths % 10}"
    } else {
        (votes.toDouble() / divisor).roundToLong().toString()
    }
    return pattern.replace("%1\$s", number)
}
