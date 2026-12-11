package com.voiceconnect.app

import android.content.Context
import com.voiceconnect.app.billing.BillingManager
import com.voiceconnect.app.call.CallEngine
import com.voiceconnect.app.call.DemoCallEngine
import com.voiceconnect.app.call.UnconfiguredCallEngine
import com.voiceconnect.app.data.AuthRepository
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.data.NotificationRepository
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.data.SafetyRepository
import com.voiceconnect.app.data.SessionStore
import com.voiceconnect.app.data.WalletRepository
import com.voiceconnect.app.data.demo.DemoBackend
import com.voiceconnect.app.data.remote.RemoteBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import okhttp3.OkHttpClient

/**
 * Manual dependency container. Keeps start-up fast (no reflection or annotation processing)
 * and makes the demo/prod switch explicit.
 */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val session = SessionStore(context)

    @Volatile private var accessToken: String? = null
    @Volatile private var userId: String? = null

    init {
        session.session.onEach { accessToken = it.accessToken; userId = it.userId }.launchIn(appScope)
    }

    val okHttp: OkHttpClient = OkHttpClient.Builder().build()

    private val backend: Any = if (BuildConfig.DEMO_BACKEND) DemoBackend() else RemoteBackend(context, { accessToken }, okHttp)

    val auth = backend as AuthRepository
    val profile = backend as ProfileRepository
    val discovery = backend as DiscoveryRepository
    val wallet = backend as WalletRepository
    val calls = backend as CallRepository
    val safety = backend as SafetyRepository
    val notifications = backend as NotificationRepository

    val callEngine: CallEngine = if (BuildConfig.DEMO_BACKEND) DemoCallEngine(appScope) else UnconfiguredCallEngine()

    val billing = BillingManager(context, wallet, appScope) { userId }
}
