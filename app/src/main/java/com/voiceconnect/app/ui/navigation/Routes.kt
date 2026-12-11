package com.voiceconnect.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object WelcomeRoute
@Serializable data class AgeGateRoute(val loginFlow: Boolean = false)
@Serializable data class MobileRoute(val loginFlow: Boolean = false)
@Serializable object OtpRoute
@Serializable object EmailRoute
@Serializable object PersonalRoute
@Serializable object DetailsRoute
@Serializable object VerificationRoute
@Serializable object PrivacyConsentRoute
@Serializable object AllSetRoute

@Serializable object HomeRoute
@Serializable object CallsRoute
@Serializable object WalletRoute
@Serializable object SafetyRoute

@Serializable object NotificationsRoute
@Serializable data class PeerRoute(val peerId: String)
@Serializable data class CallRoute(val peerId: String)
@Serializable data class CallSummaryRoute(val peerId: String, val peerName: String, val seconds: Int, val chips: Int, val balance: Int)
@Serializable object TransactionsRoute
@Serializable object BlockedRoute
@Serializable object ReportsRoute
@Serializable object MyProfileRoute
@Serializable object EditProfileRoute
@Serializable object PrivacySettingsRoute
@Serializable object DeleteAccountRoute
@Serializable data class LegalRoute(val doc: String)
