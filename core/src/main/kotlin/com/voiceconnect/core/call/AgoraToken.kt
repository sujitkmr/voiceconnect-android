package com.voiceconnect.core.call

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.Deflater
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Agora AccessToken2 ("007") builder, ported from Agora's open-source token tools.
 *
 * Used only for sideloaded testing: with an Agora project that requires tokens, the app makes its own
 * Signaling (RTM) and Voice (RTC) tokens from the App Certificate built into the APK. Anyone who unpacks
 * the APK can read that certificate, so a real release must get tokens from a server instead.
 */
object AgoraToken {
    private const val RTC = 1
    private const val RTM = 2
    private const val RTC_JOIN = 1
    private const val RTC_PUBLISH_AUDIO = 2
    private const val RTC_PUBLISH_VIDEO = 3
    private const val RTC_PUBLISH_DATA = 4
    private const val RTM_LOGIN = 1

    fun isCertificate(s: String) = s.length == 32 && s.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    /** Voice token for [channel]; uid 0 means "any uid". */
    fun rtc(appId: String, cert: String, channel: String, uid: Long = 0, expireSeconds: Int = 24 * 3600, issueTs: Int = now(), salt: Int = salt()): String =
        build(appId, cert, expireSeconds, issueTs, salt) {
            service(RTC, mapOf(RTC_JOIN to expireSeconds, RTC_PUBLISH_AUDIO to expireSeconds, RTC_PUBLISH_VIDEO to expireSeconds, RTC_PUBLISH_DATA to expireSeconds))
            str(channel); str(if (uid == 0L) "" else uid.toString())
        }

    /** Signaling login token for [userId]. */
    fun rtm(appId: String, cert: String, userId: String, expireSeconds: Int = 24 * 3600, issueTs: Int = now(), salt: Int = salt()): String =
        build(appId, cert, expireSeconds, issueTs, salt) {
            service(RTM, mapOf(RTM_LOGIN to expireSeconds))
            str(userId)
        }

    /** Test hook: single RTC join privilege, as in Agora's reference test vectors. */
    internal fun rtcJoinOnly(appId: String, cert: String, channel: String, uid: String, expire: Int, issueTs: Int, salt: Int) =
        build(appId, cert, expire, issueTs, salt) { service(RTC, mapOf(RTC_JOIN to expire)); str(channel); str(uid) }

    internal fun rtmLoginOnly(appId: String, cert: String, userId: String, expire: Int, issueTs: Int, salt: Int) =
        build(appId, cert, expire, issueTs, salt) { service(RTM, mapOf(RTM_LOGIN to expire)); str(userId) }

    private fun now() = (System.currentTimeMillis() / 1000).toInt()
    private fun salt() = (1..99_999_999).random()

    private fun build(appId: String, cert: String, expire: Int, issueTs: Int, salt: Int, service: Buf.() -> Unit): String {
        val body = Buf().apply { str(appId); u32(issueTs); u32(expire); u32(salt); u16(1); service() }.bytes()
        val signingKey = hmac(Buf().u32(salt).bytes(), hmac(Buf().u32(issueTs).bytes(), cert.toByteArray()))
        val signature = hmac(signingKey, body)
        val content = Buf().bytesWithLength(signature).raw(body).bytes()
        return "007" + Base64.getEncoder().encodeToString(deflate(content))
    }

    private fun hmac(key: ByteArray, msg: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(msg)

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater()
        d.setInput(data); d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    /** Little-endian packer matching Agora's ByteBuf. */
    private class Buf {
        private val out = ByteArrayOutputStream()
        fun u16(v: Int) = apply { out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()) }
        fun u32(v: Int) = apply { out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()) }
        fun bytesWithLength(b: ByteArray) = apply { u16(b.size); out.write(b) }
        fun str(s: String) = bytesWithLength(s.toByteArray())
        fun raw(b: ByteArray) = apply { out.write(b) }
        fun service(type: Int, privileges: Map<Int, Int>) = apply {
            u16(type); u16(privileges.size)
            privileges.toSortedMap().forEach { (k, v) -> u16(k); u32(v) }
        }
        fun bytes(): ByteArray = out.toByteArray()
    }
}
