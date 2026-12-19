package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneValidationTest {

    @Test
    fun buildsE164NumberFromDialCodeAndNationalPart() {
        assertEquals(
            ValidationResult.Valid("+919876543210"),
            PhoneValidation.validate("91", "9876543210"),
        )
    }

    @Test
    fun ignoresPlusSignAndSpacesInDialCodeAndNumber() {
        assertEquals(
            ValidationResult.Valid("+919876543210"),
            PhoneValidation.validate("+91", "98765 43210"),
        )
    }

    @Test
    fun dropsLeadingTrunkZero() {
        assertEquals(
            ValidationResult.Valid("+9112345678"),
            PhoneValidation.validate("91", "0012345678"),
        )
    }

    @Test
    fun rejectsEmptyDialCode() {
        assertTrue(PhoneValidation.validate("", "9876543210") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsDialCodeLongerThanThreeDigits() {
        assertTrue(PhoneValidation.validate("1234", "9876543210") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsNationalPartShorterThanSix() {
        assertTrue(PhoneValidation.validate("91", "12345") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsNationalPartLongerThanTwelve() {
        assertTrue(PhoneValidation.validate("91", "1234567890123") is ValidationResult.Invalid)
    }

    @Test
    fun acceptsSixDigitNationalPart() {
        assertEquals(
            ValidationResult.Valid("+1415555"),
            PhoneValidation.validate("1", "415555"),
        )
    }

    @Test
    fun acceptsFifteenDigitTotal() {
        assertEquals(
            ValidationResult.Valid("+353123456789012"),
            PhoneValidation.validate("353", "123456789012"),
        )
    }
}
