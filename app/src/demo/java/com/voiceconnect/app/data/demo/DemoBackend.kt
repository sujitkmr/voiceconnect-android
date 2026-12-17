package com.voiceconnect.app.data.demo

import android.net.Uri
import com.voiceconnect.app.data.AlternativeBillingOrder
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.AuthRepository
import com.voiceconnect.app.data.AuthSession
import com.voiceconnect.app.data.Backend
import com.voiceconnect.app.data.CallReceipt
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.data.CallStatus
import com.voiceconnect.app.data.CallTicket
import com.voiceconnect.app.data.IncomingCall
import com.voiceconnect.app.data.DeletionReceipt
import com.voiceconnect.app.data.DiscoveryQuery
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.data.NotificationRepository
import com.voiceconnect.app.data.OtpTicket
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.data.ReportSummary
import com.voiceconnect.app.data.SafetyRepository
import com.voiceconnect.app.data.WalletRepository
import com.voiceconnect.core.domain.AgeCheck
import com.voiceconnect.core.domain.AgePolicy
import com.voiceconnect.core.domain.Validators
import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallDirection
import com.voiceconnect.core.model.CallOutcome
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.UserRole
import com.voiceconnect.core.model.CallProblem
import com.voiceconnect.core.model.EarningEntry
import com.voiceconnect.core.model.EarningType
import com.voiceconnect.core.model.EarningsSummary
import com.voiceconnect.core.model.PayoutDetails
import com.voiceconnect.core.domain.Payouts
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.payment.RechargeBonus
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.Page
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.TransactionStatus
import com.voiceconnect.core.model.TransactionType
import com.voiceconnect.core.model.VerificationStatus
import com.voiceconnect.core.model.WalletTransaction
import com.voiceconnect.core.payment.CallMeter
import com.voiceconnect.core.payment.ChipCatalog
import com.voiceconnect.core.payment.ChipLedger
import com.voiceconnect.core.payment.PackOffer
import com.voiceconnect.core.safety.ContentScreen
import com.voiceconnect.core.safety.ReportReason
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID

/**
 * In-memory backend for the `demo` build flavour: development, UI tests and store screenshots.
 * It applies the same rules as the server (age gate, content screen, ledger, call metering) so the
 * app behaves realistically. It is not shipped in the `prod` flavour.
 *
 * Demo sign-in: any valid Indian mobile number, code 123456.
 */
class DemoBackend(
    /** The demo keeps accounts in memory only; after an app restart the saved login points at nobody. */
    private val onUnauthorized: () -> Unit = {},
) : Backend {

    private val mutex = Mutex()
    private val ledger = ChipLedger()
    private val catalog = ChipCatalog.DEFAULT
    private val screen = ContentScreen()
    private val now get() = System.currentTimeMillis()

    private val profiles = DemoData.profiles().associateBy { it.id }.toMutableMap()
    private val callerIds = DemoData.callerIds()
    private val earnings = mutableListOf<EarningEntry>()
    private var payoutDetails: PayoutDetails? = null
    private val ratings = mutableMapOf<String, Int>()
    private val favourites = mutableSetOf("p2", "p5")
    private val blocked = mutableSetOf<String>()
    private val reports = mutableListOf<ReportSummary>()
    private val calls = mutableListOf<CallRecord>()
    private val txns = mutableListOf<WalletTransaction>()
    private val notifications = DemoData.notifications(now).toMutableList()
    private val activeCalls = mutableMapOf<String, CallTicket>()
    private val callStartedAt = mutableMapOf<String, Long>()
    private val incomingIds = mutableSetOf<String>()
    /** The demo rings you once, shortly after sign-up, so the incoming-call screen can be tried. */
    private var demoIncomingAt: Long? = null
    private var demoIncomingDone = false
    private var privacy = PrivacySettings()
    private var mobile: String? = null

    private val _me = MutableStateFlow<MyProfile?>(null)
    override val me: StateFlow<MyProfile?> = _me
    private val _balance = MutableStateFlow(0)
    override val balance: StateFlow<Int> = _balance
    private val _unread = MutableStateFlow(notifications.count { !it.read })
    override val unreadCount: StateFlow<Int> = _unread

    init {
        // Welcome credit so reviewers can place a test call without paying.
        // Person's rule (v1.5.0): demo starts with ₹100.
        ledger.creditPurchase("welcome-bonus", DEMO_WELCOME_RUPEES, 0, now)
        txns += WalletTransaction("t0", TransactionType.ADJUSTMENT, DEMO_WELCOME_RUPEES, DEMO_WELCOME_RUPEES * 100L, TransactionStatus.COMPLETED, now, "welcome-bonus", "Welcome balance")
        _balance.value = ledger.balance
    }

    private suspend fun net() = delay(350)

    // ---- Auth ----

    override suspend fun sendMobileOtp(mobile: String): OtpTicket {
        net()
        val n = Validators.normaliseIndianMobile(mobile)
        Validators.mobileError(n)?.let { throw AppException(it) }
        this.mobile = n
        return OtpTicket(UUID.randomUUID().toString(), 30, Validators.maskMobile(n))
    }

    override suspend fun verifyMobileOtp(requestId: String, code: String): AuthSession {
        net()
        if (code != DEMO_OTP) throw AppException("That code is not correct. Check the SMS and try again.")
        val existing = _me.value
        if (existing == null) {
            _me.value = MyProfile(
                id = "me", fullName = "", displayName = "", dateOfBirth = "", city = "", state = "",
                languages = emptyList(), bio = "", interests = emptyList(), avatarUrl = null,
                phoneVerified = true, email = null, emailVerified = false,
                selfieStatus = VerificationStatus.NOT_STARTED, idStatus = VerificationStatus.NOT_STARTED,
                status = AccountStatus.ONBOARDING,
            )
        }
        return AuthSession("me", "demo-token-${UUID.randomUUID()}", isNewUser = existing == null)
    }

    override suspend fun sendEmailOtp(email: String): OtpTicket {
        net()
        Validators.emailError(email)?.let { throw AppException(it) }
        update { it.copy(email = email.trim(), emailVerified = false) }
        return OtpTicket(UUID.randomUUID().toString(), 30, email.trim())
    }

    override suspend fun verifyEmailOtp(requestId: String, code: String) {
        net()
        if (code != DEMO_OTP) throw AppException("That code is not correct.")
        update { it.copy(emailVerified = true) }
    }

    override suspend fun logout() {
        net()
    }

    /** The demo "server" lives in memory, so its data is kept; only the signed-in profile is forgotten. */
    override fun clearLocalState() {
        _me.value = null
    }

    // ---- Profile ----

    private fun update(f: (MyProfile) -> MyProfile) {
        _me.value = _me.value?.let(f)
    }

    override suspend fun refresh() {
        if (_me.value == null) { onUnauthorized(); return }
        finishDemoReviews()
        _balance.value = ledger.balance
    }

    override suspend fun saveBasics(fullName: String, dateOfBirth: LocalDate, city: String, state: String, avatar: Uri?) {
        net()
        if (AgePolicy.check(dateOfBirth, LocalDate.now()) !is AgeCheck.Adult) throw AppException("VoiceConnect is only for people aged 18 and over.")
        Validators.nameError(fullName)?.let { throw AppException(it) }
        if (screen.screen(fullName).isNotEmpty()) throw AppException("Please use your real name without contact details.")
        update {
            it.copy(
                fullName = fullName.trim(),
                displayName = fullName.trim().substringBefore(' '),
                dateOfBirth = dateOfBirth.toString(),
                city = city.trim(), state = state.trim(),
                avatarUrl = avatar?.toString() ?: it.avatarUrl,
            )
        }
    }

    override suspend fun saveDetails(languages: List<String>, bio: String, interests: List<String>) {
        net()
        if (languages.isEmpty()) throw AppException("Pick at least one language.")
        val issues = screen.screen(bio)
        if (issues.isNotEmpty()) throw AppException(issues.first().message)
        update { it.copy(languages = languages, bio = bio.trim(), interests = interests) }
    }

    /** The demo "reviews" a selfie or ID about 5 seconds after upload, so the whole listener flow can be tried. */
    private var selfieApprovedAt: Long? = null
    private var idApprovedAt: Long? = null

    override suspend fun uploadSelfie(photo: Uri) {
        delay(900)
        update { it.copy(selfieStatus = VerificationStatus.PENDING) }
        selfieApprovedAt = now + 5_000
    }

    override suspend fun uploadIdDocument(document: Uri) {
        delay(900)
        update { it.copy(idStatus = VerificationStatus.PENDING) }
        idApprovedAt = now + 5_000
    }

    private fun finishDemoReviews() {
        selfieApprovedAt?.let { if (now >= it) { update { p -> p.copy(selfieStatus = VerificationStatus.VERIFIED) }; selfieApprovedAt = null; notify("Selfie approved", "Callers can now find you.") } }
        idApprovedAt?.let { if (now >= it) { update { p -> p.copy(idStatus = VerificationStatus.VERIFIED) }; idApprovedAt = null; notify("ID verified", "You can now withdraw your earnings.") } }
    }

    private fun notify(title: String, body: String) {
        notifications += AppNotification(UUID.randomUUID().toString(), title, body, now, false)
        _unread.value = notifications.count { !it.read }
    }

    override suspend fun setRole(role: UserRole, ratePerMinute: Int?) {
        net()
        val current = _me.value?.role
        if (current != null && current != role) throw AppException("Your role can't be changed after sign-up.")
        val rate = if (role == UserRole.LISTENER) (ratePerMinute ?: ListenerRate.DEFAULT) else 0
        if (role == UserRole.LISTENER) ListenerRate.error(rate)?.let { throw AppException(it) }
        update { it.copy(role = role, ratePerMinuteChips = rate) }
    }

    override suspend fun setRate(ratePerMinute: Int) {
        net()
        if (_me.value?.isListener != true) throw AppException("Only listeners set a rate.")
        ListenerRate.error(ratePerMinute)?.let { throw AppException(it) }
        update { it.copy(ratePerMinuteChips = ratePerMinute) }
    }

    override suspend fun privacy(): PrivacySettings = privacy

    override suspend fun updatePrivacy(settings: PrivacySettings) {
        net()
        privacy = settings
    }

    override suspend fun completeOnboarding(legalVersion: String) {
        net()
        update { it.copy(status = AccountStatus.UNDER_REVIEW) }
        // In the demo the review completes straight away so every screen can be tried.
        update { it.copy(status = AccountStatus.ACTIVE) }
        // Listeners get one demo call from a caller shortly after sign-up, so the incoming-call screen can be tried.
        if (demoIncomingAt == null && _me.value?.isListener == true) demoIncomingAt = now + 25_000
    }

    override suspend fun requestAccountDeletion(): DeletionReceipt {
        net()
        update { it.copy(status = AccountStatus.PENDING_DELETION) }
        return DeletionReceipt("del-${UUID.randomUUID()}", now + 30L * 24 * 3600 * 1000)
    }

    override suspend fun updateAvatar(photo: Uri) {
        net()
        update { it.copy(avatarUrl = photo.toString()) }
    }

    override suspend fun registerPushToken(token: String) = Unit

    override suspend fun cancelAccountDeletion() {
        net()
        update { it.copy(status = AccountStatus.ACTIVE) }
    }

    // ---- Discovery ----

    override suspend fun page(query: DiscoveryQuery, key: String?, pageSize: Int): Page<Profile> {
        net()
        val q = query.search.trim().lowercase()
        // Callers browse listeners. Listeners don't browse: they receive calls.
        if (_me.value?.role != UserRole.CALLER) return Page(emptyList(), null)
        val all = profiles.values
            .filter { it.id !in callerIds }
            .filter { it.id !in blocked }
            .filter { !query.favouritesOnly || it.id in favourites }
            .filter { !query.onlineOnly || it.isOnline }
            .filter { query.language == null || query.language in it.languages }
            .filter { query.category == null || it.category == query.category }
            .filter { !query.starOnly || it.isStar }
            .filter {
                q.isEmpty() || it.displayName.lowercase().contains(q) || it.city.lowercase().contains(q) ||
                    it.state.lowercase().contains(q) || it.languages.any { l -> l.contains(q) }
            }
            .sortedWith(compareBy<Profile> { it.presence.ordinal }.thenBy { it.id.drop(1).toInt() })
            .map { it.copy(isFavorite = it.id in favourites) }
        val start = key?.toIntOrNull() ?: 0
        val items = all.drop(start).take(pageSize)
        val next = if (start + pageSize < all.size) (start + pageSize).toString() else null
        return Page(items, next)
    }

    override suspend fun profile(id: String): Profile {
        net()
        val p = profiles[id] ?: throw AppException("This profile is no longer available.")
        return p.copy(isFavorite = id in favourites)
    }

    override suspend fun setFavourite(id: String, favourite: Boolean) {
        if (favourite) favourites += id else favourites -= id
    }

    // ---- Wallet ----

    override suspend fun offers(): List<PackOffer> = catalog.offers(emptyList(), now)

    override suspend fun verifyPlayPurchase(productId: String, purchaseToken: String, orderId: String?): Int = mutex.withLock {
        net()
        val custom = RechargeBonus.rupeesFromCustomProductId(productId)
        val (chips, promo, paise) = if (custom != null) {
            RechargeBonus.customAmountError(custom.toString())?.let { throw AppException(it) }
            Triple(RechargeBonus.totalChips(custom), 0, custom * RechargeBonus.PAISE_PER_CHIP)
        } else {
            val offer = offers().firstOrNull { it.pack.productId == productId } ?: throw AppException("Unknown product.")
            Triple(offer.pack.chips, offer.promoChips, offer.pack.pricePaise)
        }
        val total = chips + promo
        val result = ledger.creditPurchase(purchaseToken, chips, promo, now)
        if (result is ChipLedger.Result.Applied) {
            txns += WalletTransaction(
                UUID.randomUUID().toString(), TransactionType.PURCHASE, total, paise,
                TransactionStatus.COMPLETED, now, orderId ?: purchaseToken.take(12), "Recharge of ${com.voiceconnect.core.payment.formatRupees(paise)}",
            )
        }
        _balance.value = ledger.balance
        ledger.balance
    }

    override suspend fun createAlternativeBillingOrder(productId: String, externalTransactionToken: String): AlternativeBillingOrder {
        throw AppException("UPI payments are not available yet.")
    }

    override suspend fun transactions(key: String?, pageSize: Int): Page<WalletTransaction> {
        net()
        val all = txns.sortedByDescending { it.createdAtEpochMs }
        val start = key?.toIntOrNull() ?: 0
        return Page(all.drop(start).take(pageSize), if (start + pageSize < all.size) (start + pageSize).toString() else null)
    }

    // ---- Calls ----

    override suspend fun startCall(peerId: String): CallTicket = mutex.withLock {
        net()
        if (_me.value?.role != UserRole.CALLER) throw AppException("Listeners receive calls; only callers can place them.")
        val peer = profiles[peerId] ?: throw AppException("This profile is no longer available.")
        if (peer.id in callerIds) throw AppException("You can only call listeners.")
        if (peerId in blocked) throw AppException("You have blocked this person.")
        if (!peer.isOnline) throw AppException("${peer.displayName} is offline right now.")
        if (peer.isBusy) throw AppException("${peer.displayName} is on another call. Try again in a few minutes.")
        val meter = CallMeter(peer.ratePerMinuteChips)
        if (!meter.canStart(ledger.balance)) throw AppException("You need at least ${peer.ratePerMinuteChips} chips to start this call.")
        val ticket = CallTicket(UUID.randomUUID().toString(), peerId, peer.ratePerMinuteChips, ledger.balance, meter.graceSeconds, "demo")
        activeCalls[ticket.callId] = ticket
        callStartedAt[ticket.callId] = now
        ticket
    }

    override suspend fun incoming(): List<IncomingCall> {
        finishDemoReviews()
        val at = demoIncomingAt ?: return emptyList()
        if (demoIncomingDone || now < at || now > at + 45_000 || activeCalls.isNotEmpty()) return emptyList()
        val p = profiles.getValue(DEMO_CALLER_ID)
        val info = com.voiceconnect.core.model.CallerInfo(isVerified = true, memberSinceEpochMs = now - 40L * 24 * 3600 * 1000, callsWithYou = 0, isNewUser = false)
        return listOf(IncomingCall(DEMO_INCOMING_ID, p.id, p.displayName, p.avatarUrl, p.city, at, info))
    }

    override suspend fun accept(callId: String): CallTicket = mutex.withLock {
        net()
        if (callId != DEMO_INCOMING_ID || demoIncomingDone) throw AppException("This call has ended.")
        demoIncomingDone = true
        val peer = profiles.getValue(DEMO_CALLER_ID)
        val ticket = CallTicket(callId, peer.id, _me.value?.ratePerMinuteChips ?: 2, ledger.balance, 10, "demo")
        activeCalls[callId] = ticket
        incomingIds += callId
        callStartedAt[callId] = now - 10_000
        ticket
    }

    override suspend fun decline(callId: String) {
        demoIncomingDone = true
        val peer = profiles.getValue(DEMO_CALLER_ID)
        calls += CallRecord(callId, peer.id, peer.displayName, peer.avatarUrl, CallDirection.INCOMING, now, 0, 0, CallOutcome.DECLINED)
    }

    /** Simulated server: an outgoing call rings for about 3 seconds, then is answered. */
    override suspend fun heartbeat(callId: String): CallStatus {
        val started = callStartedAt[callId] ?: return CallStatus(callId, "ENDED", 0, "HANGUP")
        if (callId !in activeCalls) return CallStatus(callId, "ENDED", 0, "HANGUP")
        val elapsed = now - started
        return if (elapsed < 3_000) CallStatus(callId, "RINGING") else CallStatus(callId, "CONNECTED", ((elapsed - 3_000) / 1000).toInt())
    }

    override suspend fun endCall(callId: String, connectedSeconds: Int): CallReceipt = mutex.withLock {
        val ticket = activeCalls.remove(callId) ?: throw AppException("Call not found.")
        val incoming = callId in incomingIds
        val meter = CallMeter(ticket.ratePerMinuteChips, ticket.graceSeconds)
        val billable = meter.maxConnectedSeconds(ledger.balance)?.let { connectedSeconds.coerceAtMost(it) } ?: connectedSeconds
        val charge = if (incoming) 0 else meter.chargeFor(billable)
        if (charge > 0) ledger.chargeCall(callId, charge, now)
        val peer = profiles.getValue(ticket.peerId)
        calls += CallRecord(
            callId, peer.id, peer.displayName, peer.avatarUrl, if (incoming) CallDirection.INCOMING else CallDirection.OUTGOING, now - connectedSeconds * 1000L,
            connectedSeconds, charge, if (connectedSeconds > 0) CallOutcome.COMPLETED else CallOutcome.MISSED,
        )
        if (charge > 0) {
            txns += WalletTransaction(
                UUID.randomUUID().toString(), TransactionType.CALL_CHARGE, -charge, null, TransactionStatus.COMPLETED,
                now, callId, "Call with ${peer.displayName} (@₹${ticket.ratePerMinuteChips}/min)",
            )
        }
        if (incoming) {
            // The demo caller pays this listener's rate; the listener earns per chip spent.
            val chips = meter.chargeFor(connectedSeconds)
            if (chips > 0) {
                earnings += EarningEntry(
                    UUID.randomUUID().toString(), EarningType.CALL_EARNING, Payouts.earningPaise(chips, Payouts.DEFAULT_PAISE_PER_CHIP), now,
                    "Call with ${peer.displayName} · ${(connectedSeconds + 59) / 60} min",
                )
            }
        }
        _balance.value = ledger.balance
        CallReceipt(callId, connectedSeconds, charge, ledger.balance)
    }

    override suspend fun feedback(callId: String, rating: Int?, problem: CallProblem?, note: String) {
        net()
        if (rating != null) {
            if (rating !in 1..5) throw AppException("Pick 1 to 5 stars")
            ratings[callId] = rating
        }
        if (problem != null) notify("We got your report", "Thanks for telling us about this call. Our team will check it and reply within 2 days.")
    }

    // ---- Earnings ----

    private fun summary(): EarningsSummary {
        val me = _me.value ?: throw AppException("Please sign in again.")
        if (!me.isListener) throw AppException("Only listeners earn.")
        return EarningsSummary(
            availablePaise = earnings.sumOf { it.amountPaise },
            lifetimePaise = earnings.filter { it.type == EarningType.CALL_EARNING }.sumOf { it.amountPaise },
            pendingPayoutPaise = earnings.filter { it.type == EarningType.PAYOUT && it.status == "REQUESTED" }.sumOf { -it.amountPaise },
            paisePerChip = Payouts.DEFAULT_PAISE_PER_CHIP,
            minPayoutPaise = DEMO_MIN_PAYOUT_PAISE,
            payoutDetails = payoutDetails,
            idVerified = me.idStatus == VerificationStatus.VERIFIED,
        )
    }

    override suspend fun earnings(): EarningsSummary { net(); finishDemoReviews(); return summary() }

    override suspend fun earningsHistory(key: String?, pageSize: Int): Page<EarningEntry> {
        net()
        val all = earnings.sortedByDescending { it.createdAtEpochMs }
        val start = key?.toIntOrNull() ?: 0
        return Page(all.drop(start).take(pageSize), if (start + pageSize < all.size) (start + pageSize).toString() else null)
    }

    override suspend fun savePayoutDetails(legalName: String, upiId: String, pan: String): EarningsSummary {
        net()
        Validators.nameError(legalName)?.let { throw AppException("Enter the name on your bank account") }
        Payouts.upiError(upiId)?.let { throw AppException(it) }
        Payouts.panError(pan)?.let { throw AppException(it) }
        payoutDetails = PayoutDetails(legalName.trim(), upiId.trim().lowercase(), Payouts.maskPan(pan))
        return summary()
    }

    override suspend fun requestPayout(): EarningsSummary {
        net()
        val s = summary()
        Payouts.requestError(s.availablePaise, s.minPayoutPaise, s.payoutDetails != null, s.idVerified)?.let { throw AppException(it) }
        if (s.pendingPayoutPaise > 0) throw AppException("You already have a withdrawal in progress. You can ask again once it's paid.")
        earnings += EarningEntry(
            UUID.randomUUID().toString(), EarningType.PAYOUT, -s.availablePaise, now, "Withdrawal to ${s.payoutDetails?.upiId}", "REQUESTED",
        )
        notify("Withdrawal requested", "${Payouts.rupees(s.availablePaise)} will reach ${s.payoutDetails?.upiId} within 3 working days.")
        return summary()
    }

    override suspend fun history(key: String?, pageSize: Int): Page<CallRecord> {
        net()
        val all = calls.sortedByDescending { it.startedAtEpochMs }
        val start = key?.toIntOrNull() ?: 0
        return Page(all.drop(start).take(pageSize), if (start + pageSize < all.size) (start + pageSize).toString() else null)
    }

    // ---- Safety ----

    override suspend fun report(userId: String, reason: ReportReason, note: String, callId: String?, alsoBlock: Boolean) {
        net()
        val name = profiles[userId]?.displayName ?: "User"
        reports += ReportSummary(UUID.randomUUID().toString(), name, reason.label, "Under review", now)
        if (alsoBlock) blocked += userId
    }

    override suspend fun block(userId: String) {
        net()
        blocked += userId
        favourites -= userId
    }

    override suspend fun unblock(userId: String) {
        net()
        blocked -= userId
    }

    override suspend fun blockedUsers(): List<Profile> = blocked.mapNotNull { profiles[it] }

    override suspend fun myReports(): List<ReportSummary> = reports.sortedByDescending { it.createdAtEpochMs }

    // ---- Notifications ----

    override suspend fun page(key: String?, pageSize: Int): Page<AppNotification> {
        net()
        val start = key?.toIntOrNull() ?: 0
        val all = notifications.sortedByDescending { it.createdAtEpochMs }
        return Page(all.drop(start).take(pageSize), if (start + pageSize < all.size) (start + pageSize).toString() else null)
    }

    override suspend fun markAllRead() {
        notifications.replaceAll { it.copy(read = true) }
        _unread.value = 0
    }

    companion object {
        const val DEMO_OTP = "123456"
        const val DEMO_WELCOME_RUPEES = 100
        /** Low in the demo so a withdrawal can be tried after one short call. */
        private const val DEMO_MIN_PAYOUT_PAISE = 100L
        private const val DEMO_INCOMING_ID = "demo-incoming-1"
        /** Arjun, a caller, rings a listener in the demo. */
        private const val DEMO_CALLER_ID = "p2"
    }
}
