package io.github.hypercar.iap2

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiscoveryPolicyTest {
    private val target = "00:88:21:04:58:04"
    private fun JiuyinDiscoveryPolicy.step(now: Long, ticket: Long = 1, peer: String? = target,
        listening: Boolean = true, bonded: Boolean = true, discovering: Boolean = false,
        edge: Long? = null, acl: JiuyinAclCycle? = null) = next(now, ticket, peer, listening, bonded, discovering, edge, acl)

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
    @Test fun exactCandidateUuidClassificationDoesNotTreatOtherServicesAsIap2() {
        val iphone = JiuyinDiscoveryPolicy.IPHONE_UUID
        val standard = JiuyinDiscoveryPolicy.STANDARD_UUID
        assertEquals("unknown", JiuyinDiscoveryPolicy.classify(null))
        assertEquals("absent", JiuyinDiscoveryPolicy.classify(emptySet()))
        assertEquals("absent", JiuyinDiscoveryPolicy.classify(setOf("4de17a00-52cb-11e6-bdf4-0800200c9a66")))
        assertEquals("iphone_present", JiuyinDiscoveryPolicy.classify(setOf(iphone.uppercase())))
        assertEquals("present", JiuyinDiscoveryPolicy.classify(setOf(standard)))
        assertEquals("both_present", JiuyinDiscoveryPolicy.classify(setOf(iphone, standard)))
    }

    @Test fun standardFirstThenOneCandidatePerTicketAndTarget() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        assertEquals(JiuyinDiscoveryPolicy.Path.STANDARD, p.choosePath("both_present", true))
        p.noteDial(JiuyinDiscoveryPolicy.Path.STANDARD)
        assertEquals(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT, p.choosePath("both_present", true))
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        assertNull(p.choosePath("iphone_present", true))
        assertEquals(JiuyinDiscoveryPolicy.Path.STANDARD, p.choosePath("both_present", true))
        assertNull(p.choosePath("both_present", false))
        p.step(200_000, ticket = 2)
        assertEquals(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT, p.choosePath("iphone_present", true))
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        p.step(210_000, ticket = 2, peer = "11:22:33:44:55:66")
        assertEquals(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT, p.choosePath("iphone_present", true))
    }

    @Test fun candidateCanBeSelectedOnlyFromPositiveCurrentResult() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        for (result in listOf("absent", "unknown", "timeout", "cancelled", "not-started", "cached")) {
            assertNull(p.choosePath(result, true))
        }
        assertNull(p.choosePath("iphone_present", false))
        assertEquals(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT, p.choosePath("iphone_present", true))
    }

    @Test fun rebootRearmsExactlyOneCandidateWithFreshSdpAndQuietWindow() {
        val p = JiuyinDiscoveryPolicy()
        val up = JiuyinAclCycle.observe(null, target, true, 0)
        p.step(0, acl = up)
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(90_000, acl = up))
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        val down = JiuyinAclCycle.observe(up, target, false, 100_000)
        assertEquals(JiuyinDiscoveryPolicy.State.WAIT_ACL, p.step(110_000, acl = down))
        val again = JiuyinAclCycle.observe(down, target, true, 120_000)
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(120_000, edge = 120_000, acl = again))
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(209_999, acl = again))
        assertEquals(JiuyinDiscoveryPolicy.State.PROBE, p.step(210_000, acl = again))
        assertNull(p.choosePath("timeout", true))
        assertNull(p.choosePath("iphone_present", false))
        assertEquals(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT, p.choosePath("iphone_present", true))
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        assertEquals(2, p.candidateAttempts)
        assertTrue(p.candidateBudgetExhausted)
        val third = JiuyinAclCycle.observe(JiuyinAclCycle.observe(again, target, false, 220_000), target, true, 230_000)
        p.step(230_000, acl = third)
        p.step(320_000, acl = third)
        assertNull(p.choosePath("iphone_present", true))
        assertEquals(JiuyinDiscoveryPolicy.Path.STANDARD, p.choosePath("present", true))
    }

    @Test fun duplicateAclAndProfileEdgesDoNotRearm() {
        val p = JiuyinDiscoveryPolicy()
        val up = JiuyinAclCycle.observe(null, target, true, 0)
        p.step(0, acl = up)
        p.step(90_000, acl = up)
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        val duplicate = JiuyinAclCycle.observe(up, target, true, 100_000)
        assertEquals(up.cycle, duplicate.cycle)
        assertEquals(JiuyinDiscoveryPolicy.State.PASSIVE_WINDOW, p.step(100_000, edge = 100_000, acl = duplicate))
        p.step(190_000, acl = duplicate)
        assertNull(p.choosePath("iphone_present", true))
    }

    @Test fun disconnectAndReconnectInvalidateOldSdpEvenIfLoopMissesDownEdge() {
        val up = JiuyinAclCycle.observe(null, target, true, 0)
        val down = JiuyinAclCycle.observe(up, target, false, 100)
        val again = JiuyinAclCycle.observe(down, target, true, 200)
        assertFalse(JiuyinAclCycle.stillCurrent(up, down))
        assertFalse(JiuyinAclCycle.stillCurrent(up, again))
        assertTrue(JiuyinAclCycle.stillCurrent(again, JiuyinAclCycle.observe(again, target, true, 300)))
        assertEquals(again, JiuyinAclCycle.observe(again, target, false, 150))
        assertTrue(JiuyinAclCycle.stillCurrent(null, up))
        assertFalse(JiuyinAclCycle.stillCurrent(null, again))
        assertFalse(JiuyinAclCycle.stillCurrent(null, down))
    }

    @Test fun firstObservedAclUpIsNotProofOfReboot() {
        val p = JiuyinDiscoveryPolicy()
        p.step(0)
        p.step(90_000)
        p.noteDial(JiuyinDiscoveryPolicy.Path.IPHONE_EXPERIMENT)
        val first = JiuyinAclCycle.observe(null, target, true, 100_000)
        p.step(100_000, acl = first, edge = 100_000)
        p.step(190_000, acl = first)
        assertNull(p.choosePath("iphone_present", true))
        assertEquals(1, p.candidateAttempts)
        p.step(200_000, ticket = 2, acl = first)
        assertEquals(0, p.candidateAttempts)
    }
}
