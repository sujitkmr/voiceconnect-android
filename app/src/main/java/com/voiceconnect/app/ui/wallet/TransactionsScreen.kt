package com.voiceconnect.app.ui.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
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
import com.voiceconnect.app.data.WalletRepository
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.SkeletonCard
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.cursorPager
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.TransactionStatus
import com.voiceconnect.core.payment.formatRupees
import java.text.DateFormat
import java.util.Date

class TransactionsViewModel(wallet: WalletRepository) : ViewModel() {
    val items = cursorPager { key, size -> wallet.transactions(key, size) }.cachedIn(viewModelScope)
}

/** W3 Transactions: purchases, call charges and refunds with their order reference for support. */
@Composable
fun TransactionsScreen(onBack: () -> Unit) {
    val vm = vcViewModel { TransactionsViewModel(it.wallet) }
    val paged = vm.items.collectAsLazyPagingItems()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Transactions", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (val r = paged.loadState.refresh) {
                is LoadState.Loading -> if (paged.itemCount == 0) items(3) { SkeletonCard() }
                is LoadState.Error -> item { ErrorState(r.error.message ?: "Couldn't load transactions.", paged::retry) }
                is LoadState.NotLoading -> if (paged.itemCount == 0) item {
                    EmptyState(Icons.AutoMirrored.Outlined.ReceiptLong, "No transactions yet", "Purchases and call charges will appear here.")
                }
            }
            items(paged.itemCount, key = paged.itemKey { it.id }) { i ->
                val t = paged[i] ?: return@items
                VcCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.description, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                            Text(fmt.format(Date(t.createdAtEpochMs)), style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                            Text("Ref: ${t.reference}", style = MaterialTheme.typography.labelSmall, color = VcColors.TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                (if (t.chipsDelta > 0) "+" else "") + "${t.chipsDelta} chips",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (t.chipsDelta >= 0) VcColors.Success else VcColors.TextPrimary,
                            )
                            t.amountPaise?.let { Text(formatRupees(it), style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary) }
                            if (t.status != TransactionStatus.COMPLETED) {
                                Text(t.status.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = VcColors.Warning)
                            }
                        }
                    }
                }
            }
        }
    }
}
