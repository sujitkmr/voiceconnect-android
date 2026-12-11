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

    @Test fun `base pack has no bonus`() {
        val first = catalog.offers(emptyList(), now).first()
        assertEquals(15, first.baseChips)
        assertEquals(0, first.volumeBonusChips)
        assertEquals(0, first.extraPercentVsBase)
    }

    @Test fun `bigger packs show the true extra percentage`() {
        val byId = catalog.offers(emptyList(), now).associateBy { it.pack.productId }
        assertEquals(16, byId.getValue("chips_200").extraPercentVsBase) // 35 vs 30
        assertEquals(20, byId.getValue("chips_500").extraPercentVsBase) // 90 vs 75
        assertEquals(26, byId.getValue("chips_5000").extraPercentVsBase) // 950 vs 750
    }

    @Test fun `reference 50 percent off claim is rejected`() {
        val result = PromoClaimValidator.checkDiscountClaim(50, referencePricePaise = null, salePricePaise = 100_00)
        assertTrue(result is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `reference 50 percent extra banner is rejected without a promotion`() {
        val result = PromoClaimValidator.checkExtraChipsClaim(50, catalog.offers(emptyList(), now))
        assertTrue(result is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `a real promotion makes the claim true and adds the chips`() {
        val promo = Promotion("diwali", 50, now - 1, now + 1000, setOf("chips_100"))
        val offers = catalog.offers(listOf(promo), now)
        val first = offers.first { it.pack.productId == "chips_100" }
        assertEquals(7, first.promoChips)
        assertEquals(22, first.totalChips)
        assertEquals(PromoClaimValidator.Result.Ok, PromoClaimValidator.checkExtraChipsClaim(46, offers))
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
