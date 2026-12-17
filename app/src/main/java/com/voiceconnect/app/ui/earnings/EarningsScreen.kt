package com.voiceconnect.app.ui.earnings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.EarningsRepository
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.cursorPager
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.domain.Payouts
import com.voiceconnect.core.model.EarningEntry
import com.voiceconnect.core.model.EarningType
import com.voiceconnect.core.model.EarningsSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

data class EarningsUiState(
    val summary: EarningsSummary? = null,
    val loadError: String? = null,
    val editingDetails: Boolean = false,
    val legalName: String = "",
    val upiId: String = "",
    val pan: String = "",
    val errors: Map<String, String> = emptyMap(),
    val busy: Boolean = false,
    val message: String? = null,
)

class EarningsViewModel(private val repo: EarningsRepository) : ViewModel() {
    private val _state = MutableStateFlow(EarningsUiState())
    val state: StateFlow<EarningsUiState> = _state
    val history = cursorPager { key, size -> repo.earningsHistory(key, size) }.cachedIn(viewModelScope)

    fun load() {
        viewModelScope.launch {
            try {
                val s = repo.earnings()
                _state.update { it.copy(summary = s, loadError = null, legalName = it.legalName.ifBlank { s.payoutDetails?.legalName.orEmpty() }) }
            } catch (e: AppException) {
                _state.update { it.copy(loadError = e.userMessage) }
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
    fun edit(on: Boolean) = _state.update { it.copy(editingDetails = on, errors = emptyMap()) }
    fun setName(v: String) = _state.update { it.copy(legalName = v, errors = it.errors - "name") }
    fun setUpi(v: String) = _state.update { it.copy(upiId = v.trim(), errors = it.errors - "upi") }
    fun setPan(v: String) = _state.update { it.copy(pan = Payouts.normalisePan(v).take(10), errors = it.errors - "pan") }

    fun saveDetails() {
        val s = _state.value
        val errors = buildMap {
            com.voiceconnect.core.domain.Validators.nameError(s.legalName)?.let { put("name", "Enter the name on your bank account") }
            Payouts.upiError(s.upiId)?.let { put("upi", it) }
            Payouts.panError(s.pan)?.let { put("pan", it) }
        }
        if (errors.isNotEmpty()) { _state.update { it.copy(errors = errors) }; return }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val summary = repo.savePayoutDetails(s.legalName, s.upiId, s.pan)
                _state.update { it.copy(summary = summary, busy = false, editingDetails = false, pan = "", message = "Payout details saved") }
            } catch (e: AppException) {
                _state.update { it.copy(busy = false, message = e.userMessage) }
            }
        }
    }

    fun withdraw(onDone: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val summary = repo.requestPayout()
                _state.update { it.copy(summary = summary, busy = false, message = "Withdrawal requested. It reaches your UPI within 3 working days.") }
                onDone()
            } catch (e: AppException) {
                _state.update { it.copy(busy = false, message = e.userMessage) }
            }
        }
    }
}

/** Listener's Earnings tab: balance, UPI payout details and withdrawals, and every earning and payout. */
@Composable
fun EarningsScreen(snackbar: SnackbarHostState, onVerifyId: () -> Unit) {
    val vm = vcViewModel { EarningsViewModel(it.earnings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val history = vm.history.collectAsLazyPagingItems()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    // Fresh numbers each time the tab opens (a call may have just ended).
    LaunchedEffect(Unit) { vm.load(); history.refresh() }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Earnings", onBack = null)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val wide = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            val s = state.summary
            if (s == null) {
                item { state.loadError?.let { ErrorState(it, vm::load) } ?: Text("Loading…", color = VcColors.TextSecondary) }
                return@LazyColumn
            }
            item(key = "balance") {
                VcCard(wide) {
                    Text("Ready to withdraw", style = MaterialTheme.typography.titleSmall, color = VcColors.TextSecondary)
                    Text(Payouts.rupees(s.availablePaise), style = MaterialTheme.typography.displaySmall, color = VcColors.PrimaryDark)
                    Text(
                        "Earned so far ${Payouts.rupees(s.lifetimePaise)}" +
                            if (s.pendingPayoutPaise > 0) " · ${Payouts.rupees(s.pendingPayoutPaise)} on its way" else "",
                        style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary,
                    )
                    val blocker = Payouts.requestError(s.availablePaise, s.minPayoutPaise, s.payoutDetails != null, s.idVerified)
                        ?: if (s.pendingPayoutPaise > 0) "Your last withdrawal is still on its way" else null
                    PrimaryButton(
                        "Withdraw ${Payouts.rupees(s.availablePaise)}",
                        { vm.withdraw { history.refresh() } },
                        Modifier.fillMaxWidth(),
                        enabled = blocker == null,
                        loading = state.busy,
                    )
                    blocker?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary) }
                }
            }
            if (!s.idVerified) item(key = "id") {
                VcCard(wide, onClick = onVerifyId) {
                    Text("Verify your ID", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                    Text(
                        "Needed once before your first withdrawal, so payments reach the right person. Use Aadhaar, PAN, driving licence or passport.",
                        style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary,
                    )
                }
            }
            item(key = "details") {
                VcCard(wide) {
                    Text("Payout details", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                    val d = s.payoutDetails
                    if (d != null && !state.editingDetails) {
                        Text("${d.legalName} · ${d.upiId}", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary)
                        Text("PAN ${d.panMasked}", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                        OutlineButton("Change", { vm.edit(true) }, Modifier.fillMaxWidth())
                    } else {
                        VcTextField(state.legalName, vm::setName, "Name on bank account", placeholder = "Priya Sharma", required = true, leadingIcon = Icons.Outlined.Person, error = state.errors["name"])
                        VcTextField(state.upiId, vm::setUpi, "UPI ID", placeholder = "name@okhdfcbank", required = true, leadingIcon = Icons.Outlined.AccountBalance, error = state.errors["upi"], keyboardType = KeyboardType.Email)
                        VcTextField(state.pan, vm::setPan, "PAN", placeholder = "ABCDE1234F", required = true, leadingIcon = Icons.Outlined.Badge, error = state.errors["pan"], maxLength = 10)
                        PrimaryButton("Save payout details", vm::saveDetails, Modifier.fillMaxWidth(), loading = state.busy)
                        if (d != null) OutlineButton("Cancel", { vm.edit(false) }, Modifier.fillMaxWidth())
                    }
                }
            }
            item(key = "info") {
                InfoStrip(
                    Icons.Outlined.Info,
                    "You earn ${Payouts.rupees(s.paisePerChip.toLong())} for every chip a caller spends with you. Withdraw from ${Payouts.rupees(s.minPayoutPaise)}. " +
                        "PAN is needed for tax records. Earnings are taxable income.",
                    modifier = wide,
                )
            }
            item(key = "historyTitle") { Text("History", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, modifier = wide) }
            when (val r = history.loadState.refresh) {
                is LoadState.Error -> item { ErrorState(r.error.message ?: "Couldn't load history.", history::retry) }
                is LoadState.NotLoading -> if (history.itemCount == 0) item {
                    EmptyState(Icons.Outlined.Savings, "No earnings yet", "Turn on Available for calls. What you earn from each call shows here.")
                }
                else -> Unit
            }
            items(history.itemCount, key = history.itemKey { it.id }) { i ->
                val e = history[i] ?: return@items
                EarningRow(e, fmt.format(Date(e.createdAtEpochMs)), wide)
            }
        }
    }
}

@Composable
private fun EarningRow(e: EarningEntry, time: String, modifier: Modifier) {
    VcCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.description, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                Text(time, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                if (e.type == EarningType.PAYOUT) {
                    Text(
                        when (e.status) {
                            "PAID" -> "Paid · Ref ${e.reference}"
                            "RETURNED" -> "Returned to your balance"
                            else -> "On its way"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (e.status == "PAID") VcColors.Success else VcColors.Warning,
                    )
                }
            }
            Text(
                (if (e.amountPaise > 0) "+" else "−") + Payouts.rupees(kotlin.math.abs(e.amountPaise)),
                style = MaterialTheme.typography.titleSmall,
                color = if (e.amountPaise >= 0) VcColors.Success else VcColors.TextPrimary,
            )
        }
    }
}
