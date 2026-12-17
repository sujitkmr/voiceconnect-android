package com.voiceconnect.app.ui.caller

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.SelectChip
import com.voiceconnect.app.ui.components.SkeletonCard
import com.voiceconnect.app.ui.components.pressable
import com.voiceconnect.app.ui.home.HomeViewModel
import com.voiceconnect.app.ui.home.ProfileSheet
import com.voiceconnect.app.ui.safety.ReportSheet
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.LISTENER_CATEGORIES
import com.voiceconnect.core.model.Presence
import com.voiceconnect.core.model.Profile
import kotlinx.coroutines.launch

/**
 * Caller Home (v1.5.0, simple journey): header with ₹ balance, Random call banner, filter tabs and listener cards.
 * Call Now goes straight to the call; with too little balance it opens the wallet instead.
 */
@Composable
fun CallerHomeScreen(
    snackbar: SnackbarHostState,
    onMyProfile: () -> Unit,
    onAddBalance: () -> Unit,
    onCall: (Profile) -> Unit,
) {
    val container = appContainer()
    val vm = vcViewModel { HomeViewModel(it.discovery, it.safety) }
    val query by vm.query.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    val paged = vm.profiles.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()

    var sheetProfile by remember { mutableStateOf<Profile?>(null) }
    var reporting by remember { mutableStateOf<Profile?>(null) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    // Keep the balance fresh when coming back from a call or the wallet.
    LaunchedEffect(Unit) { runCatching { container.wallet.refresh() } }

    val tryCall: (Profile) -> Unit = { p ->
        when {
            p.presence == Presence.OFFLINE -> scope.launch { snackbar.showSnackbar("${p.displayName} is offline right now.") }
            p.presence == Presence.BUSY -> scope.launch { snackbar.showSnackbar("${p.displayName} is on another call. Try again in a few minutes.") }
            balance < p.ratePerMinuteChips -> {
                onAddBalance()
                scope.launch { snackbar.showSnackbar("Add balance to call ${p.displayName} (₹${p.ratePerMinuteChips}/min).") }
            }
            else -> onCall(p)
        }
    }
    val tab: String? = if (query.starOnly) HomeViewModel.STAR_TAB else query.category
    val minRate = (0 until paged.itemCount).mapNotNull { paged.peek(it)?.ratePerMinuteChips }.filter { it > 0 }.minOrNull()

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF3ECFF), VcColors.Background)))) {
        CallerHeader(balance, me?.avatarUrl, me?.id ?: "me", me?.displayName ?: "Me", onAddBalance, onMyProfile)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "random") {
                RandomCallBanner(minRate, Modifier.widthIn(max = 720.dp)) {
                    val pick = (0 until paged.itemCount).mapNotNull { paged.peek(it) }.filter { it.presence == Presence.ONLINE }.randomOrNull()
                    if (pick == null) scope.launch { snackbar.showSnackbar("No one is free right now. Try again in a minute.") } else tryCall(pick)
                }
            }
            item(key = "title") {
                Text("Featured listeners", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary, modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp))
            }
            item(key = "tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    item { SelectChip("All", tab == null, { vm.setFilter(null) }) }
                    item { SelectChip(HomeViewModel.STAR_TAB, tab == HomeViewModel.STAR_TAB, { vm.setFilter(HomeViewModel.STAR_TAB) }) }
                    items(LISTENER_CATEGORIES, key = { it }) { c -> SelectChip(c, tab == c, { vm.setFilter(c) }) }
                }
            }
            when (val refresh = paged.loadState.refresh) {
                is LoadState.Loading -> if (paged.itemCount == 0) items(4, key = { "skeleton$it" }) { SkeletonCard() }
                is LoadState.Error -> item(key = "error") { ErrorState(refresh.error.message ?: "Couldn't load listeners.", onRetry = paged::retry) }
                is LoadState.NotLoading -> if (paged.itemCount == 0) {
                    item(key = "empty") { EmptyState(Icons.Outlined.PersonSearch, "No one here yet", "Try another tab.") }
                }
            }
            items(count = paged.itemCount, key = paged.itemKey { it.id }) { index ->
                paged[index]?.let { p ->
                    ListenerCard(p, onOpen = { sheetProfile = p }, onCall = { tryCall(p) }, modifier = Modifier.widthIn(max = 720.dp))
                }
            }
            when (paged.loadState.append) {
                is LoadState.Loading -> item(key = "appendLoading") {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = VcColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    }
                }
                is LoadState.Error -> item(key = "appendError") { OutlineButton("Couldn't load more. Tap to retry.", paged::retry) }
                else -> Unit
            }
        }
    }

    sheetProfile?.let { p ->
        ProfileSheet(
            profile = p,
            onDismiss = { sheetProfile = null },
            onCall = { sheetProfile = null; tryCall(p) },
            onToggleFavourite = { vm.toggleFavourite(p); sheetProfile = null },
            onReport = { sheetProfile = null; reporting = p },
            onBlock = { vm.block(p); sheetProfile = null },
        )
    }
    reporting?.let { p ->
        ReportSheet(p.displayName, onDismiss = { reporting = null }) { reason, note, block ->
            vm.report(p, reason, note, block)
            reporting = null
        }
    }
}

@Composable
private fun RandomCallBanner(minRate: Int?, modifier: Modifier, onRandom: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFEDE4FF), Color(0xFFFCE7F3))))
            .border(1.dp, Color(0xFFE6DAFA), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Connect & make friends", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            Text(minRate?.let { "from ₹$it/min" } ?: "Talk to someone now", color = VcColors.Primary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier
                .pressable(onClick = onRandom)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFFE11D74), VcColors.Primary)))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("randomCall"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Random Call", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.Shuffle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
