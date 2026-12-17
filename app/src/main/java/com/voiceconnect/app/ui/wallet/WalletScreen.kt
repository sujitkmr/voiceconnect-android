package com.voiceconnect.app.ui.wallet

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.ui.platform.testTag
import com.voiceconnect.app.ui.caller.LightTopBar
import com.voiceconnect.app.ui.caller.OutlinePill
import com.voiceconnect.app.ui.caller.rupees
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.billing.BillingEvent
import com.voiceconnect.app.billing.BillingManager
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.WalletRepository
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.CoinDot
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.payment.PackOffer
import com.voiceconnect.core.payment.RechargeBonus
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.voiceconnect.core.payment.formatRupees
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

data class WalletUiState(
    val loading: Boolean = true,
    val offers: List<PackOffer> = emptyList(),
    val selected: String? = null,
    val playPrices: Map<String, String> = emptyMap(),
    val error: String? = null,
    /** What the user typed in "Enter amount", in whole rupees. */
    val customInput: String = "",
    val customError: String? = null,
) {
    val customSelected get() = selected == CUSTOM
    val customRupees: Int? get() = customInput.trim().toIntOrNull()

    companion object {
        const val CUSTOM = "custom"
    }
}

class WalletViewModel(private val wallet: WalletRepository, private val billing: BillingManager) : ViewModel() {
    private val _state = MutableStateFlow(WalletUiState())
    val state: StateFlow<WalletUiState> = _state

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        try {
            wallet.refresh()
            val offers = wallet.offers()
            val prices = billing.loadProducts(offers.map { it.pack.productId }).mapValues { (_, d) -> d.oneTimePurchaseOfferDetails?.formattedPrice ?: "" }
                .filterValues { it.isNotEmpty() }
            _state.update {
                it.copy(
                    loading = false,
                    offers = offers,
                    playPrices = prices,
                    selected = it.selected ?: offers.firstOrNull { o -> o.pack.mostPopular }?.pack?.productId ?: offers.firstOrNull()?.pack?.productId,
                )
            }
            billing.restorePending()
        } catch (e: AppException) {
            _state.update { it.copy(loading = false, error = e.userMessage) }
        }
    }

    fun select(productId: String) = _state.update { it.copy(selected = productId, customError = null) }

    fun setCustom(v: String) = _state.update {
        it.copy(customInput = v.filter { c -> c.isDigit() }.take(5), selected = WalletUiState.CUSTOM, customError = null)
    }

    fun buy(activity: Activity) {
        val s = _state.value
        val id = s.selected ?: return
        if (id == WalletUiState.CUSTOM) {
            val err = RechargeBonus.customAmountError(s.customInput)
            if (err != null) { _state.update { it.copy(customError = err) }; return }
            viewModelScope.launch { billing.purchaseCustom(s.customRupees!!) }
            return
        }
        viewModelScope.launch { billing.purchase(activity, id) }
    }
}

/** W1 Wallet (v1.5.0): "My Balance ₹…", amount tiles, Add Balance. ₹1 = 1 minute-unit of talk; no extra on any amount. */
@Composable
fun WalletScreen(snackbar: SnackbarHostState, onTransactions: () -> Unit, onBack: (() -> Unit)?) {
    val container = appContainer()
    val vm = vcViewModel { WalletViewModel(it.wallet, it.billing) }
    val state by vm.state.collectAsStateWithLifecycle()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        container.billing.billingEvents.collect { e ->
            when (e) {
                is BillingEvent.Credited -> snackbar.showSnackbar(
                    if (com.voiceconnect.app.BuildConfig.DEMO_BACKEND) "Demo recharge, no money charged. Balance: ${rupees(e.balance)}" else "Balance added. New balance: ${rupees(e.balance)}",
                )
                BillingEvent.Pending -> snackbar.showSnackbar("Payment pending. Balance will be added when it completes.")
                BillingEvent.Cancelled -> Unit
                is BillingEvent.Failed -> snackbar.showSnackbar(e.message)
                is BillingEvent.OpenAlternativeCheckout -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url)))
            }
        }
    }
    val selectedOffer = state.offers.firstOrNull { it.pack.productId == state.selected }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF3ECFF), VcColors.Background)))) {
        LightTopBar("Wallet", onBack = onBack) { OutlinePill("Transactions", Icons.Outlined.SwapVert, onTransactions) }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BalanceCard(balance)
            if (state.error != null) {
                ErrorState(state.error!!, vm::load)
                return@Column
            }
            Text("Add balance to wallet", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary, modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp))
            AmountGrid(state, vm::select)
            TrustRow()
        }
        Column(
            Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PrimaryButton(
                selectedOffer?.let { "Add ${formatRupees(it.pack.pricePaise)}" } ?: "Add Balance",
                { (context as? Activity)?.let(vm::buy) },
                enabled = selectedOffer != null && !state.loading,
                modifier = Modifier.widthIn(max = 720.dp).testTag("addBalance"),
            )
            Text(
                "₹1 = ₹1 of talk time. Balance is used only for calls and can't be withdrawn. Prices include taxes.",
                style = MaterialTheme.typography.bodySmall,
                color = VcColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 720.dp),
            )
        }
    }
}

@Composable
private fun BalanceCard(balance: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("My Balance", style = MaterialTheme.typography.titleMedium, color = VcColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(rupees(balance), style = MaterialTheme.typography.headlineSmall, color = VcColors.Primary, modifier = Modifier.testTag("walletBalance"))
    }
}

@Composable
private fun AmountGrid(state: WalletUiState, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.offers.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { o ->
                    AmountTile(o, state.selected == o.pack.productId, { onSelect(o.pack.productId) }, Modifier.weight(1f))
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AmountTile(offer: PackOffer, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color(0xFFF6F0FF) else Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) VcColors.Primary else VcColors.CardBorder, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag("pack_${offer.pack.productId}")
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(formatRupees(offer.pack.pricePaise), style = MaterialTheme.typography.titleLarge, color = VcColors.Primary, modifier = Modifier.weight(1f))
        if (offer.pack.mostPopular) {
            Text(
                "Popular",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.clip(CircleShape).background(VcColors.AgeBadgeText).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun TrustRow() {
    Row(Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        TrustItem(Icons.Outlined.VerifiedUser, "Verified listeners")
        TrustItem(Icons.Outlined.Shield, "100% private")
        TrustItem(Icons.Outlined.Lock, "Secure payment")
    }
}

@Composable
private fun TrustItem(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = VcColors.TextPrimary, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = VcColors.TextSecondary)
    }
}
