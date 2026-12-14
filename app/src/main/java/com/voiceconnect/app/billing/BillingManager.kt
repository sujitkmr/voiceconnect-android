package com.voiceconnect.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.UserChoiceBillingListener
import com.android.billingclient.api.UserChoiceDetails
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryPurchasesAsync
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.WalletRepository
import com.voiceconnect.core.payment.RechargeBonus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import kotlin.coroutines.resume

sealed interface BillingEvent {
    data class Credited(val balance: Int) : BillingEvent
    data object Pending : BillingEvent
    data object Cancelled : BillingEvent
    data class Failed(val message: String) : BillingEvent
    /** The user chose UPI in Play's user choice screen; open this checkout. */
    data class OpenAlternativeCheckout(val url: String) : BillingEvent
}

/**
 * Google Play Billing for chip packs (consumable in-app products).
 *
 * Flow: launch Play purchase -> Play returns a purchase token -> the server verifies it with the
 * Google Play Developer API and credits chips once per token -> the app consumes the purchase.
 * If the app dies mid-way, [restorePending] re-sends unconsumed purchases on the next start; the
 * server credit is idempotent, so this never double-credits.
 *
 * India user choice billing: when [BuildConfig.USER_CHOICE_BILLING_ENABLED] is true (only after Google
 * approves enrolment), Play shows its own choice screen. If the user picks the alternative (UPI) option,
 * [UserChoiceBillingListener] receives an external transaction token; the server creates the UPI order,
 * and must report the transaction to Google within 24 hours.
 */
class BillingManager(
    context: Context,
    private val wallet: WalletRepository,
    private val scope: CoroutineScope,
    private val userIdProvider: () -> String?,
) {
    private val events = Channel<BillingEvent>(Channel.BUFFERED)
    val billingEvents: Flow<BillingEvent> = events.receiveAsFlow()

    private val purchasesListener = PurchasesUpdatedListener { result, purchases ->
        when (result.responseCode) {
            BillingResponseCode.OK -> purchases.orEmpty().forEach { scope.launch { handlePurchase(it) } }
            BillingResponseCode.USER_CANCELED -> events.trySend(BillingEvent.Cancelled)
            BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { restorePending() }
            else -> events.trySend(BillingEvent.Failed(messageFor(result)))
        }
    }

    private val userChoiceListener = UserChoiceBillingListener { details: UserChoiceDetails ->
        scope.launch {
            try {
                val productId = details.products.firstOrNull()?.id ?: throw AppException("No product selected.")
                val order = wallet.createAlternativeBillingOrder(productId, details.externalTransactionToken)
                events.send(BillingEvent.OpenAlternativeCheckout(order.checkoutUrl))
            } catch (e: AppException) {
                events.send(BillingEvent.Failed(e.userMessage))
            }
        }
    }

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(purchasesListener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .apply { if (BuildConfig.USER_CHOICE_BILLING_ENABLED) enableUserChoiceBilling(userChoiceListener) }
        .build()

    private val productCache = mutableMapOf<String, ProductDetails>()

    private suspend fun ensureConnected(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    // Next call reconnects.
                }
            })
        }
    }

    /** Play's localised prices by product ID, used to show the exact price Play will charge. */
    suspend fun loadProducts(productIds: List<String>): Map<String, ProductDetails> {
        if (!ensureConnected()) return emptyMap()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                productIds.map {
                    QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
                },
            )
            .build()
        val list = suspendCancellableCoroutine<List<ProductDetails>> { cont ->
            client.queryProductDetailsAsync(params) { result, details ->
                val items = if (result.responseCode == BillingResponseCode.OK) details.productDetailsList else emptyList()
                if (cont.isActive) cont.resume(items)
            }
        }
        list.forEach { productCache[it.productId] = it }
        return list.associateBy { it.productId }
    }

    fun formattedPrice(productId: String): String? = productCache[productId]?.oneTimePurchaseOfferDetails?.formattedPrice

    suspend fun purchase(activity: Activity, productId: String) {
        if (BuildConfig.DEMO_BACKEND) {
            // Demo build: there is no Play listing to sell from, so simulate a completed purchase. No money is charged.
            try {
                val balance = wallet.verifyPlayPurchase(productId, "demo-${java.util.UUID.randomUUID()}", null)
                events.send(BillingEvent.Credited(balance))
            } catch (e: AppException) {
                events.send(BillingEvent.Failed(e.userMessage))
            }
            return
        }
        if (!ensureConnected()) {
            events.send(BillingEvent.Failed("Google Play isn't available. Check that Play Store is installed and signed in."))
            return
        }
        val details = productCache[productId] ?: loadProducts(listOf(productId))[productId]
        if (details == null) {
            // Happens when the app wasn't installed from Google Play, or the packs aren't set up in Play Console yet.
            events.send(BillingEvent.Failed("Chips can be bought once VoiceConnect is installed from Google Play. This copy was installed directly, so Play can't sell to it yet."))
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .apply { details.oneTimePurchaseOfferDetailsList?.firstOrNull()?.offerToken?.let { setOfferToken(it) } }
            .build()
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .apply { userIdProvider()?.let { setObfuscatedAccountId(sha256(it)) } }
            .build()
        val result = client.launchBillingFlow(activity, flow)
        if (result.responseCode != BillingResponseCode.OK) events.send(BillingEvent.Failed(messageFor(result)))
    }

    /**
     * Custom recharge amount (₹101 and up). Google Play only sells fixed products, so a custom amount needs the
     * UPI (alternative billing) checkout. The demo build simulates it; the live build says so until UPI is switched on.
     */
    suspend fun purchaseCustom(rupees: Int) {
        RechargeBonus.customAmountError(rupees.toString())?.let { events.send(BillingEvent.Failed(it)); return }
        if (BuildConfig.DEMO_BACKEND) {
            try {
                val balance = wallet.verifyPlayPurchase(RechargeBonus.customProductId(rupees), "demo-${java.util.UUID.randomUUID()}", null)
                events.send(BillingEvent.Credited(balance))
            } catch (e: AppException) {
                events.send(BillingEvent.Failed(e.userMessage))
            }
            return
        }
        events.send(BillingEvent.Failed("Custom amounts open once UPI payments are switched on. Please pick a pack for now."))
    }

    /** Re-verifies purchases that were paid but not yet consumed (app killed, network lost). */
    suspend fun restorePending() {
        if (!ensureConnected()) return
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params).purchasesList.forEach { handlePurchase(it) }
    }

    private suspend fun handlePurchase(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> {
                // e.g. UPI collect awaiting approval in Play. Chips are credited when it completes.
                events.send(BillingEvent.Pending)
                return
            }
            Purchase.PurchaseState.PURCHASED -> Unit
            else -> return
        }
        try {
            val productId = purchase.products.firstOrNull() ?: return
            val balance = wallet.verifyPlayPurchase(productId, purchase.purchaseToken, purchase.orderId)
            client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build())
            events.send(BillingEvent.Credited(balance))
        } catch (e: AppException) {
            // Not consumed: it will be retried by restorePending() and refunded by Play after 3 days if never acknowledged.
            events.send(BillingEvent.Failed(e.userMessage))
        }
    }

    private fun messageFor(result: BillingResult): String = when (result.responseCode) {
        BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.SERVICE_DISCONNECTED -> "Google Play is not reachable. Try again."
        BillingResponseCode.BILLING_UNAVAILABLE -> "Purchases are not available on this device or account."
        BillingResponseCode.ITEM_UNAVAILABLE -> "This pack isn't available right now."
        BillingResponseCode.NETWORK_ERROR -> "No internet connection. Check your network and try again."
        else -> "The payment didn't go through. Please try again."
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
