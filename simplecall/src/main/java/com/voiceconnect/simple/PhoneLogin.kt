package com.voiceconnect.simple

import android.app.Activity
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

/**
 * Phone OTP login with Firebase Authentication. Firebase sends the SMS and checks the code.
 * Switched on only when the build has the Firebase project settings (from google-services.json in CI);
 * otherwise the app skips this step.
 */
object PhoneLogin {
    val enabled: Boolean get() = BuildConfig.FIREBASE_APP_ID.isNotBlank() && BuildConfig.FIREBASE_API_KEY.isNotBlank()

    /** CI only: lets Firebase's test numbers work on an emulator without the reCAPTCHA check. */
    @Volatile var testMode = false

    sealed interface Event {
        data class CodeSent(val verificationId: String, val resend: PhoneAuthProvider.ForceResendingToken?) : Event
        data class SignedIn(val phone: String) : Event
        data class Failed(val message: String) : Event
    }

    private fun auth(ctx: Context): FirebaseAuth {
        val app = FirebaseApp.getApps(ctx).firstOrNull() ?: FirebaseApp.initializeApp(
            ctx,
            FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .build(),
        )
        return FirebaseAuth.getInstance(app).also {
            if (testMode) it.firebaseAuthSettings.setAppVerificationDisabledForTesting(true)
        }
    }

    fun sendCode(activity: Activity, phone: String, resend: PhoneAuthProvider.ForceResendingToken?, on: (Event) -> Unit) {
        val auth = runCatching { auth(activity) }.getOrElse { on(Event.Failed("Sign-in isn't set up: ${it.message}")); return }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            // Some phones read the SMS by themselves; then no code needs typing.
            override fun onVerificationCompleted(credential: PhoneAuthCredential) = signIn(auth, credential, phone, on)
            override fun onVerificationFailed(e: FirebaseException) = on(Event.Failed(friendly(e)))
            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) = on(Event.CodeSent(id, token))
        }
        val b = PhoneAuthOptions.newBuilder(auth).setPhoneNumber(phone).setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity).setCallbacks(callbacks)
        if (resend != null) b.setForceResendingToken(resend)
        PhoneAuthProvider.verifyPhoneNumber(b.build())
    }

    fun checkCode(ctx: Context, verificationId: String, code: String, phone: String, on: (Event) -> Unit) {
        val auth = runCatching { auth(ctx) }.getOrElse { on(Event.Failed(it.message ?: "Sign-in failed")); return }
        signIn(auth, PhoneAuthProvider.getCredential(verificationId, code), phone, on)
    }

    private fun signIn(auth: FirebaseAuth, c: PhoneAuthCredential, phone: String, on: (Event) -> Unit) {
        auth.signInWithCredential(c).addOnCompleteListener { t ->
            if (t.isSuccessful) on(Event.SignedIn(t.result?.user?.phoneNumber ?: phone))
            else on(Event.Failed(t.exception?.let { friendly(it) } ?: "That code didn't work"))
        }
    }

    private fun friendly(e: Exception): String {
        val m = e.message.orEmpty()
        return when {
            "invalid" in m.lowercase() && "code" in m.lowercase() -> "That code is wrong. Check the SMS and try again."
            "expired" in m.lowercase() -> "That code has expired. Tap Resend."
            "quota" in m.lowercase() || "too many" in m.lowercase() || "blocked" in m.lowercase() -> "Too many tries. Please wait a while and try again."
            "network" in m.lowercase() -> "No internet. Check your connection and try again."
            else -> "Couldn't verify the number. ${m.take(120)}"
        }
    }
}
