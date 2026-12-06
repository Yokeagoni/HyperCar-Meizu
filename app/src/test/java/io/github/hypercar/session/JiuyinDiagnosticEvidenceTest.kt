package io.github.hypercar.session

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiagnosticEvidenceTest {
    @Test fun localServiceAndFailedSocketDoNotImplyCarPlayRecognition() {
        val journal = ConnectionDiagnostics { 100L }
        val attempt = journal.begin("manual", "jiuyin_m752 remote=false")
        journal.mark(attempt, ConnectionDiagnostics.Stage.BLUETOOTH_LISTENING)
        journal.jiuyinEvent("JY-DIAG attempt=$attempt phase=2 event=SDP_RESULT result=timeout")
        journal.jiuyinEvent("JY-DIAG attempt=$attempt phase=3 event=CONNECT_FAILED error_code=unavailable")
        val report = journal.report().single()
        assertTrue(report.contains("S1=LOCAL_LISTENING_PEER_UNVERIFIED"))
        assertTrue(report.contains("S2=TIMEOUT"))
        assertTrue(report.contains("S3=SOCKET_FAILURE_OBSERVED"))
        assertTrue(report.contains("S4=NOT_REACHED"))
        assertTrue(report.contains("receiver_display=unknown,receiver_audio=unknown"))
    }

    @Test fun successfulEvidenceIsAttemptScopedAndNeverConfirmsReceiverRendering() {
        val journal = ConnectionDiagnostics { 100L }
        val old = journal.begin("manual", "jiuyin_m752")
        val active = journal.begin("manual", "jiuyin_m752")
        journal.jiuyinEvent("JY-DIAG attempt=$old phase=4 event=AUTH_LOCAL_COMPLETE")
        journal.jiuyinEvent("JY-DIAG attempt=0 phase=4 event=AUTH_LOCAL_COMPLETE")
        assertTrue(journal.report().last().contains("S4=NOT_REACHED"))
        journal.jiuyinEvent("JY-DIAG attempt=$active phase=4 event=AUTH_LOCAL_COMPLETE")
        journal.mark(active, ConnectionDiagnostics.Stage.FIRST_VIDEO_FRAME)
        val report = journal.report().last()
        assertTrue(report.contains("S4=LOCAL_AUTH_PATH_COMPLETED"))
        assertTrue(report.contains("video_written=true"))
        assertTrue(report.contains("receiver_display=unknown,receiver_audio=unknown"))
        journal.finish(active, "STOPPED", "test")
        journal.jiuyinEvent("JY-DIAG attempt=$active phase=2 event=SDP_RESULT result=present")
        assertTrue(journal.report().last().contains("S2=NOT_PROBED"))
    }
    @Test fun candidateSocketDoesNotImplyIap2LinkOrAuthentication() {
        val journal = ConnectionDiagnostics { 100L }
        val id = journal.begin("manual", "jiuyin_m752")
        journal.jiuyinEvent("JY-DIAG attempt=$id phase=2 event=SDP_RESULT result=iphone_present")
        journal.jiuyinEvent("JY-DIAG attempt=$id phase=3 event=SESSION_ADMITTED outbound_uuid=ec884348")
        journal.jiuyinEvent("JY-DIAG attempt=$id phase=4 event=PROTOCOL_PROBE_BEGIN")
        assertTrue(journal.report().single().contains("S4=CANDIDATE_LINK_PROBING"))
        journal.jiuyinEvent("JY-DIAG attempt=$id phase=4 event=PROTOCOL_UNCONFIRMED")
        assertTrue(journal.report().single().contains("S4=CANDIDATE_LINK_UNCONFIRMED"))
        journal.jiuyinEvent("JY-DIAG attempt=$id phase=4 event=PROTOCOL_CONFIRMED")
        val report = journal.report().single()
        assertTrue(report.contains("S2=IPHONE_PRESENT"))
        assertTrue(report.contains("S4=CANDIDATE_LINK_CONFIRMED"))
        assertFalse(report.contains("LOCAL_AUTH_PATH_COMPLETED"))
    }
}
