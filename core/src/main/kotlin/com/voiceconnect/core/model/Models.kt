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
 * Chosen once at sign-up and locked afterwards. It decides the user's role:
 * women are listeners (they set a per-minute rate and receive calls), men are speakers
 * (they buy chips and call listeners).
 */
enum class Gender(val label: String) {
    FEMALE("Woman"),
    MALE("Man");

    val role: UserRole get() = if (this == FEMALE) UserRole.LISTENER else UserRole.SPEAKER
}

enum class UserRole { LISTENER, SPEAKER }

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
    val gender: Gender? = null,
)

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
    val gender: Gender? = null,
    /** Listener's own per-minute rate in chips. Unused for speakers. */
    val ratePerMinuteChips: Int = 0,
) {
    val role: UserRole? get() = gender?.role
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
