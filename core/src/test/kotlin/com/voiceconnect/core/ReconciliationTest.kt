package com.voiceconnect.core

import com.voiceconnect.core.payment.LedgerPurchase
import com.voiceconnect.core.payment.PaymentChannel.ALTERNATIVE_BILLING
import com.voiceconnect.core.payment.PaymentChannel.GOOGLE_PLAY
import com.voiceconnect.core.payment.ProviderRecord
import com.voiceconnect.core.payment.Reconciliation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconciliationTest {
    @Test fun `clean when everything matches`() {
        val r = Reconciliation.reconcile(
            listOf(LedgerPurchase("a", GOOGLE_PLAY, 100_00, false)),
            listOf(ProviderRecord("a", GOOGLE_PLAY, 100_00, false)),
        )
        assertTrue(r.isClean)
        assertEquals(listOf("a"), r.matched)
    }

    @Test fun `finds every kind of break`() {
        val r = Reconciliation.reconcile(
            ledger = listOf(
                LedgerPurchase("a", GOOGLE_PLAY, 100_00, false),
                LedgerPurchase("b", ALTERNATIVE_BILLING, 200_00, false),
                LedgerPurchase("c", GOOGLE_PLAY, 500_00, false),
            ),
            provider = listOf(
                ProviderRecord("a", GOOGLE_PLAY, 100_00, true),
                ProviderRecord("b", ALTERNATIVE_BILLING, 150_00, false),
                ProviderRecord("d", ALTERNATIVE_BILLING, 100_00, false),
            ),
        )
        assertFalse(r.isClean)
        assertEquals(listOf("a"), r.refundsToReverse)
        assertEquals("b", r.amountMismatches.single().first.reference)
        assertEquals("c", r.missingAtProvider.single().reference)
        assertEquals("d", r.missingInLedger.single().reference)
    }
}
