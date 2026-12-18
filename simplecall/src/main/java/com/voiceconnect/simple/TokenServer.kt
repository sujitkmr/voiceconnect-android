package com.voiceconnect.simple

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Gets Agora tokens from the token server (token-server/), so the App Certificate never ships in the APK. */
class TokenServer(private val baseUrl: String) {
    data class Token(val appId: String, val token: String)

    val enabled: Boolean get() = baseUrl.startsWith("https://")

    suspend fun rtm(userId: String) = get("/rtm?uid=" + enc(userId))
    suspend fun rtc(channel: String) = get("/rtc?channel=" + enc(channel))

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(path: String): Token = withContext(Dispatchers.IO) {
        var last: Exception? = null
        repeat(3) { attempt ->
            try {
                val c = URL(baseUrl + path).openConnection() as HttpURLConnection
                c.connectTimeout = 8_000
                c.readTimeout = 8_000
                try {
                    val code = c.responseCode
                    val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val j = JSONObject(body)
                    return@withContext Token(j.getString("appId"), j.getString("token"))
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                last = e
                if (attempt < 2) kotlinx.coroutines.delay(800L * (attempt + 1))
            }
        }
        throw last ?: IllegalStateException("no response")
    }
}
