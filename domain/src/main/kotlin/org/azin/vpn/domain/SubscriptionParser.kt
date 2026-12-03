// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

class SubscriptionContent(val profiles: List<ProxyProfile>, val rejected: Int)
object SubscriptionParser {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_PROFILES = 5000
    fun parse(body: String): SubscriptionContent {
        require(body.length <= MAX_BYTES)
        val clean = body.trim().removePrefix("\uFEFF").trim()
        val text = if (clean.contains("://")) clean else Base64Text.decode(clean).removePrefix("\uFEFF")
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith('#') }.take(MAX_PROFILES + 1).toList()
        require(lines.size <= MAX_PROFILES)
        val parsed = lines.mapNotNull { try { LinkParser.parse(it) } catch (_: InvalidLink) { null } }
        return SubscriptionContent(parsed, lines.size - parsed.size)
    }
}
