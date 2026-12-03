package org.azin.vpn.domain

import org.junit.Assert.*
import org.junit.Test

class RoutingDefaultsTest {
    @Test fun iranBypassIsDefault() {
        val policy = RoutingDefaults()
        assertEquals(RoutingMode.IRAN_BYPASS, policy.mode)
        assertTrue(policy.bypassIranianApps)
        assertTrue(policy.bypassLan)
        assertTrue(policy.foreignDnsThroughProxy)
        assertTrue(policy.blockForeignFallbackToDirect)
        assertEquals(setOf("geosite-ir", "geoip-ir"), policy.iranRuleSetTags)
    }
    @Test fun globalModeDisablesCountryRules() {
        assertTrue(RoutingDefaults(mode = RoutingMode.GLOBAL).iranRuleSetTags.isEmpty())
    }
    @Test fun protocolsRecognizeAliasesAndRejectUnknownSchemes() {
        ProxyProtocol.entries.forEach { assertEquals(it, ProxyProtocol.fromScheme(it.scheme)) }
        assertEquals(ProxyProtocol.HYSTERIA2, ProxyProtocol.fromScheme("HY2"))
        assertNull(ProxyProtocol.fromScheme("https"))
    }
}
