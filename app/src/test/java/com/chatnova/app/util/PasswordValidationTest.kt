package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordValidationTest {

    @Test
    fun acceptsLetterAndDigitAtMinimumLength() {
        assertEquals(ValidationResult.Valid("abcdefg1"), PasswordValidation.validate("abcdefg1"))
    }

    @Test
    fun acceptsLongMixedPassword() {
        val password = "Secret-Pass-2026"
        assertEquals(ValidationResult.Valid(password), PasswordValidation.validate(password))
    }

    @Test
    fun rejectsShorterThanEight() {
        assertTrue(PasswordValidation.validate("abc12") is ValidationResult.Invalid)
        assertTrue(PasswordValidation.validate("abcdef1") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsLongerThan128() {
        val tooLong = "a1" + "b".repeat(127)
        assertEquals(129, tooLong.length)
        assertTrue(PasswordValidation.validate(tooLong) is ValidationResult.Invalid)
        assertTrue(PasswordValidation.validate("a1" + "b".repeat(126)) is ValidationResult.Valid)
    }

    @Test
    fun rejectsNoLetter() {
        val message = (PasswordValidation.validate("12345678") as ValidationResult.Invalid).message
        assertEquals("Add at least one letter to the password.", message)
    }

    @Test
    fun rejectsNoDigit() {
        val message = (PasswordValidation.validate("abcdefgh") as ValidationResult.Invalid).message
        assertEquals("Add at least one number to the password.", message)
    }

    @Test
    fun checkNotEmptyOnlyRejectsEmpty() {
        assertTrue(PasswordValidation.checkNotEmpty("") is ValidationResult.Invalid)
        assertEquals(ValidationResult.Valid("x"), PasswordValidation.checkNotEmpty("x"))
    }
}
