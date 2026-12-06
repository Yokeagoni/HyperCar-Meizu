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
