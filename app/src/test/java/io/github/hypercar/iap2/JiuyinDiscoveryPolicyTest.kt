package io.github.hypercar.iap2

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiscoveryPolicyTest {
    private val target = "00:88:21:04:58:04"
    private fun JiuyinDiscoveryPolicy.step(now: Long, ticket: Long = 1, peer: String? = target,
        listening: Boolean = true, bonded: Boolean = true, discovering: Boolean = false,
        edge: Long? = null) = next(now, ticket, peer, listening, bonded, discovering, edge)

    @Test fun firstPairingWaitsForBondAndQuietWindow() {
        val p = JiuyinDiscoveryPolicy()
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_LISTENER, p.step(0, listening = false))
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_BOND, p.step(1_000, bonded = false))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(100_000))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(189_999))
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(190_000))
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_PROBE, p.step(219_999))
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(220_000))
    }

    @Test fun lateManualConnectionRestartsQuietWindowEvenAfterProbe() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(90_000))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(240_000, edge = 240_000))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(329_999, edge = 240_000))
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(330_000, edge = 240_000))
    }

    @Test fun changedTicketTargetOrListenerCannotReuseOldWindow() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(90_000))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(91_000, ticket = 2))
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_BOND, p.step(100_000, ticket = 2, peer = null))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(300_000, ticket = 2))
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_LISTENER, p.step(400_000, ticket = 2, listening = false))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(410_000, ticket = 2))
    }

    @Test fun systemDiscoveryAndNegativeResultsNeverCauseSpeculativeDial() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        assertEquals(JiuyinDiscoveryPolicy.State.SYSTEM_DISCOVERING, p.step(90_000, discovering = true))
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(91_000))
        for (result in listOf("absent", "unknown", "timeout", "cancelled", "not-started", "cached")) {
            assertFalse(JiuyinDiscoveryPolicy.mayDial(result, true))
        }
        assertFalse(JiuyinDiscoveryPolicy.mayDial("present", false))
        assertTrue(JiuyinDiscoveryPolicy.mayDial("present", true))
    }
}
