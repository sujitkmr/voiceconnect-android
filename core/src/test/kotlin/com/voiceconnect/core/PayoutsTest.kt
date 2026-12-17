package com.voiceconnect.core

import com.voiceconnect.core.domain.Payouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PayoutsTest {
    @Test fun `earning is chips times paise per chip`() {
        assertEquals(400L, Payouts.earningPaise(10, 40))
        assertEquals(0L, Payouts.earningPaise(-5, 40))
    }

    @Test fun `upi ids`() {
        assertNull(Payouts.upiError("priya.k@okhdfcbank"))
        assertNull(Payouts.upiError("9876543210@ybl"))
        assertNotNull(Payouts.upiError("priya"))
        assertNotNull(Payouts.upiError("@ybl"))
        assertNotNull(Payouts.upiError(""))
    }

    @Test fun `pan is normalised and masked`() {
        assertNull(Payouts.panError("abcde 1234 f"))
        assertNotNull(Payouts.panError("ABCD1234F"))
        assertEquals("••••••234F", Payouts.maskPan("abcde1234f"))
    }

    @Test fun `payout request rules`() {
        assertNotNull(Payouts.requestError(100_000, 50_000, hasDetails = true, idVerified = false))
        assertNotNull(Payouts.requestError(100_000, 50_000, hasDetails = false, idVerified = true))
        assertEquals("You can withdraw once you have ₹500", Payouts.requestError(49_999, 50_000, true, true))
        assertNull(Payouts.requestError(50_000, 50_000, true, true))
    }

    @Test fun `rupee formatting`() {
        assertEquals("₹12.40", Payouts.rupees(1240))
        assertEquals("₹500", Payouts.rupees(50_000))
    }
}
