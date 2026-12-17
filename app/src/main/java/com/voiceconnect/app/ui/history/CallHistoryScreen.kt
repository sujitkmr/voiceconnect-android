package com.voiceconnect.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.SkeletonCard
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.cursorPager
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.CallDirection
import com.voiceconnect.core.model.CallOutcome
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

class CallHistoryViewModel(calls: CallRepository) : ViewModel() {
    val items = cursorPager { key, size -> calls.history(key, size) }.cachedIn(viewModelScope)
}

/** C4 Call history. Tapping a row opens that profile so the user sees the current rate before calling again. */
@Composable
fun CallHistoryScreen(onOpenProfile: (String) -> Unit, snackbar: androidx.compose.material3.SnackbarHostState? = null) {
    val vm = vcViewModel { CallHistoryViewModel(it.calls) }
    val container = com.voiceconnect.app.ui.appContainer()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var problemFor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val paged = vm.items.collectAsLazyPagingItems()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Call history", onBack = null)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (val r = paged.loadState.refresh) {
                is LoadState.Loading -> if (paged.itemCount == 0) items(3) { SkeletonCard() }
                is LoadState.Error -> item { ErrorState(r.error.message ?: "Couldn't load calls.", paged::retry) }
                is LoadState.NotLoading -> if (paged.itemCount == 0) item {
                    EmptyState(Icons.Outlined.History, "No calls yet", "Calls you make will appear here with their duration and cost.")
                }
            }
            items(paged.itemCount, key = paged.itemKey { it.id }) { i ->
                val c = paged[i] ?: return@items
                VcCard(onClick = { onOpenProfile(c.peerId) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(c.peerAvatarUrl, c.peerName, c.peerId, 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.peerName, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val (icon, tint) = when {
                                    c.outcome == CallOutcome.MISSED || c.outcome == CallOutcome.FAILED -> Icons.AutoMirrored.Filled.CallMissed to VcColors.Danger
                                    c.direction == CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to VcColors.Success
                                    else -> Icons.AutoMirrored.Filled.CallReceived to VcColors.Primary
                                }
                                Icon(icon, contentDescription = c.outcome.name.lowercase(), tint = tint, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(fmt.format(Date(c.startedAtEpochMs)), style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("%d:%02d".format(c.durationSeconds / 60, c.durationSeconds % 60), style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                            if (c.direction == CallDirection.OUTGOING) {
                                Text("${c.chipsCharged} chips", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                            }
                        }
                    }
                    if (c.direction == CallDirection.OUTGOING && c.chipsCharged > 0) {
                        com.voiceconnect.app.ui.components.TextLinkButton("Problem with this call?", { problemFor = c.id })
                    }
                }
            }
        }
    }
    problemFor?.let { callId ->
        com.voiceconnect.app.ui.call.CallProblemSheet(onDismiss = { problemFor = null }) { p, note ->
            problemFor = null
            scope.launch {
                val msg = try {
                    container.calls.feedback(callId, null, p, note)
                    "Thanks. We'll check this call and reply within 2 days."
                } catch (e: com.voiceconnect.app.data.AppException) { e.userMessage }
                snackbar?.showSnackbar(msg)
            }
        }
    }
}
