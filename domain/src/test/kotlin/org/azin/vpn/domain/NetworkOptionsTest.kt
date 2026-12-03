package org.azin.vpn.domain
import org.junit.Test
import org.junit.Assert.*
class NetworkOptionsTest {
    @Test fun exclusions() {
        val catalog = setOf("com.bank.app", "org.azin.vpn")
        val custom = setOf("com.other.app", "bad package", "org.azin.vpn")
        assertEquals(setOf("com.bank.app", "com.other.app"), PackagePolicy.exclusions(true, catalog, custom, "org.azin.vpn"))
        assertEquals(setOf("com.other.app"), PackagePolicy.exclusions(false, catalog, custom, "org.azin.vpn"))
    }
    @Test fun versionComparison() {
        assertEquals(true, ReleaseVersion.newer("v0.10.0", "0.9.9"))
        assertEquals(false, ReleaseVersion.newer("0.5.0", "0.5.0"))
        assertEquals(false, ReleaseVersion.newer("0.4.99", "0.5.0"))
        assertNull(ReleaseVersion.newer("v1.0.0-beta", "0.5.0"))
        assertTrue(ReleaseVersion.validRepository("example/azin-vpn"))
        assertFalse(ReleaseVersion.validRepository("example/.."))
        assertFalse(ReleaseVersion.validRepository("example/repo?x=y"))
    }
}
