package com.voiceconnect.app.data.remote

import com.voiceconnect.app.data.AlternativeBillingOrder
import com.voiceconnect.app.data.AuthSession
import com.voiceconnect.app.data.CallReceipt
import com.voiceconnect.app.data.CallStatus
import com.voiceconnect.app.data.CallTicket
import com.voiceconnect.app.data.IncomingCall
import com.voiceconnect.app.data.DeletionReceipt
import com.voiceconnect.app.data.OtpTicket
import com.voiceconnect.app.data.ReportSummary
import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.WalletTransaction
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/** REST contract with the VoiceConnect server. The full contract is in docs/api-contract.md. */
interface ApiService {
    @POST("auth/otp/mobile") suspend fun sendMobileOtp(@Body body: MobileOtpRequest): OtpTicket
    @POST("auth/otp/mobile/verify") suspend fun verifyMobileOtp(@Body body: VerifyOtpRequest): AuthSession
    @POST("auth/otp/email") suspend fun sendEmailOtp(@Body body: EmailOtpRequest): OtpTicket
    @POST("auth/otp/email/verify") suspend fun verifyEmailOtp(@Body body: VerifyOtpRequest)
    @POST("auth/logout") suspend fun logout()

    @GET("me") suspend fun me(): MyProfile
    @PUT("me/basics") suspend fun saveBasics(@Body body: BasicsRequest): MyProfile
    @PUT("me/details") suspend fun saveDetails(@Body body: DetailsRequest): MyProfile
    @Multipart @POST("me/avatar") suspend fun uploadAvatar(@Part file: MultipartBody.Part): MyProfile
    @Multipart @POST("me/verification/selfie") suspend fun uploadSelfie(@Part file: MultipartBody.Part): MyProfile
    @Multipart @POST("me/verification/id") suspend fun uploadId(@Part file: MultipartBody.Part): MyProfile
    @PUT("me/role") suspend fun setRole(@Body body: RoleRequest): MyProfile
    @PUT("me/rate") suspend fun setRate(@Body body: RateRequest): MyProfile
    @GET("me/privacy") suspend fun privacy(): PrivacySettings
    @PUT("me/privacy") suspend fun updatePrivacy(@Body body: PrivacySettings): PrivacySettings
    @POST("me/onboarding/complete") suspend fun completeOnboarding(@Body body: ConsentRequest): MyProfile
    @POST("me/deletion") suspend fun requestDeletion(): DeletionReceipt
    @DELETE("me/deletion") suspend fun cancelDeletion()
    @PUT("me/push-token") suspend fun pushToken(@Body body: PushTokenRequest)

    @GET("profiles") suspend fun profiles(
        @Query("q") search: String?,
        @Query("language") language: String?,
        @Query("favourites") favouritesOnly: Boolean,
        @Query("online") onlineOnly: Boolean,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int,
    ): PageDto<Profile>
    @GET("profiles/{id}") suspend fun profile(@Path("id") id: String): Profile
    @PUT("profiles/{id}/favourite") suspend fun favourite(@Path("id") id: String)
    @DELETE("profiles/{id}/favourite") suspend fun unfavourite(@Path("id") id: String)

    @GET("wallet") suspend fun wallet(): WalletDto
    @GET("wallet/catalog") suspend fun catalog(): CatalogDto
    @POST("wallet/purchases/play") suspend fun verifyPlayPurchase(@Body body: PlayPurchaseRequest): WalletDto
    @POST("wallet/purchases/alternative") suspend fun createAlternativeOrder(@Body body: AlternativeOrderRequest): AlternativeBillingOrder
    @GET("wallet/transactions") suspend fun transactions(@Query("cursor") cursor: String?, @Query("limit") limit: Int): PageDto<WalletTransaction>

    @POST("calls") suspend fun startCall(@Body body: StartCallRequest): CallTicket
    @POST("calls/{id}/end") suspend fun endCall(@Path("id") id: String, @Body body: EndCallRequest): CallReceipt
    @GET("calls/incoming") suspend fun incomingCalls(): List<IncomingCall>
    @POST("calls/{id}/accept") suspend fun acceptCall(@Path("id") id: String): CallTicket
    @POST("calls/{id}/decline") suspend fun declineCall(@Path("id") id: String)
    @POST("calls/{id}/heartbeat") suspend fun heartbeat(@Path("id") id: String): CallStatus
    @POST("calls/{id}/feedback") suspend fun feedback(@Path("id") id: String, @Body body: CallFeedbackRequest)
    @GET("earnings") suspend fun earnings(): com.voiceconnect.core.model.EarningsSummary
    @GET("earnings/history") suspend fun earningsHistory(@Query("cursor") cursor: String?, @Query("limit") limit: Int): PageDto<com.voiceconnect.core.model.EarningEntry>
    @PUT("earnings/payout-details") suspend fun savePayoutDetails(@Body body: PayoutDetailsRequest): com.voiceconnect.core.model.EarningsSummary
    @POST("earnings/payouts") suspend fun requestPayout(): com.voiceconnect.core.model.EarningsSummary
    @GET("calls") suspend fun calls(@Query("cursor") cursor: String?, @Query("limit") limit: Int): PageDto<CallRecord>

    @POST("reports") suspend fun report(@Body body: ReportRequest)
    @GET("reports/mine") suspend fun myReports(): List<ReportSummary>
    @PUT("blocks/{id}") suspend fun block(@Path("id") id: String)
    @DELETE("blocks/{id}") suspend fun unblock(@Path("id") id: String)
    @GET("blocks") suspend fun blocked(): List<Profile>

    @GET("notifications") suspend fun notifications(@Query("cursor") cursor: String?, @Query("limit") limit: Int): PageDto<AppNotification>
    @POST("notifications/read-all") suspend fun markAllRead()
    @GET("notifications/unread-count") suspend fun unreadCount(): CountDto
}

@Serializable data class MobileOtpRequest(val mobile: String)
@Serializable data class EmailOtpRequest(val email: String)
@Serializable data class VerifyOtpRequest(val requestId: String, val code: String)
@Serializable data class BasicsRequest(val fullName: String, val dateOfBirth: String, val city: String, val state: String)
@Serializable data class DetailsRequest(val languages: List<String>, val bio: String, val interests: List<String>)
@Serializable data class RoleRequest(val role: String, val ratePerMinute: Int? = null)
@Serializable data class CallFeedbackRequest(val rating: Int? = null, val problem: String? = null, val note: String = "")
@Serializable data class PayoutDetailsRequest(val legalName: String, val upiId: String, val pan: String)
@Serializable data class RateRequest(val ratePerMinute: Int)
@Serializable data class ConsentRequest(val legalVersion: String, val acceptedTerms: Boolean, val acceptedPrivacy: Boolean, val acceptedGuidelines: Boolean)
@Serializable data class PageDto<T>(val items: List<T>, val nextCursor: String? = null)
@Serializable data class WalletDto(val balanceChips: Int)
@Serializable data class CatalogPackDto(val productId: String, val pricePaise: Long, val chips: Int, val mostPopular: Boolean = false)
@Serializable data class PromotionDto(val id: String, val extraPercent: Int, val startsAtEpochMs: Long, val endsAtEpochMs: Long, val productIds: List<String>)
@Serializable data class CatalogDto(val packs: List<CatalogPackDto>, val promotions: List<PromotionDto> = emptyList(), val serverTimeEpochMs: Long)
@Serializable data class PlayPurchaseRequest(val productId: String, val purchaseToken: String, val orderId: String?)
@Serializable data class AlternativeOrderRequest(val productId: String, val externalTransactionToken: String)
@Serializable data class StartCallRequest(val peerId: String)
@Serializable data class EndCallRequest(val connectedSeconds: Int)
@Serializable data class ReportRequest(val userId: String, val reason: String, val note: String, val callId: String?, val alsoBlock: Boolean)
@Serializable data class CountDto(val count: Int)
@Serializable data class PushTokenRequest(val token: String)
@Serializable data class ErrorBody(val message: String? = null)
