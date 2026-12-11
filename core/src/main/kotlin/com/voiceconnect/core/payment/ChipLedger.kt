package com.voiceconnect.core.payment

/**
 * Chip ledger rules, mirrored from the server. Every change is an entry; the balance is their sum.
 * Credits are idempotent on the purchase reference so a retried verification never double-credits.
 */
class ChipLedger {
    enum class Kind { PURCHASE, PROMO_BONUS, CALL_CHARGE, REFUND_REVERSAL, ADJUSTMENT }

    data class Entry(val id: Long, val kind: Kind, val chips: Int, val reference: String, val atEpochMs: Long)

    sealed interface Result {
        data class Applied(val entry: Entry, val balance: Int) : Result
        data class Duplicate(val balance: Int) : Result
        data class Rejected(val reason: String, val balance: Int) : Result
    }

    private val entries = mutableListOf<Entry>()
    private val purchaseRefs = mutableSetOf<String>()
    private val reversedRefs = mutableSetOf<String>()
    private var nextId = 1L

    val balance: Int get() = entries.sumOf { it.chips }
    fun history(): List<Entry> = entries.toList()

    /** Credit after the purchase has been verified server-side (Play purchase token or alternative-billing payment). */
    fun creditPurchase(reference: String, chips: Int, promoChips: Int, atEpochMs: Long): Result {
        require(chips > 0 && promoChips >= 0)
        if (reference in purchaseRefs) return Result.Duplicate(balance)
        purchaseRefs += reference
        val e = add(Kind.PURCHASE, chips, reference, atEpochMs)
        if (promoChips > 0) add(Kind.PROMO_BONUS, promoChips, reference, atEpochMs)
        return Result.Applied(e, balance)
    }

    fun chargeCall(callId: String, chips: Int, atEpochMs: Long): Result {
        require(chips >= 0)
        if (entries.any { it.kind == Kind.CALL_CHARGE && it.reference == callId }) return Result.Duplicate(balance)
        if (chips > balance) return Result.Rejected("Insufficient chips", balance)
        return Result.Applied(add(Kind.CALL_CHARGE, -chips, callId, atEpochMs), balance)
    }

    /**
     * A refunded or voided purchase removes the chips it granted (including its promo chips).
     * If some were already spent the balance can go below zero; calls stay blocked until it is positive.
     */
    fun reversePurchase(reference: String, atEpochMs: Long): Result {
        if (reference !in purchaseRefs) return Result.Rejected("Unknown purchase", balance)
        if (reference in reversedRefs) return Result.Duplicate(balance)
        reversedRefs += reference
        val granted = entries.filter { it.reference == reference && (it.kind == Kind.PURCHASE || it.kind == Kind.PROMO_BONUS) }
            .sumOf { it.chips }
        return Result.Applied(add(Kind.REFUND_REVERSAL, -granted, reference, atEpochMs), balance)
    }

    private fun add(kind: Kind, chips: Int, reference: String, at: Long): Entry =
        Entry(nextId++, kind, chips, reference, at).also { entries += it }
}
