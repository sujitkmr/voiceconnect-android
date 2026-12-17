package com.voiceconnect.core

import com.voiceconnect.core.domain.RoomGuard
import com.voiceconnect.core.domain.VoiceRooms
import kotlin.random.Random
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class VoiceRoomsTest {
    @Test fun `new codes are six digits and valid`() {
        val r = Random(7)
        repeat(1000) {
            val c = VoiceRooms.newCode(r)
            assertEquals(6, c.length)
            assertNotEquals('0', c[0])
            assertNull(VoiceRooms.codeError(c))
        }
    }

    @Test fun `codes rarely repeat so pairs of testers don't collide`() {
        val r = Random(11)
        val codes = List(1000) { VoiceRooms.newCode(r) }.toSet()
        assertTrue(codes.size >= 995)
    }

    @Test fun `bad codes are rejected`() {
        assertEquals("Enter the 6-digit room code", VoiceRooms.codeError(""))
        assertEquals("Room codes have 6 digits", VoiceRooms.codeError("12345"))
        assertEquals("Room codes have 6 digits", VoiceRooms.codeError("1234567"))
        assertEquals("Room codes have 6 digits", VoiceRooms.codeError("12a456"))
        assertThrows(IllegalArgumentException::class.java) { VoiceRooms.channelFor("12") }
    }

    @Test fun `typing keeps only six digits`() {
        assertEquals("123456", VoiceRooms.cleanInput("12 34-56 78"))
        assertEquals("", VoiceRooms.cleanInput("abc"))
    }

    @Test fun `different codes give different channels and never a real call channel`() {
        assertEquals("vctest-482913", VoiceRooms.channelFor("482913"))
        assertNotEquals(VoiceRooms.channelFor("482913"), VoiceRooms.channelFor("482914"))
    }

    @Test fun `first person is the partner, a third is muted`() {
        val g = RoomGuard()
        g.onSelfJoined(0)
        assertEquals(RoomGuard.Action.PARTNER, g.onUserJoined(5, 10_000))
        assertEquals(RoomGuard.Action.MUTE_EXTRA, g.onUserJoined(9, 20_000))
        assertEquals(RoomGuard.Action.IGNORE, g.onUserJoined(5, 21_000))
        assertFalse(g.roomWasFull())
        assertEquals(5, g.partner)
    }

    @Test fun `joining a room that already has two people means full`() {
        val g = RoomGuard()
        g.onSelfJoined(1_000)
        g.onUserJoined(1, 1_200)
        g.onUserJoined(2, 1_300)
        assertTrue(g.roomWasFull())
    }

    @Test fun `joining a room with one person is fine`() {
        val g = RoomGuard()
        g.onSelfJoined(1_000)
        assertEquals(RoomGuard.Action.PARTNER, g.onUserJoined(1, 1_200))
        assertFalse(g.roomWasFull())
    }

    @Test fun `partner leaving frees the slot`() {
        val g = RoomGuard()
        g.onSelfJoined(0)
        g.onUserJoined(1, 5_000)
        g.onUserLeft(1)
        assertFalse(g.hasPartner)
        assertEquals(RoomGuard.Action.PARTNER, g.onUserJoined(3, 9_000))
    }
}
