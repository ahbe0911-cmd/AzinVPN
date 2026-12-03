// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

/** Parses bounded DNS TXT observations, not proof of leak-free DNS. */
object DnsObservation {
    fun parseTxt(data: ByteArray, id: Int): String? {
        fun u8(p: Int) = data[p].toInt() and 255
        fun u16(p: Int) = (u8(p) shl 8) or u8(p + 1)
        fun skipName(start: Int): Int {
            var p = start
            while (true) { val n = u8(p++); if (n == 0) return p; if (n and 0xc0 == 0xc0) { require(p < data.size); return p + 1 }; require(n <= 63); p += n; require(p < data.size) }
        }
        return runCatching {
            require(data.size >= 12 && u16(0) == id && u16(2) and 0x8000 != 0 && u16(2) and 0x020f == 0 && u16(4) == 1)
            var p = skipName(12) + 4
            val answers = mutableListOf<String>()
            repeat(u16(6).coerceAtMost(128)) {
                p = skipName(p); val type = u16(p); val cls = u16(p + 2); val len = u16(p + 8); p += 10
                val end = p + len; require(end <= data.size)
                if (type == 16 && cls == 1) while (p < end) {
                    val n = u8(p++); require(p + n <= end)
                    val txt = String(data, p, n, Charsets.US_ASCII); p += n
                    // Only display numeric IP observations; no arbitrary server text.
                    if (txt.matches(Regex("[0-9a-fA-F:.]{3,45}"))) answers.add(txt)
                }
                p = end
            }
            answers.distinct().take(6).joinToString(", ").ifBlank { null }
        }.getOrNull()
    }
}
