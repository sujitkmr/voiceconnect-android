package com.voiceconnect.app.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.voiceconnect.app.AppContainer
import com.voiceconnect.app.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Firebase is set up from build settings (no google-services.json in the repo). When they are empty,
 * as in the demo build, push is off and incoming calls ring only while the app is open.
 */
object PushSetup {
    val configured: Boolean get() = BuildConfig.FIREBASE_APP_ID.isNotBlank() && BuildConfig.FIREBASE_PROJECT_ID.isNotBlank()

    fun init(context: Context) {
        CallNotifications.ensureChannels(context)
        if (!configured || FirebaseApp.getApps(context).isNotEmpty()) return
        runCatching {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build(),
            )
        }
    }

    /** Sends this phone's push token to the server once signed in, so calls can ring it. */
    suspend fun registerCurrent(container: AppContainer) {
        if (!configured) return
        val token = runCatching {
            suspendCancellableCoroutine { cont ->
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(null) }
            }
        }.getOrNull() ?: return
        register(container, token)
    }

    suspend fun register(container: AppContainer, token: String) {
        if (container.session.current().isSignedIn) container.profile.registerPushToken(token)
    }
}
