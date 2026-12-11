package com.voiceconnect.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.voiceconnect.app.data.NotificationRepository
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.cursorPager
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import java.text.DateFormat
import java.util.Date

class NotificationsViewModel(repo: NotificationRepository) : ViewModel() {
    val items = cursorPager { key, size -> repo.page(key, size) }.cachedIn(viewModelScope)
}

/** H3 Notifications. Opening the screen marks everything as read. */
@Composable
fun NotificationsScreen(onBack: () -> Unit) {
    val container = appContainer()
    val vm = vcViewModel { NotificationsViewModel(it.notifications) }
    val paged = vm.items.collectAsLazyPagingItems()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LaunchedEffect(Unit) { runCatching { container.notifications.markAllRead() } }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Notifications", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (val r = paged.loadState.refresh) {
                is LoadState.Error -> item { ErrorState(r.error.message ?: "Couldn't load notifications.", paged::retry) }
                is LoadState.NotLoading -> if (paged.itemCount == 0) item {
                    EmptyState(Icons.Outlined.NotificationsNone, "You're all caught up", "Account updates and receipts will appear here.")
                }
                else -> Unit
            }
            items(paged.itemCount, key = paged.itemKey { it.id }) { i ->
                val n = paged[i] ?: return@items
                VcCard {
                    Row(verticalAlignment = Alignment.Top) {
                        if (!n.read) {
                            Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(VcColors.Primary))
                            Spacer(Modifier.width(8.dp))
                        }
                        Column {
                            Text(n.title, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                            Text(n.body, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
                            Text(fmt.format(Date(n.createdAtEpochMs)), style = MaterialTheme.typography.labelSmall, color = VcColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
