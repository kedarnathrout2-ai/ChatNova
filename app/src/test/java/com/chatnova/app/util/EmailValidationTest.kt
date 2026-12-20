package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailValidationTest {

    @Test
    fun acceptsTypicalAddressAndLowercasesIt() {
        assertEquals(
            ValidationResult.Valid("name.surname@example.co.in"),
            EmailValidation.validate("  Name.Surname@Example.co.in  "),
        )
    }

    @Test
    fun acceptsPlusAndUnderscoreInLocalPart() {
        assertEquals(
            ValidationResult.Valid("a_b+tag@mail.example.com"),
            EmailValidation.validate("a_b+tag@mail.example.com"),
        )
    }

    @Test
    fun rejectsEmptyAndBlank() {
        assertTrue(EmailValidation.validate("") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("   ") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsMissingAtOrDomain() {
        assertTrue(EmailValidation.validate("nameexample.com") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("name@") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("name@example") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("name@example.c") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsDotProblemsInLocalPart() {
        assertTrue(EmailValidation.validate(".name@example.com") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("name.@example.com") is ValidationResult.Invalid)
        assertTrue(EmailValidation.validate("na..me@example.com") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsSpacesInside() {
        assertTrue(EmailValidation.validate("na me@example.com") is ValidationResult.Invalid)
    }

    @Test
    fun rejectsOverLongAddress() {
        val local = "a".repeat(64)
        val domain = (1..5).joinToString(".") { "d".repeat(50) } + ".com"
        val tooLong = "$local@$domain"
        assertTrue(tooLong.length > 254)
        assertTrue(EmailValidation.validate(tooLong) is ValidationResult.Invalid)
    }

    @Test
    fun invalidMessagesAreReadable() {
        val message = (EmailValidation.validate("bad") as ValidationResult.Invalid).message
        assertEquals("Enter a valid email address, like name@example.com.", message)
    }
}
