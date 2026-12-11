package com.voiceconnect.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.safety.ReportSheet
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.Profile
import kotlinx.coroutines.launch

/** Opens one profile (from call history or a notification) with the same sheets as Home. */
@Composable
fun PeerScreen(peerId: String, snackbar: SnackbarHostState, onBack: () -> Unit, onCall: () -> Unit, onBuyChips: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val balance by container.wallet.balance.collectAsStateWithLifecycle()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var preCall by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    LaunchedEffect(peerId) {
        try {
            profile = container.discovery.profile(peerId)
        } catch (e: AppException) {
            snackbar.showSnackbar(e.userMessage)
            onBack()
        }
    }

    Box(Modifier.fillMaxSize().background(VcColors.Background), contentAlignment = Alignment.Center) {
        if (profile == null) CircularProgressIndicator(color = VcColors.Primary)
    }
    val p = profile ?: return
    when {
        reporting -> ReportSheet(p.displayName, onDismiss = { reporting = false }) { reason, note, block ->
            reporting = false
            scope.launch {
                val msg = try { container.safety.report(p.id, reason, note, null, block); "Report sent. Our team will review it." } catch (e: AppException) { e.userMessage }
                snackbar.showSnackbar(msg)
                if (block) onBack()
            }
        }
        preCall -> PreCallSheet(p, balance, onDismiss = { preCall = false }, onStart = onCall, onBuyChips = onBuyChips)
        else -> ProfileSheet(
            profile = p,
            onDismiss = onBack,
            onCall = { preCall = true },
            onToggleFavourite = {
                scope.launch {
                    runCatching { container.discovery.setFavourite(p.id, !p.isFavorite) }
                    profile = p.copy(isFavorite = !p.isFavorite)
                }
            },
            onReport = { reporting = true },
            onBlock = {
                scope.launch {
                    val msg = try { container.safety.block(p.id); "${p.displayName} is blocked." } catch (e: AppException) { e.userMessage }
                    snackbar.showSnackbar(msg)
                    onBack()
                }
            },
        )
    }
}
