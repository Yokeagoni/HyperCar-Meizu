package io.github.hypercar.iap2

/** M752 experiment: give the receiver time after the user's system Bluetooth connection.
 * No speculative RFCOMM dial; a new Android SDP callback must contain an allowed service UUID.
 * The clock is elapsedRealtime, not wall time. This policy is owned by one client thread.
 */
internal class JiuyinDiscoveryPolicy(
    private val passiveMillis: Long = 90_000L,
    private val probeIntervalMillis: Long = 30_000L,
) {
    enum class State { WAIT_LISTENER, WAIT_BOND, WAIT_ACL, PASSIVE_WINDOW, SYSTEM_DISCOVERING, WAIT_PROBE, PROBE }
    private var ticket: Long? = null
    private var target: String? = null
    private var readySince: Long? = null
    private var lastProbe: Long? = null
    private var standardTried = false
    private var iphoneTried = false
    private var aclCycle = 0L
    private var iphoneAttempts = 0
    val candidateAttempts: Int get() = iphoneAttempts
    val candidateBudgetExhausted: Boolean get() = iphoneAttempts >= MAX_IPHONE_ATTEMPTS

    enum class Path { STANDARD, IPHONE_EXPERIMENT }

    /** Called only after a fresh callback for this ticket and explicit target. */
    fun choosePath(result: String, current: Boolean): Path? {
        if (!current) return null
        val standard = result == "present" || result == "both_present"
        val iphone = result == "iphone_present" || result == "both_present"
        return when {
            standard && !standardTried -> Path.STANDARD
            iphone && !iphoneTried && !candidateBudgetExhausted -> Path.IPHONE_EXPERIMENT
            standard -> Path.STANDARD
            else -> null
        }
    }

    /** Reserve immediately before a dial, not while the system is still discovering. */
    fun noteDial(path: Path) {
        when (path) {
            Path.STANDARD -> standardTried = true
            Path.IPHONE_EXPERIMENT -> {
                check(!iphoneTried && !candidateBudgetExhausted)
                iphoneTried = true
                iphoneAttempts++
            }
        }
    }

    fun next(now: Long, sessionTicket: Long, peer: String?, listening: Boolean, bonded: Boolean,
             discovering: Boolean, aclConnectedAt: Long?,
             acl: JiuyinAclCycle? = null): State {
        if (ticket != sessionTicket || target != peer) {
            ticket = sessionTicket
            target = peer
            readySince = null
            lastProbe = null
            standardTried = false
            iphoneTried = false
            iphoneAttempts = 0
            aclCycle = acl?.cycle ?: 0L
        }
        // Only a genuine observed ACL down/up cycle re-arms the candidate.
        // A2DP/HFP reconnects merely extend the quiet window. Keep the ticket budget.
        if (acl != null && acl.cycle > aclCycle) {
            aclCycle = acl.cycle
            readySince = null
            lastProbe = null
            standardTried = false
            iphoneTried = false
        }
        if (!listening) {
            readySince = null
            return State.WAIT_LISTENER
        }
        if (peer.isNullOrBlank() || !bonded) {
            readySince = null
            return State.WAIT_BOND
        }
        if (acl?.connected == false) {
            readySince = null
            return State.WAIT_ACL
        }
        val start = maxOf(readySince ?: now, aclConnectedAt?.coerceAtMost(now) ?: Long.MIN_VALUE,
            acl?.takeIf { it.connected }?.observedAt?.coerceAtMost(now) ?: Long.MIN_VALUE)
        readySince = start
        if (now - start < passiveMillis) return State.PASSIVE_WINDOW
        if (discovering) return State.SYSTEM_DISCOVERING
        if (lastProbe?.let { now - it < probeIntervalMillis } == true) return State.WAIT_PROBE
        lastProbe = now
        return State.PROBE
    }

    companion object {
        // An old cache or an absent/unknown/timeout callback is not permission to dial.
        const val MAX_IPHONE_ATTEMPTS = 2
        const val IPHONE_UUID = "ec884348-cd41-40a2-9727-575d50bf1fd3"
        const val STANDARD_UUID = "00000000-deca-fade-deca-deafdecacaff"

        fun classify(uuids: Set<String>?): String {
            if (uuids == null) return "unknown"
            val standard = uuids.any { it.equals(STANDARD_UUID, true) }
            val iphone = uuids.any { it.equals(IPHONE_UUID, true) }
            return when {
                standard && iphone -> "both_present"
                standard -> "present"
                iphone -> "iphone_present"
                else -> "absent"
            }
        }

        fun mayDial(result: String, current: Boolean): Boolean = current &&
            result in setOf("present", "iphone_present", "both_present")
    }
}

/** Immutable receiver-thread observation; profile state is deliberately not an ACL cycle. */
internal data class JiuyinAclCycle(
    val peer: String,
    val connected: Boolean,
    val cycle: Long,
    val observedAt: Long,
) {
    companion object {
        fun observe(old: JiuyinAclCycle?, peer: String, connected: Boolean, at: Long): JiuyinAclCycle {
            if (old == null || !old.peer.equals(peer, true)) return JiuyinAclCycle(peer, connected, 0L, at)
            if (at < old.observedAt) return old
            return old.copy(connected = connected,
                cycle = old.cycle + if (!old.connected && connected) 1L else 0L,
                observedAt = at)
        }

        // A first observed up event is not a proven reconnect. An observed down or a
        // new cycle invalidates any pending SDP result or socket from the older cycle.
        fun stillCurrent(expected: JiuyinAclCycle?, actual: JiuyinAclCycle?): Boolean =
            actual == null && expected == null || actual != null && actual.connected &&
                (if (expected == null) actual.cycle == 0L
                 else expected.connected && expected.peer.equals(actual.peer, true) && expected.cycle == actual.cycle)
    }
}
