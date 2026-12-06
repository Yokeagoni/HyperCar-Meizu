package io.github.hypercar.session

/** Per-attempt evidence for the local M752 diagnostic profile. No connection policy depends on this journal. */
internal class JiuyinDiagnosticEvidence {
    internal data class Event(val attempt: Long, val phase: Int, val name: String, val detail: String)

    companion object {
        private val pattern = Regex("""^JY-DIAG attempt=(\d+) phase=([1-5]) event=([A-Z0-9_]+)(?: (.*))?$""")
        fun parse(line: String): Event? {
            val match = pattern.matchEntire(line) ?: return null
            val attempt = match.groupValues[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return Event(attempt, match.groupValues[2].toInt(), match.groupValues[3],
                match.groupValues[4].replace(Regex("[\\r\\n\\t]"), " ").take(480))
        }
    }

    // Event names are fixed at the instrumented call sites. Keep only the latest detail per event;
    // never mix different attempts, and do not turn a local registration into remote recognition.
    private val events = linkedMapOf<Pair<Int, String>, String>()
    fun record(event: Event) {
        events[event.phase to event.name] = event.detail
        if (events.size > 64) events.remove(events.keys.first())
    }

    fun summary(stages: Set<String>): String {
        fun has(phase: Int, name: String) = events.containsKey(phase to name)
        fun detail(phase: Int, name: String) = events[phase to name].orEmpty()
        val admitted = has(3, "SESSION_ADMITTED") || "BT_INBOUND_ADMITTED" in stages
        val inbound = detail(1, "INBOUND_OBSERVED").contains("target_match=true") || "BT_INBOUND_ADMITTED" in stages
        val s1 = when {
            inbound -> "TARGET_INBOUND_OBSERVED_NOT_SDP_PROOF"
            has(1, "LOCAL_SDP_REGISTERED") || "BLUETOOTH_LISTENING" in stages -> "LOCAL_LISTENING_PEER_UNVERIFIED"
            has(1, "LISTENER_FAILURE") -> "LOCAL_LISTENER_ERROR"
            else -> "NOT_OBSERVED"
        }
        val s2 = when {
            has(2, "SDP_RESULT") -> detail(2, "SDP_RESULT").substringAfter("result=", "unknown").substringBefore(' ').uppercase()
            has(2, "TARGET_NOT_BONDED") -> "TARGET_NOT_BONDED"
            has(2, "CACHED_PROBE") -> "CACHED_EVIDENCE_ONLY"
            has(2, "SDP_QUERY") -> "QUERY_PENDING"
            detail(1, "DISCOVERY_POLICY").contains("state=wait_bond") -> "WAITING_FOR_BOND"
            detail(1, "DISCOVERY_POLICY").contains("state=passive_window") -> "PASSIVE_WINDOW"
            else -> "NOT_PROBED"
        }
        val s3 = when {
            admitted -> "SESSION_ADMITTED_OBSERVED"
            has(3, "CONNECT_OK") -> "OUTBOUND_SOCKET_OBSERVED"
            detail(3, "INBOUND_SOCKET").contains("target_match=true") -> "INBOUND_SOCKET_OBSERVED"
            has(3, "CONNECT_FAILED") || has(3, "CREATE_FAILED") -> "SOCKET_FAILURE_OBSERVED"
            has(3, "CONNECT_START") -> "CONNECT_ATTEMPTED"
            has(3, "OUTBOUND_DEFERRED") -> "OUTBOUND_DEFERRED"
            else -> "NOT_OBSERVED"
        }
        val s4 = when {
            has(4, "AUTH_LOCAL_COMPLETE") -> "LOCAL_AUTH_PATH_COMPLETED"
            has(4, "SESSION_EXCEPTION") -> "EXCEPTION_OBSERVED"
            has(4, "LINK_READY") -> "LINK_READY"
            has(4, "PROTOCOL_CONFIRMED") -> "CANDIDATE_LINK_CONFIRMED"
            has(4, "SESSION_BEGIN") -> "STARTED"
            has(4, "PROTOCOL_UNCONFIRMED") -> "CANDIDATE_LINK_UNCONFIRMED"
            has(4, "PROTOCOL_CANCELLED") -> "CANDIDATE_LINK_CANCELLED"
            has(4, "PROTOCOL_PROBE_BEGIN") -> "CANDIDATE_LINK_PROBING"
            "IAP2_STARTED" in stages -> "STARTED"
            else -> "NOT_REACHED"
        }
        val s5 = "credentials_or_endpoint=${"IAP2_PARAMETERS" in stages},wifi_bound=${"WIFI_BOUND" in stages}," +
            "invite=${"CTRL_INVITED" in stages},airplay_start=${"AIRPLAY_START" in stages}," +
            "pair_verify_observed=${has(5, "AIRPLAY_PAIR_VERIFY_OK")},session_setup_observed=${has(5, "AIRPLAY_SESSION_SETUP_OK")}," +
            "record=${"RECORD" in stages},control=${"CONTROL_READY" in stages}," +
            "screen_setup=${"SCREEN_SETUP" in stages},video_channel=${"VIDEO_CHANNEL_READY" in stages}," +
            "video_written=${"FIRST_VIDEO_FRAME" in stages},audio_ready=${detail(5, "PIPELINE").substringAfter("audio_ready=", "unknown").substringBefore(' ')}," +
            "receiver_display=unknown,receiver_audio=unknown"
        return "JY_SUMMARY scope=attempt_observations S1=$s1 S2=$s2 S3=$s3 S4=$s4 S5=[$s5]"
    }
}
