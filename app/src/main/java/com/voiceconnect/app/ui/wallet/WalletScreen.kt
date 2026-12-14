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

/** W1 Wallet. Every figure on this screen is computed from the catalog, so offers can't overstate. */
@Composable
fun WalletScreen(snackbar: SnackbarHostState, onTransactions: () -> Unit, onRefunds: () -> Unit, onBack: (() -> Unit)?) {
    val container = appContainer()
    val vm = vcViewModel { WalletViewModel(it.wallet, it.billing) }
    val state by vm.state.collectAsStateWithLifecycle()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        container.billing.billingEvents.collect { e ->
            when (e) {
                is BillingEvent.Credited -> snackbar.showSnackbar(
                    if (com.voiceconnect.app.BuildConfig.DEMO_BACKEND) "Demo purchase, no money charged. New balance: ${e.balance}" else "Chips added. New balance: ${e.balance}",
                )
                BillingEvent.Pending -> snackbar.showSnackbar("Payment pending. Chips will be added when it completes.")
                BillingEvent.Cancelled -> Unit
                is BillingEvent.Failed -> snackbar.showSnackbar(e.message)
                is BillingEvent.OpenAlternativeCheckout -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url)))
            }
        }
    }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Wallet", onBack = onBack) {
            IconButton(onClick = onTransactions) { Icon(Icons.Outlined.History, contentDescription = "Transaction history", tint = Color.White) }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BalanceCard(balance)
            if (state.error != null) {
                ErrorState(state.error!!, vm::load)
                return@Column
            }
            state.offers.firstOrNull { it.activePromotion != null }?.let { PromoCard(it) }
            BonusTiersCard()
            Text("Choose an amount", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp))
            PackGrid(state, vm::select)
            CustomAmountCard(state, vm::setCustom)
            PrimaryButton(
                if (state.customSelected) state.customRupees?.let { "Recharge ${formatRupees(it * 100L)}" } ?: "Recharge" else "Recharge now",
                { (context as? Activity)?.let(vm::buy) },
                icon = Icons.Filled.Bolt,
                enabled = state.selected != null && !state.loading,
                modifier = Modifier.widthIn(max = 720.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Payments are processed securely by Google Play", style = MaterialTheme.typography.bodySmall, color = VcColors.PrimaryDark)
            }
            InfoStrip(
                Icons.Outlined.Info,
                "Chips are a digital item used only for calls in VoiceConnect. They have no cash value and can't be withdrawn or transferred. " +
                    "Prices shown by Google Play include applicable taxes. 1 chip = ₹1 of talk time, and bonus chips are already included in each total.",
                modifier = Modifier.widthIn(max = 720.dp),
            )
            Text(
                "Payments and refunds policy",
                style = MaterialTheme.typography.labelLarge,
                color = VcColors.Primary,
                modifier = Modifier.clickable(role = Role.Button, onClick = onRefunds).padding(8.dp),
            )
        }
    }
}

@Composable
private fun BalanceCard(balance: Int) {
    VcCard(Modifier.widthIn(max = 720.dp), background = Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(VcColors.Lavender), contentAlignment = Alignment.Center) { CoinDot(36.dp) }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Chip balance", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
                Text("$balance", style = MaterialTheme.typography.headlineSmall, color = VcColors.TextPrimary)
            }
        }
    }
}

/** Shown only while a real promotion is running, with its true numbers and end date. */
@Composable
private fun PromoCard(offer: PackOffer) {
    val promo = offer.activePromotion ?: return
    val ends = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(promo.endsAtEpochMs))
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFFDE7F3), Color(0xFFEDE4FF))))
            .padding(18.dp),
    ) {
        Text("Limited-time offer", style = MaterialTheme.typography.labelLarge, color = VcColors.AgeBadgeText)
        Text(
            "${promo.extraPercent}% extra chips on selected packs",
            style = MaterialTheme.typography.titleLarge,
            color = VcColors.TextPrimary,
        )
        Text("Ends $ends. Extra chips are shown in each pack below.", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
    }
}

@Composable
private fun PackGrid(state: WalletUiState, onSelect: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        val columns = if (maxWidth < 360.dp) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.offers.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { o ->
                        PackCard(
                            offer = o,
                            price = state.playPrices[o.pack.productId] ?: formatRupees(o.pack.pricePaise),
                            selected = state.selected == o.pack.productId,
                            onClick = { onSelect(o.pack.productId) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PackCard(offer: PackOffer, price: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val bonus = offer.volumeBonusChips + offer.promoChips
    val percent = offer.extraPercentVsBase
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = if (offer.pack.mostPopular) 10.dp else 0.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) Color(0xFFF6F0FF) else Color.White)
                .border(if (selected) 2.dp else 1.dp, if (selected) VcColors.Primary else VcColors.CardBorder, RoundedCornerShape(18.dp))
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics { this.selected = selected }
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CoinDot(30.dp)
            Spacer(Modifier.height(8.dp))
            Text(price, style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary)
            Text("${offer.totalChips} chips", style = MaterialTheme.typography.titleSmall, color = VcColors.Primary)
            Spacer(Modifier.height(6.dp))
            Text(
                if (bonus > 0) "+$percent% extra" else "Starter pack",
                style = MaterialTheme.typography.labelSmall,
                color = if (bonus > 0) VcColors.AgeBadgeText else VcColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (bonus > 0) VcColors.AgeBadgeBg else VcColors.Lavender)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        if (offer.pack.mostPopular) {
            Text(
                "Most popular",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .clip(CircleShape)
                    .background(VcColors.buttonBrush)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.CheckCircle, contentDescription = null, tint = VcColors.Primary,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 16.dp).size(20.dp),
            )
        }
    }
}

/** The recharge bonus table, straight from [RechargeBonus] so the screen can't promise more than is credited. */
@Composable
private fun BonusTiersCard() {
    val tiers = listOf(
        "Up to ₹100" to RechargeBonus.bonusPercent(100),
        "₹101 to ₹199" to RechargeBonus.bonusPercent(150),
        "₹200 to ₹299" to RechargeBonus.bonusPercent(200),
        "₹300 to ₹399" to RechargeBonus.bonusPercent(300),
        "₹400 and above" to RechargeBonus.bonusPercent(400),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFFDF6E3), Color(0xFFF3ECFF))))
            .border(1.dp, VcColors.GoldLight, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Extra talk time on every recharge", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary)
        tiers.forEach { (range, pct) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(range, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, modifier = Modifier.weight(1f))
                Text("+$pct%", style = MaterialTheme.typography.titleSmall, color = VcColors.GoldDeep)
            }
        }
        Text("Example: ₹100 gives 110 chips.", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
    }
}

/** "Enter amount": any whole rupee amount above ₹100, with the chips it buys shown live. */
@Composable
private fun CustomAmountCard(state: WalletUiState, onChange: (String) -> Unit) {
    val rupees = state.customRupees
    val valid = RechargeBonus.customAmountError(state.customInput) == null
    VcCard(Modifier.widthIn(max = 720.dp), borderColor = if (state.customSelected) VcColors.Primary else VcColors.CardBorder) {
        Text("Or enter your own amount", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.customInput,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            prefix = { Text("₹") },
            placeholder = { Text("More than 100") },
            singleLine = true,
            isError = state.customError != null,
            supportingText = {
                Text(
                    when {
                        state.customError != null -> state.customError
                        rupees != null && valid -> "You get ${RechargeBonus.totalChips(rupees)} chips (+${RechargeBonus.bonusPercent(rupees)}% extra)"
                        else -> "Minimum ₹${RechargeBonus.CUSTOM_MIN_RUPEES}"
                    },
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = VcColors.Primary,
                unfocusedBorderColor = VcColors.CardBorder,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
            ),
        )
    }
}
