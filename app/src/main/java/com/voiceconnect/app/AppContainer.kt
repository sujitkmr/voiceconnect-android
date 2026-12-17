package com.voiceconnect.app

import android.content.Context
import com.voiceconnect.app.billing.BillingManager
import com.voiceconnect.app.call.CallEngine
import com.voiceconnect.app.data.AuthRepository
import com.voiceconnect.app.data.Backend
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.data.NotificationRepository
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.data.SafetyRepository
import com.voiceconnect.app.data.SessionStore
import com.voiceconnect.app.data.WalletRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Manual dependency container. Keeps start-up fast (no reflection or annotation processing).
 * The backend and call engine come from the build flavour ([FlavorModule] in src/demo or src/prod),
 * so demo code is never packaged in the prod app.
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

    private val expired = Channel<Unit>(Channel.CONFLATED)

    /** Emits when the server rejected the saved login; the UI returns to the welcome screen. */
    val sessionExpired: Flow<Unit> = expired.receiveAsFlow()

    private val backend: Backend = FlavorModule.backend(context, { accessToken }, okHttp) {
        if (accessToken != null) {
            appScope.launch {
                endSession(notifyServer = false)
                expired.send(Unit)
            }
        }
    }

    val auth: AuthRepository = backend
    val profile: ProfileRepository = backend
    val discovery: DiscoveryRepository = backend
    val wallet: WalletRepository = backend
    val calls: CallRepository = backend
    val safety: SafetyRepository = backend
    val notifications: NotificationRepository = backend
    val earnings: com.voiceconnect.app.data.EarningsRepository = backend

    val callEngine: CallEngine = FlavorModule.callEngine(context, appScope)

    val billing = BillingManager(context, wallet, appScope) { userId }

    /** A call to show, from a push or a tap on the call notification. true = the user already tapped Answer. */
    val pendingIncoming = kotlinx.coroutines.flow.MutableStateFlow<Pair<com.voiceconnect.app.data.IncomingCall, Boolean>?>(null)

    /** Set by the app's process lifecycle; a push for a call rings in-app when true, by notification when false. */
    @Volatile var appInForeground: Boolean = false

    /**
     * Signs out on this device: optionally revokes the token on the server, deletes the saved login,
     * and wipes the profile, balance and counters held in memory, so the next person on this phone sees none of it.
     */
    suspend fun endSession(notifyServer: Boolean) {
        if (notifyServer) runCatching { auth.logout() }
        accessToken = null
        userId = null
        session.clear()
        backend.clearLocalState()
    }
}
