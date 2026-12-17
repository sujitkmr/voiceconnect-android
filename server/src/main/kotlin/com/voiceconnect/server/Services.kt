package com.voiceconnect.server

import com.voiceconnect.core.domain.AgeCheck
import com.voiceconnect.core.domain.AgePolicy
import com.voiceconnect.core.domain.Validators
import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.CallPermission
import com.voiceconnect.core.model.UserRole
import com.voiceconnect.core.domain.Payouts
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.MyProfile
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.VerificationStatus
import com.voiceconnect.core.safety.ContentScreen
import java.sql.ResultSet
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Everything the routes need. Each method is one transaction and enforces the rules itself. */
class Services(
    val config: Config,
    val db: Db,
    val sms: SmsSender = Msg91Sender(config.msg91AuthKey, config.msg91TemplateId),
    val rtc: RtcTokens = RtcTokens(config.agoraAppId, config.agoraAppCertificate),
    val firebase: FirebaseTokens = FirebaseTokens(config.firebaseProjectId),
    val play: PlayVerifier = PlayVerifier(config.playServiceAccountJson, config.playPackageName, config.playTestMode),
    val push: PushSender = config.firebaseServiceAccountJson?.let { FcmSender(it) } ?: NoPush,
    val clock: () -> Long = System::currentTimeMillis,
) {
    /** Pushes go out on their own thread so a slow Google call never holds a database transaction. */
    private val pushExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "push").apply { isDaemon = true } }
    private val screen = ContentScreen()
    private val limiter = RateLimiter(clock)

    // ---------------------------------------------------------------- users

    data class User(
        val id: String, val mobile: String?, val email: String?, val emailVerified: Boolean, val fullName: String,
        val displayName: String, val dob: String, val city: String, val state: String, val languages: List<String>,
        val bio: String, val interests: List<String>, val avatarId: String?, val selfieStatus: VerificationStatus,
        val idStatus: VerificationStatus, val status: AccountStatus, val hidden: Boolean, val rate: Int,
        val privacy: PrivacySettings, val lastSeenMs: Long, val deletionDueMs: Long?, val role: UserRole? = null,
        val createdMs: Long = 0, val pushToken: String? = null,
        val payoutName: String? = null, val payoutUpi: String? = null, val payoutPan: String? = null,
    ) {
        val isListener get() = role == UserRole.LISTENER
        val isCaller get() = role == UserRole.CALLER
    }

    private fun ResultSet.user() = User(
        id = getString("id"), mobile = getString("mobile"), email = getString("email"), emailVerified = getBoolean("email_verified"),
        fullName = getString("full_name"), displayName = getString("display_name"), dob = getString("dob"), city = getString("city"),
        state = getString("state"), languages = getString("languages").csv(), bio = getString("bio"), interests = getString("interests").csv(),
        avatarId = getString("avatar_id"), selfieStatus = VerificationStatus.valueOf(getString("selfie_status")),
        idStatus = VerificationStatus.valueOf(getString("id_status")), status = AccountStatus.valueOf(getString("status")),
        hidden = getBoolean("hidden"), rate = getInt("rate_per_minute"),
        privacy = PrivacySettings(
            whoCanCallMe = CallPermission.valueOf(getString("who_can_call")), showOnlineStatus = getBoolean("show_online"),
            allowNotifications = getBoolean("allow_notifications"), availableForCalls = getBoolean("available_for_calls"),
        ),
        lastSeenMs = getLong("last_seen_ms"), deletionDueMs = longOrNull("deletion_due_ms"),
        role = getString("role")?.let { r -> UserRole.entries.firstOrNull { it.name == r } },
        createdMs = getLong("created_ms"), pushToken = getString("push_token"),
        payoutName = getString("payout_name"), payoutUpi = getString("payout_upi"), payoutPan = getString("payout_pan"),
    )

    fun Tx.userById(id: String): User? = one("SELECT * FROM users WHERE id = ?", id) { it.user() }

    fun avatarUrl(id: String?) = id?.let { "${config.publicBaseUrl.trimEnd('/')}/v1/media/$it" }

    private fun User.isOnline(now: Long) = privacy.showOnlineStatus && now - lastSeenMs < ONLINE_WINDOW_MS

    fun User.toMine() = MyProfile(
        id = id, fullName = fullName, displayName = displayName, dateOfBirth = dob, city = city, state = state,
        languages = languages, bio = bio, interests = interests, avatarUrl = avatarUrl(avatarId), phoneVerified = mobile != null,
        email = email, emailVerified = emailVerified, selfieStatus = selfieStatus, idStatus = idStatus, status = status,
        role = role, ratePerMinuteChips = if (isListener) rate else 0,
    )

    data class Rating(val average: Double?, val count: Int)

    fun Tx.ratingOf(uid: String): Rating = one(
        "SELECT AVG(CAST(rating AS DOUBLE PRECISION)), COUNT(rating) FROM call_feedback WHERE callee_id = ? AND rating IS NOT NULL", uid,
    ) { r -> Rating(r.getDouble(1).takeIf { !r.wasNull() }?.let { Math.round(it * 10) / 10.0 }, r.getInt(2)) } ?: Rating(null, 0)

    fun User.toPublic(now: Long, favourite: Boolean, rating: Rating = Rating(null, 0)) = Profile(
        id = id, displayName = displayName, age = runCatching { AgePolicy.ageOn(LocalDate.parse(dob), LocalDate.now()) }.getOrDefault(0),
        city = city, state = state, languages = languages, avatarUrl = avatarUrl(avatarId), bio = bio, interests = interests,
        isOnline = isOnline(now), isVerified = selfieStatus == VerificationStatus.VERIFIED, ratePerMinuteChips = rate, isFavorite = favourite,
        ratingAverage = rating.average, ratingCount = rating.count,
    )

    /** Resolves a bearer token and records presence. */
    fun authenticate(token: String?): User {
        if (token.isNullOrBlank()) unauthorized()
        return db.tx {
            val uid = one("SELECT user_id FROM sessions WHERE token_hash = ?", Crypto.sha256(token)) { it.getString(1) } ?: unauthorized()
            val u = userById(uid) ?: unauthorized()
            if (clock() - u.lastSeenMs > 15_000) exec("UPDATE users SET last_seen_ms = ? WHERE id = ?", clock(), uid)
            // A listener coming back after a while: tell callers who favourited her.
            if (u.isListener && u.privacy.availableForCalls && clock() - u.lastSeenMs > COMEBACK_GAP_MS) alertFavourites(u)
            u
        }
    }

    // ---------------------------------------------------------------- auth

    fun sendMobileOtp(rawMobile: String, ip: String): OtpTicket {
        val mobile = Validators.normaliseIndianMobile(rawMobile)
        Validators.mobileError(mobile)?.let { bad(it) }
        limiter.check("otp:m:$mobile", 5, HOUR)
        limiter.check("otp:ip:$ip", 20, HOUR)
        val reviewer = mobile == config.reviewerMobile && !config.reviewerOtp.isNullOrBlank()
        val code = when {
            reviewer -> config.reviewerOtp!!
            config.otpTestMode -> TEST_OTP
            else -> Crypto.otp()
        }
        if (!reviewer && !config.otpTestMode) sms.send(mobile, code)
        val id = Crypto.id()
        db.tx {
            exec(
                "INSERT INTO otps(request_id, kind, target, code_hash, expires_ms, created_ms) VALUES (?, 'mobile', ?, ?, ?, ?)",
                id, mobile, Crypto.sha256("$id:$code"), clock() + OTP_TTL_MS, clock(),
            )
        }
        return OtpTicket(id, 30, Validators.maskMobile(mobile))
    }

    /** Checks a code and marks it used. Returns the target it was sent to. */
    private fun Tx.consumeOtp(requestId: String, code: String, kind: String): String {
        if (Validators.otpError(code) != null) bad("Enter the 6-digit code")
        data class Otp(val target: String, val hash: String, val expires: Long, val attempts: Int, val used: Boolean)
        val o = one("SELECT * FROM otps WHERE request_id = ? AND kind = ?", requestId, kind) {
            Otp(it.getString("target"), it.getString("code_hash"), it.getLong("expires_ms"), it.getInt("attempts"), it.getBoolean("used"))
        } ?: bad("This code has expired. Ask for a new one.")
        if (o.used || o.expires < clock()) bad("This code has expired. Ask for a new one.")
        if (o.attempts >= 5) throw ApiError(429, "Too many wrong tries. Ask for a new code.")
        if (!Crypto.constantTimeEquals(o.hash, Crypto.sha256("$requestId:$code"))) {
            exec("UPDATE otps SET attempts = attempts + 1 WHERE request_id = ?", requestId)
            c.commit()
            bad("That code is not correct. Check the SMS and try again.")
        }
        exec("UPDATE otps SET used = TRUE WHERE request_id = ?", requestId)
        return o.target
    }

    fun verifyMobileOtp(requestId: String, code: String): AuthSession = db.tx {
        val mobile = consumeOtp(requestId, code, "mobile")
        signIn(mobile)
    }

    fun firebaseLogin(idToken: String): AuthSession {
        val mobile = firebase.verifiedMobile(idToken)
        return db.tx { signIn(mobile) }
    }

    private fun Tx.signIn(mobile: String): AuthSession {
        var u = one("SELECT * FROM users WHERE mobile = ?", mobile) { it.user() }
        val isNew = u == null || u.status == AccountStatus.ONBOARDING
        if (u == null) {
            val id = Crypto.id()
            exec(
                "INSERT INTO users(id, mobile, created_ms, last_seen_ms, rate_per_minute) VALUES (?, ?, ?, ?, ?)",
                id, mobile, clock(), clock(), config.defaultRatePerMinute,
            )
            u = userById(id)!!
        }
        if (u.status == AccountStatus.PENDING_DELETION) {
            // Logging in during the 30-day grace period cancels the deletion, as the app and web page promise.
            exec("UPDATE users SET status = 'ACTIVE', hidden = FALSE, deletion_due_ms = NULL WHERE id = ?", u.id)
            notify(u.id, "Account deletion cancelled", "Welcome back. Your account will not be deleted.")
        }
        val token = Crypto.token()
        exec("INSERT INTO sessions(token_hash, user_id, created_ms) VALUES (?, ?, ?)", Crypto.sha256(token), u.id, clock())
        return AuthSession(u.id, token, isNew)
    }

    fun logout(token: String) = db.tx { exec("DELETE FROM sessions WHERE token_hash = ?", Crypto.sha256(token)) }

    fun sendEmailOtp(user: User, email: String): OtpTicket {
        Validators.emailError(email)?.let { bad(it) }
        limiter.check("otp:e:${user.id}", 5, HOUR)
        // No email provider is connected yet, so email codes work only in test mode.
        if (!config.otpTestMode) throw ApiError(503, "Email verification isn't available yet. You can skip this step.")
        val id = Crypto.id()
        db.tx {
            exec(
                "INSERT INTO otps(request_id, kind, target, user_id, code_hash, expires_ms, created_ms) VALUES (?, 'email', ?, ?, ?, ?, ?)",
                id, email.trim(), user.id, Crypto.sha256("$id:$TEST_OTP"), clock() + OTP_TTL_MS, clock(),
            )
        }
        return OtpTicket(id, 30, email.trim())
    }

    fun verifyEmailOtp(user: User, requestId: String, code: String) = db.tx {
        val email = consumeOtp(requestId, code, "email")
        exec("UPDATE users SET email = ?, email_verified = TRUE WHERE id = ?", email, user.id)
    }

    // ---------------------------------------------------------------- profile

    fun me(user: User): MyProfile = db.tx { userById(user.id)!!.toMine() }

    fun saveBasics(user: User, r: BasicsRequest): MyProfile = db.tx {
        Validators.nameError(r.fullName)?.let { bad(it) }
        if (screen.screen(r.fullName).isNotEmpty()) bad("Use your name only, without contact details")
        val dob = runCatching { LocalDate.parse(r.dateOfBirth) }.getOrNull() ?: bad("Enter a valid date of birth")
        when (AgePolicy.check(dob, LocalDate.now())) {
            is AgeCheck.Adult -> Unit
            AgeCheck.Underage -> {
                // Under 18: the partial account and everything collected so far is deleted.
                deleteUserData(user.id)
                c.commit()
                forbidden("VoiceConnect is only for adults aged 18 and over.")
            }
            else -> bad("Enter a valid date of birth")
        }
        if (screen.screen(r.city).isNotEmpty()) bad("Enter a city name")
        val display = r.fullName.trim().split(Regex("\\s+")).first().take(20)
        exec(
            "UPDATE users SET full_name = ?, display_name = ?, dob = ?, city = ?, state = ? WHERE id = ?",
            r.fullName.trim(), display, dob.toString(), r.city.trim().take(60), r.state.trim().take(60), user.id,
        )
        userById(user.id)!!.toMine()
    }

    fun saveDetails(user: User, r: DetailsRequest): MyProfile = db.tx {
        val langs = r.languages.filter { Language.fromCode(it) != null }.distinct()
        if (langs.isEmpty()) bad("Pick at least one language")
        Validators.bioError(r.bio)?.let { bad(it) }
        screen.screen(r.bio).firstOrNull()?.let { bad(it.message) }
        val interests = r.interests.filter { it in com.voiceconnect.core.model.INTERESTS }.take(6)
        exec("UPDATE users SET languages = ?, bio = ?, interests = ? WHERE id = ?", langs.joinToString(","), r.bio.trim(), interests.joinToString(","), user.id)
        userById(user.id)!!.toMine()
    }

    fun uploadImage(user: User, kind: String, bytes: ByteArray): MyProfile {
        val clean = Images.sanitize(bytes, if (kind == "avatar") 640 else 1600)
        return db.tx {
            val id = Crypto.id()
            exec("INSERT INTO media(id, owner_id, kind, content_type, bytes, created_ms) VALUES (?, ?, ?, 'image/jpeg', ?, ?)", id, user.id, kind, clean, clock())
            when (kind) {
                "avatar" -> {
                    user.avatarId?.let { exec("DELETE FROM media WHERE id = ?", it) }
                    exec("UPDATE users SET avatar_id = ? WHERE id = ?", id, user.id)
                }
                "selfie" -> {
                    exec("DELETE FROM media WHERE owner_id = ? AND kind = 'selfie' AND id <> ?", user.id, id)
                    exec("UPDATE users SET selfie_status = 'PENDING' WHERE id = ?", user.id)
                }
                "id" -> {
                    exec("DELETE FROM media WHERE owner_id = ? AND kind = 'id' AND id <> ?", user.id, id)
                    exec("UPDATE users SET id_status = 'PENDING' WHERE id = ?", user.id)
                }
            }
            userById(user.id)!!.toMine()
        }
    }

    /** Avatars are public by unguessable id; verification images are only served to admins. */
    fun media(id: String, admin: Boolean): ByteArray = db.tx {
        one("SELECT kind, bytes FROM media WHERE id = ?", id) { it.getString(1) to it.getBytes(2) }
            ?.takeIf { it.first == "avatar" || admin }?.second ?: notFound()
    }

    /** Sets the role (listener or caller) once. Anyone can pick either; it can't be changed afterwards. */
    fun setRole(user: User, r: RoleRequest): MyProfile = db.tx {
        val role = r.role?.let { n -> UserRole.entries.firstOrNull { it.name == n } }
            ?: when (r.gender) { "FEMALE" -> UserRole.LISTENER; "MALE" -> UserRole.CALLER; else -> null }
            ?: bad("Choose listener or caller")
        val u = userById(user.id)!!
        if (u.role != null && u.role != role) forbidden("Your role can't be changed after sign-up.")
        if (role == UserRole.LISTENER) {
            val rate = r.ratePerMinute ?: ListenerRate.DEFAULT
            ListenerRate.error(rate)?.let { bad(it) }
            exec("UPDATE users SET role = ?, rate_per_minute = ? WHERE id = ?", role.name, rate, user.id)
        } else {
            exec("UPDATE users SET role = ? WHERE id = ?", role.name, user.id)
        }
        userById(user.id)!!.toMine()
    }

    /** Listeners can change their per-minute rate. Calls already in progress keep the rate they started with. */
    fun setRate(user: User, r: RateRequest): MyProfile = db.tx {
        if (userById(user.id)?.isListener != true) forbidden("Only listeners set a rate.")
        ListenerRate.error(r.ratePerMinute)?.let { bad(it) }
        exec("UPDATE users SET rate_per_minute = ? WHERE id = ?", r.ratePerMinute, user.id)
        userById(user.id)!!.toMine()
    }

    fun updatePrivacy(user: User, p: PrivacySettings): PrivacySettings = db.tx {
        val before = userById(user.id)!!
        exec(
            "UPDATE users SET who_can_call = ?, show_online = ?, allow_notifications = ?, available_for_calls = ? WHERE id = ?",
            p.whoCanCallMe.name, p.showOnlineStatus, p.allowNotifications, p.availableForCalls, user.id,
        )
        if (before.isListener && p.availableForCalls && !before.privacy.availableForCalls) alertFavourites(before)
        p
    }

    /** "Priya is available": at most once every 6 hours per caller who favourited her. */
    fun Tx.alertFavourites(listener: User) {
        if (listener.status != AccountStatus.ACTIVE || listener.hidden) return
        val now = clock()
        val fans = query("SELECT user_id FROM favourites WHERE peer_id = ? AND alerted_ms < ?", listener.id, now - FAVOURITE_ALERT_GAP_MS) { it.getString(1) }
        fans.filterNot { blockedEitherWay(it, listener.id) }.forEach { fan ->
            exec("UPDATE favourites SET alerted_ms = ? WHERE user_id = ? AND peer_id = ?", now, fan, listener.id)
            notify(fan, "${listener.displayName} is available", "${listener.displayName} is taking calls now.", mapOf("type" to "favourite_online", "peerId" to listener.id))
        }
    }

    fun completeOnboarding(user: User, r: ConsentRequest): MyProfile = db.tx {
        if (!(r.acceptedTerms && r.acceptedPrivacy && r.acceptedGuidelines)) bad("Please accept the Terms, Privacy Policy and Community Guidelines")
        val u = userById(user.id)!!
        if (u.dob.isBlank() || u.displayName.isBlank()) bad("Please finish your profile first")
        if (u.role == null) bad("Choose listener or caller to finish sign-up")
        if (u.languages.isEmpty()) exec("UPDATE users SET languages = 'en' WHERE id = ?", u.id)
        if (u.status == AccountStatus.ONBOARDING) {
            val status = if (config.autoApprove) "ACTIVE" else "UNDER_REVIEW"
            exec("UPDATE users SET status = ?, legal_version = ?, consent_ms = ? WHERE id = ?", status, r.legalVersion.take(20), clock(), u.id)
            if (config.welcomeChips > 0 && u.isCaller) {
                credit(u.id, "welcome:${u.id}", config.welcomeChips, "ADJUSTMENT", null, "welcome-bonus", "Welcome chips")
                notify(u.id, "Welcome chips added", "We added ${config.welcomeChips} chips so you can try your first call.")
            }
            notify(
                u.id,
                if (config.autoApprove) "You're all set" else "Profile under review",
                when {
                    !config.autoApprove -> "We'll let you know once your profile is approved."
                    u.isListener && config.requireListenerSelfie -> "Add a selfie from your home screen. Callers can find you once it's approved."
                    else -> "Your profile is live. Add a selfie to get the Verified badge."
                },
            )
        }
        userById(u.id)!!.toMine()
    }

    fun requestDeletion(user: User): DeletionReceipt = db.tx {
        val due = clock() + 30L * DAY
        exec("UPDATE users SET status = 'PENDING_DELETION', hidden = TRUE, deletion_due_ms = ? WHERE id = ?", due, user.id)
        exec("DELETE FROM sessions WHERE user_id = ?", user.id)
        audit("deletion_requested", user.id, null)
        DeletionReceipt(Crypto.id(), due)
    }

    fun cancelDeletion(user: User) = db.tx {
        exec("UPDATE users SET status = 'ACTIVE', hidden = FALSE, deletion_due_ms = NULL WHERE id = ? AND status = 'PENDING_DELETION'", user.id)
    }

    fun setPushToken(user: User, token: String) = db.tx { exec("UPDATE users SET push_token = ? WHERE id = ?", token.take(400), user.id) }

    /** Public web deletion page: always answers the same way, so it can't be used to discover who has an account. */
    fun publicDeletionOtp(rawMobile: String, ip: String): String {
        val mobile = Validators.normaliseIndianMobile(rawMobile)
        if (Validators.mobileError(mobile) != null) bad("Enter a valid Indian mobile number")
        limiter.check("del:ip:$ip", 10, HOUR)
        val exists = db.tx { long("SELECT COUNT(*) FROM users WHERE mobile = ?", mobile) > 0 }
        return if (exists) sendMobileOtp(mobile, ip).requestId else Crypto.id()
    }

    fun publicDeletionConfirm(requestId: String, code: String): DeletionReceipt = db.tx {
        val mobile = consumeOtp(requestId, code, "mobile")
        val u = one("SELECT * FROM users WHERE mobile = ?", mobile) { it.user() } ?: bad()
        val due = clock() + 30L * DAY
        exec("UPDATE users SET status = 'PENDING_DELETION', hidden = TRUE, deletion_due_ms = ? WHERE id = ?", due, u.id)
        exec("DELETE FROM sessions WHERE user_id = ?", u.id)
        DeletionReceipt(Crypto.id(), due)
    }

    /** Removes personal data. Ledger and call rows stay (tax and billing law); they hold only ids and amounts. */
    fun Tx.deleteUserData(uid: String) {
        exec("DELETE FROM sessions WHERE user_id = ?", uid)
        exec("DELETE FROM media WHERE owner_id = ?", uid)
        exec("DELETE FROM favourites WHERE user_id = ? OR peer_id = ?", uid, uid)
        exec("DELETE FROM blocks WHERE user_id = ?", uid)
        exec("DELETE FROM notifications WHERE user_id = ?", uid)
        exec("DELETE FROM users WHERE id = ?", uid)
        audit("user_deleted", uid, null)
    }

    // ---------------------------------------------------------------- discovery

    fun discover(user: User, q: String?, language: String?, favouritesOnly: Boolean, onlineOnly: Boolean, cursor: String?, limit: Int): PageDto<Profile> = db.tx {
        val now = clock()
        val size = limit.coerceIn(1, 50)
        val offset = cursor?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val args = mutableListOf<Any?>(user.id, user.id, user.id)
        val sql = StringBuilder(
            """
            SELECT u.*, CASE WHEN f.peer_id IS NULL THEN FALSE ELSE TRUE END AS fav FROM users u
            LEFT JOIN favourites f ON f.user_id = ? AND f.peer_id = u.id
            WHERE u.status = 'ACTIVE' AND u.hidden = FALSE AND u.available_for_calls = TRUE AND u.id <> ?
              AND NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.user_id = ? AND b.peer_id = u.id) OR (b.user_id = u.id AND b.peer_id = ?))
            """.trimIndent(),
        )
        args += user.id
        // Callers browse listeners. Listeners don't browse: they receive calls.
        if (!user.isCaller) return@tx PageDto(emptyList<Profile>(), null)
        sql.append(" AND u.role = 'LISTENER'")
        if (config.requireListenerSelfie) sql.append(" AND u.selfie_status = 'VERIFIED'")
        if (favouritesOnly) sql.append(" AND f.peer_id IS NOT NULL")
        if (onlineOnly) { sql.append(" AND u.show_online = TRUE AND u.last_seen_ms > ?"); args += now - ONLINE_WINDOW_MS }
        if (!language.isNullOrBlank()) { sql.append(" AND (',' || u.languages || ',') LIKE ?"); args += "%,${language.take(5)},%" }
        val term = q?.trim()?.lowercase()?.take(50)
        if (!term.isNullOrEmpty()) {
            sql.append(" AND (LOWER(u.display_name) LIKE ? OR LOWER(u.city) LIKE ? OR LOWER(u.state) LIKE ?)")
            repeat(3) { args += "%${term.replace("%", "").replace("_", "")}%" }
        }
        sql.append(" ORDER BY CASE WHEN u.show_online = TRUE AND u.last_seen_ms > ? THEN 0 ELSE 1 END, u.last_seen_ms DESC, u.id LIMIT ? OFFSET ?")
        args += now - ONLINE_WINDOW_MS; args += size + 1; args += offset
        val rows = query(sql.toString(), *args.toTypedArray()) { it.user() to it.getBoolean("fav") }
        val items = rows.take(size).map { (u, fav) -> u.toPublic(now, fav, ratingOf(u.id)) }
        PageDto(items, if (rows.size > size) (offset + size).toString() else null)
    }

    fun profile(user: User, id: String): Profile = db.tx {
        val u = userById(id)?.takeIf { it.status == AccountStatus.ACTIVE && !it.hidden } ?: notFound("This profile is no longer available.")
        if (blockedEitherWay(user.id, id)) notFound("This profile is no longer available.")
        u.toPublic(clock(), long("SELECT COUNT(*) FROM favourites WHERE user_id = ? AND peer_id = ?", user.id, id) > 0, ratingOf(u.id))
    }

    fun setFavourite(user: User, id: String, on: Boolean) = db.tx {
        if (on) {
            userById(id) ?: notFound()
            insertIgnore("INSERT INTO favourites(user_id, peer_id) VALUES (?, ?)", user.id, id)
        } else exec("DELETE FROM favourites WHERE user_id = ? AND peer_id = ?", user.id, id)
        Unit
    }

    fun Tx.blockedEitherWay(a: String, b: String) =
        long("SELECT COUNT(*) FROM blocks WHERE (user_id = ? AND peer_id = ?) OR (user_id = ? AND peer_id = ?)", a, b, b, a) > 0

    // ---------------------------------------------------------------- notifications

    fun Tx.notify(uid: String, title: String, body: String, extra: Map<String, String> = emptyMap()) {
        exec("INSERT INTO notifications(id, user_id, title, body, created_ms) VALUES (?, ?, ?, ?, ?)", Crypto.id(), uid, title, body, clock())
        val target = one("SELECT push_token, allow_notifications FROM users WHERE id = ?", uid) { it.getString(1) to it.getBoolean(2) }
        if (target?.first != null && target.second) pushTo(target.first, mapOf("type" to "notification", "title" to title, "body" to body) + extra, 24 * 3600, false)
    }

    /** Sends a push after the current work, on the push thread. Failures are logged, never shown to users. */
    fun pushTo(token: String?, data: Map<String, String>, ttlSeconds: Int, highPriority: Boolean) {
        if (token.isNullOrBlank() || !push.configured) return
        pushExecutor.execute { runCatching { push.send(token, data, ttlSeconds, highPriority) } }
    }

    fun notifications(user: User, cursor: String?, limit: Int): PageDto<AppNotification> = db.tx {
        val size = limit.coerceIn(1, 50)
        val offset = cursor?.toIntOrNull() ?: 0
        val rows = query(
            "SELECT * FROM notifications WHERE user_id = ? ORDER BY created_ms DESC LIMIT ? OFFSET ?", user.id, size + 1, offset,
        ) { AppNotification(it.getString("id"), it.getString("title"), it.getString("body"), it.getLong("created_ms"), it.getBoolean("is_read")) }
        PageDto(rows.take(size), if (rows.size > size) (offset + size).toString() else null)
    }

    fun unreadCount(user: User) = db.tx { CountDto(long("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE", user.id).toInt()) }
    fun markAllRead(user: User) = db.tx { exec("UPDATE notifications SET is_read = TRUE WHERE user_id = ?", user.id) }

    fun Tx.audit(action: String, target: String?, detail: String?) =
        exec("INSERT INTO audit(id, action, target, detail, created_ms) VALUES (?, ?, ?, ?, ?)", Crypto.id(), action, target, detail?.take(500), clock())

    // ---------------------------------------------------------------- ledger

    fun Tx.balance(uid: String): Int = long("SELECT COALESCE(SUM(delta), 0) FROM ledger WHERE user_id = ? AND status = 'COMPLETED'", uid).toInt()

    /** Idempotent: the same [idemKey] is applied once, however many times it is sent. */
    fun Tx.credit(uid: String, idemKey: String, delta: Int, type: String, amountPaise: Long?, reference: String, description: String): Boolean =
        insertIgnore(
            "INSERT INTO ledger(id, user_id, idem_key, delta, type, amount_paise, status, reference, description, created_ms) VALUES (?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?)",
            Crypto.id(), uid, idemKey, delta, type, amountPaise, reference.take(300), description.take(200), clock(),
        )

    companion object {
        const val TEST_OTP = "123456"
        const val OTP_TTL_MS = 5 * 60 * 1000L
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val ONLINE_WINDOW_MS = 90_000L
        const val COMEBACK_GAP_MS = 30 * 60 * 1000L
        const val FAVOURITE_ALERT_GAP_MS = 6 * HOUR
    }
}

fun String.csv(): List<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** Fixed-window limiter kept in memory. Enough for one server instance. */
class RateLimiter(private val clock: () -> Long) {
    private val hits = ConcurrentHashMap<String, MutableList<Long>>()
    fun check(key: String, max: Int, windowMs: Long) {
        val now = clock()
        val list = hits.computeIfAbsent(key) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > windowMs }
            if (list.size >= max) throw ApiError(429, "Too many attempts. Please wait a while and try again.")
            list += now
        }
    }
}
