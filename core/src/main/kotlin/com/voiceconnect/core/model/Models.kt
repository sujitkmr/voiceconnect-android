package com.voiceconnect.core.model

import kotlinx.serialization.Serializable

/** Languages offered in onboarding and as discovery filters. */
enum class Language(val code: String, val displayName: String, val nativeLabel: String) {
    ENGLISH("en", "English", "En"),
    HINDI("hi", "Hindi", "अ"),
    BENGALI("bn", "Bengali", "অ"),
    MARATHI("mr", "Marathi", "म"),
    TAMIL("ta", "Tamil", "த"),
    TELUGU("te", "Telugu", "తె"),
    KANNADA("kn", "Kannada", "ಕ"),
    GUJARATI("gu", "Gujarati", "ગ"),
    MALAYALAM("ml", "Malayalam", "മ"),
    PUNJABI("pa", "Punjabi", "ਪ");

    companion object {
        fun fromCode(code: String): Language? = entries.firstOrNull { it.code == code }
    }
}

val INTERESTS = listOf("Music", "Travel", "Movies", "Books", "Fitness", "Gaming", "Cooking", "Art", "Cricket", "Tech")

/**
 * Chosen once at sign-up and locked afterwards. Anyone can pick either role; it isn't tied to gender.
 * Listeners set a per-minute rate, receive calls and earn. Callers buy chips and call listeners.
 */
enum class UserRole(val label: String) {
    LISTENER("Listener"),
    CALLER("Caller"),
}

enum class VerificationStatus { NOT_STARTED, PENDING, VERIFIED, REJECTED }

enum class AccountStatus { ONBOARDING, UNDER_REVIEW, ACTIVE, SUSPENDED, PENDING_DELETION }

/** A profile as shown in discovery. Never contains phone number, email or exact location. */
@Serializable
data class Profile(
    val id: String,
    val displayName: String,
    val age: Int,
    val city: String,
    val state: String,
    val languages: List<String>,
    val avatarUrl: String? = null,
    val bio: String = "",
    val interests: List<String> = emptyList(),
    val isOnline: Boolean = false,
    val isVerified: Boolean = false,
    val ratePerMinuteChips: Int = 0,
    val isFavorite: Boolean = false,
    /** Average post-call rating from callers (1-5), null until rated. */
    val ratingAverage: Double? = null,
    val ratingCount: Int = 0,
    /** On a call right now: shown as Busy. */
    val isBusy: Boolean = false,
    /** Featured listener: corner ribbon on cards. */
    val isStar: Boolean = false,
    /** What the listener likes talking about, e.g. "Relationship". Empty for none. */
    val category: String = "",
    /** Last time they were seen online, for "Active 3 hours ago". 0 = unknown. */
    val lastActiveEpochMs: Long = 0,
) {
    val presence: Presence get() = when {
        isOnline && isBusy -> Presence.BUSY
        isOnline -> Presence.ONLINE
        else -> Presence.OFFLINE
    }
}

enum class Presence(val label: String) { ONLINE("Online"), BUSY("Busy"), OFFLINE("Offline") }

/** Filter tabs on the caller home screen. */
val LISTENER_CATEGORIES = listOf("Relationship", "Marriage", "Confidence", "Friendship", "Career")

@Serializable
data class MyProfile(
    val id: String,
    val fullName: String,
    val displayName: String,
    val dateOfBirth: String, // ISO-8601, stored server-side only for age checks
    val city: String,
    val state: String,
    val languages: List<String>,
    val bio: String,
    val interests: List<String>,
    val avatarUrl: String?,
    val phoneVerified: Boolean,
    val email: String?,
    val emailVerified: Boolean,
    val selfieStatus: VerificationStatus,
    val idStatus: VerificationStatus,
    val status: AccountStatus,
    /** Null until chosen at sign-up; can't be changed afterwards. */
    val role: UserRole? = null,
    /** Listener's own per-minute rate in chips. Unused for callers. */
    val ratePerMinuteChips: Int = 0,
) {
    val isListener: Boolean get() = role == UserRole.LISTENER
}

@Serializable
data class PrivacySettings(
    val whoCanCallMe: CallPermission = CallPermission.VERIFIED_USERS,
    val showOnlineStatus: Boolean = true,
    val allowNotifications: Boolean = true,
    val availableForCalls: Boolean = false,
)

enum class CallPermission(val label: String) {
    EVERYONE("Everyone"),
    VERIFIED_USERS("Verified users only"),
    FAVOURITES("Favourites only"),
    NOBODY("Nobody"),
}

enum class CallDirection { OUTGOING, INCOMING }

enum class CallOutcome { COMPLETED, MISSED, DECLINED, FAILED, ENDED_LOW_BALANCE }

@Serializable
data class CallRecord(
    val id: String,
    val peerId: String,
    val peerName: String,
    val peerAvatarUrl: String?,
    val direction: CallDirection,
    val startedAtEpochMs: Long,
    val durationSeconds: Int,
    val chipsCharged: Int,
    val outcome: CallOutcome,
)

enum class TransactionType { PURCHASE, CALL_CHARGE, REFUND, BONUS_REVERSAL, ADJUSTMENT }

enum class TransactionStatus { PENDING, COMPLETED, FAILED, REFUNDED }

@Serializable
data class WalletTransaction(
    val id: String,
    val type: TransactionType,
    val chipsDelta: Int,
    val amountPaise: Long? = null,
    val status: TransactionStatus,
    val createdAtEpochMs: Long,
    val reference: String, // Play order ID, external transaction ID or call ID
    val description: String,
)

@Serializable
data class AppNotification(
    val id: String,
    val title: String,
    val body: String,
    val createdAtEpochMs: Long,
    val read: Boolean,
)

data class Page<T>(val items: List<T>, val nextKey: String?)

/** What a caller can tell us after a call. */
enum class CallProblem(val label: String) {
    DROPPED("Call dropped"),
    NO_AUDIO("Couldn't hear / no audio"),
    POOR_QUALITY("Poor sound quality"),
    WRONGLY_CHARGED("Charged wrongly"),
    OTHER("Something else"),
}

/** A listener's earnings in paise (₹1 = 100 paise). */
@Serializable
data class EarningsSummary(
    val availablePaise: Long,
    val lifetimePaise: Long,
    val pendingPayoutPaise: Long,
    val paisePerChip: Int,
    val minPayoutPaise: Long,
    val payoutDetails: PayoutDetails? = null,
    /** True once the listener's ID has been checked; payouts need it. */
    val idVerified: Boolean = false,
)

@Serializable
data class PayoutDetails(val legalName: String, val upiId: String, val panMasked: String = "")

enum class EarningType { CALL_EARNING, PAYOUT, PAYOUT_RETURNED, CALL_REFUND_REVERSAL, ADJUSTMENT }

@Serializable
data class EarningEntry(
    val id: String,
    val type: EarningType,
    val amountPaise: Long,
    val createdAtEpochMs: Long,
    val description: String,
    /** For payouts: REQUESTED, PAID or RETURNED. */
    val status: String = "",
    val reference: String = "",
)

/** What a listener sees about a caller before answering. */
@Serializable
data class CallerInfo(
    val isVerified: Boolean = false,
    val memberSinceEpochMs: Long = 0,
    val callsWithYou: Int = 0,
    val isNewUser: Boolean = false,
)
