package com.voiceconnect.app

import android.os.Bundle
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

    override fun onResume() {
        super.onResume()
        // Picks up chips from a purchase that finished while the app was in the background.
        val container = (application as VoiceConnectApp).container
        if (session?.isSignedIn == true) lifecycleScope.launch { runCatching { container.billing.restorePending() } }
    }
}
