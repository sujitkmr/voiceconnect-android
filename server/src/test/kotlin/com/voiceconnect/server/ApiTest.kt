package com.voiceconnect.server

import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.WalletTransaction
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiTest {
    private var now = 1_800_000_000_000L
    private val config = Config(otpTestMode = true, playTestMode = true, adminToken = "admin-token-0123456789", welcomeChips = 10, defaultRatePerMinute = 2)
    private val services = Services(config, Db(config).also { it.migrate() }, clock = { now })

    private fun run(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { voiceConnect(services, runSweeper = false) }
        val client = createClient { install(ContentNegotiation) { json(ApiJson) } }
        block(client)
    }

    private fun HttpRequestBuilder.auth(token: String) = header("Authorization", "Bearer $token")
    private fun HttpRequestBuilder.json(body: Any) { contentType(ContentType.Application.Json); setBody(body) }

    private suspend fun HttpClient.signUp(mobile: String, name: String, dob: String = "1995-04-02", gender: String = "MALE", rate: Int? = null): Pair<String, String> {
        val ticket: OtpTicket = post("/v1/auth/otp/mobile") { json(MobileOtpRequest(mobile)) }.body()
        val session: AuthSession = post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(ticket.requestId, "123456")) }.body()
        assertTrue(session.isNewUser)
        val t = session.accessToken
        assertEquals(HttpStatusCode.OK, put("/v1/me/basics") { auth(t); json(BasicsRequest(name, dob, "Pune", "Maharashtra")) }.status)
        put("/v1/me/details") { auth(t); json(DetailsRequest(listOf("hi", "en"))) }
        assertEquals(HttpStatusCode.OK, put("/v1/me/role") { auth(t); json(RoleRequest(gender, rate)) }.status)
        val me: MyProfile = post("/v1/me/onboarding/complete") { auth(t); json(ConsentRequest("2026-12-11", true, true, true)) }.body()
        assertEquals("ACTIVE", me.status.name)
        return session.userId to t
    }

    private suspend fun HttpClient.balance(t: String) = get("/v1/wallet") { auth(t) }.body<WalletDto>().balanceChips

    @Test
    fun `sign up, discover, call, bill and see history`() = run { c ->
        val (aId, a) = c.signUp("9876543210", "Arjun Rao")
        val (bId, b) = c.signUp("9876543211", "Bina Khan", gender = "FEMALE", rate = 2)
        assertEquals(10, c.balance(a))

        val page: PageDto<Profile> = c.get("/v1/profiles?limit=20") { auth(a) }.body()
        assertEquals(listOf(bId), page.items.map { it.id })
        assertTrue(page.items.single().isOnline)
        assertEquals("Bina", page.items.single().displayName)
        assertEquals(2, page.items.single().ratePerMinuteChips)

        val ticket: CallTicket = c.post("/v1/calls") { auth(a); json(StartCallRequest(bId)) }.body()
        val incoming: List<IncomingCall> = c.get("/v1/calls/incoming") { auth(b) }.body()
        assertEquals(ticket.callId, incoming.single().callId)
        assertEquals("Arjun", incoming.single().callerName)

        assertEquals(HttpStatusCode.OK, c.post("/v1/calls/${ticket.callId}/accept") { auth(b) }.status)
        now += 70_000 // 70 seconds connected = 2 started minutes at 2 chips
        val receipt: CallReceipt = c.post("/v1/calls/${ticket.callId}/end") { auth(a); json(EndCallRequest(5)) }.body()
        assertEquals(70, receipt.connectedSeconds) // server time, not the 5 seconds the app claimed
        assertEquals(4, receipt.chipsCharged)
        assertEquals(6, c.balance(a))
        assertEquals(0, c.balance(b)) // listeners get no welcome chips and are never charged

        // Ending again is harmless.
        c.post("/v1/calls/${ticket.callId}/end") { auth(a) }
        assertEquals(6, c.balance(a))

        val hist: PageDto<CallRecord> = c.get("/v1/calls") { auth(b) }.body()
        assertEquals("INCOMING", hist.items.single().direction.name)
        val tx: PageDto<WalletTransaction> = c.get("/v1/wallet/transactions") { auth(a) }.body()
        assertEquals(listOf(-4, 10), tx.items.map { it.chipsDelta })
        assertEquals(aId, services.db.tx { one("SELECT caller_id FROM calls") { it.getString(1) } })
    }

    @Test
    fun `purchase credits once per token`() = run { c ->
        val (_, a) = c.signUp("9876543212", "Chitra")
        repeat(2) { c.post("/v1/wallet/purchases/play") { auth(a); json(PlayPurchaseRequest("chips_200", "tok-1", "GPA.1")) } }
        assertEquals(250, c.balance(a)) // 10 welcome + ₹200 -> 240 chips (20% bonus)
        val n: PageDto<AppNotification> = c.get("/v1/notifications") { auth(a) }.body()
        assertTrue(n.items.any { it.title == "Chips added" })
    }

    @Test
    fun `blocking hides both ways and stops calls`() = run { c ->
        val (_, a) = c.signUp("9876543213", "Dev")
        val (bId, b) = c.signUp("9876543214", "Esha", gender = "FEMALE")
        c.put("/v1/blocks/$bId") { auth(a) }
        assertTrue(c.get("/v1/profiles") { auth(a) }.body<PageDto<Profile>>().items.isEmpty())
        assertTrue(c.get("/v1/profiles") { auth(b) }.body<PageDto<Profile>>().items.isEmpty())
        assertEquals(HttpStatusCode.NotFound, c.post("/v1/calls") { auth(a); json(StartCallRequest(bId)) }.status)
    }

    @Test
    fun `under 18 is refused and deleted`() = run { c ->
        val ticket: OtpTicket = c.post("/v1/auth/otp/mobile") { json(MobileOtpRequest("9876543215")) }.body()
        val s: AuthSession = c.post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(ticket.requestId, "123456")) }.body()
        val r: HttpResponse = c.put("/v1/me/basics") { auth(s.accessToken); json(BasicsRequest("Young Person", "2012-01-01")) }
        assertEquals(HttpStatusCode.Forbidden, r.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/v1/me") { auth(s.accessToken) }.status)
    }

    @Test
    fun `wrong codes are limited and expired codes rejected`() = run { c ->
        val t: OtpTicket = c.post("/v1/auth/otp/mobile") { json(MobileOtpRequest("9876543216")) }.body()
        repeat(5) { assertEquals(HttpStatusCode.BadRequest, c.post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(t.requestId, "000000")) }.status) }
        assertEquals(HttpStatusCode.TooManyRequests, c.post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(t.requestId, "123456")) }.status)
        val t2: OtpTicket = c.post("/v1/auth/otp/mobile") { json(MobileOtpRequest("9876543216")) }.body()
        now += 6 * 60_000
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(t2.requestId, "123456")) }.status)
    }

    @Test
    fun `missed call and admin suspend`() = run { c ->
        val (_, a) = c.signUp("9876543217", "Farhan")
        val (bId, b) = c.signUp("9876543218", "Gita", gender = "FEMALE")
        c.post("/v1/calls") { auth(a); json(StartCallRequest(bId)) }
        now += 50_000
        c.get("/v1/me") { auth(a) }
        services.sweepCalls()
        val n: PageDto<AppNotification> = c.get("/v1/notifications") { auth(b) }.body()
        assertTrue(n.items.any { it.title == "Missed call" })
        assertEquals(10, c.balance(a))

        val adm = c.post("/v1/admin/users/$bId/action") { header("X-Admin-Token", "admin-token-0123456789"); json(AdminAction("suspend")) }
        assertEquals(HttpStatusCode.NoContent, adm.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/v1/me") { auth(b) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/v1/admin/stats") { header("X-Admin-Token", "wrong") }.status)
    }

    @Test
    fun `roles - speakers see and call only listeners, listeners can't call, gender is locked`() = run { c ->
        val (_, man) = c.signUp("9876543220", "Hari")
        val (otherManId, _) = c.signUp("9876543221", "Ishaan")
        val (womanId, woman) = c.signUp("9876543222", "Jaya", gender = "FEMALE", rate = 5)

        val seen = c.get("/v1/profiles") { auth(man) }.body<PageDto<Profile>>().items.map { it.id }
        assertEquals(listOf(womanId), seen)
        assertTrue(c.get("/v1/profiles") { auth(woman) }.body<PageDto<Profile>>().items.isEmpty())

        assertEquals(HttpStatusCode.Forbidden, c.post("/v1/calls") { auth(man); json(StartCallRequest(otherManId)) }.status)
        assertEquals(HttpStatusCode.Forbidden, c.post("/v1/calls") { auth(woman); json(StartCallRequest(otherManId)) }.status)

        assertEquals(HttpStatusCode.Forbidden, c.put("/v1/me/role") { auth(woman); json(RoleRequest("MALE")) }.status)
        assertEquals(HttpStatusCode.Forbidden, c.put("/v1/me/rate") { auth(man); json(RateRequest(4)) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.put("/v1/me/rate") { auth(woman); json(RateRequest(0)) }.status)
        val me: MyProfile = c.put("/v1/me/rate") { auth(woman); json(RateRequest(4)) }.body()
        assertEquals(4, me.ratePerMinuteChips)
        assertEquals("FEMALE", me.gender?.name)
    }

    @Test
    fun `legal pages are served`() = run { c ->
        assertEquals(HttpStatusCode.OK, c.get("/privacy").status)
        assertEquals(HttpStatusCode.OK, c.get("/delete-account").status)
        assertEquals(HttpStatusCode.OK, c.get("/admin").status)
    }
}
