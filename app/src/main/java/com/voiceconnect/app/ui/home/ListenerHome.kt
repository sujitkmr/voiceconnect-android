package com.voiceconnect.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.HomeHeader
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.onboarding.GenderPicker
import com.voiceconnect.app.ui.onboarding.RateStepper
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.model.Gender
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
    /** Role setup for accounts created before v1.3.0, which have no gender yet. */
    val pendingGender: Gender? = null,
    val pendingRate: Int = ListenerRate.DEFAULT,
    val message: String? = null,
)

class ListenerHomeViewModel(private val profile: ProfileRepository) : ViewModel() {
    private val _state = MutableStateFlow(ListenerUiState())
    val state: StateFlow<ListenerUiState> = _state
    private var rateJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching { profile.privacy() }.getOrNull()?.let { p -> _state.update { it.copy(available = p.availableForCalls) } }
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

    fun pickGender(g: Gender) = _state.update { it.copy(pendingGender = g) }
    fun pickRate(r: Int) = _state.update { it.copy(pendingRate = r) }

    fun saveRole() {
        val g = _state.value.pendingGender ?: run { _state.update { it.copy(message = "Choose woman or man") }; return }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            try {
                profile.setRole(g, if (g == Gender.FEMALE) _state.value.pendingRate else null)
                _state.update { it.copy(saving = false) }
            } catch (e: AppException) {
                _state.update { it.copy(saving = false, message = e.userMessage) }
            }
        }
    }
}

/** Home for listeners (women): no browsing. She goes available, sets her rate, and calls ring here. */
@Composable
fun ListenerHomeScreen(snackbar: SnackbarHostState, onNotifications: () -> Unit, onMyProfile: () -> Unit, onCallHistory: () -> Unit) {
    val container = appContainer()
    val vm = vcViewModel { ListenerHomeViewModel(it.profile) }
    val state by vm.state.collectAsStateWithLifecycle()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val unread by container.notifications.unreadCount.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        HomeHeader(unread, me?.avatarUrl, me?.id ?: "me", me?.displayName ?: "Me", onNotifications, onMyProfile)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            val wide = Modifier.widthIn(max = 720.dp)
            VcCard(wide) {
                Text("You're a listener", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
                Text(
                    if (state.available) "You're available. Calls from speakers ring here while VoiceConnect is open."
                    else "You're away. Speakers can't call you until you turn this on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VcColors.TextSecondary,
                )
            }
            SettingRow(
                Icons.Outlined.Headphones,
                "Available for calls",
                modifier = wide,
                subtitle = if (state.available) "Shown to speakers" else "Hidden from speakers",
                checked = state.available,
                onCheckedChange = vm::setAvailable,
            )
            Text("Your rate", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, modifier = wide.fillMaxWidth())
            RateStepper(state.rate ?: me?.ratePerMinuteChips?.takeIf { it > 0 } ?: ListenerRate.DEFAULT, vm::setRate, wide)
            SettingRow(Icons.Outlined.PhoneInTalk, "Call history", modifier = wide, subtitle = "Calls you've taken", onClick = onCallHistory)
            InfoStrip(
                Icons.Outlined.Info,
                "Speakers pay your rate for each started minute, counted from when you answer. A new rate applies to the next call.",
                modifier = wide,
            )
        }
    }
}

/** One-time role setup for accounts made before gender was asked at sign-up. */
@Composable
fun ChooseRoleScreen(snackbar: SnackbarHostState) {
    val vm = vcViewModel { ListenerHomeViewModel(it.profile) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    Column(
        Modifier.fillMaxSize().background(VcColors.Background).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("One quick question", style = MaterialTheme.typography.headlineSmall, color = VcColors.TextPrimary)
        Text(
            "Women are listeners who receive calls. Men are speakers who call listeners.",
            style = MaterialTheme.typography.bodyMedium,
            color = VcColors.TextSecondary,
        )
        GenderPicker(state.pendingGender, vm::pickGender)
        if (state.pendingGender == Gender.FEMALE) RateStepper(state.pendingRate, vm::pickRate)
        PrimaryButton("Continue", vm::saveRole, loading = state.saving, enabled = state.pendingGender != null)
    }
}

