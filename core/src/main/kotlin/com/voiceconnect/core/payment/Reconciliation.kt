package com.voiceconnect.core.payment

enum class PaymentChannel { GOOGLE_PLAY, ALTERNATIVE_BILLING }

/** A purchase as recorded in our ledger. */
data class LedgerPurchase(val reference: String, val channel: PaymentChannel, val pricePaise: Long, val refunded: Boolean)

/** A purchase as reported by the payment provider (Play orders report or the alternative PSP settlement file). */
data class ProviderRecord(val reference: String, val channel: PaymentChannel, val amountPaise: Long, val refunded: Boolean)

data class ReconciliationReport(
    val matched: List<String>,
    /** Paid at the provider but never credited: credit or refund the user. */
    val missingInLedger: List<ProviderRecord>,
    /** Credited but unknown to the provider: investigate for fraud, then reverse. */
    val missingAtProvider: List<LedgerPurchase>,
    val amountMismatches: List<Pair<LedgerPurchase, ProviderRecord>>,
    /** Refunded at the provider but chips not yet reversed. */
    val refundsToReverse: List<String>,
) {
    val isClean: Boolean
        get() = missingInLedger.isEmpty() && missingAtProvider.isEmpty() && amountMismatches.isEmpty() && refundsToReverse.isEmpty()
}

/** Daily reconciliation job logic. Runs per channel on the server; exposed here so it is unit tested. */
object Reconciliation {
    fun reconcile(ledger: List<LedgerPurchase>, provider: List<ProviderRecord>): ReconciliationReport {
        val byRefLedger = ledger.associateBy { it.reference }
        val byRefProvider = provider.associateBy { it.reference }
        val matched = mutableListOf<String>()
        val mismatches = mutableListOf<Pair<LedgerPurchase, ProviderRecord>>()
        val refunds = mutableListOf<String>()
        for ((ref, l) in byRefLedger) {
            val p = byRefProvider[ref] ?: continue
            if (l.pricePaise != p.amountPaise || l.channel != p.channel) mismatches += l to p else matched += ref
            if (p.refunded && !l.refunded) refunds += ref
        }
        return ReconciliationReport(
            matched = matched.sorted(),
            missingInLedger = provider.filter { it.reference !in byRefLedger },
            missingAtProvider = ledger.filter { it.reference !in byRefProvider },
            amountMismatches = mismatches,
            refundsToReverse = refunds.sorted(),
        )
    }
}
