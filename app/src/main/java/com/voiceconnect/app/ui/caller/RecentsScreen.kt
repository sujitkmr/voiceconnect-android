package com.voiceconnect.app.ui.caller

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.pressable
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.CallDirection
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.Presence
import com.voiceconnect.core.model.Profile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RecentRow(val call: CallRecord, val peer: Profile?)

data class RecentsState(
    val loading: Boolean = true,
    val rows: List<RecentRow> = emptyList(),
    val onlineOnly: Boolean = false,
    val error: String? = null,
) {
    val visible get() = if (onlineOnly) rows.filter { it.peer?.presence == Presence.ONLINE } else rows
}

class RecentsViewModel(private val calls: CallRepository, private val discovery: DiscoveryRepository) : ViewModel() {
    private val _state = MutableStateFlow(RecentsState())
    val state: StateFlow<RecentsState> = _state

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = it.rows.isEmpty(), error = null) }
        try {
            val history = calls.history(null, 50).items.filter { it.direction == CallDirection.OUTGOING }
            val peers = history.map { it.peerId }.distinct()
                .map { id -> async { id to runCatching { discovery.profile(id) }.getOrNull() } }
                .awaitAll().toMap()
            _state.update { it.copy(loading = false, rows = history.map { c -> RecentRow(c, peers[c.peerId]) }) }
        } catch (e: AppException) {
            _state.update { it.copy(loading = false, error = e.userMessage) }
        }
    }

    fun setOnlineOnly(v: Boolean) = _state.update { it.copy(onlineOnly = v) }
}

private val DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun duration(s: Int) = "${s / 60}m ${s % 60}s"

/** Recents: past calls by date, each with the listener's live status and a call button that works only when they're free. */
@Composable
fun RecentsScreen(snackbar: SnackbarHostState, onGoHome: () -> Unit, onOpenProfile: (String) -> Unit, onCall: (Profile) -> Unit, onAddBalance: () -> Unit) {
    val container = appContainer()
    val vm = vcViewModel { RecentsViewModel(it.calls, it.discovery) }
    val state by vm.state.collectAsStateWithLifecycle()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.load() }
    val zone = ZoneId.systemDefault()

    Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFF3ECFF), VcColors.Background)))) {
        LightTopBar("Recents", onBack = null) {
            Text("Online", color = VcColors.Primary, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = state.onlineOnly,
                onCheckedChange = vm::setOnlineOnly,
                colors = SwitchDefaults.colors(checkedTrackColor = VcColors.Primary, checkedThumbColor = Color.White),
                modifier = Modifier.semantics { contentDescription = "Show online only" },
            )
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = VcColors.Primary) }
            state.error != null -> ErrorState(state.error!!, { vm.load() })
            state.visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    Icons.Outlined.PersonOff,
                    if (state.onlineOnly) "No listeners online" else "No calls yet",
                    if (state.onlineOnly) "No one from your history is online right now. Find more online listeners!" else "People you call will show up here.",
                ) { PrimaryButton("Go to Home", onGoHome, modifier = Modifier.widthIn(max = 220.dp)) }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                state.visible.groupBy { Instant.ofEpochMilli(it.call.startedAtEpochMs).atZone(zone).toLocalDate() }.forEach { (day, rows) ->
                    item(key = "d$day") {
                        Text(
                            if (day == LocalDate.now(zone)) "Today" else day.format(DAY),
                            style = MaterialTheme.typography.titleSmall,
                            color = VcColors.TextSecondary,
                            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(top = 4.dp),
                        )
                    }
                    items(rows, key = { it.call.id }) { r ->
                        RecentCard(r, zone, Modifier.widthIn(max = 720.dp), onOpen = { onOpenProfile(r.call.peerId) }) {
                            val p = r.peer ?: return@RecentCard
                            if (balance < p.ratePerMinuteChips) {
                                onAddBalance()
                                scope.launch { snackbar.showSnackbar("Add balance to call ${p.displayName}.") }
                            } else onCall(p)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCard(r: RecentRow, zone: ZoneId, modifier: Modifier, onOpen: () -> Unit, onCall: () -> Unit) {
    val p = r.peer
    val free = p?.presence == Presence.ONLINE
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (p != null) PresenceAvatar(p, 48.dp) else com.voiceconnect.app.ui.components.Avatar(r.call.peerAvatarUrl, r.call.peerName, r.call.peerId, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.call.peerName, style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val time = Instant.ofEpochMilli(r.call.startedAtEpochMs).atZone(zone).format(TIME).lowercase()
            Text("${duration(r.call.durationSeconds)} · $time", fontSize = 13.sp, color = VcColors.TextSecondary)
            if (p != null && p.presence == Presence.OFFLINE && p.lastActiveEpochMs > 0) {
                Text(
                    "Active " + DateUtils.getRelativeTimeSpanString(p.lastActiveEpochMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                    fontSize = 12.sp, color = VcColors.TextSecondary,
                )
            }
        }
        Box(
            Modifier
                .size(48.dp)
                .pressable(enabled = free, onClick = onCall)
                .clip(CircleShape)
                .background(if (free) VcColors.buttonBrush else VcColors.buttonDisabledBrush)
                .semantics { contentDescription = "Call ${r.call.peerName}" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
    }
}
