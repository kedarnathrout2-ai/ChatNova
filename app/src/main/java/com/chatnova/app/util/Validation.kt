package com.chatnova.app.util

/** Result of checking user input. Invalid carries a message that is safe to show on screen. */
sealed interface ValidationResult<out T> {
    data class Valid<out T>(val value: T) : ValidationResult<T>
    data class Invalid(val message: String) : ValidationResult<Nothing>
}
