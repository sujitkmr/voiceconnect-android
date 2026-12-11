package com.voiceconnect.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "session")

data class Session(val userId: String?, val accessToken: String?, val onboardingComplete: Boolean) {
    val isSignedIn: Boolean get() = userId != null && accessToken != null
}

/**
 * Stores the session in app-private storage, with the token encrypted by a Keystore key ([TokenCipher]).
 * Backups and device transfer are disabled in the manifest, so it never leaves the device. Only an opaque, revocable token is kept;
 * no phone number, OTP or payment data is stored on the device.
 */
class SessionStore(private val context: Context) {
    private object Keys {
        val userId = stringPreferencesKey("user_id")
        val token = stringPreferencesKey("access_token_enc")
        val onboarded = booleanPreferencesKey("onboarding_complete")
    }

    val session: Flow<Session> = context.sessionDataStore.data.map { it.toSession() }

    suspend fun current(): Session = session.first()

    suspend fun signIn(userId: String, token: String, onboardingComplete: Boolean) {
        context.sessionDataStore.edit {
            it[Keys.userId] = userId
            it[Keys.token] = TokenCipher.encrypt(token)
            it[Keys.onboarded] = onboardingComplete
        }
    }

    suspend fun markOnboardingComplete() {
        context.sessionDataStore.edit { it[Keys.onboarded] = true }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }

    private fun Preferences.toSession() = Session(this[Keys.userId], this[Keys.token]?.let(TokenCipher::decrypt), this[Keys.onboarded] ?: false)
}
