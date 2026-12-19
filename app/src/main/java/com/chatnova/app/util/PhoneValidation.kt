package com.chatnova.app.util

object PhoneValidation {
    private const val MIN_NATIONAL = 6
    private const val MAX_NATIONAL = 12
    private const val MAX_DIAL = 3
    private const val MAX_TOTAL = 15
    private const val INDIA_DIAL = "91"
    private const val INDIA_NATIONAL_LENGTH = 10

    /** Longest national number the number box accepts for this country code: 10 for India, 12 otherwise. */
    fun maxInputLength(dialCode: String): Int {
        return if (dialCode.filter { it.isDigit() } == INDIA_DIAL) INDIA_NATIONAL_LENGTH else MAX_NATIONAL
    }

    /**
     * Cleans what is typed or pasted in the number box: digits only, never longer than the country allows.
     * A pasted number with the country code ("+91 98765 43210") loses the country code, and a leading
     * trunk zero is dropped when the text is too long.
     */
    fun cleanNationalInput(dialCode: String, raw: String): String {
        val dial = dialCode.filter { it.isDigit() }
        val limit = maxInputLength(dial)
        var digits = raw.filter { it.isDigit() }
        val typedWithCountryCode = raw.trimStart().startsWith("+") || digits.length >= limit + dial.length
        if (dial.isNotEmpty() && typedWithCountryCode && digits.startsWith(dial)) {
            digits = digits.substring(dial.length)
        }
        if (digits.length > limit && digits.startsWith("0")) {
            digits = digits.substring(1)
        }
        return digits.take(limit)
    }

    /**
     * Plain-English hint for the number box while the number is incomplete or wrong.
     * Returns null when the number is valid, so the Send button can be used.
     */
    fun hint(dialCode: String, nationalInput: String): String? {
        if (validate(dialCode, nationalInput) is ValidationResult.Valid<*>) return null
        val dial = dialCode.filter { it.isDigit() }
        val national = nationalInput.filter { it.isDigit() }.trimStart('0')
        return when {
            dial == INDIA_DIAL && national.length < INDIA_NATIONAL_LENGTH -> "Enter 10 digit mobile number"
            dial == INDIA_DIAL -> "Indian mobile numbers start with 6, 7, 8 or 9."
            else -> "Enter a mobile number with $MIN_NATIONAL to $MAX_NATIONAL digits."
        }
    }

    /**
     * Builds an E.164 number ("+<country code><national number>"), for example "+919876543210".
     * A leading trunk zero is dropped ("098765..." becomes "98765..."), and for India a typed
     * "91" country code in front of the 10-digit number is dropped too ("9198765..." becomes "98765...").
     */
    fun validate(dialCode: String, nationalInput: String): ValidationResult<String> {
        val dial = dialCode.filter { it.isDigit() }
        if (dial.isEmpty() || dial.length > MAX_DIAL) {
            return ValidationResult.Invalid("Please choose a country code.")
        }
        var national = nationalInput.filter { it.isDigit() }.trimStart('0')
        if (dial == INDIA_DIAL && national.length == INDIA_NATIONAL_LENGTH + INDIA_DIAL.length &&
            national.startsWith(INDIA_DIAL)
        ) {
            national = national.substring(INDIA_DIAL.length)
        }
        if (dial == INDIA_DIAL) {
            if (national.length != INDIA_NATIONAL_LENGTH) {
                return ValidationResult.Invalid("Indian mobile numbers have 10 digits after +91.")
            }
            if (national.first() !in '6'..'9') {
                return ValidationResult.Invalid("Indian mobile numbers start with 6, 7, 8 or 9.")
            }
        }
        if (national.length !in MIN_NATIONAL..MAX_NATIONAL) {
            return ValidationResult.Invalid("Enter a mobile number with $MIN_NATIONAL to $MAX_NATIONAL digits.")
        }
        if (dial.length + national.length > MAX_TOTAL) {
            return ValidationResult.Invalid("This number is too long.")
        }
        return ValidationResult.Valid("+$dial$national")
    }
}
