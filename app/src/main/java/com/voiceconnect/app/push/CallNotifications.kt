package com.voiceconnect.app.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.voiceconnect.app.MainActivity
import com.voiceconnect.app.R
import com.voiceconnect.app.data.IncomingCall

/**
 * Incoming-call and general notifications. An incoming call uses Android's call style with a full-screen
 * intent, so it rings and shows over the lock screen like a phone call even when VoiceConnect is closed.
 */
object CallNotifications {
    const val CALLS_CHANNEL = "incoming_calls_v1"
    const val GENERAL_CHANNEL = "general_v1"

    const val EXTRA_CALL_ID = "vc_call_id"
    const val EXTRA_CALLER_ID = "vc_caller_id"
    const val EXTRA_CALLER_NAME = "vc_caller_name"
    const val EXTRA_CALLER_CITY = "vc_caller_city"
    const val EXTRA_CALLER_AVATAR = "vc_caller_avatar"
    const val EXTRA_ANSWER = "vc_answer"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CALLS_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CALLS_CHANNEL, context.getString(R.string.incoming_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.incoming_channel_desc)
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    enableVibration(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (nm.getNotificationChannel(GENERAL_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(GENERAL_CHANNEL, context.getString(R.string.general_channel_name), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun callIntent(context: Context, call: IncomingCall, answer: Boolean): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = if (answer) "com.voiceconnect.ANSWER" else "com.voiceconnect.RING"
            putExtra(EXTRA_CALL_ID, call.callId)
            putExtra(EXTRA_CALLER_ID, call.callerId)
            putExtra(EXTRA_CALLER_NAME, call.callerName)
            putExtra(EXTRA_CALLER_CITY, call.callerCity)
            putExtra(EXTRA_CALLER_AVATAR, call.callerAvatarUrl)
            putExtra(EXTRA_ANSWER, answer)
        }

    fun parse(intent: Intent?): Pair<IncomingCall, Boolean>? {
        val id = intent?.getStringExtra(EXTRA_CALL_ID) ?: return null
        val call = IncomingCall(
            callId = id,
            callerId = intent.getStringExtra(EXTRA_CALLER_ID).orEmpty(),
            callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty(),
            callerAvatarUrl = intent.getStringExtra(EXTRA_CALLER_AVATAR)?.takeIf { it.isNotBlank() },
            callerCity = intent.getStringExtra(EXTRA_CALLER_CITY).orEmpty(),
        )
        return call to intent.getBooleanExtra(EXTRA_ANSWER, false)
    }

    @android.annotation.SuppressLint("MissingPermission") // checked in canNotify()
    fun showIncoming(context: Context, call: IncomingCall) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val code = call.callId.hashCode()
        val ring = PendingIntent.getActivity(context, code, callIntent(context, call, answer = false), flags)
        val answer = PendingIntent.getActivity(context, code + 1, callIntent(context, call, answer = true), flags)
        val decline = PendingIntent.getBroadcast(
            context, code + 2,
            Intent(context, DeclineReceiver::class.java).putExtra(EXTRA_CALL_ID, call.callId),
            flags,
        )
        val caller = Person.Builder().setName(call.callerName.ifBlank { "Caller" }).setImportant(true).build()
        val n = NotificationCompat.Builder(context, CALLS_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(call.callerName.ifBlank { "Incoming call" })
            .setContentText(context.getString(R.string.incoming_call_text))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(45_000)
            .setContentIntent(ring)
            .setFullScreenIntent(ring, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(caller, decline, answer))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(code, n) }
    }

    fun cancel(context: Context, callId: String) {
        NotificationManagerCompat.from(context).cancel(callId.hashCode())
    }

    @android.annotation.SuppressLint("MissingPermission") // checked in canNotify()
    fun showGeneral(context: Context, title: String, body: String) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, GENERAL_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify((title + body).hashCode(), n) }
    }
}
