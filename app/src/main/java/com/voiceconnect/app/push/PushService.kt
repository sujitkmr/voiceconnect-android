package com.voiceconnect.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.voiceconnect.app.VoiceConnectApp
import com.voiceconnect.app.data.IncomingCall
import kotlinx.coroutines.launch

/**
 * Receives the server's data messages. incoming_call rings the phone (full-screen call notification),
 * call_ended stops it, notification shows a normal notification (favourite online, payout paid, missed call).
 */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val container = (application as VoiceConnectApp).container
        container.appScope.launch { PushSetup.register(container, token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val d = message.data
        when (d["type"]) {
            "incoming_call" -> {
                val call = IncomingCall(
                    callId = d["callId"] ?: return,
                    callerId = d["callerId"].orEmpty(),
                    callerName = d["callerName"].orEmpty(),
                    callerAvatarUrl = d["callerAvatarUrl"]?.takeIf { it.isNotBlank() },
                    callerCity = d["callerCity"].orEmpty(),
                )
                val container = (application as VoiceConnectApp).container
                // If the app is open, the in-app screen rings instead.
                if (container.appInForeground) container.pendingIncoming.value = call to false
                else CallNotifications.showIncoming(this, call)
            }
            "call_ended" -> d["callId"]?.let { CallNotifications.cancel(this, it) }
            "notification" -> CallNotifications.showGeneral(this, d["title"].orEmpty(), d["body"].orEmpty())
        }
    }
}
