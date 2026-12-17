package com.voiceconnect.app.data

import android.net.Uri
import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.CallProblem
import com.voiceconnect.core.model.CallerInfo
import com.voiceconnect.core.model.EarningEntry
import com.voiceconnect.core.model.EarningsSummary
import com.voiceconnect.core.model.UserRole
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.Page
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.WalletTransaction
import com.voiceconnect.core.payment.PackOffer
import com.voiceconnect.core.safety.ReportReason
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** A failure the UI can show as-is. Network and server errors are mapped to one of these. */
class AppException(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

@Serializable
data class OtpTicket(val requestId: String, val resendAfterSeconds: Int, val destinationMasked: String)

@Serializable
data class AuthSession(val userId: String, val accessToken: String, val isNewUser: Boolean)

interface AuthRepository {
    suspend fun sendMobileOtp(mobile: String): OtpTicket
    suspend fun verifyMobileOtp(requestId: String, code: String): AuthSession
    suspend fun sendEmailOtp(email: String): OtpTicket
    suspend fun verifyEmailOtp(requestId: String, code: String)
    suspend fun logout()
}

interface ProfileRepository {
    val me: StateFlow<MyProfile?>
    suspend fun refresh()
    suspend fun saveBasics(fullName: String, dateOfBirth: LocalDate, city: String, state: String, avatar: Uri?)
    suspend fun saveDetails(languages: List<String>, bio: String, interests: List<String>)
    suspend fun updateAvatar(photo: Uri)
    suspend fun uploadSelfie(photo: Uri)
    suspend fun uploadIdDocument(document: Uri)
    /** Sets the role once at sign-up (listener with [ratePerMinute], or caller). Anyone can pick either. Locked afterwards. */
    suspend fun setRole(role: UserRole, ratePerMinute: Int?)
    /** Listener only: change the per-minute rate. */
    suspend fun setRate(ratePerMinute: Int)
    suspend fun privacy(): PrivacySettings
    suspend fun updatePrivacy(settings: PrivacySettings)
    /** Records acceptance of the Terms, Privacy Policy and Community Guidelines at [legalVersion]. */
    suspend fun completeOnboarding(legalVersion: String)
    suspend fun requestAccountDeletion(): DeletionReceipt
    suspend fun cancelAccountDeletion()
    /** Firebase Cloud Messaging token, so the server can ring this phone when the app is closed. */
    suspend fun registerPushToken(token: String)
}

@Serializable
data class DeletionReceipt(val requestId: String, val scheduledForEpochMs: Long)

data class DiscoveryQuery(
    val search: String = "",
    val language: String? = null,
    val favouritesOnly: Boolean = false,
    val onlineOnly: Boolean = false,
    /** One of [com.voiceconnect.core.model.LISTENER_CATEGORIES], or null for all. */
    val category: String? = null,
    val starOnly: Boolean = false,
)

interface DiscoveryRepository {
    suspend fun page(query: DiscoveryQuery, key: String?, pageSize: Int): Page<Profile>
    suspend fun profile(id: String): Profile
    suspend fun setFavourite(id: String, favourite: Boolean)
}

@Serializable
data class AlternativeBillingOrder(val orderId: String, val checkoutUrl: String)

interface WalletRepository {
    val balance: StateFlow<Int>
    suspend fun refresh()
    suspend fun offers(): List<PackOffer>
    /** Sends a Play purchase token to the server, which verifies it with the Play Developer API and credits chips. */
    suspend fun verifyPlayPurchase(productId: String, purchaseToken: String, orderId: String?): Int
    /** Creates an order with the alternative (UPI) provider after the user picked it in Play's choice screen. */
    suspend fun createAlternativeBillingOrder(productId: String, externalTransactionToken: String): AlternativeBillingOrder
    suspend fun transactions(key: String?, pageSize: Int): Page<WalletTransaction>
}

@Serializable
data class CallTicket(
    val callId: String,
    val peerId: String,
    val ratePerMinuteChips: Int,
    val balanceChips: Int,
    val graceSeconds: Int,
    val rtcToken: String,
    /** Voice provider (Agora) app ID; empty when the server has no voice provider configured. */
    val rtcAppId: String = "",
    val rtcChannel: String = "",
    val rtcUid: Int = 0,
)

/** A call ringing for the signed-in user. */
@Serializable
data class IncomingCall(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callerAvatarUrl: String? = null,
    val callerCity: String = "",
    val createdAtEpochMs: Long = 0,
    val callerInfo: CallerInfo = CallerInfo(),
)

/** The server's view of a call: RINGING, CONNECTED or ENDED (with a reason such as DECLINED or MISSED). */
@Serializable
data class CallStatus(val callId: String, val status: String, val connectedSeconds: Int = 0, val endReason: String? = null)

@Serializable
data class CallReceipt(val callId: String, val connectedSeconds: Int, val chipsCharged: Int, val balanceChips: Int)

interface CallRepository {
    suspend fun startCall(peerId: String): CallTicket
    /** Calls ringing for me right now. Polled while the app is open. */
    suspend fun incoming(): List<IncomingCall>
    suspend fun accept(callId: String): CallTicket
    suspend fun decline(callId: String)
    /** Keeps the call alive on the server and returns its state, so each side learns when the other answers or hangs up. */
    suspend fun heartbeat(callId: String): CallStatus
    suspend fun endCall(callId: String, connectedSeconds: Int): CallReceipt
    suspend fun history(key: String?, pageSize: Int): Page<CallRecord>
    /** Caller's 1-5 star rating and/or a problem report for an ended call. */
    suspend fun feedback(callId: String, rating: Int?, problem: CallProblem?, note: String)
}

/** Listener earnings: ₹ per chip spent with them, withdrawn to UPI once their ID is verified. */
interface EarningsRepository {
    suspend fun earnings(): EarningsSummary
    suspend fun earningsHistory(key: String?, pageSize: Int): Page<EarningEntry>
    suspend fun savePayoutDetails(legalName: String, upiId: String, pan: String): EarningsSummary
    suspend fun requestPayout(): EarningsSummary
}

@Serializable
data class ReportSummary(val id: String, val reportedName: String, val reason: String, val status: String, val createdAtEpochMs: Long)

interface SafetyRepository {
    suspend fun report(userId: String, reason: ReportReason, note: String, callId: String?, alsoBlock: Boolean)
    suspend fun block(userId: String)
    suspend fun unblock(userId: String)
    suspend fun blockedUsers(): List<Profile>
    suspend fun myReports(): List<ReportSummary>
}

interface NotificationRepository {
    val unreadCount: StateFlow<Int>
    suspend fun page(key: String?, pageSize: Int): Page<AppNotification>
    suspend fun markAllRead()
}

/** Everything the app needs from a server. Implemented by the demo (in-memory) and prod (HTTPS) backends. */
interface Backend :
    AuthRepository, ProfileRepository, DiscoveryRepository, WalletRepository,
    CallRepository, SafetyRepository, NotificationRepository, EarningsRepository {
    /** Forgets everything cached in memory for the signed-in user (profile, balance, unread count). */
    fun clearLocalState()
}
