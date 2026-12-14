package com.voiceconnect.core

import com.voiceconnect.core.payment.RechargeBonus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RechargeBonusTest {
    @Test fun `tiers follow the spec`() {
        assertEquals(10, RechargeBonus.bonusPercent(50))
        assertEquals(10, RechargeBonus.bonusPercent(100))
        assertEquals(15, RechargeBonus.bonusPercent(101))
        assertEquals(15, RechargeBonus.bonusPercent(199))
        assertEquals(20, RechargeBonus.bonusPercent(200))
        assertEquals(20, RechargeBonus.bonusPercent(299))
        assertEquals(30, RechargeBonus.bonusPercent(300))
        assertEquals(30, RechargeBonus.bonusPercent(399))
        assertEquals(50, RechargeBonus.bonusPercent(400))
        assertEquals(50, RechargeBonus.bonusPercent(500))
        assertEquals(50, RechargeBonus.bonusPercent(2000))
    }

    @Test fun `chips for an amount`() {
        assertEquals(110, RechargeBonus.totalChips(100))
        assertEquals(172, RechargeBonus.totalChips(150)) // 150 + 22 (15%, rounded down)
        assertEquals(240, RechargeBonus.totalChips(200))
        assertEquals(750, RechargeBonus.totalChips(500))
        assertEquals(1500, RechargeBonus.totalChips(1000))
    }

    @Test fun `custom amount must be more than 100`() {
        assertNotNull(RechargeBonus.customAmountError(""))
        assertNotNull(RechargeBonus.customAmountError("100"))
        assertNotNull(RechargeBonus.customAmountError("50"))
        assertNotNull(RechargeBonus.customAmountError("12a"))
        assertNotNull(RechargeBonus.customAmountError("150.50"))
        assertNotNull(RechargeBonus.customAmountError("20000"))
        assertNull(RechargeBonus.customAmountError("101"))
        assertNull(RechargeBonus.customAmountError(" 250 "))
    }

    @Test fun `custom product id round trip`() {
        assertEquals("custom_250", RechargeBonus.customProductId(250))
        assertEquals(250, RechargeBonus.rupeesFromCustomProductId("custom_250"))
        assertNull(RechargeBonus.rupeesFromCustomProductId("chips_250"))
    }
}
