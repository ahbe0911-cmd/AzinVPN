// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.domain

object ReconnectPolicy {
    /** Bounded retries without unbounded network/battery churn. */
    fun delayMillis(attempt: Int): Long {
        require(attempt >= 0)
        return 2_000L shl attempt.coerceAtMost(4)
    }
}
