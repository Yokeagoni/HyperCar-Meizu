package io.github.hypercar.iap2

/** M752 experiment: give the receiver time after the user's system Bluetooth connection.
 * No speculative RFCOMM dial; a new Android SDP callback must contain the accessory UUID.
 * The clock is elapsedRealtime, not wall time. This policy is owned by one client thread.
 */
internal class JiuyinDiscoveryPolicy(
    private val passiveMillis: Long = 90_000L,
    private val probeIntervalMillis: Long = 30_000L,
) {
    enum class State { WAIT_LISTENER, WAIT_BOND, PASSIVE_WINDOW, SYSTEM_DISCOVERING, WAIT_PROBE, PROBE }
    private var ticket: Long? = null
    private var target: String? = null
    private var readySince: Long? = null
    private var lastProbe: Long? = null

    fun next(now: Long, sessionTicket: Long, peer: String?, listening: Boolean, bonded: Boolean,
             discovering: Boolean, aclConnectedAt: Long?): State {
        if (ticket != sessionTicket || target != peer) {
            ticket = sessionTicket
            target = peer
            readySince = null
            lastProbe = null
        }
        if (!listening) {
            readySince = null
            return State.WAIT_LISTENER
        }
        if (peer.isNullOrBlank() || !bonded) {
            readySince = null
            return State.WAIT_BOND
        }
        val start = maxOf(readySince ?: now, aclConnectedAt?.coerceAtMost(now) ?: Long.MIN_VALUE)
        readySince = start
        if (now - start < passiveMillis) return State.PASSIVE_WINDOW
        if (discovering) return State.SYSTEM_DISCOVERING
        if (lastProbe?.let { now - it < probeIntervalMillis } == true) return State.WAIT_PROBE
        lastProbe = now
        return State.PROBE
    }

    companion object {
        // An old cache or an absent/unknown/timeout callback is not permission to dial.
        fun mayDial(result: String, current: Boolean): Boolean = current && result == "present"
    }
}
