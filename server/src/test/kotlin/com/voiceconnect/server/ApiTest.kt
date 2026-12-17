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

private const val ADMIN = "admin-token-0123456789"

class ApiTest {
    private var now = 1_800_000_000_000L
    private val config = Config(
        otpTestMode = true, playTestMode = true, adminToken = ADMIN, welcomeChips = 10, defaultRatePerMinute = 2,
        minPayoutPaise = 100,
    )
    private val pushes = mutableListOf<Pair<String, Map<String, String>>>()
    private val fakePush = object : PushSender {
        override val configured = true
        override fun send(token: String, data: Map<String, String>, ttlSeconds: Int, highPriority: Boolean) { synchronized(pushes) { pushes += token to data } }
    }
    private val voided = mutableListOf<PlayVerifier.Voided>()
    private val fakePlay = object : PlayVerifier(null, "com.voiceconnect.app", true) {
        override fun voidedSince(sinceMs: Long) = voided.toList()
    }
    private val services = Services(config, Db(config).also { it.migrate() }, play = fakePlay, push = fakePush, clock = { now })

    private fun waitForPushes(n: Int) { repeat(50) { if (synchronized(pushes) { pushes.size } >= n) return; Thread.sleep(20) } }

    private fun run(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { voiceConnect(services, runSweeper = false) }
        val client = createClient { install(ContentNegotiation) { json(ApiJson) } }
        block(client)
    }

    private fun HttpRequestBuilder.auth(token: String) = header("Authorization", "Bearer $token")
    private fun HttpRequestBuilder.json(body: Any) { contentType(ContentType.Application.Json); setBody(body) }

    private fun HttpRequestBuilder.admin() = header("X-Admin-Token", ADMIN)

    /** A listener whose selfie an admin has approved, so callers can find her. */
    private suspend fun HttpClient.listener(mobile: String, name: String, rate: Int = 2): Pair<String, String> {
        val (id, t) = signUp(mobile, name, role = "LISTENER", rate = rate)
        assertEquals(HttpStatusCode.NoContent, post("/v1/admin/users/$id/action") { admin(); json(AdminAction("verify_selfie")) }.status)
        return id to t
    }

    private suspend fun HttpClient.signUp(mobile: String, name: String, dob: String = "1995-04-02", role: String = "CALLER", rate: Int? = null): Pair<String, String> {
        val ticket: OtpTicket = post("/v1/auth/otp/mobile") { json(MobileOtpRequest(mobile)) }.body()
        val session: AuthSession = post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(ticket.requestId, "123456")) }.body()
        assertTrue(session.isNewUser)
        val t = session.accessToken
        assertEquals(HttpStatusCode.OK, put("/v1/me/basics") { auth(t); json(BasicsRequest(name, dob, "Pune", "Maharashtra")) }.status)
        put("/v1/me/details") { auth(t); json(DetailsRequest(listOf("hi", "en"))) }
        assertEquals(HttpStatusCode.OK, put("/v1/me/role") { auth(t); json(RoleRequest(role, rate)) }.status)
        val me: MyProfile = post("/v1/me/onboarding/complete") { auth(t); json(ConsentRequest("2026-12-11", true, true, true)) }.body()
        assertEquals("ACTIVE", me.status.name)
        return session.userId to t
    }

    private suspend fun HttpClient.balance(t: String) = get("/v1/wallet") { auth(t) }.body<WalletDto>().balanceChips

    @Test
    fun `sign up, discover, call, bill and see history`() = run { c ->
        val (aId, a) = c.signUp("9876543210", "Arjun Rao")
        val (bId, b) = c.listener("9876543211", "Bina Khan", rate = 2)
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
        assertEquals(210, c.balance(a)) // 10 welcome + ₹200 -> 200 chips (no bonus)
        val n: PageDto<AppNotification> = c.get("/v1/notifications") { auth(a) }.body()
        assertTrue(n.items.any { it.title == "Chips added" })
    }

    @Test
    fun `blocking hides both ways and stops calls`() = run { c ->
        val (_, a) = c.signUp("9876543213", "Dev")
        val (bId, b) = c.listener("9876543214", "Esha")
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
        val (bId, b) = c.listener("9876543218", "Gita")
        c.post("/v1/calls") { auth(a); json(StartCallRequest(bId)) }
        now += 50_000
        c.get("/v1/me") { auth(a) }
        services.sweepCalls()
        val n: PageDto<AppNotification> = c.get("/v1/notifications") { auth(b) }.body()
        assertTrue(n.items.any { it.title == "Missed call" })
        assertEquals(10, c.balance(a))

        val adm = c.post("/v1/admin/users/$bId/action") { admin(); json(AdminAction("suspend")) }
        assertEquals(HttpStatusCode.NoContent, adm.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/v1/me") { auth(b) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/v1/admin/stats") { header("X-Admin-Token", "wrong") }.status)
    }

    @Test
    fun `roles - anyone picks listener or caller, callers see only listeners, role is locked`() = run { c ->
        val (_, caller) = c.signUp("9876543220", "Jaya") // a woman can be a caller
        val (otherCallerId, _) = c.signUp("9876543221", "Ishaan")
        val (listenerId, listener) = c.listener("9876543222", "Hari", rate = 5) // and a man a listener

        val seen = c.get("/v1/profiles") { auth(caller) }.body<PageDto<Profile>>().items.map { it.id }
        assertEquals(listOf(listenerId), seen)
        assertTrue(c.get("/v1/profiles") { auth(listener) }.body<PageDto<Profile>>().items.isEmpty())

        assertEquals(HttpStatusCode.Forbidden, c.post("/v1/calls") { auth(caller); json(StartCallRequest(otherCallerId)) }.status)
        assertEquals(HttpStatusCode.Forbidden, c.post("/v1/calls") { auth(listener); json(StartCallRequest(otherCallerId)) }.status)

        assertEquals(HttpStatusCode.Forbidden, c.put("/v1/me/role") { auth(listener); json(RoleRequest("CALLER")) }.status)
        assertEquals(HttpStatusCode.Forbidden, c.put("/v1/me/rate") { auth(caller); json(RateRequest(4)) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.put("/v1/me/rate") { auth(listener); json(RateRequest(0)) }.status)
        val me: MyProfile = c.put("/v1/me/rate") { auth(listener); json(RateRequest(4)) }.body()
        assertEquals(4, me.ratePerMinuteChips)
        assertEquals("LISTENER", me.role?.name)
    }

    @Test
    fun `v1_3 apps that still send gender get the matching role`() = run { c ->
        val ticket: OtpTicket = c.post("/v1/auth/otp/mobile") { json(MobileOtpRequest("9876543230")) }.body()
        val s: AuthSession = c.post("/v1/auth/otp/mobile/verify") { json(VerifyOtpRequest(ticket.requestId, "123456")) }.body()
        val me: MyProfile = c.put("/v1/me/role") { auth(s.accessToken); json(RoleRequest(gender = "FEMALE", ratePerMinute = 3)) }.body()
        assertEquals("LISTENER", me.role?.name)
    }

    @Test
    fun `listeners stay hidden and can't be called until their selfie is approved`() = run { c ->
        val (_, caller) = c.signUp("9876543231", "Kabir")
        val (id, listener) = c.signUp("9876543232", "Lata", role = "LISTENER")
        c.get("/v1/me") { auth(listener) }
        assertTrue(c.get("/v1/profiles") { auth(caller) }.body<PageDto<Profile>>().items.isEmpty())
        assertEquals(HttpStatusCode.NotFound, c.post("/v1/calls") { auth(caller); json(StartCallRequest(id)) }.status)
        c.post("/v1/admin/users/$id/action") { admin(); json(AdminAction("verify_selfie")) }
        assertEquals(listOf(id), c.get("/v1/profiles") { auth(caller) }.body<PageDto<Profile>>().items.map { it.id })
    }

    @Test
    fun `listener earns 40 paise per chip and withdraws to UPI`() = run { c ->
        val (_, caller) = c.signUp("9876543233", "Manav")
        val (lId, l) = c.listener("9876543234", "Nandini", rate = 2)
        val t: CallTicket = c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.body()
        c.post("/v1/calls/${t.callId}/accept") { auth(l) }
        now += 70_000
        c.post("/v1/calls/${t.callId}/end") { auth(l) }

        var e: com.voiceconnect.core.model.EarningsSummary = c.get("/v1/earnings") { auth(l) }.body()
        assertEquals(160, e.availablePaise) // 4 chips x 40 paise
        assertEquals(160, e.lifetimePaise)
        assertEquals(40, e.paisePerChip)
        assertEquals(HttpStatusCode.Forbidden, c.get("/v1/earnings") { auth(caller) }.status)

        // ID must be verified, then UPI + PAN saved, before a payout.
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/earnings/payouts") { auth(l) }.status)
        c.post("/v1/admin/users/$lId/action") { admin(); json(AdminAction("verify_id")) }
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/earnings/payouts") { auth(l) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.put("/v1/earnings/payout-details") { auth(l); json(PayoutDetailsRequest("Nandini Rao", "nandini", "ABCDE1234F")) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.put("/v1/earnings/payout-details") { auth(l); json(PayoutDetailsRequest("Nandini Rao", "nandini@okaxis", "ABC")) }.status)
        e = c.put("/v1/earnings/payout-details") { auth(l); json(PayoutDetailsRequest("Nandini Rao", "Nandini.R@okaxis", "abcde1234f")) }.body()
        assertEquals("nandini.r@okaxis", e.payoutDetails?.upiId)
        assertEquals("••••••234F", e.payoutDetails?.panMasked)

        now += 1_000 // so history order doesn't depend on ids
        e = c.post("/v1/earnings/payouts") { auth(l) }.body()
        assertEquals(0, e.availablePaise)
        assertEquals(160, e.pendingPayoutPaise)
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/earnings/payouts") { auth(l) }.status) // nothing left, one at a time

        val queue: List<AdminPayout> = c.get("/v1/admin/payouts") { admin() }.body()
        assertEquals(160, queue.single().amountPaise)
        assertEquals("ABCDE1234F", queue.single().pan)
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/admin/payouts/${queue.single().id}/paid") { admin(); json(AdminAction("paid")) }.status)
        assertEquals(HttpStatusCode.NoContent, c.post("/v1/admin/payouts/${queue.single().id}/paid") { admin(); json(AdminAction("paid", note = "UTR123456789")) }.status)
        e = c.get("/v1/earnings") { auth(l) }.body()
        assertEquals(0, e.pendingPayoutPaise)
        val hist: PageDto<com.voiceconnect.core.model.EarningEntry> = c.get("/v1/earnings/history") { auth(l) }.body()
        assertEquals(listOf("PAYOUT", "CALL_EARNING"), hist.items.map { it.type.name })
        assertEquals("PAID", hist.items.first().status)
        assertTrue(c.get("/v1/notifications") { auth(l) }.body<PageDto<AppNotification>>().items.any { it.title == "Withdrawal paid" })
    }

    @Test
    fun `a returned withdrawal goes back to the balance`() = run { c ->
        val (_, caller) = c.signUp("9876543235", "Om")
        val (lId, l) = c.listener("9876543236", "Pallavi", rate = 3)
        val t: CallTicket = c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.body()
        c.post("/v1/calls/${t.callId}/accept") { auth(l) }
        now += 30_000
        c.post("/v1/calls/${t.callId}/end") { auth(caller) }
        c.post("/v1/admin/users/$lId/action") { admin(); json(AdminAction("verify_id")) }
        c.put("/v1/earnings/payout-details") { auth(l); json(PayoutDetailsRequest("Pallavi S", "pallavi@ybl", "ABCDE1234F")) }
        c.post("/v1/earnings/payouts") { auth(l) }
        val id = c.get("/v1/admin/payouts") { admin() }.body<List<AdminPayout>>().single().id
        c.post("/v1/admin/payouts/$id/returned") { admin(); json(AdminAction("returned", note = "UPI ID not found")) }
        assertEquals(120, c.get("/v1/earnings") { auth(l) }.body<com.voiceconnect.core.model.EarningsSummary>().availablePaise)
    }

    @Test
    fun `incoming call rings the listener's phone and stops when declined`() = run { c ->
        val (_, caller) = c.signUp("9876543237", "Pranav")
        val (lId, l) = c.listener("9876543238", "Rekha")
        c.put("/v1/me/push-token") { auth(l); json(PushTokenRequest("phone-token-1")) }
        val t: CallTicket = c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.body()
        waitForPushes(1)
        val ring = synchronized(pushes) { pushes.first { it.second["type"] == "incoming_call" } }
        assertEquals("phone-token-1", ring.first)
        assertEquals(t.callId, ring.second["callId"])
        assertEquals("Pranav", ring.second["callerName"])
        c.post("/v1/calls/${t.callId}/decline") { auth(l) }
        waitForPushes(2)
        assertTrue(synchronized(pushes) { pushes.any { it.second["type"] == "call_ended" && it.second["callId"] == t.callId } })
    }

    @Test
    fun `listener sees caller info and repeat unanswered calls are limited`() = run { c ->
        val (_, caller) = c.signUp("9876543239", "Sahil")
        val (lId, l) = c.listener("9876543240", "Tara")
        repeat(3) {
            val t: CallTicket = c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.body()
            val info = c.get("/v1/calls/incoming") { auth(l) }.body<List<IncomingCall>>().single().callerInfo
            assertTrue(info.isNewUser)
            assertEquals(0, info.callsWithYou)
            c.post("/v1/calls/${t.callId}/decline") { auth(l) }
            now += 1_000
        }
        assertEquals(HttpStatusCode.TooManyRequests, c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.status)
        now += 61 * 60_000
        c.get("/v1/me") { auth(l) }
        assertEquals(HttpStatusCode.OK, c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.status)
    }

    @Test
    fun `rating shows on the profile and a call problem can be refunded`() = run { c ->
        val (_, caller) = c.signUp("9876543241", "Uday")
        val (lId, l) = c.listener("9876543242", "Vani", rate = 2)
        val t: CallTicket = c.post("/v1/calls") { auth(caller); json(StartCallRequest(lId)) }.body()
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/calls/${t.callId}/feedback") { auth(caller); json(CallFeedbackRequest(rating = 5)) }.status)
        c.post("/v1/calls/${t.callId}/accept") { auth(l) }
        now += 70_000
        c.post("/v1/calls/${t.callId}/end") { auth(caller) }
        assertEquals(6, c.balance(caller))

        assertEquals(HttpStatusCode.Forbidden, c.post("/v1/calls/${t.callId}/feedback") { auth(l); json(CallFeedbackRequest(rating = 5)) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/calls/${t.callId}/feedback") { auth(caller); json(CallFeedbackRequest(rating = 6)) }.status)
        assertEquals(HttpStatusCode.NoContent, c.post("/v1/calls/${t.callId}/feedback") { auth(caller); json(CallFeedbackRequest(rating = 4)) }.status)
        val p: Profile = c.get("/v1/profiles/$lId") { auth(caller) }.body()
        assertEquals(4.0, p.ratingAverage)
        assertEquals(1, p.ratingCount)

        c.post("/v1/calls/${t.callId}/feedback") { auth(caller); json(CallFeedbackRequest(problem = "DROPPED", note = "cut after a minute")) }
        val issues: List<AdminCallIssue> = c.get("/v1/admin/call-issues") { admin() }.body()
        assertEquals("DROPPED", issues.single().problem)
        assertEquals(4, issues.single().rating)
        c.post("/v1/admin/call-issues/${t.callId}/refund") { admin() }
        assertEquals(10, c.balance(caller))
        assertEquals(0, c.get("/v1/earnings") { auth(l) }.body<com.voiceconnect.core.model.EarningsSummary>().availablePaise)
        assertEquals(HttpStatusCode.BadRequest, c.post("/v1/admin/call-issues/${t.callId}/refund") { admin() }.status)
    }

    @Test
    fun `chips from a purchase Google refunded are taken back`() = run { c ->
        val (_, a) = c.signUp("9876543243", "Waseem")
        c.post("/v1/wallet/purchases/play") { auth(a); json(PlayPurchaseRequest("chips_100", "tok-void", "GPA.9")) }
        assertEquals(110, c.balance(a)) // 10 welcome + ₹100 (no bonus)
        voided += PlayVerifier.Voided("tok-void", "GPA.9", now)
        assertEquals(1, services.reverseVoidedPurchases(force = true))
        assertEquals(0, services.reverseVoidedPurchases(force = true)) // only once
        assertEquals(10, c.balance(a))
        assertTrue(c.get("/v1/notifications") { auth(a) }.body<PageDto<AppNotification>>().items.any { it.title == "Purchase refunded" })
    }

    @Test
    fun `favourites hear when a listener becomes available, at most every 6 hours`() = run { c ->
        val (_, caller) = c.signUp("9876543244", "Yash")
        val (lId, l) = c.listener("9876543245", "Zara")
        c.put("/v1/profiles/$lId/favourite") { auth(caller) }
        val p = c.get("/v1/me/privacy") { auth(l) }.body<com.voiceconnect.core.model.PrivacySettings>()
        suspend fun toggle() {
            c.put("/v1/me/privacy") { auth(l); json(p.copy(availableForCalls = false)) }
            c.put("/v1/me/privacy") { auth(l); json(p.copy(availableForCalls = true)) }
        }
        toggle(); toggle()
        suspend fun alerts() = c.get("/v1/notifications") { auth(caller) }.body<PageDto<AppNotification>>().items.count { it.title == "Zara is available" }
        assertEquals(1, alerts())
        now += 7 * 3_600_000L
        toggle()
        assertEquals(2, alerts())
    }

    @Test
    fun `admin funnel counts each step`() = run { c ->
        val (_, a) = c.signUp("9876543246", "Aman")
        val (lId, l) = c.listener("9876543247", "Bela")
        c.post("/v1/wallet/purchases/play") { auth(a); json(PlayPurchaseRequest("chips_100", "tok-f1")) }
        val t: CallTicket = c.post("/v1/calls") { auth(a); json(StartCallRequest(lId)) }.body()
        c.post("/v1/calls/${t.callId}/accept") { auth(l) }
        val s: AdminStats = c.get("/v1/admin/stats") { admin() }.body()
        assertEquals(1, s.funnel.callers)
        assertEquals(1, s.funnel.listeners)
        assertEquals(1, s.funnel.listenersVerified)
        assertEquals(1, s.funnel.callersWithCall)
        assertEquals(1, s.funnel.callersWithPurchase)
        assertEquals(0, s.funnel.callersRepeatPurchase)
        assertEquals(10000, s.revenuePaise30d)
    }

    @Test
    fun `legal pages are served`() = run { c ->
        assertEquals(HttpStatusCode.OK, c.get("/privacy").status)
        assertEquals(HttpStatusCode.OK, c.get("/delete-account").status)
        assertEquals(HttpStatusCode.OK, c.get("/admin").status)
    }
}
