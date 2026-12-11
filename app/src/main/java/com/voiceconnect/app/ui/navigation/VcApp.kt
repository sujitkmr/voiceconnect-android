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
import com.voiceconnect.app.ui.home.HomeScreen
import com.voiceconnect.app.ui.home.PeerScreen
import com.voiceconnect.app.ui.notifications.NotificationsScreen
import com.voiceconnect.app.ui.onboarding.AgeGateScreen
import com.voiceconnect.app.ui.onboarding.AllSetScreen
import com.voiceconnect.app.ui.onboarding.EmailScreen
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.onboarding.MobileScreen
import com.voiceconnect.app.ui.onboarding.OnboardingViewModel
import com.voiceconnect.app.ui.onboarding.OtpScreen
import com.voiceconnect.app.ui.onboarding.PersonalDetailsScreen
import com.voiceconnect.app.ui.onboarding.PrivacyConsentScreen
import com.voiceconnect.app.ui.onboarding.ProfileDetailsScreen
import com.voiceconnect.app.ui.onboarding.VerificationScreen
import com.voiceconnect.app.ui.onboarding.WelcomeScreen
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

private val TABS = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(CallsRoute, "Calls", Icons.Outlined.History, Icons.Filled.History),
    Tab(WalletRoute, "Wallet", Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet),
    Tab(SafetyRoute, "Safety", Icons.Outlined.Shield, Icons.Filled.Shield),
)

@Composable
fun VcApp(signedIn: Boolean, onboarded: Boolean) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val onboarding = vcViewModel { OnboardingViewModel(it.auth, it.profile, it.session) }
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val showBar = dest != null && (dest.hasRoute(HomeRoute::class) || dest.hasRoute(CallsRoute::class) || dest.hasRoute(WalletRoute::class) || dest.hasRoute(SafetyRoute::class))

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

    val start: Any = when {
        signedIn && onboarded -> HomeRoute
        signedIn -> AgeGateRoute(loginFlow = true)
        else -> WelcomeRoute
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = VcColors.Background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Color.White) {
                    TABS.forEach { tab ->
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
                mainGraph(nav, snackbar, toWelcome)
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
    composable<WelcomeRoute> {
        WelcomeScreen(
            onRegister = { nav.navigate(AgeGateRoute(loginFlow = false)) },
            onLogin = { nav.navigate(MobileRoute(loginFlow = true)) },
        )
    }
    composable<AgeGateRoute> { e ->
        val r = e.toRoute<AgeGateRoute>()
        val s by vm.state.collectAsStateWithLifecycle()
        AgeGateScreen(vm, s, onBack = { if (!nav.popBackStack()) nav.goWelcomeClearingBackStack() }) {
            if (r.loginFlow) nav.navigate(EmailRoute) else nav.navigate(MobileRoute(loginFlow = false))
        }
    }
    composable<MobileRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        MobileScreen(vm, s, onBack = { nav.popBackStack() }) { nav.navigate(OtpRoute) }
    }
    composable<OtpRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        OtpScreen(vm, s, onBack = { nav.popBackStack() }) { _, onboarded ->
            when {
                onboarded -> nav.goHomeClearingBackStack()
                // A returning sign-in that never finished onboarding, or a new user who skipped the age gate via Log in.
                s.dateOfBirth == null -> nav.navigate(AgeGateRoute(loginFlow = true)) { popUpTo(WelcomeRoute) }
                else -> nav.navigate(EmailRoute) { popUpTo(WelcomeRoute) }
            }
        }
    }
    composable<EmailRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        EmailScreen(vm, s, onBack = { nav.popBackStack() }) { nav.navigate(PersonalRoute) }
    }
    composable<PersonalRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        PersonalDetailsScreen(vm, s, onBack = { nav.popBackStack() }) { nav.navigate(DetailsRoute) }
    }
    composable<DetailsRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        ProfileDetailsScreen(vm, s, onBack = { nav.popBackStack() }) { nav.navigate(VerificationRoute) }
    }
    composable<VerificationRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        VerificationScreen(vm, s, onBack = { nav.popBackStack() }) { nav.navigate(PrivacyConsentRoute) }
    }
    composable<PrivacyConsentRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        PrivacyConsentScreen(vm, s, onBack = { nav.popBackStack() }, onOpenLegal = { nav.navigate(LegalRoute(it.name)) }) {
            nav.navigate(AllSetRoute) { popUpTo(graphIdOf(nav)) { inclusive = true } }
        }
    }
    composable<AllSetRoute> {
        val s by vm.state.collectAsStateWithLifecycle()
        AllSetScreen(s) { nav.goHomeClearingBackStack() }
    }
}

private fun graphIdOf(nav: NavHostController) = nav.graph.id

private fun androidx.navigation.NavGraphBuilder.mainGraph(nav: NavHostController, snackbar: SnackbarHostState, toWelcome: () -> Unit) {
    composable<HomeRoute> {
        HomeScreen(
            snackbar = snackbar,
            onNotifications = { nav.navigate(NotificationsRoute) },
            onMyProfile = { nav.navigate(MyProfileRoute) },
            onCall = { nav.navigate(CallRoute(it.id)) },
            onBuyChips = { nav.switchTab(WalletRoute) },
        )
    }
    composable<CallsRoute> { CallHistoryScreen(onOpenProfile = { nav.navigate(PeerRoute(it)) }) }
    composable<WalletRoute> {
        WalletScreen(snackbar, onTransactions = { nav.navigate(TransactionsRoute) }, onRefunds = { nav.navigate(LegalRoute(LegalDoc.REFUNDS.name)) }, onBack = null)
    }
    composable<SafetyRoute> {
        SafetyScreen(onBlocked = { nav.navigate(BlockedRoute) }, onReports = { nav.navigate(ReportsRoute) }, onLegal = { nav.navigate(LegalRoute(it.name)) })
    }
    composable<NotificationsRoute> { NotificationsScreen(onBack = { nav.popBackStack() }) }
    composable<PeerRoute> { e ->
        val r = e.toRoute<PeerRoute>()
        PeerScreen(r.peerId, snackbar, onBack = { nav.popBackStack() }, onCall = { nav.navigate(CallRoute(r.peerId)) { popUpTo<PeerRoute> { inclusive = true } } }, onBuyChips = { nav.switchTab(WalletRoute) })
    }
    composable<CallRoute> { e ->
        val r = e.toRoute<CallRoute>()
        CallScreen(
            peerId = r.peerId,
            onFinished = { receipt, name ->
                if (receipt != null) {
                    nav.navigate(CallSummaryRoute(r.peerId, name, receipt.connectedSeconds, receipt.chipsCharged, receipt.balanceChips)) {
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
        CallSummaryScreen(r.peerId, r.peerName, r.seconds, r.chips, r.balance, snackbar, onDone = { nav.popBackStack() }, onBuyChips = { nav.popBackStack(); nav.switchTab(WalletRoute) })
    }
    composable<TransactionsRoute> { TransactionsScreen(onBack = { nav.popBackStack() }) }
    composable<BlockedRoute> { BlockedUsersScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<ReportsRoute> { MyReportsScreen(onBack = { nav.popBackStack() }) }
    composable<MyProfileRoute> {
        MyProfileScreen(
            onBack = { nav.popBackStack() },
            onEdit = { nav.navigate(EditProfileRoute) },
            onPrivacy = { nav.navigate(PrivacySettingsRoute) },
            onLegal = { nav.navigate(LegalRoute(it.name)) },
            onDelete = { nav.navigate(DeleteAccountRoute) },
            onLoggedOut = toWelcome,
        )
    }
    composable<EditProfileRoute> { EditProfileScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<PrivacySettingsRoute> { PrivacySettingsScreen(snackbar, onBack = { nav.popBackStack() }) }
    composable<DeleteAccountRoute> { DeleteAccountScreen(snackbar, onBack = { nav.popBackStack() }, onDeleted = toWelcome) }
    composable<LegalRoute> { e ->
        val r = e.toRoute<LegalRoute>()
        LegalScreen(LegalDoc.valueOf(r.doc), onBack = { nav.popBackStack() })
    }
}
