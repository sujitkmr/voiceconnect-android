package com.voiceconnect.core

import com.voiceconnect.core.payment.RechargeBonus
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull

class RechargeBonusTest {
    @Test fun noExtraOnAnyAmount() {
        listOf(50, 100, 101, 199, 200, 400, 500, 2000).forEach { assertEquals(0, RechargeBonus.bonusPercent(it)) }
    }

    @Test fun chipsEqualRupees() {
        assertEquals(100, RechargeBonus.totalChips(100))
        assertEquals(150, RechargeBonus.totalChips(150))
        assertEquals(1000, RechargeBonus.totalChips(1000))
    }

    @Test fun customAmountValidation() {
        assertNotNull(RechargeBonus.customAmountError(""))
        assertNotNull(RechargeBonus.customAmountError("49"))
        assertNotNull(RechargeBonus.customAmountError("12a"))
        assertNotNull(RechargeBonus.customAmountError("150.50"))
        assertNotNull(RechargeBonus.customAmountError("20000"))
        assertNull(RechargeBonus.customAmountError("50"))
        assertNull(RechargeBonus.customAmountError(" 250 "))
    }

    @Test fun customProductIdRoundTrip() {
        assertEquals("custom_250", RechargeBonus.customProductId(250))
        assertEquals(250, RechargeBonus.rupeesFromCustomProductId("custom_250"))
        assertNull(RechargeBonus.rupeesFromCustomProductId("chips_250"))
    }
}
