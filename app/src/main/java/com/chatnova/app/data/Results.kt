package com.chatnova.app.data

sealed interface Outcome {
    data object Ok : Outcome
    data class Error(val message: String) : Outcome
}

sealed interface SaveResult {
    data object Saved : SaveResult
    data object UsernameTaken : SaveResult
    data class Failed(val message: String) : SaveResult
}
