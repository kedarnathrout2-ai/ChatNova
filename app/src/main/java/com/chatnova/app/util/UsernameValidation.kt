package com.chatnova.app.util

object UsernameValidation {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 24
    private val allowed = Regex("^[a-z][a-z0-9_.]*$")

    /** Trims and lowercases, then checks the rules. The valid value is what gets stored. */
    fun validate(raw: String): ValidationResult<String> {
        val username = raw.trim().lowercase()
        return when {
            username.length < MIN_LENGTH -> ValidationResult.Invalid("Username kam se kam $MIN_LENGTH characters ka hona chahiye")
            username.length > MAX_LENGTH -> ValidationResult.Invalid("Username $MAX_LENGTH characters se zyada nahi ho sakta")
            !allowed.matches(username) -> ValidationResult.Invalid("Username letter se shuru ho, aur sirf a-z, 0-9, _ aur . use kare")
            username.endsWith('.') -> ValidationResult.Invalid("Username dot se khatam nahi ho sakta")
            username.contains("..") -> ValidationResult.Invalid("Username mein do dot ek saath nahi ho sakte")
            else -> ValidationResult.Valid(username)
        }
    }
}
