package io.github.hypercar.iap2

import org.junit.Test

/** Regression for M752 660: a connected client socket must not leave both ends silent. */
class JiuyinActiveLinkTest {
    private val marker = Iap2LinkEngine.MARKER

    @Test fun passiveListenerStillStartsSilent() {
        val engine = Iap2LinkEngine(rfcommWriteFeedback = true)
        engine.start(0, passive = true)
        check(engine.state == Iap2LinkEngine.State.NEGOTIATING)
        engine.advanceTime(1000)
        check(engine.takeOutput().isEmpty())
        check(engine.peerSynchronization == null)
    }

    @Test fun capturedM752SynIsAcceptedByPassiveListener() {
        // A/B iPhone HCI sample: peer proposes Link v1 and control session v2.
        val syn = "FF 5A 00 1A 80 01 00 00 0C 01 01 10 00 7F FF 3F FF 10 01 0A 00 02 0B 02 01 07"
            .split(' ').map { it.toInt(16).toByte() }.toByteArray()
        val engine = Iap2LinkEngine(rfcommWriteFeedback = true)
        engine.start(0, passive = true)
        engine.feed(marker, 1)
        check(engine.takeOutput().contentEquals(marker))
        engine.feed(syn, 2)
        val echo = engine.takeOutput()
        check(echo.size >= 26 && (echo[4].toInt() and 255) == 0xc0)
        val negotiated = checkNotNull(Iap2LinkEngine.SynchronizationPayload.decode(echo.copyOfRange(9, echo.lastIndex)))
        check(negotiated.sessions.any { it.id == 0x0a && it.kind == 0 && it.version == 2 })
        check(negotiated.sessions.any { it.id == 0x0b && it.kind == 2 && it.version == 1 })
        val ticket = engine.takeSocketWrites().single().ticket
        engine.socketWriteFinished(ticket, 2)
        val ack = byteArrayOf(0xff.toByte(), 0x5a, 0, 9, 0x40, 1, echo[5], 0, 0)
        ack[8] = (-ack.sumOf { it.toInt() and 255 }).toByte()
        engine.feed(ack, 3, writtenSynAck = ticket)
        check(engine.state == Iap2LinkEngine.State.NORMAL)
        check(engine.controlSessionVersion == 2)
    }

    @Test fun activeClientEmitsDetectAndSynBeforeAnyRead() {
        val engine = Iap2LinkEngine(rfcommWriteFeedback = true)
        engine.start(0, passive = false)
        val bytes = engine.takeOutput()
        check(bytes.copyOfRange(0, marker.size).contentEquals(marker))
        val syn = bytes.copyOfRange(marker.size, bytes.size)
        check((syn[0].toInt() and 255) == 0xff && syn[1].toInt() == 0x5a)
        check((syn[4].toInt() and 255) == 0x80 && syn[7].toInt() == 0)
        check(Iap2LinkEngine.SynchronizationPayload.decode(syn.copyOfRange(9, syn.lastIndex)) != null)
        check(engine.peerSynchronization == null)
        check(engine.state == Iap2LinkEngine.State.NEGOTIATING)
    }

    @Test fun activeAndPassiveEnginesCompleteThreeWayHandshake() {
        val active = Iap2LinkEngine(rfcommWriteFeedback = true)
        val passive = Iap2LinkEngine(rfcommWriteFeedback = true)
        passive.start(0, passive = true)
        active.start(0, passive = false)
        passive.feed(active.takeOutput(), 1)
        val synAck = passive.takeOutput()
        val ticket = passive.takeSocketWrites().single().ticket
        passive.socketWriteFinished(ticket, 1)
        check(passive.state == Iap2LinkEngine.State.NEGOTIATING)
        active.feed(synAck, 2)
        check(active.state == Iap2LinkEngine.State.NORMAL)
        check(active.peerSynchronization != null)
        val ack = active.takeOutput()
        check(ack.size == 9 && (ack[4].toInt() and 255) == 0x40)
        passive.feed(ack, 3, writtenSynAck = ticket)
        check(passive.state == Iap2LinkEngine.State.NORMAL)
        check(passive.peerSynchronization != null)
    }

    @Test fun activeClientRetriesButDoesNotPromoteSilentOrInvalidPeer() {
        val engine = Iap2LinkEngine(rfcommWriteFeedback = true)
        engine.start(0, passive = false)
        engine.takeOutput()
        engine.feed(byteArrayOf(0x01, 0x02, 0x03), 10)
        engine.advanceTime(1000)
        val retry = engine.takeOutput()
        check(retry.isNotEmpty())
        check(retry.copyOfRange(0, marker.size).contentEquals(marker))
        check(engine.state == Iap2LinkEngine.State.NEGOTIATING)
        check(engine.peerSynchronization == null)
    }
}
