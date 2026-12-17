package com.voiceconnect.server

import io.agora.media.RtcTokenBuilder2
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.slf4j.LoggerFactory
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.util.Base64
import java.util.UUID
import javax.imageio.ImageIO

private val log = LoggerFactory.getLogger("providers")
private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
private val json = Json { ignoreUnknownKeys = true }
private val random = SecureRandom()

object Crypto {
    fun sha256(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    fun id(): String = UUID.randomUUID().toString()
    fun token(): String = ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
    fun otp(): String = (random.nextInt(900_000) + 100_000).toString()
    fun constantTimeEquals(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
}

/** Sends login codes by SMS. MSG91 needs DLT registration in India; Firebase phone login avoids it (see [FirebaseTokens]). */
interface SmsSender {
    val configured: Boolean
    fun send(mobile10: String, code: String)
}

class Msg91Sender(private val authKey: String?, private val templateId: String?) : SmsSender {
    override val configured = !authKey.isNullOrBlank() && !templateId.isNullOrBlank()
    override fun send(mobile10: String, code: String) {
        if (!configured) throw ApiError(503, "Login by SMS isn't available right now. Please try again later.")
        val url = "https://control.msg91.com/api/v5/otp?template_id=${enc(templateId!!)}&mobile=91$mobile10&otp=$code"
        val req = HttpRequest.newBuilder(URI(url)).header("authkey", authKey).timeout(Duration.ofSeconds(10))
            .POST(HttpRequest.BodyPublishers.noBody()).build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) {
            log.warn("MSG91 send failed: {}", res.statusCode())
            throw ApiError(503, "We couldn't send the SMS. Please try again.")
        }
    }
}

/** Short-lived Agora tokens: one channel per call, uid 1 = caller, 2 = callee. */
class RtcTokens(private val appId: String?, private val certificate: String?) {
    fun token(channel: String, uid: Int): String {
        if (appId.isNullOrBlank()) return ""
        if (certificate.isNullOrBlank()) return "" // App ID-only projects (testing) accept an empty token.
        return RtcTokenBuilder2().buildTokenWithUid(appId, certificate, channel, uid, RtcTokenBuilder2.Role.ROLE_PUBLISHER, 3600, 3600)
    }
    val appIdOrEmpty get() = appId.orEmpty()
}

/** Verifies Firebase phone-login ID tokens and returns the verified 10-digit Indian mobile. */
class FirebaseTokens(private val projectId: String?) {
    val configured = !projectId.isNullOrBlank()
    @Volatile private var certs: Map<String, java.security.PublicKey> = emptyMap()
    @Volatile private var certsAt = 0L

    private fun keys(): Map<String, java.security.PublicKey> {
        if (System.currentTimeMillis() - certsAt < 3_600_000 && certs.isNotEmpty()) return certs
        val res = http.send(
            HttpRequest.newBuilder(URI("https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com")).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        val cf = CertificateFactory.getInstance("X.509")
        certs = json.parseToJsonElement(res.body()).jsonObject.mapValues { (_, v) ->
            cf.generateCertificate(ByteArrayInputStream(v.jsonPrimitive.content.toByteArray())).publicKey
        }
        certsAt = System.currentTimeMillis()
        return certs
    }

    fun verifiedMobile(idToken: String): String {
        if (!configured) throw ApiError(503, "Phone login isn't set up yet.")
        val parts = idToken.split('.')
        if (parts.size != 3) unauthorized()
        val dec = Base64.getUrlDecoder()
        val header = json.parseToJsonElement(String(dec.decode(parts[0]))).jsonObject
        val claims = json.parseToJsonElement(String(dec.decode(parts[1]))).jsonObject
        val key = keys()[header["kid"]?.jsonPrimitive?.contentOrNull] ?: unauthorized()
        val ok = Signature.getInstance("SHA256withRSA").run {
            initVerify(key); update("${parts[0]}.${parts[1]}".toByteArray()); verify(dec.decode(parts[2]))
        }
        val now = System.currentTimeMillis() / 1000
        if (!ok || header["alg"]?.jsonPrimitive?.content != "RS256") unauthorized()
        if (claims["aud"]?.jsonPrimitive?.content != projectId) unauthorized()
        if (claims["iss"]?.jsonPrimitive?.content != "https://securetoken.google.com/$projectId") unauthorized()
        if ((claims["exp"]?.jsonPrimitive?.longOrNull ?: 0) < now) unauthorized()
        val phone = claims["phone_number"]?.jsonPrimitive?.contentOrNull ?: unauthorized()
        return phone.removePrefix("+91").takeIf { it.length == 10 } ?: forbidden("Only Indian mobile numbers are supported.")
    }
}

/** Gets OAuth access tokens for a Google service account (Play Developer API, Firebase Cloud Messaging). */
class GoogleServiceAccount(private val serviceAccountJson: String, private val scope: String) {
    @Volatile private var accessToken: String? = null
    @Volatile private var tokenExpiry = 0L

    val projectId: String? get() = runCatching { json.parseToJsonElement(serviceAccountJson).jsonObject.str("project_id") }.getOrNull()

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull

    @Synchronized
    fun token(): String {
        accessToken?.takeIf { System.currentTimeMillis() < tokenExpiry - 60_000 }?.let { return it }
        val sa = json.parseToJsonElement(serviceAccountJson).jsonObject
        val email = sa.str("client_email")!!
        val tokenUri = sa.str("token_uri") ?: "https://oauth2.googleapis.com/token"
        val pem = sa.str("private_key")!!.replace(Regex("-----[A-Z ]+-----|\\s"), "")
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)))
        val now = System.currentTimeMillis() / 1000
        val b64 = Base64.getUrlEncoder().withoutPadding()
        val head = b64.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
        val claims = b64.encodeToString(
            """{"iss":"$email","scope":"$scope","aud":"$tokenUri","iat":$now,"exp":${now + 3600}}""".toByteArray(),
        )
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(key); update("$head.$claims".toByteArray()); sign() }
        val assertion = "$head.$claims.${b64.encodeToString(sig)}"
        val form = "grant_type=${enc("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=$assertion"
        val res = http.send(
            HttpRequest.newBuilder(URI(tokenUri)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        val body = json.parseToJsonElement(res.body()).jsonObject
        accessToken = body.str("access_token") ?: throw ApiError(503, "Google sign-in for the server failed.")
        tokenExpiry = System.currentTimeMillis() + (body["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600) * 1000
        return accessToken!!
    }
}

/** Checks Play purchases with the Google Play Developer API using a service account. */
open class PlayVerifier(private val serviceAccountJson: String?, private val packageName: String, private val testMode: Boolean) {
    data class Verified(val orderId: String?, val obfuscatedAccountId: String?)
    data class Voided(val purchaseToken: String, val orderId: String?, val voidedAtMs: Long)

    private val account = serviceAccountJson?.takeIf { it.isNotBlank() }?.let { GoogleServiceAccount(it, "https://www.googleapis.com/auth/androidpublisher") }

    open fun verify(productId: String, purchaseToken: String): Verified {
        if (account == null) {
            if (testMode) return Verified(null, null)
            throw ApiError(503, "Purchases can't be confirmed right now. You have not been charged twice; we'll retry.")
        }
        val url = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${enc(packageName)}" +
            "/purchases/products/${enc(productId)}/tokens/${enc(purchaseToken)}"
        val res = http.send(HttpRequest.newBuilder(URI(url)).header("Authorization", "Bearer ${account.token()}").build(), HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() == 404 || res.statusCode() == 400) bad("This purchase couldn't be verified.")
        if (res.statusCode() !in 200..299) throw ApiError(503, "Purchases can't be confirmed right now. Please try again.")
        val body = json.parseToJsonElement(res.body()).jsonObject
        if (body["purchaseState"]?.jsonPrimitive?.intOrNull != 0) throw ApiError(402, "This payment hasn't completed yet.")
        return Verified(body.str("orderId"), body.str("obfuscatedExternalAccountId"))
    }

    /** Purchases Google refunded, charged back or cancelled since [sinceMs] (Voided Purchases API keeps 30 days). */
    open fun voidedSince(sinceMs: Long): List<Voided> {
        if (account == null) return emptyList()
        val out = mutableListOf<Voided>()
        var page: String? = null
        repeat(20) {
            val url = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${enc(packageName)}" +
                "/purchases/voidedpurchases?startTime=$sinceMs&maxResults=1000" + (page?.let { "&token=${enc(it)}" } ?: "")
            val res = http.send(HttpRequest.newBuilder(URI(url)).header("Authorization", "Bearer ${account.token()}").build(), HttpResponse.BodyHandlers.ofString())
            if (res.statusCode() !in 200..299) { log.warn("Voided purchases check failed: {}", res.statusCode()); return out }
            val body = json.parseToJsonElement(res.body()).jsonObject
            body["voidedPurchases"]?.let { arr ->
                (arr as kotlinx.serialization.json.JsonArray).forEach { e ->
                    val o = e.jsonObject
                    val token = o.str("purchaseToken") ?: return@forEach
                    out += Voided(token, o.str("orderId"), o.str("voidedTimeMillis")?.toLongOrNull() ?: 0)
                }
            }
            page = body["tokenPagination"]?.jsonObject?.str("nextPageToken") ?: return out
        }
        return out
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
}

/** Sends data messages to phones. Incoming calls use high priority so the phone rings even when the app is closed. */
interface PushSender {
    val configured: Boolean
    fun send(token: String, data: Map<String, String>, ttlSeconds: Int, highPriority: Boolean)
}

object NoPush : PushSender {
    override val configured = false
    override fun send(token: String, data: Map<String, String>, ttlSeconds: Int, highPriority: Boolean) = Unit
}

class FcmSender(serviceAccountJson: String) : PushSender {
    private val account = GoogleServiceAccount(serviceAccountJson, "https://www.googleapis.com/auth/firebase.messaging")
    private val projectId = account.projectId
    override val configured = projectId != null

    override fun send(token: String, data: Map<String, String>, ttlSeconds: Int, highPriority: Boolean) {
        if (!configured) return
        val payload = kotlinx.serialization.json.buildJsonObject {
            put("message", kotlinx.serialization.json.buildJsonObject {
                put("token", kotlinx.serialization.json.JsonPrimitive(token))
                put("data", kotlinx.serialization.json.JsonObject(data.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) }))
                put("android", kotlinx.serialization.json.buildJsonObject {
                    put("priority", kotlinx.serialization.json.JsonPrimitive(if (highPriority) "HIGH" else "NORMAL"))
                    put("ttl", kotlinx.serialization.json.JsonPrimitive("${ttlSeconds}s"))
                })
            })
        }
        val req = HttpRequest.newBuilder(URI("https://fcm.googleapis.com/v1/projects/$projectId/messages:send"))
            .header("Authorization", "Bearer ${account.token()}").header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(10)).POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) log.warn("FCM send failed: {}", res.statusCode())
    }
}

/** Re-encodes uploads as JPEG: drops EXIF (including GPS location), caps size, and rejects anything that isn't an image. */
object Images {
    const val MAX_BYTES = 8 * 1024 * 1024

    fun sanitize(bytes: ByteArray, maxSide: Int = 1280): ByteArray {
        if (bytes.size > MAX_BYTES) bad("Please choose an image under 8 MB.")
        val src = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: bad("Please choose a JPG or PNG photo.")
        val scale = minOf(1.0, maxSide.toDouble() / maxOf(src.width, src.height))
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        out.createGraphics().apply {
            setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(src, 0, 0, w, h, java.awt.Color.WHITE, null)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(out, "jpg", it) }.toByteArray()
    }
}

private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
