// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

import java.net.URI
import java.net.URLDecoder
import java.util.UUID
import kotlinx.serialization.json.*

/** Secrets are deliberately excluded from toString(). Keep original link for lossless import. */
class ProxyProfile(val protocol: ProxyProtocol, val name: String, val host: String,
    val port: Int, val credential: String, val options: Map<String, String>, val original: String) {
    override fun toString() = "ProxyProfile(${protocol.name})"
}
class InvalidLink : IllegalArgumentException("Invalid or unsupported proxy link")

object LinkParser {
    const val MAX_LINK = 16384
    fun parse(input: String): ProxyProfile = try {
        val raw = input.trim().also { require(it.length in 1..MAX_LINK) }
        val scheme = raw.substringBefore("://")
        val protocol = ProxyProtocol.fromScheme(scheme) ?: throw InvalidLink()
        require(raw.contains("://"))
        val rest = raw.substringAfter("://")
        when (protocol) {
            ProxyProtocol.VMESS -> if ('@' !in rest.substringBefore('#')) vmess(raw, rest) else uri(raw, rest, protocol)
            ProxyProtocol.SHADOWSOCKS -> shadowsocks(raw, rest)
            else -> uri(raw, rest, protocol)
        }
    } catch (e: Exception) { throw InvalidLink() }

    private fun decoded(s: String) = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    private fun options(query: String?): Map<String,String> = query.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
        decoded(it.substringBefore('=')) to decoded(it.substringAfter('=', ""))
    }
    private fun label(s: String?, host: String) = s?.filterNot { it.isISOControl() }?.take(160)?.ifBlank { host } ?: host
    private fun make(p: ProxyProtocol, n: String?, h: String, port: Int, secret: String, opts: Map<String,String>, raw: String): ProxyProfile {
        val host = h.removePrefix("[").removeSuffix("]")
        require(host.isNotBlank() && host.length <= 253 && host.none { it.isWhitespace() || it.isISOControl() || it in "/?#@" })
        require(port in 1..65535 && secret.isNotBlank() && secret.none { it.isISOControl() })
        if (p == ProxyProtocol.VLESS || p == ProxyProtocol.VMESS) {
            require(UUID.fromString(secret).toString().equals(secret, true))
        }
        return ProxyProfile(p, label(n, host), host, port, secret, opts, raw)
    }
    private fun uri(raw: String, rest: String, p: ProxyProtocol): ProxyProfile {
        // Encode literal spaces in display labels only; reject malformed authority.
        val u = URI("proxy://" + rest.substringBefore('#'))
        require(u.rawPath.isNullOrEmpty() || u.rawPath == "/")
        val host = u.host ?: throw InvalidLink()
        val port = if (u.port == -1 && p == ProxyProtocol.HYSTERIA2) 443 else u.port
        val secret = decoded(u.rawUserInfo ?: throw InvalidLink())
        return make(p, rest.substringAfter('#', "").let(::decoded), host, port, secret, options(u.rawQuery), raw)
    }
    private fun vmess(raw: String, rest: String): ProxyProfile {
        val json = Json.parseToJsonElement(Base64Text.decode(rest.substringBefore('#'))).jsonObject
        fun field(k: String) = (json[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val opts = json.mapNotNull { (k,v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap() - setOf("id", "ps", "add", "port")
        val name = rest.substringAfter('#', "").let(::decoded).ifBlank { field("ps") }
        return make(ProxyProtocol.VMESS, name, field("add"), field("port").toInt(), field("id"), opts, raw)
    }
    private fun shadowsocks(raw: String, rest: String): ProxyProfile {
        val body = rest.substringBefore('#')
        val authority = body.substringBefore('?').removeSuffix("/")
        val legacy = '@' !in authority
        val plain = if (legacy) Base64Text.decode(authority) else authority
        val user = plain.substringBeforeLast('@', "")
        require(user.isNotEmpty())
        val endpoint = URI("proxy://" + plain.substringAfterLast('@'))
        val credentials = if (legacy) user else if (':' in user) decoded(user.substringBefore(':')) + ":" + decoded(user.substringAfter(':'))
            else Base64Text.decode(decoded(user))
        val method = credentials.substringBefore(':')
        val password = credentials.substringAfter(':', "")
        require(method.matches(Regex("[A-Za-z0-9_-]+")))
        return make(ProxyProtocol.SHADOWSOCKS, decoded(rest.substringAfter('#', "")), endpoint.host ?: throw InvalidLink(), endpoint.port, password,
            options(body.substringAfter('?', "")) + ("method" to method), raw)
    }
}
