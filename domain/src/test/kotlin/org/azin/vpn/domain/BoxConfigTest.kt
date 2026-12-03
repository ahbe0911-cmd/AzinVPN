package org.azin.vpn.domain
import kotlinx.serialization.json.*
import org.junit.Test
import org.junit.Assert.*

class BoxConfigTest {
    private val vless = "vless://11111111-2222-4333-8444-555555555555@example.org:443?security=tls&type=ws&path=%2Fws&sni=example.org#Test"
    private fun config(mode: RoutingMode = RoutingMode.IRAN_BYPASS, lan: Boolean = true) = Json.parseToJsonElement(
        BoxConfig.create(LinkParser.parse(vless), RoutingDefaults(mode = mode, bypassLan = lan), "192.168.1.1", "/tmp/rules.db", 15432, "test", "secret")
    ).jsonObject
    @Test fun defaultIranPolicy() {
        val root = config(); val route = root.getValue("route").jsonObject; val dns = root.getValue("dns").jsonObject
        assertEquals("proxy", route.getValue("final").jsonPrimitive.content)
        assertEquals("remote", dns.getValue("final").jsonPrimitive.content)
        val sets = route.getValue("rule_set").jsonArray.map { it.jsonObject }
        assertEquals(setOf("geosite-ir", "geoip-ir"), sets.map { it.getValue("tag").jsonPrimitive.content }.toSet())
        assertTrue(sets.all { it.getValue("download_detour").jsonPrimitive.content == "proxy" })
        val rules = route.getValue("rules").jsonArray
        assertEquals("hijack-dns", rules[2].jsonObject.getValue("action").jsonPrimitive.content)
        assertTrue(rules.any { it.jsonObject["domain_suffix"]?.jsonArray?.any { d -> d.jsonPrimitive.content == ".ir" } == true && it.jsonObject["outbound"]?.jsonPrimitive?.content == "direct" })
        assertEquals("proxy", dns.getValue("servers").jsonArray[1].jsonObject.getValue("detour").jsonPrimitive.content)
    }
    @Test fun probeOnlyCannotEstablishTunnelOrDirectTraffic() {
        val root = Json.parseToJsonElement(BoxConfig.probeOnly(LinkParser.parse(vless), RoutingDefaults(), "192.168.1.1", 15432, "test", "secret")).jsonObject
        val inbound = root.getValue("inbounds").jsonArray.single().jsonObject
        assertEquals("mixed", inbound.getValue("type").jsonPrimitive.content)
        assertEquals("127.0.0.1", inbound.getValue("listen").jsonPrimitive.content)
        assertTrue(inbound.getValue("users").jsonArray.isNotEmpty())
        val route = root.getValue("route").jsonObject
        assertEquals("proxy", route.getValue("final").jsonPrimitive.content)
        assertTrue(route.getValue("rule_set").jsonArray.isEmpty())
        assertFalse(root.containsKey("experimental"))
    }
    @Test fun globalNoLan() {
        val root = config(RoutingMode.GLOBAL, false); val route = root.getValue("route").jsonObject
        assertTrue(route.getValue("rule_set").jsonArray.isEmpty())
        assertFalse(route.getValue("rules").jsonArray.any { it.jsonObject["outbound"]?.jsonPrimitive?.content == "direct" })
        assertTrue(root.getValue("dns").jsonObject.getValue("rules").jsonArray.isEmpty())
    }
    @Test fun selectedDnsAndTlsFragment() {
        val root = Json.parseToJsonElement(BoxConfig.create(LinkParser.parse(vless), RoutingDefaults(remoteDns = RemoteDns.QUAD9, tlsFragment = TlsFragment.RECORD), "192.168.1.1", "/tmp/cache", 15432, "test", "secret")).jsonObject
        val dns = root.getValue("dns").jsonObject.getValue("servers").jsonArray[1].jsonObject
        assertEquals("9.9.9.9", dns.getValue("server").jsonPrimitive.content)
        assertEquals("proxy", dns.getValue("detour").jsonPrimitive.content)
        assertTrue(root.getValue("outbounds").jsonArray[0].jsonObject.getValue("tls").jsonObject.getValue("record_fragment").jsonPrimitive.boolean)
    }
    @Test fun noFragmentForReality() {
        val p = LinkParser.parse(vless.replace("security=tls", "security=reality&pbk=example-key&sid=1234&fp=chrome"))
        val tls = BoxConfig.outbound(p, TlsFragment.TCP).getValue("tls").jsonObject
        assertFalse(tls.containsKey("fragment"))
    }
    @Test fun supportedProfiles() {
        val links = listOf(vless, "vmess://11111111-2222-4333-8444-555555555555@example.org:443?security=tls&type=grpc&serviceName=test", "trojan://test@example.org:443?security=tls", "ss://aes-128-gcm:secret@example.org:8388", "hysteria2://secret@example.org:443?sni=example.org&obfs=salamander&obfs-password=test")
        val types = links.map { BoxConfig.outbound(LinkParser.parse(it)).getValue("type").jsonPrimitive.content }
        assertEquals(listOf("vless", "vmess", "trojan", "shadowsocks", "hysteria2"), types)
    }
    @Test fun realityAndStrictTls() {
        val p = LinkParser.parse(vless.replace("security=tls", "security=reality&pbk=example-key&sid=1234&fp=chrome"))
        val tls = BoxConfig.outbound(p).getValue("tls").jsonObject
        assertEquals(false, tls.getValue("insecure").jsonPrimitive.boolean)
        assertEquals("example-key", tls.getValue("reality").jsonObject.getValue("public_key").jsonPrimitive.content)
    }
    @Test(expected = IllegalArgumentException::class) fun insecureRejected() { BoxConfig.outbound(LinkParser.parse("trojan://secret@example.org:443?allowInsecure=1")) }
}
