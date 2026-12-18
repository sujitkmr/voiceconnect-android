package com.voiceconnect.core

import com.voiceconnect.core.call.Person
import com.voiceconnect.core.profile.Avatars
import com.voiceconnect.core.profile.Gender
import com.voiceconnect.core.profile.Onboarding
import com.voiceconnect.core.profile.Profile
import com.voiceconnect.core.profile.Step
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class OnboardingTest {
    @Test fun firstOpenStartsAtProfileChoice() {
        assertEquals(Step.CHOOSE_PROFILE, Onboarding.next(Profile()))
        assertFalse(Onboarding.done(Profile()))
    }

    @Test fun maleJourneyHasNoCamera() {
        var p = Onboarding.choose(Profile(), Gender.MALE)
        assertEquals(Step.ABOUT, Onboarding.next(p))
        p = p.copy(name = "Bala", languages = listOf("Tamil"))
        assertEquals(Step.AVATAR, Onboarding.next(p))
        p = p.copy(avatar = "m2")
        assertEquals(Step.PLEDGE, Onboarding.next(p))
        p = p.copy(pledged = true)
        assertEquals(Step.DONE, Onboarding.next(p))
        assertTrue(Onboarding.done(p))
        assertTrue(Step.FACE_CHECK !in Onboarding.steps(Gender.MALE))
    }

    @Test fun femaleJourneyStartsWithFaceCheck() {
        var p = Onboarding.choose(Profile(), Gender.FEMALE)
        assertEquals(Step.FACE_CHECK, Onboarding.next(p))
        p = p.copy(faceChecked = true)
        assertEquals(Step.AVATAR, Onboarding.next(p))
        p = p.copy(avatar = "f4")
        assertEquals(Step.ABOUT, Onboarding.next(p))
        p = p.copy(name = "Asha", languages = listOf("Hindi", "English"))
        assertEquals(Step.PLEDGE, Onboarding.next(p))
        assertEquals(5 to 5, Onboarding.position(p))
        assertTrue(Onboarding.done(p.copy(pledged = true)))
    }

    @Test fun pledgeMustBeAccepted() {
        val p = Profile(gender = Gender.MALE, name = "Bala", avatar = "m1", languages = listOf("Tamil"), pledged = false)
        assertEquals(Step.PLEDGE, Onboarding.next(p))
    }

    @Test fun avatarMustMatchProfileType() {
        val p = Profile(gender = Gender.FEMALE, name = "Asha", avatar = "m1", languages = listOf("Hindi"), faceChecked = true, pledged = true)
        assertEquals(Step.AVATAR, Onboarding.next(p))
    }

    @Test fun switchingToFemaleNeedsFaceCheckAndNewAvatar() {
        val male = Profile(gender = Gender.MALE, name = "Sam", avatar = "m1", languages = listOf("English"), pledged = true)
        val f = Onboarding.choose(male, Gender.FEMALE)
        assertEquals(Step.FACE_CHECK, Onboarding.next(f))
        assertNull(f.avatar)
        assertEquals("Sam", f.name)
    }

    @Test fun backUndoesThePreviousStep() {
        val p = Profile(gender = Gender.FEMALE, faceChecked = true, avatar = "f1")
        assertEquals(Step.ABOUT, Onboarding.next(p))
        assertEquals(Step.AVATAR, Onboarding.next(Onboarding.back(p)))
        val first = Profile(gender = Gender.MALE)
        assertEquals(Step.CHOOSE_PROFILE, Onboarding.next(Onboarding.back(first)))
        assertEquals(Profile(), Onboarding.back(Profile()))
    }

    @Test fun usernames() {
        assertEquals("Asha K", Onboarding.validName("  Asha   K "))
        assertNull(Onboarding.validName("A"))
        assertNull(Onboarding.validName("12345"))
        assertNull(Onboarding.validName("bad<script>"))
        assertNull(Onboarding.validName("x".repeat(21)))
    }

    @Test fun languagesUpToThree() {
        var l = listOf<String>()
        l = Onboarding.toggleLanguage(l, "Hindi")
        l = Onboarding.toggleLanguage(l, "Tamil")
        l = Onboarding.toggleLanguage(l, "English")
        assertEquals(3, Onboarding.toggleLanguage(l, "Telugu").size)
        assertEquals(listOf("Hindi", "English"), Onboarding.toggleLanguage(l, "Tamil"))
    }

    @Test fun presenceCarriesAvatarOnlyFromTheBuiltInSet() {
        val st = Person.state("Asha", true, false, "f3", Gender.FEMALE, listOf("Hindi", "English"))
        val p = Person.fromState("id1", st, "x")
        assertEquals("f3", p.avatar)
        assertEquals(Gender.FEMALE, p.gender)
        assertEquals(listOf("Hindi", "English"), p.languages)
        val evil = Person.fromState("id2", mapOf("name" to "X", "av" to "https://example.com/face.jpg", "lang" to "Klingon"), "x")
        assertNull(evil.avatar)
        assertTrue(evil.languages.isEmpty())
        assertTrue(Avatars.belongsTo("f1", Gender.FEMALE))
    }

    @Test fun otpComesFirstWhenSignInIsSetUp() {
        assertEquals(Step.PHONE, Onboarding.next(Profile(), otp = true))
        val p = Profile(phone = "+919999900001")
        assertEquals(Step.CHOOSE_PROFILE, Onboarding.next(p, otp = true))
        val done = Profile(gender = Gender.MALE, name = "Bala", avatar = "m1", languages = listOf("Tamil"), pledged = true)
        assertTrue(Onboarding.done(done))
        assertEquals(Step.PHONE, Onboarding.next(done, otp = true))
        // Back from profile choice never undoes the confirmed number.
        assertEquals("+919999900001", Onboarding.back(Profile(phone = "+919999900001", gender = Gender.MALE), otp = true).phone)
    }

    @Test fun indianMobileNumbers() {
        assertEquals("+919999900001", Onboarding.indianMobile("99999 00001"))
        assertEquals("+919876543210", Onboarding.indianMobile("+91 98765-43210"))
        assertEquals("+919876543210", Onboarding.indianMobile("09876543210"))
        assertNull(Onboarding.indianMobile("12345"))
        assertNull(Onboarding.indianMobile("5876543210"))
    }
}
