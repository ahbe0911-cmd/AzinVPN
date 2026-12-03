// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** API 24-compatible RFC 4648 decoder (standard and URL-safe alphabets). */
object Base64Text {
    fun decode(value: String): String {
        val s = value.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
        val clean = s.trimEnd('=')
        require(s.length - clean.length <= 2 && clean.length % 4 != 1)
        if (s.endsWith('=')) require(s.length % 4 == 0)
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = ByteArrayOutputStream(clean.length * 3 / 4)
        var bits = 0; var acc = 0
        for (c in clean) {
            val x = alphabet.indexOf(c); require(x >= 0)
            acc = (acc shl 6) or x; bits += 6
            if (bits >= 8) { bits -= 8; out.write((acc shr bits) and 255) }
        }
        require(bits == 0 || (acc and ((1 shl bits) - 1)) == 0)
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString()
    }
}

data class SubscriptionUsage(val upload: Long?, val download: Long?, val total: Long?, val expiresEpochSeconds: Long?) {
    val remaining: Long? get() = total?.let { t -> upload?.let { u -> download?.let { d -> (t - minOf(t,u) - minOf(t-minOf(t,u),d)).coerceAtLeast(0) } } }
    companion object {
        fun parse(header: String?): SubscriptionUsage {
            val fields = header.orEmpty().split(';').mapNotNull { part ->
                val k = part.substringBefore('=').trim().lowercase(java.util.Locale.ROOT)
                part.substringAfter('=', "").trim().toLongOrNull()?.takeIf { it >= 0 }?.let { k to it }
            }.toMap()
            return SubscriptionUsage(fields["upload"], fields["download"], fields["total"]?.takeIf { it > 0 }, fields["expire"]?.takeIf { it > 0 })
        }
    }
}
