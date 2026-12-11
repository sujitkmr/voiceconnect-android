package com.voiceconnect.core

import com.voiceconnect.core.domain.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ValidatorsTest {
    @Test fun `normalises pasted numbers`() {
        assertEquals("9876543210", Validators.normaliseIndianMobile("+91 98765-43210"))
        assertEquals("9876543210", Validators.normaliseIndianMobile("09876543210"))
    }

    @Test fun `mobile rules`() {
        assertNull(Validators.mobileError("9876543210"))
        assertNotNull(Validators.mobileError("5876543210"))
        assertNotNull(Validators.mobileError("98765"))
        assertNotNull(Validators.mobileError(""))
    }

    @Test fun `email rules`() {
        assertNull(Validators.emailError("priya@example.com"))
        assertNotNull(Validators.emailError("priya@"))
    }

    @Test fun `otp is six digits`() {
        assertNull(Validators.otpError("123456"))
        assertNotNull(Validators.otpError("12345"))
        assertNotNull(Validators.otpError("12a456"))
    }

    @Test fun `names allow Indic letters`() {
        assertNull(Validators.nameError("Priya Sharma"))
        assertNull(Validators.nameError("प्रिया"))
        assertNotNull(Validators.nameError("P"))
        assertNotNull(Validators.nameError("Priya123"))
    }

    @Test fun `mask hides the middle digits`() =
        assertEquals("+91 98••• ••210", Validators.maskMobile("9876543210"))
}
