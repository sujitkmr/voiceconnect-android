package com.voiceconnect.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.EarningsRepository
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.HomeHeader
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.onboarding.RateStepper
import com.voiceconnect.app.ui.onboarding.RolePicker
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.domain.Payouts
import com.voiceconnect.core.model.EarningsSummary
import com.voiceconnect.core.model.UserRole
import com.voiceconnect.core.model.VerificationStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ListenerUiState(
    val available: Boolean = true,
    val rate: Int? = null,
    val saving: Boolean = false,
    val earnings: EarningsSummary? = null,
    /** Role setup for accounts created before roles were chosen at sign-up. */
    val pendingRole: UserRole? = null,
    val pendingRate: Int = ListenerRate.DEFAULT,
    val message: String? = null,
)

class ListenerHomeViewModel(private val profile: ProfileRepository, private val earnings: EarningsRepository) : ViewModel() {
    private val _state = MutableStateFlow(ListenerUiState())
    val state: StateFlow<ListenerUiState> = _state
    private var rateJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching { profile.privacy() }.getOrNull()?.let { p -> _state.update { it.copy(available = p.availableForCalls) } }
        }
    }

    fun refreshEarnings() {
        viewModelScope.launch {
            runCatching { earnings.earnings() }.getOrNull()?.let { e -> _state.update { it.copy(earnings = e) } }
            runCatching { profile.refresh() }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    fun setAvailable(v: Boolean) {
        val before = _state.value.available
        _state.update { it.copy(available = v) }
        viewModelScope.launch {
            try {
                profile.updatePrivacy(profile.privacy().copy(availableForCalls = v))
            } catch (e: AppException) {
                _state.update { it.copy(available = before, message = e.userMessage) }
            }
        }
    }

    /** Saves the rate shortly after the last tap, so tapping + five times sends one request. */
    fun setRate(r: Int) {
        _state.update { it.copy(rate = r) }
        rateJob?.cancel()
        rateJob = viewModelScope.launch {
            delay(700)
            try {
                profile.setRate(r)
                _state.update { it.copy(message = "Your rate is now $r chips per minute") }
            } catch (e: AppException) {
                _state.update { it.copy(rate = null, message = e.userMessage) }
            }
        }
    }

    fun pickRole(r: UserRole) = _state.update { it.copy(pendingRole = r) }
    fun pickRate(r: Int) = _state.update { it.copy(pendingRate = r) }

    fun saveRole() {
        val r = _state.value.pendingRole ?: run { _state.update { it.copy(message = "Choose listen or talk") }; return }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            try {
                profile.setRole(r, if (r == UserRole.LISTENER) _state.value.pendingRate else null)
                _state.update { it.copy(saving = false) }
            } catch (e: AppException) {
                _state.update { it.copy(saving = false, message = e.userMessage) }
            }
        }
    }
}

/** Home for listeners: no browsing. They go available, set a rate, see what they've earned, and calls ring here. */
@Composable
fun ListenerHomeScreen(
    snackbar: SnackbarHostState,
    onNotifications: () -> Unit,
    onMyProfile: () -> Unit,
    onCallHistory: () -> Unit,
    onEarnings: () -> Unit,
    onVerify: () -> Unit,
) {
    val container = appContainer()
    val vm = vcViewModel { ListenerHomeViewModel(it.profile, it.earnings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val unread by container.notifications.unreadCount.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    LaunchedEffect(Unit) { vm.refreshEarnings() }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Listeners need notifications so calls can ring with the app closed.
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    val lockScreenCalls = androidx.compose.runtime.remember {
        android.os.Build.VERSION.SDK_INT < 34 ||
            context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    }
    val selfie = me?.selfieStatus ?: VerificationStatus.NOT_STARTED
    val live = selfie == VerificationStatus.VERIFIED

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        HomeHeader(unread, me?.avatarUrl, me?.id ?: "me", me?.displayName ?: "Me", onNotifications, onMyProfile)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val wide = Modifier.widthIn(max = 720.dp)
            if (!live) SelfieGateCard(selfie, onVerify, wide)
            VcCard(wide) {
                Text("You're a listener", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
                Text(
                    when {
                        !live -> "Callers can find you once your selfie is approved."
                        state.available -> "You're available. Your phone rings for calls, even when VoiceConnect is closed."
                        else -> "You're away. Callers can't ring you until you turn this on."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VcColors.TextSecondary,
                )
            }
            SettingRow(
                Icons.Outlined.Headphones,
                "Available for calls",
                modifier = wide,
                subtitle = if (state.available) "Shown to callers" else "Hidden from callers",
                checked = state.available,
                onCheckedChange = vm::setAvailable,
            )
            EarningsCard(state.earnings, onEarnings, wide)
            Text("Your rate", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, modifier = wide.fillMaxWidth())
            val rate = state.rate ?: me?.ratePerMinuteChips?.takeIf { it > 0 } ?: ListenerRate.DEFAULT
            RateStepper(rate, vm::setRate, wide)
            state.earnings?.let { e ->
                InfoStrip(
                    Icons.Outlined.Info,
                    "At $rate chips a minute you earn ${Payouts.rupees(Payouts.earningPaise(rate, e.paisePerChip))} a minute. " +
                        "Callers pay for each started minute from when you answer. A new rate applies to the next call.",
                    modifier = wide,
                )
            }
            SettingRow(Icons.Outlined.PhoneInTalk, "Call history", modifier = wide, subtitle = "Calls you've taken", onClick = onCallHistory)
            if (!lockScreenCalls) {
                SettingRow(
                    Icons.Outlined.NotificationsActive, "Let calls ring on the lock screen", modifier = wide,
                    subtitle = "Turn on full-screen alerts for VoiceConnect",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                                    .setData(android.net.Uri.parse("package:${context.packageName}")),
                            )
                        }
                    },
                )
            }
            InfoStrip(Icons.Outlined.NotificationsActive, "Allow notifications so your phone can ring when someone calls.", modifier = wide)
        }
    }
}

@Composable
private fun SelfieGateCard(status: VerificationStatus, onVerify: () -> Unit, modifier: Modifier) {
    VcCard(modifier, borderColor = VcColors.Primary) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Icon(
                if (status == VerificationStatus.PENDING) Icons.Outlined.HourglassTop else Icons.Outlined.CameraAlt,
                contentDescription = null, tint = VcColors.Primary,
            )
            Text(
                when (status) {
                    VerificationStatus.PENDING -> "Selfie under review"
                    VerificationStatus.REJECTED -> "Selfie not accepted"
                    else -> "Add a selfie to go live"
                },
                style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary,
            )
        }
        Text(
            when (status) {
                VerificationStatus.PENDING -> "We check every listener so callers know they're talking to a real person. This usually takes a few hours."
                VerificationStatus.REJECTED -> "Please take a new selfie in good light, with your face clearly visible."
                else -> "We check every listener with a quick selfie. Callers can find you once it's approved."
            },
            style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary,
        )
        if (status != VerificationStatus.PENDING) PrimaryButton("Take a selfie", onVerify, Modifier.fillMaxWidth())
    }
}

@Composable
private fun EarningsCard(e: EarningsSummary?, onOpen: () -> Unit, modifier: Modifier) {
    VcCard(modifier, onClick = onOpen) {
        Text("Your earnings", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary)
        Text(
            e?.let { Payouts.rupees(it.availablePaise) } ?: "…",
            style = MaterialTheme.typography.headlineMedium, color = VcColors.PrimaryDark,
        )
        Text(
            e?.let { "Ready to withdraw · ${Payouts.rupees(it.paisePerChip.toLong())} for every chip callers spend with you" } ?: "Loading",
            style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary,
        )
    }
}

/** One-time role setup for accounts made before the role was asked at sign-up. */
@Composable
fun ChooseRoleScreen(snackbar: SnackbarHostState) {
    val vm = vcViewModel { ListenerHomeViewModel(it.profile, it.earnings) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    Column(
        Modifier.fillMaxSize().background(VcColors.Background).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("One quick question", style = MaterialTheme.typography.headlineSmall, color = VcColors.TextPrimary)
        Text(
            "Listeners take calls and earn. Callers recharge chips and call listeners. Anyone can be either.",
            style = MaterialTheme.typography.bodyMedium,
            color = VcColors.TextSecondary,
        )
        RolePicker(state.pendingRole, vm::pickRole)
        if (state.pendingRole == UserRole.LISTENER) RateStepper(state.pendingRate, vm::pickRate)
        PrimaryButton("Continue", vm::saveRole, loading = state.saving, enabled = state.pendingRole != null)
    }
}
