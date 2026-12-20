package com.chatnova.app.util

object UsernameValidation {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 24
    private val allowed = Regex("^[a-z][a-z0-9_.]*$")

    /** Trims and lowercases, then checks the rules. The valid value is what gets stored. */
    fun validate(raw: String): ValidationResult<String> {
        val username = raw.trim().lowercase()
        return when {
            username.length < MIN_LENGTH -> ValidationResult.Invalid("Username must be at least $MIN_LENGTH characters long")
            username.length > MAX_LENGTH -> ValidationResult.Invalid("Username can be at most $MAX_LENGTH characters long")
            !allowed.matches(username) -> ValidationResult.Invalid("Username must start with a letter and use only a-z, 0-9, _ and .")
            username.endsWith('.') -> ValidationResult.Invalid("Username cannot end with a dot")
            username.contains("..") -> ValidationResult.Invalid("Username cannot have two dots in a row")
            else -> ValidationResult.Valid(username)
        }
    }
}
