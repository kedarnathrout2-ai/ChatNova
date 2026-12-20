package com.chatnova.app.util

/** Checks an email address typed on the sign-in screen. Pure Kotlin, no Android calls. */
object EmailValidation {

    private const val MAX_LENGTH = 254
    private val pattern = Regex(
        "[A-Za-z0-9._%+\\-]+@[A-Za-z0-9](?:[A-Za-z0-9\\-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9\\-]*[A-Za-z0-9])?)*\\.[A-Za-z]{2,}",
    )

    /** Returns the trimmed, lower-case address when it looks valid. */
    fun validate(input: String): ValidationResult<String> {
        val email = input.trim().lowercase()
        if (email.isEmpty()) return ValidationResult.Invalid("Enter your email address.")
        if (email.length > MAX_LENGTH) return ValidationResult.Invalid("That email address is too long.")
        if (!pattern.matches(email)) {
            return ValidationResult.Invalid("Enter a valid email address, like name@example.com.")
        }
        val localPart = email.substringBefore('@')
        if (localPart.startsWith('.') || localPart.endsWith('.') || localPart.contains("..")) {
            return ValidationResult.Invalid("Enter a valid email address, like name@example.com.")
        }
        return ValidationResult.Valid(email)
    }
}
