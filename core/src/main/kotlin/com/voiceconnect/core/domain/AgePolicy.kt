package com.voiceconnect.core.domain

import java.time.LocalDate
import java.time.Period

/**
 * VoiceConnect is for adults only. The age gate runs before any personal data is collected,
 * and the server repeats the check on the date of birth it receives.
 */
object AgePolicy {
    const val MINIMUM_AGE = 18
    const val MAXIMUM_AGE = 100

    fun ageOn(dateOfBirth: LocalDate, today: LocalDate): Int =
        Period.between(dateOfBirth, today).years

    fun check(dateOfBirth: LocalDate?, today: LocalDate): AgeCheck = when {
        dateOfBirth == null -> AgeCheck.Missing
        dateOfBirth.isAfter(today) -> AgeCheck.Invalid
        ageOn(dateOfBirth, today) > MAXIMUM_AGE -> AgeCheck.Invalid
        ageOn(dateOfBirth, today) < MINIMUM_AGE -> AgeCheck.Underage
        else -> AgeCheck.Adult(ageOn(dateOfBirth, today))
    }

    /** Latest date of birth that is allowed today; used to bound the date picker. */
    fun latestAllowedBirthDate(today: LocalDate): LocalDate = today.minusYears(MINIMUM_AGE.toLong())
}

sealed interface AgeCheck {
    data object Missing : AgeCheck
    data object Invalid : AgeCheck
    data object Underage : AgeCheck
    data class Adult(val age: Int) : AgeCheck
}
