package com.voiceconnect.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.voiceconnect.app.push.CallNotifications
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.voiceconnect.app.data.Session
import com.voiceconnect.app.ui.navigation.VcApp
import com.voiceconnect.app.ui.theme.VoiceConnectTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var session by mutableStateOf<Session?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the system splash only until the local session is read (a few milliseconds); no network wait.
        splash.setKeepOnScreenCondition { session == null }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        val container = (application as VoiceConnectApp).container
        handleCallIntent(intent)
        lifecycleScope.launch {
            val s = container.session.current()
            if (s.isSignedIn) launch { runCatching { container.profile.refresh() } }
            session = s
        }
        setContent {
            VoiceConnectTheme {
                val s = session
                if (s != null) VcApp(signedIn = s.isSignedIn, onboarded = s.onboardingComplete)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCallIntent(intent)
    }

    /** Opened from the incoming-call notification: show over the lock screen and hand the call to the app. */
    private fun handleCallIntent(intent: Intent?) {
        val parsed = CallNotifications.parse(intent) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        CallNotifications.cancel(this, parsed.first.callId)
        (application as VoiceConnectApp).container.pendingIncoming.value = parsed
        intent?.removeExtra(CallNotifications.EXTRA_CALL_ID)
    }

    override fun onResume() {
        super.onResume()
        // Picks up chips from a purchase that finished while the app was in the background.
        val container = (application as VoiceConnectApp).container
        if (session?.isSignedIn == true) lifecycleScope.launch { runCatching { container.billing.restorePending() } }
    }
}
