package com.voiceconnect.app.ui.home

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.CoinDot
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.ErrorState
import com.voiceconnect.app.ui.components.HomeHeader
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.ProfileCard
import com.voiceconnect.app.ui.components.SegmentedTabs
import com.voiceconnect.app.ui.components.SelectChip
import com.voiceconnect.app.ui.components.SkeletonCard
import com.voiceconnect.app.ui.safety.ReportSheet
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.Profile
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role

/** H1 Home: search, All / Favourites, language filter and the paged profile list. */
@Composable
fun HomeScreen(
    snackbar: SnackbarHostState,
    onNotifications: () -> Unit,
    onMyProfile: () -> Unit,
    onCall: (Profile) -> Unit,
    onBuyChips: () -> Unit,
) {
    val container = appContainer()
    val vm = vcViewModel { HomeViewModel(it.discovery, it.safety) }
    val query by vm.query.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val unread by container.notifications.unreadCount.collectAsStateWithLifecycle()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    val paged = vm.profiles.collectAsLazyPagingItems()

    var sheetProfile by remember { mutableStateOf<Profile?>(null) }
    var preCall by remember { mutableStateOf<Profile?>(null) }
    var reporting by remember { mutableStateOf<Profile?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        HomeHeader(
            unreadCount = unread,
            avatarUrl = me?.avatarUrl,
            userId = me?.id ?: "me",
            userName = me?.displayName ?: "Me",
            onNotifications = onNotifications,
            onProfile = onMyProfile,
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "search", contentType = "search") {
                SearchField(query.search, vm::setSearch, Modifier.widthIn(max = 720.dp))
            }
            item(key = "segments", contentType = "segments") {
                SegmentedTabs(
                    options = listOf("All" to Icons.Filled.Groups, "Favourites" to Icons.Filled.Star),
                    selectedIndex = if (query.favouritesOnly) 1 else 0,
                    onSelect = { vm.setFavouritesOnly(it == 1) },
                    modifier = Modifier.widthIn(max = 720.dp),
                )
            }
            item(key = "languages", contentType = "languages") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    item { SelectChip("All", query.language == null, { vm.setLanguage(null) }) }
                    items(Language.entries, key = { it.code }) { l ->
                        SelectChip(l.displayName, query.language == l.code, { vm.setLanguage(if (query.language == l.code) null else l.code) }, leadingText = l.nativeLabel)
                    }
                }
            }
            when (me?.status) {
                com.voiceconnect.core.model.AccountStatus.SUSPENDED -> item(key = "status", contentType = "banner") {
                    com.voiceconnect.app.ui.components.InfoStrip(
                        Icons.Outlined.PersonSearch,
                        "Your account is suspended after a safety review, so calls are turned off. See Profile for details.",
                    )
                }
                com.voiceconnect.core.model.AccountStatus.UNDER_REVIEW -> item(key = "status", contentType = "banner") {
                    com.voiceconnect.app.ui.components.InfoStrip(
                        Icons.Outlined.PersonSearch,
                        "Your profile is being reviewed. You can browse now; calls open once it's approved.",
                    )
                }
                else -> Unit
            }
            if (balance < LOW_BALANCE_CHIPS) {
                item(key = "lowBalance", contentType = "banner") { LowBalanceBanner(balance, onBuyChips) }
            }

            when (val refresh = paged.loadState.refresh) {
                is LoadState.Loading -> if (paged.itemCount == 0) {
                    items(4, key = { "skeleton$it" }, contentType = { "skeleton" }) { SkeletonCard() }
                }
                is LoadState.Error -> item(key = "error") {
                    ErrorState(refresh.error.message ?: "Couldn't load profiles.", onRetry = paged::retry)
                }
                is LoadState.NotLoading -> if (paged.itemCount == 0) {
                    item(key = "empty") {
                        EmptyState(
                            Icons.Outlined.PersonSearch,
                            if (query.favouritesOnly) "No favourites yet" else "No one matches",
                            if (query.favouritesOnly) "Tap the star on a profile to add it here." else "Try another language or clear your search.",
                        )
                    }
                }
            }

            items(count = paged.itemCount, key = paged.itemKey { it.id }, contentType = { "profile" }) { index ->
                val p = paged[index]
                if (p != null) {
                    ProfileCard(
                        profile = p,
                        onOpen = { sheetProfile = p },
                        onCall = { preCall = p },
                        modifier = Modifier.widthIn(max = 720.dp),
                    )
                }
            }

            when (val append = paged.loadState.append) {
                is LoadState.Loading -> item(key = "appendLoading") {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = VcColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    }
                }
                is LoadState.Error -> item(key = "appendError") {
                    OutlineButton("Couldn't load more. Tap to retry.", paged::retry)
                }
                else -> Unit
            }
        }
    }

    sheetProfile?.let { p ->
        ProfileSheet(
            profile = p,
            onDismiss = { sheetProfile = null },
            onCall = { sheetProfile = null; preCall = p },
            onToggleFavourite = { vm.toggleFavourite(p); sheetProfile = null },
            onReport = { sheetProfile = null; reporting = p },
            onBlock = { vm.block(p); sheetProfile = null },
        )
    }
    preCall?.let { p ->
        PreCallSheet(
            profile = p,
            balance = balance,
            onDismiss = { preCall = null },
            onStart = { preCall = null; onCall(p) },
            onBuyChips = { preCall = null; onBuyChips() },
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
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text("Search by name, city or language", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = VcColors.TextSecondary) },
        trailingIcon = if (value.isNotEmpty()) {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") } }
        } else null,
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = VcColors.Primary,
            unfocusedBorderColor = VcColors.CardBorder,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
        ),
    )
}

/** Below this the banner suggests a recharge: about 2 minutes at a typical listener rate. */
private const val LOW_BALANCE_CHIPS = 10

/** Honest replacement for the reference's "50% extra" banner: shown only when chips are low. */
@Composable
private fun LowBalanceBanner(balance: Int, onBuy: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFFFFF4E5), Color(0xFFFCE7F3))))
            .border(1.dp, Color(0xFFF9D9E8), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinDot(28.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("You have $balance chips", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            Text("Recharge to keep talking. Get 10% to 50% extra talk time.", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "Buy chips",
            color = VcColors.Primary,
            fontSize = 14.sp,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .clip(CircleShape)
                .border(1.5.dp, VcColors.Primary, CircleShape)
                .clickable(role = Role.Button, onClick = onBuy)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
