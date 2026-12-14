package com.voiceconnect.core

import com.voiceconnect.core.payment.CallMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallMeterTest {
    private val meter = CallMeter(ratePerMinuteChips = 3, graceSeconds = 10)

    @Test fun `grace period is free`() {
        assertEquals(0, meter.chargeFor(0))
        assertEquals(0, meter.chargeFor(10))
    }

    @Test fun `charged per started minute`() {
        assertEquals(3, meter.chargeFor(11))
        assertEquals(3, meter.chargeFor(60))
        assertEquals(6, meter.chargeFor(61))
        assertEquals(15, meter.chargeFor(5 * 60))
    }

    @Test fun `balance limits`() {
        assertEquals(3, meter.affordableMinutes(10))
        assertTrue(meter.canStart(3))
        assertFalse(meter.canStart(2))
        assertEquals(180, meter.maxConnectedSeconds(10))
    }

    @Test fun `warns when 2 minutes are left then ends`() {
        // 10 chips at 3/min = 3 minutes (180 s). Warning from 60 s connected (120 s left).
        assertFalse(meter.shouldWarnLowBalance(59, 10))
        assertTrue(meter.shouldWarnLowBalance(60, 10))
        assertTrue(meter.shouldWarnLowBalance(170, 10))
        assertFalse(meter.mustEnd(179, 10))
        assertTrue(meter.mustEnd(180, 10))
    }

    @Test fun `110 chips at 3 per minute last 36 minutes`() {
        assertEquals(36, meter.affordableMinutes(110))
        assertFalse(meter.balanceIsLowForCall(110))
        assertTrue(meter.balanceIsLowForCall(6))
        assertTrue(meter.balanceIsLowForCall(8))
        assertFalse(meter.balanceIsLowForCall(9))
    }

    @Test fun `free rate never ends`() {
        val free = CallMeter(0)
        assertNull(free.affordableMinutes(0))
        assertFalse(free.mustEnd(10_000, 0))
        assertTrue(free.canStart(0))
    }
}
