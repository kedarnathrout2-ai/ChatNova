package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernameValidationTest {

    @Test
    fun trimsAndLowercasesValidUsername() {
        assertEquals(
            ValidationResult.Valid("alice.smith"),
            UsernameValidation.validate("  Alice.Smith "),
        )
    }

    @Test
    fun allowsUnderscoreDotAndDigitsAfterFirstLetter() {
        assertEquals(
            ValidationResult.Valid("a_b.c9"),
            UsernameValidation.validate("a_b.c9"),
        )
    }

    @Test
    fun acceptsExactlyMinimumLength() {
        assertEquals(ValidationResult.Valid("abc"), UsernameValidation.validate("abc"))
    }

    @Test
    fun acceptsExactlyMaximumLength() {
        val name = "a" + "b".repeat(23)
        assertEquals(ValidationResult.Valid(name), UsernameValidation.validate(name))
    }

    @Test
    fun rejectsTooShort() {
        assertTrue(UsernameValidation.validate("ab") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsTooLong() {
        assertTrue(UsernameValidation.validate("a" + "b".repeat(24)) is ValidationResult.Invalid)
    }

    @Test
    fun rejectsStartingWithDigit() {
        assertTrue(UsernameValidation.validate("1abc") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsStartingWithUnderscore() {
        assertTrue(UsernameValidation.validate("_abc") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsSpacesAndSymbols() {
        assertTrue(UsernameValidation.validate("ab cd") is ValidationResult.Invalid)
        assertTrue(UsernameValidation.validate("ab-cd") is ValidationResult.Invalid)
        assertTrue(UsernameValidation.validate("ab@cd") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsTrailingDot() {
        assertTrue(UsernameValidation.validate("abc.") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsDoubledDot() {
        assertTrue(UsernameValidation.validate("a..b") is ValidationResult.Invalid)
    }
}
