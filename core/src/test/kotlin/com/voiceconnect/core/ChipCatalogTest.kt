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

    @Test fun `packs give one chip per rupee plus the recharge bonus`() {
        val byId = catalog.offers(emptyList(), now).associateBy { it.pack.productId }
        assertEquals(110, byId.getValue("chips_100").totalChips)
        assertEquals(240, byId.getValue("chips_200").totalChips)
        assertEquals(390, byId.getValue("chips_300").totalChips)
        assertEquals(600, byId.getValue("chips_400").totalChips)
        assertEquals(750, byId.getValue("chips_500").totalChips)
    }

    @Test fun `extra percentage shown matches the tier`() {
        val byId = catalog.offers(emptyList(), now).associateBy { it.pack.productId }
        assertEquals(100, byId.getValue("chips_100").baseChips)
        assertEquals(10, byId.getValue("chips_100").volumeBonusChips)
        assertEquals(10, byId.getValue("chips_100").extraPercentVsBase)
        assertEquals(20, byId.getValue("chips_200").extraPercentVsBase)
        assertEquals(50, byId.getValue("chips_500").extraPercentVsBase)
    }

    @Test fun `reference 50 percent off claim is rejected`() {
        val result = PromoClaimValidator.checkDiscountClaim(50, referencePricePaise = null, salePricePaise = 100_00)
        assertTrue(result is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `up to 50 percent extra claim is backed by the 500 pack, 60 is not`() {
        val offers = catalog.offers(emptyList(), now)
        assertEquals(PromoClaimValidator.Result.Ok, PromoClaimValidator.checkExtraChipsClaim(50, offers))
        assertTrue(PromoClaimValidator.checkExtraChipsClaim(60, offers) is PromoClaimValidator.Result.Misleading)
    }

    @Test fun `a real promotion adds chips on top`() {
        val promo = Promotion("diwali", 50, now - 1, now + 1000, setOf("chips_100"))
        val first = catalog.offers(listOf(promo), now).first { it.pack.productId == "chips_100" }
        assertEquals(55, first.promoChips)
        assertEquals(165, first.totalChips)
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
