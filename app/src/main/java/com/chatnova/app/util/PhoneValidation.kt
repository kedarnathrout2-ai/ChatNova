package com.chatnova.app.util

object PhoneValidation {
    private const val MIN_NATIONAL = 6
    private const val MAX_NATIONAL = 12
    private const val MAX_DIAL = 3
    private const val MAX_TOTAL = 15
    private const val INDIA_DIAL = "91"
    private const val INDIA_NATIONAL_LENGTH = 10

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
