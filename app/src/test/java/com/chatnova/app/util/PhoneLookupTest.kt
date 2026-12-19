package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLookupTest {

    @Test
    fun sha256MatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            PhoneLookup.hashFor("abc"),
        )
    }

    @Test
    fun hashIsStableAndDiffersPerNumber() {
        val a = PhoneLookup.hashFor("+919876543210")
        assertEquals(64, a.length)
        assertEquals(a, PhoneLookup.hashFor("+919876543210"))
        assertNotEquals(a, PhoneLookup.hashFor("+919876543211"))
    }

    @Test
    fun typedFullNumberWithPlusIsUsedAsIs() {
        assertEquals(
            ValidationResult.Valid("+919876543210"),
            PhoneLookup.toE164("+91 98765 43210", "1"),
        )
    }

    @Test
    fun nationalNumberGetsDefaultDialCode() {
        assertEquals(
            ValidationResult.Valid("+919876543210"),
            PhoneLookup.toE164("9876543210", "91"),
        )
    }

    @Test
    fun rejectsTooShortOrLeadingZeroInternationalNumbers() {
        assertTrue(PhoneLookup.toE164("+12", "91") is ValidationResult.Invalid)
        assertTrue(PhoneLookup.toE164("+0123456789", "91") is ValidationResult.Invalid)
    }
}
