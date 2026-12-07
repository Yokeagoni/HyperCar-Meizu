package io.github.hypercar.bluetooth

/**
 * A manual, explicit Jiuyin attempt may re-evaluate discoverability when its own
 * local SDP listeners recover, bonding completes, or the selected peer's ACL
 * connects. The peer's SDP/EIR recognition is not observable here.
 *
 * Do not consume a request for an already discoverable adapter, and do not take
 * ownership of its existing system/user window. A consumed request is bounded
 * even if the shell or foreground confirmation fails. No pairing or dial.
 *
 * All methods are called by the one discoverability watcher coroutine.
 */
internal class JiuyinDiscoveryWindowPolicy(
    private val suppressInitial: Boolean = false,
    private val maxRequests: Int = 3,
    private val cooldownMillis: Long = 5_000L,
    private val eventLifetimeMillis: Long = 120_000L,
) {
    data class Snapshot(
        val ready: Boolean,
        val listenerRevision: String?,
        val bondState: Int?,
        val aclConnected: Boolean?,
        val aclCycle: Long?,
        val scanMode: Int?,
        val discovering: Boolean?,
        val hfpConnectedAt: Long? = null,
    ) {
        fun mayOpen(): Boolean = ready && scanMode == 21 && discovering == false &&
            (bondState == 10 || bondState == 12)
        fun mayMaintain(): Boolean = ready && scanMode == 23
    }

    enum class Trigger { INITIAL_READY, LISTENER_RECOVERED, BOND_COMPLETED, ACL_CONNECTED, HFP_CONNECTED }
    enum class Recognition { WAIT_TARGET_ACL, WAIT_HFP, HFP_RECENT, HFP_WITHOUT_SESSION }
    enum class State {
        NO_SCOPE, WAIT_LISTENER, WAIT_ADAPTER, WAIT_PAIRING, WAIT_INQUIRY,
        OBSERVE_SYSTEM_WINDOW, WAIT_OWNED_WINDOW, WAIT_AUTHORIZATION, WAIT_COOLDOWN,
        WAIT_NEW_EDGE, BUDGET_EXHAUSTED, REQUEST
    }
    data class Decision(val state: State, val trigger: Trigger?, val requests: Int, val recognition: Recognition)

    private var previous: Snapshot? = null
    private var everReady = false
    private var pending: Trigger? = null
    private var pendingAt = 0L
    private var lastRequestAt: Long? = null
    private var requests = 0
    private var hfpRearmedCycle: Long? = null

    private fun queue(trigger: Trigger, now: Long) {
        pending = trigger
        pendingAt = now
    }

    fun evaluate(
        now: Long, snapshot: Snapshot?, prepared: Boolean,
        leaseOpen: Boolean, routeAvailable: Boolean,
    ): Decision {
        val hfpAt = snapshot?.takeIf { it.aclConnected == true }?.hfpConnectedAt?.takeIf { it <= now }
        val recognition = when {
            snapshot?.aclConnected != true -> Recognition.WAIT_TARGET_ACL
            hfpAt == null -> Recognition.WAIT_HFP
            now - hfpAt < 10_000L -> Recognition.HFP_RECENT
            else -> Recognition.HFP_WITHOUT_SESSION
        }
        fun result(state: State) = Decision(state, pending, requests, recognition)
        if (snapshot == null) {
            // Scope loss must never carry an edge into another target.
            previous = null
            pending = null
            return result(State.NO_SCOPE)
        }

        val old = previous
        previous = snapshot
        if (pending != null && now - pendingAt >= eventLifetimeMillis) pending = null
        if (snapshot.ready) {
            if (!everReady) {
                everReady = true
                if (!suppressInitial) queue(Trigger.INITIAL_READY, now)
            } else if (old != null && (!old.ready || old.listenerRevision != snapshot.listenerRevision)) {
                queue(Trigger.LISTENER_RECOVERED, now)
            }
        }
        // Do not treat a first read of an already-bonded peer as a new pairing.
        if (old != null && old.bondState != null && old.bondState != 12 && snapshot.bondState == 12) {
            queue(Trigger.BOND_COMPLETED, now)
        }
        if (old != null && snapshot.aclConnected == true &&
            (old.aclConnected != true || old.aclCycle != snapshot.aclCycle)) {
            // Only a real target ACL observation is supplied by Iap2Bluetooth.
            // An existing ACL on the very first snapshot is covered by initial preparation.
            queue(Trigger.ACL_CONNECTED, now)
        }

        // The HFP connection is separate from CarPlay; it is a useful observed
        // edge, not proof that the peer read manufacturer/model or our SDP.
        // At most once per real ACL cycle, even when HFP repeatedly reconnects.
        if (hfpAt != null && snapshot.aclCycle != null && snapshot.bondState == 12 &&
            hfpRearmedCycle != snapshot.aclCycle && now - hfpAt in 0L until eventLifetimeMillis) {
            hfpRearmedCycle = snapshot.aclCycle
            queue(Trigger.HFP_CONNECTED, now)
        }
        if (snapshot.aclConnected == false && pending in setOf(Trigger.ACL_CONNECTED, Trigger.HFP_CONNECTED)) {
            pending = null
        }
        if (!snapshot.ready || !prepared) return result(State.WAIT_LISTENER)
        if (leaseOpen) return result(State.WAIT_OWNED_WINDOW)
        // Never change or renew a discoverable mode we do not own.
        if (snapshot.scanMode == 23) return result(State.OBSERVE_SYSTEM_WINDOW)
        if (snapshot.scanMode != 21 || snapshot.bondState !in listOf(10, 11, 12) || snapshot.discovering == null)
            return result(State.WAIT_ADAPTER)
        if (snapshot.bondState == 11) return result(State.WAIT_PAIRING)
        if (snapshot.discovering == true) return result(State.WAIT_INQUIRY)
        if (requests >= maxRequests) return result(State.BUDGET_EXHAUSTED)
        if (pending == null) return result(State.WAIT_NEW_EDGE)
        if (!routeAvailable) return result(State.WAIT_AUTHORIZATION)
        if (lastRequestAt?.let { now - it < cooldownMillis } == true) return result(State.WAIT_COOLDOWN)
        return result(State.REQUEST)
    }

    /** Reserve only after the shared reservation was acquired, not on a mode-23 observation. */
    fun consume(now: Long) {
        check(pending != null && requests < maxRequests)
        requests++
        lastRequestAt = now
        pending = null
    }
}
