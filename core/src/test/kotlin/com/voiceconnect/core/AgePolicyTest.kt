package com.voiceconnect.core

import com.voiceconnect.core.domain.AgeCheck
import com.voiceconnect.core.domain.AgePolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AgePolicyTest {
    private val today = LocalDate.of(2026, 12, 11)

    @Test fun `exactly 18 today is adult`() =
        assertEquals(AgeCheck.Adult(18), AgePolicy.check(LocalDate.of(2008, 12, 11), today))

    @Test fun `one day short of 18 is underage`() =
        assertEquals(AgeCheck.Underage, AgePolicy.check(LocalDate.of(2008, 12, 12), today))

    @Test fun `future date is invalid`() =
        assertEquals(AgeCheck.Invalid, AgePolicy.check(today.plusDays(1), today))

    @Test fun `over 100 is invalid`() =
        assertEquals(AgeCheck.Invalid, AgePolicy.check(LocalDate.of(1900, 1, 1), today))

    @Test fun `missing date`() = assertEquals(AgeCheck.Missing, AgePolicy.check(null, today))

    @Test fun `leap day birthday turns 18 on 1 March in non leap year`() {
        val dob = LocalDate.of(2008, 2, 29)
        assertEquals(AgeCheck.Underage, AgePolicy.check(dob, LocalDate.of(2026, 2, 28)))
        assertEquals(AgeCheck.Adult(18), AgePolicy.check(dob, LocalDate.of(2026, 3, 1)))
    }

    @Test fun `latest allowed birth date`() =
        assertEquals(LocalDate.of(2008, 12, 11), AgePolicy.latestAllowedBirthDate(today))
}
