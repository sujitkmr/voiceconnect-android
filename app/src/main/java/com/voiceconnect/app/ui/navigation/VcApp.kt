package com.voiceconnect.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.voiceconnect.app.ui.call.CallScreen
import com.voiceconnect.app.ui.call.CallSummaryScreen
import com.voiceconnect.app.ui.history.CallHistoryScreen
import com.voiceconnect.app.ui.caller.CallerHomeScreen
import com.voiceconnect.app.ui.caller.RecentsScreen
import com.voiceconnect.app.ui.onboarding.LoginScreen
import com.voiceconnect.app.ui.home.ChooseRoleScreen
import com.voiceconnect.app.ui.home.ListenerHomeScreen
import com.voiceconnect.app.ui.earnings.EarningsScreen
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.outlined.Savings
import com.voiceconnect.app.ui.home.PeerScreen
import com.voiceconnect.app.ui.notifications.NotificationsScreen
import com.voiceconnect.app.data.IncomingCall
import com.voiceconnect.app.ui.call.IncomingCallScreen
import com.voiceconnect.app.ui.onboarding.AboutYouScreen
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.onboarding.OnboardingViewModel
import com.voiceconnect.app.ui.onboarding.OtpScreen
import com.voiceconnect.app.ui.onboarding.VerificationScreen
import com.voiceconnect.app.ui.profile.HelpScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import com.voiceconnect.app.ui.profile.DeleteAccountScreen
import com.voiceconnect.app.ui.profile.EditProfileScreen
import com.voiceconnect.app.ui.profile.LegalScreen
import com.voiceconnect.app.ui.profile.MyProfileScreen
import com.voiceconnect.app.ui.profile.PrivacySettingsScreen
import com.voiceconnect.app.ui.safety.BlockedUsersScreen
import com.voiceconnect.app.ui.safety.MyReportsScreen
import com.voiceconnect.app.ui.safety.SafetyScreen
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.app.ui.wallet.TransactionsScreen
import com.voiceconnect.app.ui.wallet.WalletScreen

private data class Tab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val SPEAKER_TABS = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(CallsRoute, "Calls", Icons.Outlined.History, Icons.Filled.History),
    Tab(WalletRoute, "Wallet", Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet),
    Tab(SafetyRoute, "Safety", Icons.Outlined.Shield, Icons.Filled.Shield),
)

/** Listeners don't buy chips: they have an Earnings tab instead of Wallet. */
private val LISTENER_TABS = SPEAKER_TABS.map {
    if (it.route == WalletRoute) Tab(EarningsRoute, "Earnings", Icons.Outlined.Savings, Icons.Filled.Savings) else it
}

/** Callers (v1.5.0): just Home and Recents. Wallet opens from the ₹ balance, Safety from Profile. */
private val CALLER_TABS = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(RecentsRoute, "Recents", Icons.Outlined.History, Icons.Filled.History),
)

@Composable
fun VcApp(signedIn: Boolean, onboarded: Boolean) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val onboarding = vcViewModel { OnboardingViewModel(it.auth, it.profile, it.session) }
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val showBar = dest != null && (dest.hasRoute(HomeRoute::class) || dest.hasRoute(CallsRoute::class) || dest.hasRoute(RecentsRoute::class) || dest.hasRoute(EarningsRoute::class) || dest.hasRoute(SafetyRoute::class))

    val container = com.voiceconnect.app.ui.appContainer()
    val toWelcome: () -> Unit = {
        onboarding.reset()
        nav.goWelcomeClearingBackStack()
    }
    LaunchedEffect(Unit) {
        container.sessionExpired.collect {
            toWelcome()
            snackbar.showSnackbar("Your session has ended. Please log in again.")
        }
    }

    // While the app is open, check every 3 seconds whether someone is calling.
    val session by container.session.session.collectAsStateWithLifecycle(initialValue = null)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val me by container.profile.me.collectAsStateWithLifecycle()
    val isListener = me?.isListener == true
    // Only listeners receive calls.
    val canReceive = session?.isSignedIn == true && session?.onboardingComplete == true && isListener
    // Once signed in, give the server this phone's push token so calls ring it with the app closed.
    LaunchedEffect(session?.isSignedIn) {
        if (session?.isSignedIn == true) com.voiceconnect.app.push.PushSetup.registerCurrent(container)
    }
    // A call from a push or a tap on the call notification.
    val pending by container.pendingIncoming.collectAsStateWithLifecycle()
    LaunchedEffect(pending, canReceive) {
        val (call, answered) = pending ?: return@LaunchedEffect
        if (!canReceive) return@LaunchedEffect
        container.pendingIncoming.value = null
        val busy = nav.currentDestination?.let { d -> d.hasRoute(CallRoute::class) || d.hasRoute(IncomingCallRoute::class) } == true
        if (busy) return@LaunchedEffect
        if (answered) nav.navigate(CallRoute(call.callerId, call.callId))
        else nav.navigate(IncomingCallRoute(call.callId, call.callerId, call.callerName, call.callerAvatarUrl, call.callerCity))
    }
    LaunchedEffect(canReceive) {
        if (!canReceive) return@LaunchedEffect
        val shown = mutableSetOf<String>()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val busy = nav.currentDestination?.let { d -> d.hasRoute(CallRoute::class) || d.hasRoute(IncomingCallRoute::class) } == true
                if (!busy) {
                    val call = runCatching { container.calls.incoming() }.getOrNull()?.firstOrNull { it.callId !in shown }
                    if (call != null) {
                        shown += call.callId
                        nav.navigate(
                            IncomingCallRoute(
                                call.callId, call.callerId, call.callerName, call.callerAvatarUrl, call.callerCity,
                                call.callerInfo.isVerified, call.callerInfo.isNewUser, call.callerInfo.callsWithYou,
                            ),
                        )
                    }
                }
                delay(3_000)
            }
        }
    }

    val start: Any = when {
        signedIn && onboarded -> HomeRoute
        signedIn -> AboutYouRoute
        else -> WelcomeRoute
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = VcColors.Background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Color.White) {
                    (if (isListener) LISTENER_TABS else CALLER_TABS).forEach { tab ->
                        val selected = dest?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VcColors.Primary,
                                selectedTextColor = VcColors.Primary,
                                indicatorColor = VcColors.Lavender,
                                unselectedIconColor = VcColors.TextSecondary,
                                unselectedTextColor = VcColors.TextSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(bottom = if (showBar) padding.calculateBottomPadding() else 0.dp)) {
            NavHost(
                navController = nav,
                startDestination = start,
                enterTransition = { fadeIn(tween(150)) },
                exitTransition = { fadeOut(tween(150)) },
            ) {
                onboardingGraph(nav, onboarding)
                mainGraph(nav, snackbar, toWelcome, onboarding)
            }
        }
    }
}

private fun NavHostController.switchTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.goHomeClearingBackStack() {
    navigate(HomeRoute) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

private fun NavHostController.goWelcomeClearingBackStack() {
    navigate(WelcomeRoute) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

private fun androidx.navigation.NavGraphBuilder.onboardingGraph(nav: NavHostController, vm: OnboardingViewModel) {
    // v1.5.0: one login screen (logo, number, Get OTP) for new and returning users.
    composable<WelcomeRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        LoginScreen(vm, s, onOpenLegal = { nav.navigate(LegalRoute(it.name)) }) { nav.navigate(OtpRoute) }
    }
    composable<MobileRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        LoginScreen(vm, s, onOpenLegal = { nav.navigate(LegalRoute(it.name)) }) { nav.navigate(OtpRoute) }
    }
    composable<OtpRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        OtpScreen(vm, s, onBack = { nav.popBackStack() }) { _, onboarded ->
            if (onboarded) nav.goHomeClearingBackStack()
            else nav.navigate(AboutYouRoute) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }
    composable<AboutYouRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        AboutYouScreen(vm, s) { nav.goHomeClearingBackStack() }
    }
}

private fun graphIdOf(nav: NavHostController) = nav.graph.id

private fun androidx.navigation.NavGraphBuilder.mainGraph(nav: NavHostController, snackbar: SnackbarHostState, toWelcome: () -> Unit, onboarding: OnboardingViewModel) {
    composable<HomeRoute> {
        val container = com.voiceconnect.app.ui.appContainer()
        val me by container.profile.me.collectAsStateWithLifecycle()
        when {
            me == null -> {
                // Profile still loading (or offline): retry quietly until it arrives.
                LaunchedEffect(Unit) {
                    while (true) { runCatching { container.profile.refresh() }; delay(5_000) }
                }
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = VcColors.Primary)
                }
            }
            me?.role == null -> ChooseRoleScreen(snackbar)
            me?.isListener == true -> ListenerHomeScreen(
                snackbar = snackbar,
                onNotifications = { nav.navigate(NotificationsRoute) },
                onMyProfile = { nav.navigate(MyProfileRoute) },
                onCallHistory = { nav.switchTab(CallsRoute) },
                onEarnings = { nav.switchTab(EarningsRoute) },
                onVerify = { nav.navigate(VerifyRoute) },
            )
            else -> CallerHomeScreen(
                snackbar = snackbar,
                onMyProfile = { nav.navigate(MyProfileRoute) },
                onAddBalance = { nav.navigate(WalletRoute) { launchSingleTop = true } },
                onCall = { nav.navigate(CallRoute(it.id)) },
            )
        }
    }
    composable<CallsRoute> { CallHistoryScreen(onOpenProfile = { nav.navigate(PeerRoute(it)) }, snackbar = snackbar) }
    composable<RecentsRoute> {
        RecentsScreen(
            snackbar,
            onGoHome = { nav.switchTab(HomeRoute) },
            onOpenProfile = { nav.navigate(PeerRoute(it)) },
            onCall = { nav.navigate(CallRoute(it.id)) },
            onAddBalance = { nav.navigate(WalletRoute) { launchSingleTop = true } },
        )
    }
    composable<WalletRoute> {
        WalletScreen(snackbar, onTransactions = { nav.navigate(TransactionsRoute) }, onBack = { if (!nav.popBackStack()) nav.switchTab(HomeRoute) })
    }
    composable<EarningsRoute> { EarningsScreen(snackbar, onVerifyId = { nav.navigate(VerifyRoute) }) }
    composable<SafetyRoute> {
        val fromProfile = nav.previousBackStackEntry?.destination?.hasRoute(MyProfileRoute::class) == true
        SafetyScreen(
            onBlocked = { nav.navigate(BlockedRoute) }, onReports = { nav.navigate(ReportsRoute) }, onLegal = { nav.navigate(LegalRoute(it.name)) },
            onBack = if (fromProfile) ({ nav.popBackStack() }) else null,
        )
    }
    composable<NotificationsRoute> { NotificationsScreen(onBack = { nav.popBackStack() }) }
    composable<PeerRoute> { e ->
        val r = e.toRoute<PeerRoute>()
        PeerScreen(r.peerId, snackbar, onBack = { nav.popBackStack() }, onCall = { nav.navigate(CallRoute(r.peerId)) { popUpTo<PeerRoute> { inclusive = true } } }, onBuyChips = { nav.navigate(WalletRoute) { launchSingleTop = true } })
    }
    composable<IncomingCallRoute> { e ->
        val r = e.toRoute<IncomingCallRoute>()
        IncomingCallScreen(
            IncomingCall(
                r.callId, r.callerId, r.callerName, r.callerAvatarUrl, r.callerCity,
                callerInfo = com.voiceconnect.core.model.CallerInfo(r.callerVerified, 0, r.callsWithYou, r.callerIsNew),
            ),
            onAccept = { nav.navigate(CallRoute(r.callerId, r.callId)) { popUpTo<IncomingCallRoute> { inclusive = true } } },
            onGone = { nav.popBackStack() },
        )
    }
    composable<CallRoute> { e ->
        val r = e.toRoute<CallRoute>()
        CallScreen(
            peerId = r.peerId,
            incomingCallId = r.incomingCallId,
            onFinished = { receipt, name ->
                if (receipt != null) {
                    nav.navigate(CallSummaryRoute(receipt.callId, r.peerId, name, receipt.connectedSeconds, receipt.chipsCharged, receipt.balanceChips)) {
                        popUpTo<CallRoute> { inclusive = true }
                    }
                } else {
                    nav.popBackStack()
                }
            },
            onClose = { nav.popBackStack() },
        )
    }
    composable<CallSummaryRoute> { e ->
        val r = e.toRoute<CallSummaryRoute>()
        CallSummaryScreen(r.callId, r.peerId, r.peerName, r.seconds, r.chips, r.balance, snackbar, onDone = { nav.popBackStack() }, onBuyChips = { nav.popBackStack(); nav.navigate(WalletRoute) { launchSingleTop = true } })
    }
    composable<TransactionsRoute> { TransactionsScreen(onBack = { nav.popBackStack() }, onHelp = { nav.navigate(HelpRoute) }) }
    composable<BlockedRoute> { BlockedUsersScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<ReportsRoute> { MyReportsScreen(onBack = { nav.popBackStack() }) }
    composable<MyProfileRoute> {
        MyProfileScreen(
            onBack = { nav.popBackStack() },
            onEdit = { nav.navigate(EditProfileRoute) },
            onVerify = { nav.navigate(VerifyRoute) },
            onHelp = { nav.navigate(HelpRoute) },
            onPrivacy = { nav.navigate(PrivacySettingsRoute) },
            onLegal = { nav.navigate(LegalRoute(it.name)) },
            onDelete = { nav.navigate(DeleteAccountRoute) },
            onLoggedOut = toWelcome,
            onVoiceTest = { nav.navigate(VoiceTestRoute) },
            onSafety = { nav.navigate(SafetyRoute) { launchSingleTop = true } },
            onWallet = { nav.navigate(WalletRoute) { launchSingleTop = true } },
        )
    }
    composable<VoiceTestRoute> { com.voiceconnect.app.ui.voicetest.VoiceTestScreen(onBack = { nav.popBackStack() }) }
    composable<EditProfileRoute> { EditProfileScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<VerifyRoute> {
        val s by onboarding.state.collectAsStateWithLifecycle()
        VerificationScreen(onboarding, s, onBack = { nav.popBackStack() }, onNext = { nav.popBackStack() })
    }
    composable<HelpRoute> { HelpScreen(onBack = { nav.popBackStack() }, onLegal = { nav.navigate(LegalRoute(it.name)) }) }
    composable<PrivacySettingsRoute> { PrivacySettingsScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<DeleteAccountRoute> { DeleteAccountScreen(snackbar, onBack = { nav.popBackStack() }, onDeleted = toWelcome) }
    composable<LegalRoute> { e ->
        val r = e.toRoute<LegalRoute>()
        LegalScreen(LegalDoc.valueOf(r.doc), onBack = { nav.popBackStack() })
    }
}
