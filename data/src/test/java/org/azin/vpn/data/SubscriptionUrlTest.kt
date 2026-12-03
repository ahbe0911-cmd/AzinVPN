package org.azin.vpn.data
import org.junit.Assert.*
import org.junit.Test
class SubscriptionUrlTest {
    @Test fun acceptsHttps() { assertEquals("https://example.org/sub?token=test",SubscriptionClient().validatedUrl("https://example.org/sub?token=test")) }
    @Test fun rejectsUnsafeForms() {
        for (url in listOf("http://example.org/sub","file:///etc/passwd","https://user:password@example.org","https://example.org/#token")) {
            try { SubscriptionClient().validatedUrl(url); fail("accepted unsafe form") } catch (_: SubscriptionFailure) { }
        }
    }
}
