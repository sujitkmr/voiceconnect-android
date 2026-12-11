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

    @Test fun `warns in the last minute then ends`() {
        assertFalse(meter.shouldWarnLowBalance(100, 10))
        assertTrue(meter.shouldWarnLowBalance(130, 10))
        assertFalse(meter.mustEnd(179, 10))
        assertTrue(meter.mustEnd(180, 10))
    }

    @Test fun `free rate never ends`() {
        val free = CallMeter(0)
        assertNull(free.affordableMinutes(0))
        assertFalse(free.mustEnd(10_000, 0))
        assertTrue(free.canStart(0))
    }
}
