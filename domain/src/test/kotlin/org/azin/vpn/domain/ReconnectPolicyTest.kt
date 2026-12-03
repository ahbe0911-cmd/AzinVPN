package org.azin.vpn.domain

import org.junit.Assert.*
import org.junit.Test

class ReconnectPolicyTest {
    @Test fun exponentialAndBounded() {
        assertEquals(listOf(2000L,4000L,8000L,16000L,32000L,32000L), (0..5).map(ReconnectPolicy::delayMillis))
        assertEquals(32000L, ReconnectPolicy.delayMillis(Int.MAX_VALUE))
    }
    @Test(expected = IllegalArgumentException::class) fun negativeRejected() { ReconnectPolicy.delayMillis(-1) }
}
