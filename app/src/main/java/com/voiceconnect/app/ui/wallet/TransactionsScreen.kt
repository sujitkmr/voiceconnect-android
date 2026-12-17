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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.voiceconnect.app.ui.caller.LightTopBar
import com.voiceconnect.core.model.TransactionType
import com.voiceconnect.core.model.WalletTransaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TransactionsViewModel(wallet: WalletRepository) : ViewModel() {
    val items = cursorPager { key, size -> wallet.transactions(key, size) }.cachedIn(viewModelScope)
}

private val TX_TIME = DateTimeFormatter.ofPattern("h:mm a · dd/MM/yy", Locale.ENGLISH)

/** W3 Transactions: every recharge and call in ₹, with a Txn ID to copy for support. */
@Composable
fun TransactionsScreen(onBack: () -> Unit, onHelp: () -> Unit) {
    val vm = vcViewModel { TransactionsViewModel(it.wallet) }
    val paged = vm.items.collectAsLazyPagingItems()
    Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFF3ECFF), VcColors.Background)))) {
        LightTopBar("Transactions", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (val r = paged.loadState.refresh) {
                is LoadState.Loading -> if (paged.itemCount == 0) items(3) { SkeletonCard() }
                is LoadState.Error -> item { ErrorState(r.error.message ?: "Couldn't load transactions.", paged::retry) }
                is LoadState.NotLoading -> if (paged.itemCount == 0) item {
                    EmptyState(Icons.AutoMirrored.Outlined.ReceiptLong, "No transactions yet", "Recharges and calls will appear here.")
                }
            }
            items(paged.itemCount, key = paged.itemKey { it.id }) { i ->
                val t = paged[i] ?: return@items
                TxnCard(t, onHelp, Modifier.widthIn(max = 720.dp))
            }
        }
    }
}

@Composable
private fun TxnCard(t: WalletTransaction, onHelp: () -> Unit, modifier: Modifier) {
    val clipboard = LocalClipboardManager.current
    val credit = t.chipsDelta >= 0
    val amount = (if (credit) "+" else "-") + "₹" + String.format(Locale.ENGLISH, "%,d.00", kotlin.math.abs(t.chipsDelta))
    val time = Instant.ofEpochMilli(t.createdAtEpochMs).atZone(ZoneId.systemDefault()).format(TX_TIME).replace("AM", "am").replace("PM", "pm")
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, RoundedCornerShape(18.dp)),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.description, style = MaterialTheme.typography.titleMedium, color = VcColors.Primary)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$time · Txn ID: ${t.reference.takeLast(10).uppercase()}",
                        fontSize = 12.sp, color = VcColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        Icons.Outlined.ContentCopy, contentDescription = "Copy transaction ID", tint = VcColors.TextSecondary,
                        modifier = Modifier.padding(start = 4.dp).size(14.dp).clickable { clipboard.setText(AnnotatedString(t.reference)) },
                    )
                }
                if (t.status != TransactionStatus.COMPLETED) {
                    Text(t.status.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = VcColors.Warning)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(amount, style = MaterialTheme.typography.titleMedium, color = if (credit) VcColors.Success else VcColors.TextPrimary)
        }
        if (t.type == TransactionType.PURCHASE) {
            HorizontalDivider(color = VcColors.CardBorder)
            Row(
                Modifier.fillMaxWidth().background(Color(0xFFFAF7FE)).clickable(onClick = onHelp).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Help", style = MaterialTheme.typography.labelLarge, color = VcColors.Primary)
            }
        }
    }
}
