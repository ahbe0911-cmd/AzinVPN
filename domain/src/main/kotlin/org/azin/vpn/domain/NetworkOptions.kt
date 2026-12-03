// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

enum class RemoteDns(val address: String, val tlsName: String) {
    CLOUDFLARE("1.1.1.1", "cloudflare-dns.com"),
    GOOGLE("8.8.8.8", "dns.google"),
    QUAD9("9.9.9.9", "dns.quad9.net")
}

enum class TlsFragment { OFF, RECORD, TCP }

object PackagePolicy {
    fun valid(value: String): Boolean = value.length <= 255 && value.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))
    fun exclusions(enabled: Boolean, iranian: Set<String>, custom: Set<String>, own: String): Set<String> =
        ((if (enabled) iranian else emptySet()) + custom).filter { valid(it) && it != own }.toSet()
}

object ReleaseVersion {
    private fun parse(tag: String): List<Int>? {
        val match = Regex("v?(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})").matchEntire(tag) ?: return null
        return match.groupValues.drop(1).map { it.toInt() }
    }
    fun newer(remote: String, local: String): Boolean? {
        val r = parse(remote) ?: return null
        val l = parse(local) ?: return null
        for (i in 0..2) if (r[i] != l[i]) return r[i] > l[i]
        return false
    }
    fun validRepository(value: String): Boolean = value.length <= 140 && value.matches(Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}")) && value.substringAfter('/') !in setOf(".", "..")
}
