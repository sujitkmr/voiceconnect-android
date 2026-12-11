package com.voiceconnect.core.payment

import kotlin.math.roundToInt

/**
 * A chip pack sold as a consumable in-app product.
 * [productId] must match the product configured in Play Console.
 */
data class ChipPack(
    val productId: String,
    val pricePaise: Long,
    val chips: Int,
    val mostPopular: Boolean = false,
)

/** A time-limited promotion. Only shown while active, and the extra chips are really added. */
data class Promotion(
    val id: String,
    val extraPercent: Int,
    val startsAtEpochMs: Long,
    val endsAtEpochMs: Long,
    val appliesTo: Set<String>, // product IDs
) {
    fun isActive(nowEpochMs: Long) = nowEpochMs in startsAtEpochMs until endsAtEpochMs
}

data class PackOffer(
    val pack: ChipPack,
    /** Chips the pack would hold at the base (smallest pack) price per chip. */
    val baseChips: Int,
    /** Chips above the base rate that come with this pack size. */
    val volumeBonusChips: Int,
    /** Extra chips from an active promotion. */
    val promoChips: Int,
    val activePromotion: Promotion?,
) {
    val totalChips: Int get() = pack.chips + promoChips
    /** Honest "extra" figure: total chips compared with the base rate, rounded down. */
    val extraPercentVsBase: Int
        get() = if (baseChips == 0) 0 else (((totalChips - baseChips) * 100.0) / baseChips).toInt().coerceAtLeast(0)
}

/**
 * Builds the offers shown in the wallet from the catalog. All marketing numbers on screen are
 * derived here, so a promotional claim can never differ from what the user receives.
 */
class ChipCatalog(val packs: List<ChipPack>) {
    init {
        require(packs.isNotEmpty()) { "Catalog must have at least one pack" }
        require(packs.map { it.productId }.toSet().size == packs.size) { "Duplicate product IDs" }
        require(packs.all { it.pricePaise > 0 && it.chips > 0 }) { "Price and chips must be positive" }
    }

    /** The base price of one chip, taken from the smallest (lowest-priced) pack. */
    val basePaisePerChip: Double = packs.minBy { it.pricePaise }.let { it.pricePaise.toDouble() / it.chips }

    fun offers(promotions: List<Promotion>, nowEpochMs: Long): List<PackOffer> = packs.sortedBy { it.pricePaise }.map { pack ->
        val base = (pack.pricePaise / basePaisePerChip).toInt()
        val promo = promotions.filter { it.isActive(nowEpochMs) && pack.productId in it.appliesTo }
            .maxByOrNull { it.extraPercent }
        val promoChips = promo?.let { (pack.chips * it.extraPercent / 100.0).toInt() } ?: 0
        PackOffer(
            pack = pack,
            baseChips = base,
            volumeBonusChips = (pack.chips - base).coerceAtLeast(0),
            promoChips = promoChips,
            activePromotion = promo,
        )
    }

    /** Rupee value of one chip at the base price, for "about ₹x per minute" hints. */
    fun basePaiseFor(chips: Int): Long = (chips * basePaisePerChip).roundToInt().toLong()

    companion object {
        /** Packs from the reference design; chips per pack unchanged, labels made honest. */
        val DEFAULT = ChipCatalog(
            listOf(
                ChipPack("chips_100", 100_00, 15, mostPopular = true),
                ChipPack("chips_200", 200_00, 35),
                ChipPack("chips_500", 500_00, 90),
                ChipPack("chips_1000", 1_000_00, 180),
                ChipPack("chips_2000", 2_000_00, 380),
                ChipPack("chips_5000", 5_000_00, 950),
            )
        )
    }
}

/** Checks a promotional headline against what the catalog actually gives. Used in tests and by the admin tool. */
object PromoClaimValidator {
    sealed interface Result {
        data object Ok : Result
        data class Misleading(val reason: String) : Result
    }

    fun checkExtraChipsClaim(claimedExtraPercent: Int, offers: List<PackOffer>): Result {
        if (offers.isEmpty()) return Result.Misleading("No packs to back the claim")
        val actual = offers.maxOf { it.extraPercentVsBase }
        return if (claimedExtraPercent <= actual) Result.Ok
        else Result.Misleading("Claims $claimedExtraPercent% extra but the best pack gives $actual%")
    }

    /** "% OFF" needs a real former or reference price; the catalog has none, so any discount claim fails. */
    fun checkDiscountClaim(claimedPercentOff: Int, referencePricePaise: Long?, salePricePaise: Long): Result {
        if (referencePricePaise == null) return Result.Misleading("A discount needs a genuine reference price")
        val actual = ((referencePricePaise - salePricePaise) * 100 / referencePricePaise).toInt()
        return if (claimedPercentOff <= actual) Result.Ok
        else Result.Misleading("Claims $claimedPercentOff% off but the price is $actual% lower")
    }
}

fun formatRupees(paise: Long): String {
    val rupees = paise / 100
    val rem = paise % 100
    val grouped = groupIndian(rupees)
    return if (rem == 0L) "₹$grouped" else "₹$grouped.${rem.toString().padStart(2, '0')}"
}

/** Indian digit grouping: 1,00,000. */
private fun groupIndian(value: Long): String {
    val s = value.toString()
    if (s.length <= 3) return s
    val last3 = s.takeLast(3)
    val rest = s.dropLast(3)
    return rest.reversed().chunked(2).joinToString(",").reversed() + "," + last3
}
