package com.voiceconnect.core

import com.voiceconnect.core.payment.ChipCatalog
import com.voiceconnect.core.payment.PromoClaimValidator
import com.voiceconnect.core.payment.Promotion
import com.voiceconnect.core.payment.formatRupees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChipCatalogTest {
    private val catalog = ChipCatalog.DEFAULT
    private val now = 1_800_000_000_000L

    @Test fun `packs give one chip per rupee, no extra`() {
        val offers = catalog.offers(emptyList(), now)
        assertEquals(listOf(50, 100, 150, 200, 300, 500, 1000, 2000), offers.map { it.totalChips })
        offers.forEach { assertEquals(0, it.extraPercentVsBase) }
    }

    @Test fun `reference 50 percent off claim is rejected`() {
        val result = PromoClaimValidator.checkDiscountClaim(50, referencePricePaise = null, salePricePaise = 100_00)
        assertTrue(result is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `any extra chips claim is rejected now that there is no bonus`() {
        val offers = catalog.offers(emptyList(), now)
        assertEquals(PromoClaimValidator.Result.Ok, PromoClaimValidator.checkExtraChipsClaim(0, offers))
        assertTrue(PromoClaimValidator.checkExtraChipsClaim(10, offers) is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `a real promotion adds chips on top`() {
        val promo = Promotion("diwali", 50, now - 1, now + 1000, setOf("chips_100"))
        val first = catalog.offers(listOf(promo), now).first { it.pack.productId == "chips_100" }
        assertEquals(50, first.promoChips)
        assertEquals(150, first.totalChips)
    }

    @Test fun `expired promotion is ignored`() {
        val promo = Promotion("old", 50, now - 2000, now - 1000, setOf("chips_100"))
        assertEquals(0, catalog.offers(listOf(promo), now).first().promoChips)
    }

    @Test fun `rupee formatting uses Indian grouping`() {
        assertEquals("₹100", formatRupees(100_00))
        assertEquals("₹1,00,000", formatRupees(1_00_000_00))
        assertEquals("₹6.67", formatRupees(667))
    }
}
