package com.voiceconnect.app.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voiceconnect.app.VoiceConnectApp
import kotlinx.coroutines.launch

/** Decline from the call notification, without opening the app. */
class DeclineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(CallNotifications.EXTRA_CALL_ID) ?: return
        CallNotifications.cancel(context, callId)
        val pending = goAsync()
        val container = (context.applicationContext as VoiceConnectApp).container
        container.appScope.launch {
            try { runCatching { container.calls.decline(callId) } } finally { pending.finish() }
        }
    }
}
