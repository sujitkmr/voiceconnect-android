package com.voiceconnect.server

import kotlinx.serialization.Serializable

/** A failure with an HTTP status; the message is safe to show to users. */
class ApiError(val status: Int, override val message: String) : RuntimeException(message)

fun bad(msg: String = "Please check the details and try again."): Nothing = throw ApiError(400, msg)
fun unauthorized(): Nothing = throw ApiError(401, "Your session has ended. Please sign in again.")
fun forbidden(msg: String = "This action isn't allowed for your account."): Nothing = throw ApiError(403, msg)
fun notFound(msg: String = "This item is no longer available."): Nothing = throw ApiError(404, msg)

@Serializable data class ErrorDto(val message: String)

// Requests (same shapes as app/src/main/java/com/voiceconnect/app/data/remote/ApiService.kt)
@Serializable data class MobileOtpRequest(val mobile: String)
@Serializable data class EmailOtpRequest(val email: String)
@Serializable data class VerifyOtpRequest(val requestId: String, val code: String)
@Serializable data class FirebaseLoginRequest(val idToken: String)
@Serializable data class BasicsRequest(val fullName: String, val dateOfBirth: String, val city: String = "", val state: String = "")
@Serializable data class DetailsRequest(val languages: List<String>, val bio: String = "", val interests: List<String> = emptyList())
/**
 * Sign-up choice, locked once set: role is LISTENER or CALLER. [ratePerMinute] is used for listeners.
 * [gender] is accepted only from v1.3 apps (FEMALE meant listener) and is not stored.
 */
@Serializable data class RoleRequest(val role: String? = null, val ratePerMinute: Int? = null, val gender: String? = null)
@Serializable data class PayoutDetailsRequest(val legalName: String, val upiId: String, val pan: String)
@Serializable data class CallFeedbackRequest(val rating: Int? = null, val problem: String? = null, val note: String = "")
@Serializable data class RateRequest(val ratePerMinute: Int)
@Serializable data class ConsentRequest(val legalVersion: String, val acceptedTerms: Boolean, val acceptedPrivacy: Boolean, val acceptedGuidelines: Boolean)
@Serializable data class PlayPurchaseRequest(val productId: String, val purchaseToken: String, val orderId: String? = null)
@Serializable data class AlternativeOrderRequest(val productId: String, val externalTransactionToken: String)
@Serializable data class StartCallRequest(val peerId: String)
@Serializable data class EndCallRequest(val connectedSeconds: Int = 0)
@Serializable data class ReportRequest(val userId: String, val reason: String, val note: String = "", val callId: String? = null, val alsoBlock: Boolean = false)
@Serializable data class PushTokenRequest(val token: String)
@Serializable data class PublicDeletionOtpRequest(val mobile: String)
@Serializable data class PublicDeletionConfirmRequest(val requestId: String, val code: String)

// Responses
@Serializable data class OtpTicket(val requestId: String, val resendAfterSeconds: Int, val destinationMasked: String)
@Serializable data class AuthSession(val userId: String, val accessToken: String, val isNewUser: Boolean)
@Serializable data class DeletionReceipt(val requestId: String, val scheduledForEpochMs: Long)
@Serializable data class PageDto<T>(val items: List<T>, val nextCursor: String? = null)
@Serializable data class WalletDto(val balanceChips: Int)
@Serializable data class CatalogPackDto(val productId: String, val pricePaise: Long, val chips: Int, val mostPopular: Boolean = false)
@Serializable data class PromotionDto(val id: String, val extraPercent: Int, val startsAtEpochMs: Long, val endsAtEpochMs: Long, val productIds: List<String>)
@Serializable data class CatalogDto(val packs: List<CatalogPackDto>, val promotions: List<PromotionDto> = emptyList(), val serverTimeEpochMs: Long)
@Serializable data class CountDto(val count: Int)
@Serializable data class ReportSummary(val id: String, val reportedName: String, val reason: String, val status: String, val createdAtEpochMs: Long)

@Serializable
data class CallTicket(
    val callId: String,
    val peerId: String,
    val ratePerMinuteChips: Int,
    val balanceChips: Int,
    val graceSeconds: Int,
    val rtcToken: String,
    val rtcAppId: String = "",
    val rtcChannel: String = "",
    val rtcUid: Int = 0,
)

@Serializable data class CallReceipt(val callId: String, val connectedSeconds: Int, val chipsCharged: Int, val balanceChips: Int)

/** A call ringing for the signed-in user. */
@Serializable
data class IncomingCall(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callerAvatarUrl: String?,
    val callerCity: String,
    val createdAtEpochMs: Long,
    val callerInfo: com.voiceconnect.core.model.CallerInfo = com.voiceconnect.core.model.CallerInfo(),
)

/** Server view of a call, polled by both sides to learn when the other answered or hung up. */
@Serializable data class CallStatusDto(val callId: String, val status: String, val connectedSeconds: Int, val endReason: String? = null)

@Serializable data class ConfigDto(val agoraEnabled: Boolean, val firebaseLogin: Boolean, val otpTestMode: Boolean, val minAppVersion: String = "1.0.0")
