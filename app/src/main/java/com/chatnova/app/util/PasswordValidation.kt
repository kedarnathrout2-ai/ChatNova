package com.chatnova.app.util

/** Password rules. Pure Kotlin, no Android calls. */
object PasswordValidation {

    const val MIN_LENGTH = 8
    const val MAX_LENGTH = 128

    /** Rules for a new password: 8 to 128 characters, with at least one letter and one number. */
    fun validate(password: String): ValidationResult<String> = when {
        password.length < MIN_LENGTH ->
            ValidationResult.Invalid("Use at least 8 characters for the password.")
        password.length > MAX_LENGTH ->
            ValidationResult.Invalid("Keep the password to 128 characters or fewer.")
        password.none { it.isLetter() } ->
            ValidationResult.Invalid("Add at least one letter to the password.")
        password.none { it.isDigit() } ->
            ValidationResult.Invalid("Add at least one number to the password.")
        else -> ValidationResult.Valid(password)
    }

    /** Sign-in only checks that a password was typed, because older accounts may use an older rule. */
    fun checkNotEmpty(password: String): ValidationResult<String> =
        if (password.isEmpty()) {
            ValidationResult.Invalid("Enter your password.")
        } else {
            ValidationResult.Valid(password)
        }
}
