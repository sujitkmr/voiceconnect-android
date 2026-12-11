package com.voiceconnect.core

import com.voiceconnect.core.payment.ChipLedger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChipLedgerTest {
    @Test fun `credit is idempotent on reference`() {
        val l = ChipLedger()
        assertTrue(l.creditPurchase("GPA.1", 15, 0, 1) is ChipLedger.Result.Applied)
        assertTrue(l.creditPurchase("GPA.1", 15, 0, 2) is ChipLedger.Result.Duplicate)
        assertEquals(15, l.balance)
    }

    @Test fun `call charge needs balance and is idempotent`() {
        val l = ChipLedger()
        l.creditPurchase("GPA.1", 15, 0, 1)
        assertTrue(l.chargeCall("call-1", 20, 2) is ChipLedger.Result.Rejected)
        assertTrue(l.chargeCall("call-1", 9, 3) is ChipLedger.Result.Applied)
        assertTrue(l.chargeCall("call-1", 9, 4) is ChipLedger.Result.Duplicate)
        assertEquals(6, l.balance)
    }

    @Test fun `refund reverses purchase and promo chips and may go negative`() {
        val l = ChipLedger()
        l.creditPurchase("GPA.1", 15, 7, 1)
        assertEquals(22, l.balance)
        l.chargeCall("call-1", 12, 2)
        l.reversePurchase("GPA.1", 3)
        assertEquals(-12, l.balance)
        assertTrue(l.reversePurchase("GPA.1", 4) is ChipLedger.Result.Duplicate)
        assertTrue(l.reversePurchase("unknown", 5) is ChipLedger.Result.Rejected)
    }
}
