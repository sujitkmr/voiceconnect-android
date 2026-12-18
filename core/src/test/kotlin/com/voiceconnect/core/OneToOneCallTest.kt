package com.voiceconnect.core

import com.voiceconnect.core.call.Availability
import com.voiceconnect.core.call.CallEffect
import com.voiceconnect.core.call.CallPhase
import com.voiceconnect.core.call.CallSignal
import com.voiceconnect.core.call.EndReason
import com.voiceconnect.core.call.OneToOneCall
import com.voiceconnect.core.call.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneToOneCallTest {
    /** Two phones wired together: every Send effect is delivered to the other side. */
    private class Pair2 {
        var n = 0
        val a = OneToOneCall("aaaa", { "Anu" }, { "c${++n}" })
        val b = OneToOneCall("bbbb", { "Bala" }, { "c${++n}" })
        val joined = mutableMapOf<String, String>()

        fun run(from: String, effects: List<CallEffect>) {
            val queue = ArrayDeque(effects.map { from to it })
            while (queue.isNotEmpty()) {
                val (who, e) = queue.removeFirst()
                when (e) {
                    is CallEffect.Send -> {
                        val target = if (e.to == "aaaa") a else b
                        val decoded = CallSignal.decode(e.signal.encode())!!
                        queue.addAll(target.onSignal(who, decoded).map { e.to to it })
                    }
                    is CallEffect.JoinVoice -> joined[who] = e.channel
                    is CallEffect.LeaveVoice -> joined.remove(who)
                    else -> Unit
                }
            }
        }
    }

    @Test fun aCallsB_bAnswers_bothInSameVoiceRoom_thenBHangsUp() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        assertEquals(CallPhase.CALLING, p.a.state.phase)
        assertEquals(CallPhase.RINGING, p.b.state.phase)
        assertEquals("Anu", p.b.state.peerName)
        p.run("bbbb", p.b.accept())
        assertEquals(CallPhase.CONNECTED, p.a.state.phase)
        assertEquals(CallPhase.CONNECTED, p.b.state.phase)
        assertEquals(p.joined["aaaa"], p.joined["bbbb"])
        p.run("bbbb", p.b.hangUp())
        assertEquals(EndReason.YOU_HUNG_UP, p.b.state.endReason)
        assertEquals(EndReason.THEY_HUNG_UP, p.a.state.endReason)
        assertTrue(p.joined.isEmpty())
    }

    @Test fun bCanCallAToo() {
        val p = Pair2()
        p.run("bbbb", p.b.dial("aaaa", "Anu"))
        assertEquals(CallPhase.RINGING, p.a.state.phase)
        p.run("aaaa", p.a.accept())
        assertEquals(CallPhase.CONNECTED, p.b.state.phase)
        assertEquals(p.joined["aaaa"], p.joined["bbbb"])
    }

    @Test fun decline() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        p.run("bbbb", p.b.decline())
        assertEquals(EndReason.THEY_DECLINED, p.a.state.endReason)
        assertEquals("Bala declined", p.a.state.endText)
        assertEquals(EndReason.YOU_DECLINED, p.b.state.endReason)
    }

    @Test fun noAnswer_callerTimesOut_receiverSeesMissed() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        p.run("aaaa", p.a.onTimeout())
        assertEquals(EndReason.NO_ANSWER, p.a.state.endReason)
        assertEquals(EndReason.MISSED, p.b.state.endReason)
    }

    @Test fun callerCancels() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        p.run("aaaa", p.a.hangUp())
        assertEquals(EndReason.YOU_CANCELLED, p.a.state.endReason)
        assertEquals(EndReason.MISSED, p.b.state.endReason)
    }

    @Test fun bothCallAtOnce_endUpInOneCall() {
        val p = Pair2()
        val ea = p.a.dial("bbbb", "Bala")
        val eb = p.b.dial("aaaa", "Anu")
        // Both invites cross on the wire.
        p.run("aaaa", ea)
        p.run("bbbb", eb)
        assertEquals(CallPhase.CONNECTED, p.a.state.phase)
        assertEquals(CallPhase.CONNECTED, p.b.state.phase)
        assertEquals(p.joined["aaaa"], p.joined["bbbb"])
    }

    @Test fun busyWhenAlreadyInACall() {
        var n = 0
        val c = OneToOneCall("cccc", { "Chitra" }, { "x${++n}" })
        c.onSignal("aaaa", CallSignal.Invite("k1", "Anu"))
        c.accept()
        val effects = c.onSignal("bbbb", CallSignal.Invite("k2", "Bala"))
        assertEquals(listOf(CallEffect.Send("bbbb", CallSignal.Decline("k2", busy = true))), effects)
        assertEquals("aaaa", c.state.peerId)
    }

    @Test fun peerGoesOfflineMidCall() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        p.run("bbbb", p.b.accept())
        p.a.onPeerOffline("bbbb")
        assertEquals(EndReason.THEY_WENT_OFFLINE, p.a.state.endReason)
    }

    @Test fun lateAcceptAfterCancel_getsEnded() {
        var n = 0
        val a = OneToOneCall("aaaa", { "Anu" }, { "c${++n}" })
        a.dial("bbbb", "Bala")
        a.hangUp()
        val e = a.onSignal("bbbb", CallSignal.Accept("c1"))
        assertEquals(listOf(CallEffect.Send("bbbb", CallSignal.End("c1"))), e)
    }

    @Test fun newCallWhileEndedNoteShows() {
        val p = Pair2()
        p.run("aaaa", p.a.dial("bbbb", "Bala"))
        p.run("bbbb", p.b.decline())
        p.run("bbbb", p.b.dial("aaaa", "Anu"))
        assertEquals(CallPhase.RINGING, p.a.state.phase)
        p.a.dismissEnded()
        assertEquals(CallPhase.RINGING, p.a.state.phase)
    }

    @Test fun signalsRoundTrip() {
        listOf(CallSignal.Invite("1", "A|B"), CallSignal.Accept("2"), CallSignal.Decline("3", true), CallSignal.Decline("4"), CallSignal.Cancel("5"), CallSignal.End("6"))
            .forEach { s -> assertEquals(if (s is CallSignal.Invite) s.copy(name = "A B") else s, CallSignal.decode(s.encode())) }
        assertNull(CallSignal.decode("junk"))
    }

    @Test fun availability() {
        val p = Person.fromState("x1234abcd", Person.state("Ravi", takingCalls = true, inCall = false), "?")
        assertEquals(Availability.AVAILABLE, p.availability)
        assertTrue(p.canCall)
        assertEquals(Availability.BUSY, p.copy(inCall = true).availability)
        assertEquals(Availability.AWAY, p.copy(takingCalls = false).availability)
        assertEquals(Availability.OFFLINE, p.copy(online = false).availability)
        assertFalse(p.copy(online = false).canCall)
        assertEquals("Phone ABCD", Person.defaultName("x1234abcd"))
    }
}
