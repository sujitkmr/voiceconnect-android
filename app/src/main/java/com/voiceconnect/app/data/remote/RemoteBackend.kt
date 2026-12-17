package com.voiceconnect.app.data.remote

import android.content.Context
import android.net.Uri
import com.voiceconnect.app.BuildConfig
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
import com.voiceconnect.core.domain.Validators
import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.Page
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.WalletTransaction
import com.voiceconnect.core.payment.ChipCatalog
import com.voiceconnect.core.payment.ChipPack
import com.voiceconnect.core.payment.PackOffer
import com.voiceconnect.core.payment.Promotion
import com.voiceconnect.core.safety.ReportReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Production backend over HTTPS. All money and moderation decisions are made server-side. */
class RemoteBackend(
    private val context: Context,
    private val accessToken: () -> String?,
    okHttp: OkHttpClient,
    /** Called when the server rejects the saved login (expired, revoked or account removed). */
    private val onUnauthorized: () -> Unit,
) : Backend {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private val api: ApiService = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(
            okHttp.newBuilder()
                .addInterceptor(authInterceptor())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build(),
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ApiService::class.java)

    private fun authInterceptor() = Interceptor { chain ->
        val token = accessToken()
        val req = chain.request().newBuilder()
            .header("Accept", "application/json")
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .header("X-App-Version", BuildConfig.VERSION_NAME)
            .build()
        chain.proceed(req)
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        // Only a request sent with a token can mean "your login ended"; a wrong OTP before sign-in is not that.
        if (e.code() == 401 && accessToken() != null) onUnauthorized()
        val serverMessage = runCatching {
            e.response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorBody.serializer(), it).message }
        }.getOrNull()
        val msg = serverMessage?.takeIf { it.isNotBlank() && e.code() != 401 && e.code() < 500 } ?: when (e.code()) {
            400, 422 -> "Please check the details and try again."
            401 -> "Your session has ended. Please sign in again."
            402 -> "You don't have enough chips for this."
            403 -> "This action isn't allowed for your account."
            404 -> "This item is no longer available."
            409 -> "This was already done."
            429 -> "Too many attempts. Please wait a minute and try again."
            else -> "Our server had a problem. Please try again."
        }
        throw AppException(msg, e)
    } catch (e: IOException) {
        throw AppException("No internet connection. Check your network and try again.", e)
    }

    private fun filePart(name: String, uri: Uri): MultipartBody.Part {
        val resolver = context.contentResolver
        val type = resolver.getType(uri) ?: "image/jpeg"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw AppException("Couldn't read the selected file.")
        if (bytes.size > 8 * 1024 * 1024) throw AppException("Please choose an image under 8 MB.")
        return MultipartBody.Part.createFormData(name, "upload", bytes.toRequestBody(type.toMediaType()))
    }

    // Auth
    override suspend fun sendMobileOtp(mobile: String): OtpTicket = call { api.sendMobileOtp(MobileOtpRequest(Validators.normaliseIndianMobile(mobile))) }
    override suspend fun verifyMobileOtp(requestId: String, code: String): AuthSession = call { api.verifyMobileOtp(VerifyOtpRequest(requestId, code)) }
    override suspend fun sendEmailOtp(email: String): OtpTicket = call { api.sendEmailOtp(EmailOtpRequest(email.trim())) }
    override suspend fun verifyEmailOtp(requestId: String, code: String) = call { api.verifyEmailOtp(VerifyOtpRequest(requestId, code)) }
    override suspend fun logout() { runCatching { api.logout() } }

    // Profile
    private val _me = MutableStateFlow<MyProfile?>(null)
    override val me: StateFlow<MyProfile?> = _me
    override suspend fun refresh() {
        _me.value = call { api.me() }
        _balance.value = call { api.wallet() }.balanceChips
        _unread.value = call { api.unreadCount() }.count
    }
    override suspend fun saveBasics(fullName: String, dateOfBirth: LocalDate, city: String, state: String, avatar: Uri?) {
        _me.value = call { api.saveBasics(BasicsRequest(fullName.trim(), dateOfBirth.toString(), city.trim(), state.trim())) }
        if (avatar != null) _me.value = call { api.uploadAvatar(filePart("file", avatar)) }
    }
    override suspend fun saveDetails(languages: List<String>, bio: String, interests: List<String>) {
        _me.value = call { api.saveDetails(DetailsRequest(languages, bio.trim(), interests)) }
    }
    override suspend fun updateAvatar(photo: Uri) { _me.value = call { api.uploadAvatar(filePart("file", photo)) } }
    override suspend fun registerPushToken(token: String) { runCatching { api.pushToken(PushTokenRequest(token)) } }
    override suspend fun uploadSelfie(photo: Uri) { _me.value = call { api.uploadSelfie(filePart("file", photo)) } }
    override suspend fun uploadIdDocument(document: Uri) { _me.value = call { api.uploadId(filePart("file", document)) } }
    override suspend fun setRole(role: com.voiceconnect.core.model.UserRole, ratePerMinute: Int?) {
        _me.value = call { api.setRole(RoleRequest(role.name, ratePerMinute)) }
    }
    override suspend fun setRate(ratePerMinute: Int) { _me.value = call { api.setRate(RateRequest(ratePerMinute)) } }
    override suspend fun privacy(): PrivacySettings = call { api.privacy() }
    override suspend fun updatePrivacy(settings: PrivacySettings) { call { api.updatePrivacy(settings) } }
    override suspend fun completeOnboarding(legalVersion: String) {
        _me.value = call { api.completeOnboarding(ConsentRequest(legalVersion, true, true, true)) }
    }
    override suspend fun requestAccountDeletion(): DeletionReceipt = call { api.requestDeletion() }
    override suspend fun cancelAccountDeletion() = call { api.cancelDeletion() }

    // Discovery
    override suspend fun page(query: DiscoveryQuery, key: String?, pageSize: Int): Page<Profile> = call {
        val dto = api.profiles(query.search.ifBlank { null }, query.language, query.favouritesOnly, query.onlineOnly, key, pageSize)
        // Category and Star filters are applied here until the server supports them.
        val items = dto.items
            .filter { query.category == null || it.category == query.category }
            .filter { !query.starOnly || it.isStar }
        Page(items, dto.nextCursor)
    }
    override suspend fun profile(id: String): Profile = call { api.profile(id) }
    override suspend fun setFavourite(id: String, favourite: Boolean) = call { if (favourite) api.favourite(id) else api.unfavourite(id) }

    // Wallet
    private val _balance = MutableStateFlow(0)
    override val balance: StateFlow<Int> = _balance
    override suspend fun offers(): List<PackOffer> = call {
        val dto = api.catalog()
        ChipCatalog(dto.packs.map { ChipPack(it.productId, it.pricePaise, it.chips, it.mostPopular) })
            .offers(dto.promotions.map { Promotion(it.id, it.extraPercent, it.startsAtEpochMs, it.endsAtEpochMs, it.productIds.toSet()) }, dto.serverTimeEpochMs)
    }
    override suspend fun verifyPlayPurchase(productId: String, purchaseToken: String, orderId: String?): Int = call {
        api.verifyPlayPurchase(PlayPurchaseRequest(productId, purchaseToken, orderId)).balanceChips.also { _balance.value = it }
    }
    override suspend fun createAlternativeBillingOrder(productId: String, externalTransactionToken: String): AlternativeBillingOrder =
        call { api.createAlternativeOrder(AlternativeOrderRequest(productId, externalTransactionToken)) }
    override suspend fun transactions(key: String?, pageSize: Int): Page<WalletTransaction> = call {
        api.transactions(key, pageSize).let { Page(it.items, it.nextCursor) }
    }

    // Calls
    override suspend fun startCall(peerId: String): CallTicket = call { api.startCall(StartCallRequest(peerId)) }
    override suspend fun incoming(): List<IncomingCall> = call { api.incomingCalls() }
    override suspend fun accept(callId: String): CallTicket = call { api.acceptCall(callId) }
    override suspend fun decline(callId: String) = call { api.declineCall(callId) }
    override suspend fun heartbeat(callId: String): CallStatus = call { api.heartbeat(callId) }
    override suspend fun endCall(callId: String, connectedSeconds: Int): CallReceipt = call {
        api.endCall(callId, EndCallRequest(connectedSeconds)).also { _balance.value = it.balanceChips }
    }
    override suspend fun history(key: String?, pageSize: Int): Page<CallRecord> = call { api.calls(key, pageSize).let { Page(it.items, it.nextCursor) } }
    override suspend fun feedback(callId: String, rating: Int?, problem: com.voiceconnect.core.model.CallProblem?, note: String) =
        call { api.feedback(callId, CallFeedbackRequest(rating, problem?.name, note.take(500))) }

    // Earnings
    override suspend fun earnings() = call { api.earnings() }
    override suspend fun earningsHistory(key: String?, pageSize: Int): Page<com.voiceconnect.core.model.EarningEntry> =
        call { api.earningsHistory(key, pageSize).let { Page(it.items, it.nextCursor) } }
    override suspend fun savePayoutDetails(legalName: String, upiId: String, pan: String) =
        call { api.savePayoutDetails(PayoutDetailsRequest(legalName.trim(), upiId.trim(), pan)) }
    override suspend fun requestPayout() = call { api.requestPayout() }

    // Safety
    override suspend fun report(userId: String, reason: ReportReason, note: String, callId: String?, alsoBlock: Boolean) =
        call { api.report(ReportRequest(userId, reason.name, note.take(500), callId, alsoBlock)) }
    override suspend fun block(userId: String) = call { api.block(userId) }
    override suspend fun unblock(userId: String) = call { api.unblock(userId) }
    override suspend fun blockedUsers(): List<Profile> = call { api.blocked() }
    override suspend fun myReports(): List<ReportSummary> = call { api.myReports() }

    // Notifications
    private val _unread = MutableStateFlow(0)
    override val unreadCount: StateFlow<Int> = _unread
    override suspend fun page(key: String?, pageSize: Int): Page<AppNotification> = call {
        api.notifications(key, pageSize).let { Page(it.items, it.nextCursor) }
    }
    override suspend fun markAllRead() { call { api.markAllRead() }; _unread.value = 0 }

    override fun clearLocalState() {
        _me.value = null
        _balance.value = 0
        _unread.value = 0
    }
}
