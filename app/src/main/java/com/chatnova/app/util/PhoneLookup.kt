package com.chatnova.app.util

import java.security.MessageDigest

/**
 * Phone search helpers. A phone number is never shown to other users. Search stores only
 * sha256 of the E.164 number, and only for users who opt in.
 * Note: a hash of a phone number can be guessed by trying numbers, so this is not strong privacy.
 */
object PhoneLookup {
    private const val MIN_INTERNATIONAL = 8
    private const val MAX_INTERNATIONAL = 15

    /** Lowercase hex sha256 of an E.164 number such as "+919876543210". */
    fun hashFor(e164: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(e164.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Turns what the user typed into an E.164 number. A typed "+" means the full number is given.
     * Otherwise the default country code is added to the national part.
     */
    fun toE164(raw: String, defaultDialCode: String): ValidationResult<String> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("+")) {
            val digits = trimmed.filter { it.isDigit() }
            if (digits.length !in MIN_INTERNATIONAL..MAX_INTERNATIONAL || digits.startsWith("0")) {
                return ValidationResult.Invalid("Enter the full number, with the country code")
            }
            return ValidationResult.Valid("+$digits")
        }
        return PhoneValidation.validate(defaultDialCode, trimmed)
    }
}
