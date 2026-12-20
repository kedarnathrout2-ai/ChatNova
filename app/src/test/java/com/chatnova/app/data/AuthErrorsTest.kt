package com.chatnova.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthErrorsTest {

    @Test
    fun wrongCredentialsShowOneFriendlyMessage() {
        val expected = "Email or password is not correct. Check both and try again."
        assertEquals(expected, AuthErrors.forEmailCode("ERROR_WRONG_PASSWORD"))
        assertEquals(expected, AuthErrors.forEmailCode("ERROR_INVALID_LOGIN_CREDENTIALS"))
        assertEquals(expected, AuthErrors.forEmailCode("ERROR_USER_NOT_FOUND"))
    }

    @Test
    fun duplicateEmailSuggestsSignIn() {
        assertEquals(
            "An account with this email already exists. Try signing in instead.",
            AuthErrors.forEmailCode("ERROR_EMAIL_ALREADY_IN_USE"),
        )
    }

    @Test
    fun notEnabledShowsSetupHintWithoutRawText() {
        val message = AuthErrors.forEmailCode("ERROR_OPERATION_NOT_ALLOWED")
        assertTrue(message.contains("not turned on"))
        assertFalse(message.contains("ERROR_"))
    }

    @Test
    fun unknownCodeUsesFallbackWithoutRawCode() {
        val message = AuthErrors.forEmailCode("SOMETHING_NEW")
        assertEquals("We could not sign you in right now. Please try again.", message)
        assertFalse(message.contains("SOMETHING_NEW"))
        assertEquals(
            "We could not sign you in right now. Please try again.",
            AuthErrors.forEmailCode(null),
        )
    }

    @Test
    fun invalidAndWeakPasswordMessagesAreSpecific() {
        assertTrue(AuthErrors.forEmailCode("ERROR_INVALID_EMAIL").startsWith("That email address is not valid"))
        assertTrue(AuthErrors.forEmailCode("ERROR_WEAK_PASSWORD").startsWith("This password is too weak"))
    }

    @Test
    fun tooManyAttemptsAsksToWait() {
        assertTrue(AuthErrors.forEmailCode("ERROR_TOO_MANY_REQUESTS").contains("wait"))
        assertTrue(AuthErrors.forResetCode("ERROR_TOO_MANY_REQUESTS").contains("wait"))
    }

    @Test
    fun resetUsesOwnFallbackAndMessages() {
        assertEquals(
            "We could not send the reset link right now. Please try again in a minute.",
            AuthErrors.forResetCode("ERROR_UNKNOWN"),
        )
        assertTrue(AuthErrors.forResetCode("ERROR_INVALID_EMAIL").startsWith("That email address is not valid"))
    }

    @Test
    fun googleSetupMessageIsPlain() {
        assertTrue(AuthErrors.GOOGLE_NOT_SET_UP.startsWith("Google sign-in is not set up"))
    }
}
