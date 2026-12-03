package org.azin.vpn.domain

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class LinkParserTest {
    private val uuid = "a8098c1a-f86e-11da-bd1a-00112444be1e"
    private fun b64(s: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
    @Test fun vlessReality() {
        val p = LinkParser.parse("vless://$uuid@example.org:443?security=reality&pbk=abc&sid=0123&flow=xtls-rprx-vision#%D8%AA%D8%B3%D8%AA")
        assertEquals(ProxyProtocol.VLESS,p.protocol); assertEquals("تست",p.name); assertEquals("abc",p.options["pbk"]); assertEquals(uuid,p.credential)
    }
    @Test fun vmessJson() {
        val json = """{"v":"2","ps":"test","add":"example.org","port":"443","id":"$uuid","net":"ws","path":"/x","tls":"tls"}"""
        val p = LinkParser.parse("vmess://${b64(json)}")
        assertEquals(ProxyProtocol.VMESS,p.protocol); assertEquals("ws",p.options["net"]); assertEquals(443,p.port)
    }
    @Test fun trojanEncodedPasswordAndIpv6() {
        val p = LinkParser.parse("trojan://a%40b+c@[2001:db8::1]:443?type=grpc&serviceName=test")
        assertEquals("a@b+c",p.credential); assertEquals("2001:db8::1",p.host); assertEquals("grpc",p.options["type"])
    }
    @Test fun shadowsocksFormats() {
        val a = LinkParser.parse("ss://${b64("aes-256-gcm:p@ss")}@example.org:443/?plugin=obfs-local%3Bobfs%3Dhttp")
        val b = LinkParser.parse("ss://${b64("aes-256-gcm:p%ss@example.org:443")}")
        val c = LinkParser.parse("ss://2022-blake3-aes-256-gcm:a%2Bb%3D@example.org:443")
        assertEquals("p@ss",a.credential); assertEquals("p%ss",b.credential); assertEquals("a+b=",c.credential)
        assertEquals("aes-256-gcm",a.options["method"]); assertEquals("obfs-local;obfs=http",a.options["plugin"])
    }
    @Test fun hysteriaAliasAndDefaultPort() {
        val p = LinkParser.parse("hy2://password@example.org?obfs=salamander&obfs-password=test&sni=example.org")
        assertEquals(ProxyProtocol.HYSTERIA2,p.protocol); assertEquals(443,p.port); assertEquals("salamander",p.options["obfs"])
    }
    @Test fun invalidLinksRedactSecrets() {
        listOf("vless://not-a-uuid@example.org:443","trojan://secret@example.org:99999","ss://invalid","http://example.org").forEach {
            try { LinkParser.parse(it); fail("accepted malformed link") } catch(e: InvalidLink) { assertFalse(e.message.orEmpty().contains("secret")) }
        }
    }
    @Test fun plainAndEncodedSubscription() {
        val text = "vless://$uuid@example.org:443\n# comment\ntrojan://secret@example.org:443\ninvalid"
        for (body in listOf(text,b64(text))) {
            val result = SubscriptionParser.parse(body); assertEquals(2,result.profiles.size); assertEquals(1,result.rejected)
        }
    }
    @Test fun usageAndOverflow() {
        assertEquals(70L,SubscriptionUsage.parse("upload=10; download=20; total=100; expire=1900000000").remaining)
        assertEquals(0L,SubscriptionUsage(Long.MAX_VALUE,Long.MAX_VALUE,Long.MAX_VALUE,null).remaining)
        assertNull(SubscriptionUsage.parse("total=0; upload=-1").remaining)
    }
}
