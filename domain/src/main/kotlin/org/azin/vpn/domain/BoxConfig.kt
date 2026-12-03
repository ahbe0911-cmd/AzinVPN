// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

import kotlinx.serialization.json.*

/** sing-box 1.12 schema. Credentials only exist in memory. */
object BoxConfig {
    private fun obj(vararg pairs: Pair<String, JsonElement>) = JsonObject(mapOf(*pairs))
    private fun s(v: String) = JsonPrimitive(v)
    private fun n(v: Int) = JsonPrimitive(v)
    private fun b(v: Boolean) = JsonPrimitive(v)
    private fun arr(vararg values: String) = JsonArray(values.map(::s))
    private val IR_DOMAINS = arr(".ir", "digikala.com", "melli-bank.com", "baambank.com")
    private const val RULE_BASE = "https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/"
    fun create(profile: ProxyProfile, policy: RoutingDefaults, localDns: String, cachePath: String,
               probePort: Int, probeUser: String, probePassword: String): String {
        require(policy.foreignDnsThroughProxy && policy.blockForeignFallbackToDirect)
        require(probePort in 1024..65535 && probeUser.isNotBlank() && probePassword.isNotBlank())
        require(localDns.matches(Regex("[0-9a-fA-F:.]+")))
        val iran = policy.mode == RoutingMode.IRAN_BYPASS
        val dnsRules = buildList {
            if (iran) {
                add(obj("domain_suffix" to IR_DOMAINS, "action" to s("route"), "server" to s("local")))
                add(obj("rule_set" to arr("geosite-ir"), "action" to s("route"), "server" to s("local")))
            }
        }
        val rules = buildList {
            // Probe always uses proxy, even if the probe destination is otherwise direct.
            add(obj("inbound" to arr("probe"), "action" to s("route"), "outbound" to s("proxy")))
            add(obj("action" to s("sniff")))
            add(obj("protocol" to arr("dns"), "action" to s("hijack-dns")))
            // Explicit plaintext DNS on a nonstandard port may be missed; ordinary port 53 is always intercepted.
            add(obj("port" to JsonArray(listOf(n(53))), "action" to s("hijack-dns")))
            if (iran) {
                add(obj("domain_suffix" to IR_DOMAINS, "outbound" to s("direct")))
                add(obj("rule_set" to arr("geosite-ir"), "outbound" to s("direct")))
            }
            if (policy.bypassLan) add(obj("ip_is_private" to b(true), "outbound" to s("direct")))
            if (iran) add(obj("rule_set" to arr("geoip-ir"), "outbound" to s("direct")))
        }
        val sets = if (iran) JsonArray(listOf("geosite-ir", "geoip-ir").map { tag ->
            obj("type" to s("remote"), "tag" to s(tag), "format" to s("binary"),
                "url" to s("$RULE_BASE$tag.srs"), "download_detour" to s("proxy"), "update_interval" to s("24h"))
        }) else JsonArray(emptyList())
        return obj(
            "log" to obj("disabled" to b(true)),
            "dns" to obj("servers" to JsonArray(listOf(
                obj("type" to s("udp"), "tag" to s("local"), "server" to s(localDns)),
                obj("type" to s("https"), "tag" to s("remote"), "server" to s(policy.remoteDns.address), "path" to s("/dns-query"),
                    "tls" to obj("enabled" to b(true), "server_name" to s(policy.remoteDns.tlsName)), "detour" to s("proxy"))
            )), "rules" to JsonArray(dnsRules), "final" to s("remote"), "independent_cache" to b(true), "reverse_mapping" to b(true)),
            "inbounds" to JsonArray(listOf(
                obj("type" to s("tun"), "tag" to s("tun"), "address" to arr("172.19.0.1/30", "fdfe:dcba:9876::1/126"),
                    "mtu" to n(1400), "auto_route" to b(true), "strict_route" to b(true), "stack" to s("gvisor")),
                obj("type" to s("mixed"), "tag" to s("probe"), "listen" to s("127.0.0.1"), "listen_port" to n(probePort),
                    "users" to JsonArray(listOf(obj("username" to s(probeUser), "password" to s(probePassword)))))
            )),
            "outbounds" to JsonArray(listOf(outbound(profile, policy.tlsFragment), obj("type" to s("direct"), "tag" to s("direct"), "domain_resolver" to s("local")))),
            "route" to obj("rules" to JsonArray(rules), "rule_set" to sets, "final" to s("proxy"),
                "auto_detect_interface" to b(true), "default_domain_resolver" to s("remote")),
            "experimental" to obj("cache_file" to obj("enabled" to b(true), "path" to s(cachePath)))
        ).toString()
    }

    /** Local authenticated HTTP probe only; no TUN and no public listener. */
    fun probeOnly(profile: ProxyProfile, policy: RoutingDefaults, localDns: String,
                  port: Int, user: String, password: String): String {
        val config = Json.parseToJsonElement(create(profile, policy.copy(mode = RoutingMode.GLOBAL, bypassLan = false), localDns, "unused", port, user, password)).jsonObject
        return JsonObject(config.toMutableMap().apply {
            put("inbounds", JsonArray(config.getValue("inbounds").jsonArray.filter { it.jsonObject["tag"]?.jsonPrimitive?.content == "probe" }))
            remove("experimental")
        }).toString()
    }
    fun outbound(p: ProxyProfile, fragment: TlsFragment = TlsFragment.OFF): JsonObject = buildJsonObject {
        val o = p.options
        fun opt(vararg keys: String) = keys.firstNotNullOfOrNull { o[it]?.takeIf(String::isNotBlank) }.orEmpty()
        fun flag(vararg keys: String) = opt(*keys).lowercase() in setOf("1", "true", "yes")
        require(!flag("allowInsecure", "insecure", "skip-cert-verify")) { "Insecure TLS not supported" }
        require(opt("plugin").isEmpty()) { "Shadowsocks plugins not supported" }
        require(opt("packetEncoding", "packet_encoding") in setOf("", "xudp", "packetaddr"))
        put("type", if (p.protocol == ProxyProtocol.SHADOWSOCKS) "shadowsocks" else p.protocol.scheme)
        put("tag", "proxy"); put("server", p.host); put("server_port", p.port)
        // Bootstrap exception: the proxy endpoint must resolve before proxy DNS exists.
        put("domain_resolver", "local")
        when (p.protocol) {
            ProxyProtocol.VLESS -> {
                require(opt("encryption") in setOf("", "none")); put("uuid", p.credential)
                opt("flow").takeIf(String::isNotEmpty)?.let { require(it == "xtls-rprx-vision"); put("flow", it) }
                opt("packetEncoding", "packet_encoding").takeIf(String::isNotEmpty)?.let { put("packet_encoding", it) }
            }
            ProxyProtocol.VMESS -> {
                put("uuid", p.credential); put("security", opt("scy", "cipher").ifBlank { "auto" }); put("alter_id", opt("aid", "alterId").ifBlank { "0" }.toInt())
            }
            ProxyProtocol.TROJAN -> put("password", p.credential)
            ProxyProtocol.SHADOWSOCKS -> { put("method", opt("method").also { require(it.isNotBlank()) }); put("password", p.credential) }
            ProxyProtocol.HYSTERIA2 -> {
                put("password", p.credential)
                opt("obfs").takeIf(String::isNotEmpty)?.let { require(it == "salamander"); putJsonObject("obfs") { put("type", it); put("password", opt("obfs-password", "obfsPassword").also { v -> require(v.isNotBlank()) }) } }
                require(opt("mport", "ports", "pinSHA256").isEmpty()) { "Unsupported Hysteria2 option" }
            }
        }
        if (p.protocol != ProxyProtocol.SHADOWSOCKS) {
            val vmessLegacy = p.protocol == ProxyProtocol.VMESS && o.containsKey("net")
            val security = if (vmessLegacy) opt("tls") else opt("security", "tls")
            require(security in setOf("", "none", "tls", "reality"))
            val tls = security in setOf("tls", "reality") || p.protocol in setOf(ProxyProtocol.TROJAN, ProxyProtocol.HYSTERIA2)
            if (tls) putJsonObject("tls") {
                put("enabled", true); put("server_name", opt("sni", "peer").ifBlank { p.host }); put("insecure", false)
                opt("alpn").takeIf(String::isNotEmpty)?.let { put("alpn", JsonArray(it.split(',').map { v -> s(v.trim()) })) }
                // Only ordinary TLS over TCP, not Reality, QUIC or uTLS.
                val fp = opt("fp", "fingerprint")
                if (security != "reality" && p.protocol != ProxyProtocol.HYSTERIA2 && fp.isBlank()) {
                    when (fragment) {
                        TlsFragment.OFF -> Unit
                        TlsFragment.RECORD -> put("record_fragment", true)
                        TlsFragment.TCP -> put("fragment", true)
                    }
                }
                if (fp.isNotBlank() || security == "reality") putJsonObject("utls") { put("enabled", true); put("fingerprint", fp.ifBlank { "chrome" }) }
                if (security == "reality") putJsonObject("reality") { put("enabled", true); put("public_key", opt("pbk", "publicKey").also { require(it.isNotBlank()) }); put("short_id", opt("sid", "shortId")) }
            }
            val transport = opt("net", "type", "transport").ifBlank { "tcp" }
            require(opt("headerType").let { it.isBlank() || it == "none" })
            if (vmessLegacy) require(opt("type") in setOf("", "none"))
            if (p.protocol == ProxyProtocol.HYSTERIA2) require(transport in setOf("tcp", "udp", "quic"))
            else when (transport) {
                "tcp", "raw" -> Unit
                "ws" -> putJsonObject("transport") { put("type", "ws"); put("path", opt("path").ifBlank { "/" }); opt("host").takeIf(String::isNotBlank)?.let { putJsonObject("headers") { put("Host", it) } } }
                "grpc" -> putJsonObject("transport") { require(opt("mode") in setOf("", "gun")); put("type", "grpc"); put("service_name", opt("serviceName", "service_name", "path")) }
                else -> error("Unsupported transport")
            }
        }
    }
}
