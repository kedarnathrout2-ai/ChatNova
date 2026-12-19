package com.chatnova.app.util

object PhoneValidation {
    private const val MIN_NATIONAL = 6
    private const val MAX_NATIONAL = 12
    private const val MAX_DIAL = 3
    private const val MAX_TOTAL = 15

    /**
     * Builds an E.164 number ("+<country code><national number>").
     * A leading trunk zero in the national part is dropped (e.g. "098765..." becomes "98765...").
     */
    fun validate(dialCode: String, nationalInput: String): ValidationResult<String> {
        val dial = dialCode.filter { it.isDigit() }
        if (dial.isEmpty() || dial.length > MAX_DIAL) {
            return ValidationResult.Invalid("Country code chuniye")
        }
        val national = nationalInput.filter { it.isDigit() }.trimStart('0')
        if (national.length !in MIN_NATIONAL..MAX_NATIONAL) {
            return ValidationResult.Invalid("Mobile number $MIN_NATIONAL se $MAX_NATIONAL digit ka hona chahiye")
        }
        if (dial.length + national.length > MAX_TOTAL) {
            return ValidationResult.Invalid("Number bahut lamba hai")
        }
        return ValidationResult.Valid("+$dial$national")
    }
}
