package com.nuvio.app.features.plugins.runtime.network

/**
 * Plugin fetches reach public internet hosts only (NUVIO-BUG-149). Loopback, link-local,
 * private-range, shared (carrier-grade NAT), multicast, reserved and unspecified addresses are
 * refused, so plugin code cannot read services on this computer or on the local network.
 * IPv4-mapped, IPv4-compatible, NAT64 and 6to4 IPv6 addresses are judged by the IPv4 address
 * they carry.
 */
internal fun isPublicPluginFetchAddress(address: ByteArray): Boolean = when (address.size) {
    4 -> isPublicIpv4(address, 0)
    16 -> isPublicIpv6(address)
    else -> false
}

private fun ByteArray.unsigned(index: Int): Int = this[index].toInt() and 0xFF

private fun ByteArray.allZero(from: Int, until: Int): Boolean = (from until until).all { this[it].toInt() == 0 }

private fun isPublicIpv4(address: ByteArray, offset: Int): Boolean {
    val a = address.unsigned(offset)
    val b = address.unsigned(offset + 1)
    return when {
        a == 0 -> false // "this network", includes 0.0.0.0
        a == 10 -> false
        a == 100 && b in 64..127 -> false // shared address space
        a == 127 -> false
        a == 169 && b == 254 -> false
        a == 172 && b in 16..31 -> false
        a == 192 && b == 168 -> false
        a >= 224 -> false // multicast, reserved, broadcast
        else -> true
    }
}

private fun isPublicIpv6(address: ByteArray): Boolean {
    val a = address.unsigned(0)
    val b = address.unsigned(1)
    return when {
        // ::ffff:a.b.c.d (IPv4-mapped)
        address.allZero(0, 10) && address.unsigned(10) == 0xFF && address.unsigned(11) == 0xFF ->
            isPublicIpv4(address, 12)
        // ::, ::1 and the IPv4-compatible ::a.b.c.d
        address.allZero(0, 12) -> false
        // 64:ff9b::a.b.c.d (NAT64)
        a == 0x00 && b == 0x64 && address.unsigned(2) == 0xFF && address.unsigned(3) == 0x9B && address.allZero(4, 12) ->
            isPublicIpv4(address, 12)
        // 2002:aabb:ccdd::/48 (6to4)
        a == 0x20 && b == 0x02 -> isPublicIpv4(address, 2)
        a == 0xFF -> false // multicast
        a == 0xFE && (b and 0xC0) == 0x80 -> false // link-local
        a == 0xFE && (b and 0xC0) == 0xC0 -> false // site-local
        (a and 0xFE) == 0xFC -> false // unique local
        else -> true
    }
}

/**
 * Reads a host written as a number the way the system resolver does (inet_aton): one to four
 * parts, each decimal, hexadecimal (0x) or octal (leading 0), the last part filling the remaining
 * bytes, as in 127.1, 2130706433 or 0x7f.0.0.1. Returns null for anything else, including host names.
 */
internal fun parseNumericIpv4Host(host: String): ByteArray? {
    val parts = host.split('.')
    if (parts.isEmpty() || parts.size > 4) return null
    val values = parts.map { part ->
        val lower = part.lowercase()
        val parsed = when {
            lower.isEmpty() -> null
            lower.startsWith("0x") -> lower.drop(2).let { if (it.isEmpty()) 0L else it.toLongOrNull(16) }
            lower.length > 1 && lower.startsWith("0") -> lower.drop(1).toLongOrNull(8)
            else -> lower.toLongOrNull(10)
        }
        if (parsed == null || parsed < 0) return null
        parsed
    }
    val last = values.last()
    val leading = values.dropLast(1)
    if (leading.any { it > 0xFF }) return null
    val lastBytes = 4 - leading.size
    if (last >= (1L shl (8 * lastBytes))) return null
    val out = ByteArray(4)
    leading.forEachIndexed { index, value -> out[index] = value.toByte() }
    for (i in 0 until lastBytes) {
        out[3 - i] = (last shr (8 * i)).toByte()
    }
    return out
}
