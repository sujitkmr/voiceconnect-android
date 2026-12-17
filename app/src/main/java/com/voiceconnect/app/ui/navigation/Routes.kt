package com.voiceconnect.app.ui.navigation

import kotlinx.serialization.Serializable

// Sign-up and log-in: Welcome -> Mobile -> Code -> (new users only) About you.
@Serializable object WelcomeRoute
@Serializable data class MobileRoute(val loginFlow: Boolean = false)
@Serializable object OtpRoute
@Serializable object AboutYouRoute

@Serializable object HomeRoute
@Serializable object VoiceTestRoute
@Serializable object CallsRoute
@Serializable object RecentsRoute
@Serializable object WalletRoute
@Serializable object EarningsRoute
@Serializable object SafetyRoute

@Serializable object NotificationsRoute
@Serializable data class PeerRoute(val peerId: String)
@Serializable data class CallRoute(val peerId: String, val incomingCallId: String? = null)
@Serializable data class IncomingCallRoute(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callerAvatarUrl: String? = null,
    val callerCity: String = "",
    val callerVerified: Boolean = false,
    val callerIsNew: Boolean = false,
    val callsWithYou: Int = 0,
)
@Serializable data class CallSummaryRoute(val callId: String, val peerId: String, val peerName: String, val seconds: Int, val chips: Int, val balance: Int)
@Serializable object TransactionsRoute
@Serializable object BlockedRoute
@Serializable object ReportsRoute
@Serializable object MyProfileRoute
@Serializable object EditProfileRoute
@Serializable object VerifyRoute
@Serializable object HelpRoute
@Serializable object PrivacySettingsRoute
@Serializable object DeleteAccountRoute
@Serializable data class LegalRoute(val doc: String)
