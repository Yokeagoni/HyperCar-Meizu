package io.github.hypercar.bluetooth

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiscoveryWindowPolicyTest {
    private val ready = JiuyinDiscoveryWindowPolicy.Snapshot(
        ready = true, listenerRevision = "1:1:1:1:1", bondState = 10,
        aclConnected = null, aclCycle = null, scanMode = 21, discovering = false,
    )
    private fun evaluate(
        policy: JiuyinDiscoveryWindowPolicy, now: Long,
        snapshot: JiuyinDiscoveryWindowPolicy.Snapshot? = ready,
        prepared: Boolean = snapshot?.ready == true,
        leaseOpen: Boolean = false, route: Boolean = true,
    ) = policy.evaluate(now, snapshot, prepared, leaseOpen, route)

    @Test fun observedSystemDiscoverabilityDoesNotConsumeRequest() {
        val p = JiuyinDiscoveryWindowPolicy()
        val existing = ready.copy(scanMode = 23)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.OBSERVE_SYSTEM_WINDOW, evaluate(p, 0, existing).state)
        assertEquals(0, evaluate(p, 500, existing).requests)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 30_000).state)
        p.consume(30_000)
        assertEquals(1, evaluate(p, 70_000).requests)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 70_000).state)
    }

    @Test fun captured665SequenceReevaluatesBondAclAndListenerRecoveryWithoutTakingSystemWindow() {
        val p = JiuyinDiscoveryWindowPolicy()
        val existing = ready.copy(scanMode = 23)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.OBSERVE_SYSTEM_WINDOW, evaluate(p, 0, existing).state)
        val paired = existing.copy(bondState = 12, aclConnected = true, aclCycle = 0)
        val a = evaluate(p, 210_000, paired)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.OBSERVE_SYSTEM_WINDOW, a.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.ACL_CONNECTED, a.trigger)
        assertEquals(0, a.requests)
        evaluate(p, 700_000, paired.copy(aclConnected = false))
        evaluate(p, 800_000, paired.copy(ready = false, scanMode = 20, aclConnected = false))
        val recovered = paired.copy(listenerRevision = "1:1:2:1:1", aclConnected = false)
        val b = evaluate(p, 830_000, recovered)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.OBSERVE_SYSTEM_WINDOW, b.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.LISTENER_RECOVERED, b.trigger)
        assertEquals(0, b.requests)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST,
            evaluate(p, 831_000, recovered.copy(scanMode = 21)).state)
    }

    @Test fun firstAclCanArriveBeforeBondCompletion() {
        val p = JiuyinDiscoveryWindowPolicy()
        evaluate(p, 0)
        p.consume(0)
        val bonding = ready.copy(bondState = 11, aclConnected = true, aclCycle = 0)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_PAIRING, evaluate(p, 10_000, bonding).state)
        val bonded = bonding.copy(bondState = 12)
        val d = evaluate(p, 11_000, bonded)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, d.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.BOND_COMPLETED, d.trigger)
        p.consume(11_000)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 50_000, bonded).state)
    }

    @Test fun listenerRegistrationRevisionDetectsRecoveryBetweenPolls() {
        val p = JiuyinDiscoveryWindowPolicy()
        evaluate(p, 0)
        p.consume(0)
        val changed = ready.copy(listenerRevision = "1:1:2:1:1")
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.LISTENER_RECOVERED, evaluate(p, 10_000, changed).trigger)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 10_000, changed).state)
    }

    @Test fun aclCycleDetectsReconnectBetweenPollsButDuplicateStateDoesNotRearm() {
        val p = JiuyinDiscoveryWindowPolicy()
        val up = ready.copy(bondState = 12, aclConnected = true, aclCycle = 0)
        evaluate(p, 0, up)
        p.consume(0)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 40_000, up).state)
        val reconnected = up.copy(aclCycle = 1)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.ACL_CONNECTED, evaluate(p, 50_000, reconnected).trigger)
        p.consume(50_000)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 90_000, reconnected).state)
    }

    @Test fun noLeaseWithoutAllServicesAndNoUnknownAdapterState() {
        val p = JiuyinDiscoveryWindowPolicy()
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_LISTENER, evaluate(p, 0, ready.copy(ready = false)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_ADAPTER, evaluate(p, 1, ready.copy(scanMode = null)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_ADAPTER, evaluate(p, 2, ready.copy(bondState = null)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_ADAPTER, evaluate(p, 3, ready.copy(discovering = null)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_ADAPTER, evaluate(p, 4, ready.copy(scanMode = 20)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_INQUIRY, evaluate(p, 5, ready.copy(discovering = true)).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_AUTHORIZATION, evaluate(p, 6, route = false).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 7).state)
    }

    @Test fun cooldownAndBudgetApplyAcrossGenuineEvents() {
        val p = JiuyinDiscoveryWindowPolicy()
        evaluate(p, 0)
        p.consume(0)
        val bond = ready.copy(bondState = 12)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_COOLDOWN, evaluate(p, 100, bond).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 5_000, bond).state)
        p.consume(5_000)
        val up = bond.copy(aclConnected = true, aclCycle = 0)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 10_000, up).state)
        p.consume(10_000)
        val recovered = up.copy(listenerRevision = "1:1:2:1:1")
        assertEquals(JiuyinDiscoveryWindowPolicy.State.BUDGET_EXHAUSTED, evaluate(p, 50_000, recovered).state)
        assertEquals(3, evaluate(p, 100_000, recovered).requests)
    }

    @Test fun noOverlapWithExistingOwnedWindowOrSuppressedManualHandoff() {
        val p = JiuyinDiscoveryWindowPolicy(suppressInitial = true)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_OWNED_WINDOW, evaluate(p, 0, leaseOpen = true).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 31_000).state)
        val bonded = ready.copy(bondState = 12)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_OWNED_WINDOW, evaluate(p, 40_000, bonded, leaseOpen = true).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST, evaluate(p, 60_000, bonded).state)
    }

    @Test fun stalePendingEdgeExpiresAndScopeLossClearsIt() {
        val p = JiuyinDiscoveryWindowPolicy()
        evaluate(p, 0, ready.copy(scanMode = 23))
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 120_000).state)
        val bonded = ready.copy(bondState = 12, scanMode = 23)
        evaluate(p, 121_000, bonded)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.NO_SCOPE, evaluate(p, 122_000, null).state)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, evaluate(p, 123_000, bonded.copy(scanMode = 21)).state)
    }

    @Test fun snapshotStartAndMaintainChecksKeepTheActualSystemState() {
        assertTrue(ready.mayOpen())
        assertFalse(ready.copy(scanMode = 23).mayOpen())
        assertFalse(ready.copy(bondState = 11).mayOpen())
        assertFalse(ready.copy(discovering = true).mayOpen())
        assertFalse(ready.copy(ready = false).mayOpen())
        assertTrue(ready.copy(scanMode = 23).mayMaintain())
        assertFalse(ready.copy(scanMode = 21).mayMaintain())
        assertFalse(ready.copy(scanMode = 23, ready = false).mayMaintain())
    }

    @Test fun hfpEdgeIsBoundedAndRecognitionTimeoutIsIndependentOfScanMode() {
        val p = JiuyinDiscoveryWindowPolicy()
        val up = ready.copy(bondState = 12, aclConnected = true, aclCycle = 0, scanMode = 23)
        evaluate(p, 0, up)
        val hfp = up.copy(hfpConnectedAt = 1_000)
        val d = evaluate(p, 1_000, hfp)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.HFP_CONNECTED, d.trigger)
        assertEquals(JiuyinDiscoveryWindowPolicy.Recognition.HFP_RECENT, d.recognition)
        val blocked = evaluate(p, 11_000, hfp)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.OBSERVE_SYSTEM_WINDOW, blocked.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Recognition.HFP_WITHOUT_SESSION, blocked.recognition)
        assertEquals(0, blocked.requests)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.REQUEST,
            evaluate(p, 12_000, hfp.copy(scanMode = 21)).state)
        p.consume(12_000)
        evaluate(p, 13_000, up.copy(scanMode = 21))
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE,
            evaluate(p, 14_000, hfp.copy(scanMode = 21, hfpConnectedAt = 14_000)).state)
    }

    @Test fun staleAclAndHfpEdgesCannotStartAWindowAfterDisconnect() {
        val p = JiuyinDiscoveryWindowPolicy()
        val up = ready.copy(bondState = 12, aclConnected = true, aclCycle = 0, scanMode = 23,
            hfpConnectedAt = 1_000)
        evaluate(p, 1_000, up)
        val down = up.copy(aclConnected = false, scanMode = 21)
        val d = evaluate(p, 2_000, down)
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, d.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Recognition.WAIT_TARGET_ACL, d.recognition)
        val next = up.copy(aclCycle = 1, scanMode = 21, hfpConnectedAt = 3_000)
        assertEquals(JiuyinDiscoveryWindowPolicy.Trigger.HFP_CONNECTED, evaluate(p, 3_000, next).trigger)
    }

    @Test fun unobservedOrOldHfpDoesNotCountAsPeerRecognition() {
        val p = JiuyinDiscoveryWindowPolicy(suppressInitial = true)
        val up = ready.copy(bondState = 12, aclConnected = true, aclCycle = 0)
        assertEquals(JiuyinDiscoveryWindowPolicy.Recognition.WAIT_HFP, evaluate(p, 0, up).recognition)
        val d = evaluate(p, 125_000, up.copy(hfpConnectedAt = 1_000))
        assertEquals(JiuyinDiscoveryWindowPolicy.State.WAIT_NEW_EDGE, d.state)
        assertEquals(JiuyinDiscoveryWindowPolicy.Recognition.HFP_WITHOUT_SESSION, d.recognition)
    }
}
