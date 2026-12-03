// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

enum class ProxyProtocol(val scheme: String) {
    VLESS("vless"), VMESS("vmess"), TROJAN("trojan"),
    SHADOWSOCKS("ss"), HYSTERIA2("hysteria2");

    companion object {
        fun fromScheme(scheme: String): ProxyProtocol? = when {
            scheme.equals("hy2", ignoreCase = true) -> HYSTERIA2
            else -> entries.firstOrNull { it.scheme.equals(scheme, ignoreCase = true) }
        }
    }
}

enum class RoutingMode { IRAN_BYPASS, GLOBAL }

/** Policy preferences only: enforcement belongs to the tunnel layer. */
data class RoutingDefaults(
    val mode: RoutingMode = RoutingMode.IRAN_BYPASS,
    val bypassIranianApps: Boolean = true,
    val bypassLan: Boolean = true,
    val foreignDnsThroughProxy: Boolean = true,
    val blockForeignFallbackToDirect: Boolean = true,
    val remoteDns: RemoteDns = RemoteDns.CLOUDFLARE,
    val tlsFragment: TlsFragment = TlsFragment.OFF,
) {
    val iranRuleSetTags: Set<String>
        get() = if (mode == RoutingMode.IRAN_BYPASS) setOf("geosite-ir", "geoip-ir") else emptySet()
}
