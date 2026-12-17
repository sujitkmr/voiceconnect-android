package com.voiceconnect.server

import com.voiceconnect.core.model.PrivacySettings
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticResources
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("voiceconnect")

fun main() {
    val config = Config.fromEnv()
    val db = Db(config).also { it.migrate() }
    val services = Services(config, db)
    if (config.otpTestMode) log.warn("OTP_TEST_MODE is on: every number logs in with code ${Services.TEST_OTP}. Turn it off before real users join.")
    if (!config.agoraEnabled) log.warn("AGORA_APP_ID is not set: calls will ring and bill, but carry no audio.")
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") { voiceConnect(services) }.start(wait = true)
}

@Serializable data class RequestIdDto(val requestId: String)
@Serializable data class HealthDto(val ok: Boolean, val version: String)

val ApiJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun Application.voiceConnect(s: Services, runSweeper: Boolean = true) {
    install(XForwardedHeaders)
    install(ContentNegotiation) { json(ApiJson) }
    install(StatusPages) {
        exception<ApiError> { call, e -> call.respond(HttpStatusCode.fromValue(e.status), ErrorDto(e.message)) }
        exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ErrorDto("Please check the details and try again.")) }
        exception<Throwable> { call, e ->
            log.error("Unhandled error", e)
            call.respond(HttpStatusCode.InternalServerError, ErrorDto("Our server had a problem. Please try again."))
        }
    }

    if (runSweeper) {
        launch(Dispatchers.IO) {
            while (isActive) {
                runCatching { s.sweepCalls() }.onFailure { log.warn("Sweep failed", it) }
                runCatching { s.reverseVoidedPurchases() }.onFailure { log.warn("Voided purchases check failed", it) }
                delay(10_000)
            }
        }
    }

    routing {
        get("/health") { call.respond(HealthDto(true, "1.4.0")) }
        staticResources("/", "site") {
            default("index.html")
            extensions("html")
        }
        get("/admin") { call.respondText(adminPage(), ContentType.Text.Html) }

        route("/v1") {
            get("config") { call.respond(ConfigDto(s.config.agoraEnabled, s.firebase.configured, s.config.otpTestMode)) }

            // ---- auth
            post("auth/otp/mobile") { call.respond(io { s.sendMobileOtp(call.receive<MobileOtpRequest>().mobile, call.ip()) }) }
            post("auth/otp/mobile/verify") { val r = call.receive<VerifyOtpRequest>(); call.respond(io { s.verifyMobileOtp(r.requestId, r.code) }) }
            post("auth/firebase") { call.respond(io { s.firebaseLogin(call.receive<FirebaseLoginRequest>().idToken) }) }
            post("auth/otp/email") { val u = call.user(s); call.respond(io { s.sendEmailOtp(u, call.receive<EmailOtpRequest>().email) }) }
            post("auth/otp/email/verify") { val u = call.user(s); val r = call.receive<VerifyOtpRequest>(); io { s.verifyEmailOtp(u, r.requestId, r.code) }; call.ok() }
            post("auth/logout") { call.bearer()?.let { t -> io { s.logout(t) } }; call.ok() }

            // ---- profile
            get("me") { val u = call.user(s); call.respond(io { s.me(u) }) }
            put("me/basics") { val u = call.user(s); call.respond(io { s.saveBasics(u, call.receive()) }) }
            put("me/details") { val u = call.user(s); call.respond(io { s.saveDetails(u, call.receive()) }) }
            post("me/avatar") { upload(s, "avatar") }
            post("me/verification/selfie") { upload(s, "selfie") }
            post("me/verification/id") { upload(s, "id") }
            put("me/role") { val u = call.user(s); call.respond(io { s.setRole(u, call.receive()) }) }
            put("me/rate") { val u = call.user(s); call.respond(io { s.setRate(u, call.receive()) }) }
            get("me/privacy") { call.respond(call.user(s).privacy) }
            put("me/privacy") { val u = call.user(s); call.respond(io { s.updatePrivacy(u, call.receive<PrivacySettings>()) }) }
            post("me/onboarding/complete") { val u = call.user(s); call.respond(io { s.completeOnboarding(u, call.receive()) }) }
            post("me/deletion") { val u = call.user(s); call.respond(io { s.requestDeletion(u) }) }
            delete("me/deletion") { val u = call.user(s); io { s.cancelDeletion(u) }; call.ok() }
            put("me/push-token") { val u = call.user(s); io { s.setPushToken(u, call.receive<PushTokenRequest>().token) }; call.ok() }
            get("media/{id}") {
                val bytes = io { s.media(call.parameters["id"]!!, call.isAdmin(s)) }
                call.response.headers.append("Cache-Control", "private, max-age=86400")
                call.respondBytes(bytes, ContentType.Image.JPEG)
            }

            // ---- discovery
            get("profiles") {
                val u = call.user(s); val p = call.request.queryParameters
                call.respond(
                    io {
                        s.discover(
                            u, p["q"], p["language"], p["favourites"] == "true", p["online"] == "true", p["cursor"], p["limit"]?.toIntOrNull() ?: 20,
                        )
                    },
                )
            }
            get("profiles/{id}") { val u = call.user(s); call.respond(io { s.profile(u, call.parameters["id"]!!) }) }
            put("profiles/{id}/favourite") { val u = call.user(s); io { s.setFavourite(u, call.parameters["id"]!!, true) }; call.ok() }
            delete("profiles/{id}/favourite") { val u = call.user(s); io { s.setFavourite(u, call.parameters["id"]!!, false) }; call.ok() }

            // ---- wallet
            get("wallet") { val u = call.user(s); call.respond(io { s.wallet(u) }) }
            get("wallet/catalog") { call.user(s); call.respond(s.catalog()) }
            post("wallet/purchases/play") { val u = call.user(s); call.respond(io { s.verifyPlayPurchase(u, call.receive()) }) }
            post("wallet/purchases/alternative") { call.user(s); throw ApiError(501, "UPI payments are not available yet.") }
            get("wallet/transactions") { val u = call.user(s); call.respond(io { s.transactions(u, call.request.queryParameters["cursor"], call.limit()) }) }

            // ---- calls
            post("calls") { val u = call.user(s); call.respond(io { s.startCall(u, call.receive<StartCallRequest>().peerId) }) }
            get("calls") { val u = call.user(s); call.respond(io { s.history(u, call.request.queryParameters["cursor"], call.limit()) }) }
            get("calls/incoming") { val u = call.user(s); call.respond(io { s.incomingCalls(u) }) }
            get("calls/{id}") { val u = call.user(s); call.respond(io { s.callStatus(u, call.parameters["id"]!!) }) }
            post("calls/{id}/accept") { val u = call.user(s); call.respond(io { s.acceptCall(u, call.parameters["id"]!!) }) }
            post("calls/{id}/decline") { val u = call.user(s); io { s.declineCall(u, call.parameters["id"]!!) }; call.ok() }
            post("calls/{id}/heartbeat") { val u = call.user(s); call.respond(io { s.heartbeat(u, call.parameters["id"]!!) }) }
            post("calls/{id}/feedback") { val u = call.user(s); val r = call.receive<CallFeedbackRequest>(); io { s.callFeedback(u, call.parameters["id"]!!, r) }; call.ok() }

            get("earnings") { val u = call.user(s); call.respond(io { s.earnings(u) }) }
            get("earnings/history") { val u = call.user(s); call.respond(io { s.earningsHistory(u, call.request.queryParameters["cursor"], call.limit()) }) }
            put("earnings/payout-details") { val u = call.user(s); val r = call.receive<PayoutDetailsRequest>(); call.respond(io { s.savePayoutDetails(u, r) }) }
            post("earnings/payouts") { val u = call.user(s); call.respond(io { s.requestPayout(u) }) }

            post("calls/{id}/end") { val u = call.user(s); call.respond(io { s.endCall(u, call.parameters["id"]!!) }) }

            // ---- safety
            post("reports") { val u = call.user(s); io { s.report(u, call.receive()) }; call.ok() }
            get("reports/mine") { val u = call.user(s); call.respond(io { s.myReports(u) }) }
            put("blocks/{id}") { val u = call.user(s); io { s.block(u, call.parameters["id"]!!) }; call.ok() }
            delete("blocks/{id}") { val u = call.user(s); io { s.unblock(u, call.parameters["id"]!!) }; call.ok() }
            get("blocks") { val u = call.user(s); call.respond(io { s.blocked(u) }) }

            // ---- notifications
            get("notifications") { val u = call.user(s); call.respond(io { s.notifications(u, call.request.queryParameters["cursor"], call.limit()) }) }
            post("notifications/read-all") { val u = call.user(s); io { s.markAllRead(u) }; call.ok() }
            get("notifications/unread-count") { val u = call.user(s); call.respond(io { s.unreadCount(u) }) }

            // ---- public web deletion page
            post("public/deletion/otp") { call.respond(RequestIdDto(io { s.publicDeletionOtp(call.receive<PublicDeletionOtpRequest>().mobile, call.ip()) })) }
            post("public/deletion/confirm") { val r = call.receive<PublicDeletionConfirmRequest>(); call.respond(io { s.publicDeletionConfirm(r.requestId, r.code) }) }

            adminRoutes(s)
        }
    }
}

private fun Route.adminRoutes(s: Services) = route("admin") {
    get("stats") { call.admin(s); call.respond(io { s.adminStats() }) }
    get("users") { call.admin(s); call.respond(io { s.adminUsers(call.request.queryParameters["filter"] ?: "all", call.request.queryParameters["q"]) }) }
    post("users/{id}/action") { call.admin(s); val a = call.receive<AdminAction>(); io { s.adminAct(call.parameters["id"]!!, a) }; call.ok() }
    get("reports") { call.admin(s); call.respond(io { s.adminReports(call.request.queryParameters["status"] ?: "OPEN") }) }
    post("reports/{id}/resolve") { call.admin(s); io { s.adminResolveReport(call.parameters["id"]!!) }; call.ok() }
    get("payouts") { call.admin(s); call.respond(io { s.adminPayouts(call.request.queryParameters["status"] ?: "REQUESTED") }) }
    post("payouts/{id}/{action}") {
        call.admin(s); val a = call.receive<AdminAction>()
        io { s.adminPayoutAction(call.parameters["id"]!!, call.parameters["action"]!!, a.note) }; call.ok()
    }
    get("call-issues") { call.admin(s); call.respond(io { s.adminCallIssues(call.request.queryParameters["status"] ?: "OPEN") }) }
    post("call-issues/{id}/{action}") { call.admin(s); io { s.adminCallIssueAction(call.parameters["id"]!!, call.parameters["action"]!!) }; call.ok() }
}

private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

private fun ApplicationCall.bearer(): String? =
    request.headers["Authorization"]?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")?.trim()

private suspend fun ApplicationCall.user(s: Services): Services.User { val t = bearer(); return io { s.authenticate(t) } }

private fun ApplicationCall.isAdmin(s: Services): Boolean {
    val expected = s.config.adminToken ?: return false
    val given = request.headers["X-Admin-Token"] ?: return false
    return expected.length >= 16 && Crypto.constantTimeEquals(expected, given)
}

private fun ApplicationCall.admin(s: Services) { if (!isAdmin(s)) unauthorized() }

private fun ApplicationCall.ip(): String = request.origin.remoteHost

private fun ApplicationCall.limit(): Int = request.queryParameters["limit"]?.toIntOrNull() ?: 20

private suspend fun ApplicationCall.ok() = respond(HttpStatusCode.NoContent)

private suspend fun io.ktor.server.routing.RoutingContext.upload(s: Services, kind: String) {
    val u = call.user(s)
    var bytes: ByteArray? = null
    call.receiveMultipart(formFieldLimit = Images.MAX_BYTES + 1024L).forEachPart { part ->
        if (part is PartData.FileItem && bytes == null) bytes = part.provider().toByteArray()
        part.dispose()
    }
    call.respond(io { s.uploadImage(u, kind, bytes ?: bad("Choose a photo to upload.")) })
}
