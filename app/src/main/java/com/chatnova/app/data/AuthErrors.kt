package com.chatnova.app.data

import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException

/**
 * Turns email, password reset and Google sign-in failures into short English messages.
 * Raw SDK text is never shown, because it can contain internal details.
 */
object AuthErrors {

    const val GOOGLE_NOT_SET_UP =
        "Google sign-in is not set up for this app yet. The app owner needs to check the Google sign-in setup in Firebase."

    private const val NETWORK = "No internet connection. Check your connection and try again."
    private const val FALLBACK_EMAIL = "We could not sign you in right now. Please try again."
    private const val FALLBACK_GOOGLE = "We could not sign you in with Google right now. Please try again."
    private const val FALLBACK_RESET = "We could not send the reset link right now. Please try again in a minute."

    /** Message for a failed email sign-in or sign-up. */
    fun forEmail(e: Throwable): String =
        if (e is FirebaseNetworkException) NETWORK else forEmailCode(codeOf(e))

    /** Message for a failed password reset request. */
    fun forReset(e: Throwable): String =
        if (e is FirebaseNetworkException) NETWORK else forResetCode(codeOf(e))

    /** Message for a failed Google sign-in (account picker or Firebase step). */
    fun forGoogle(e: Throwable): String = when {
        e is NoCredentialException ->
            "No Google account was found on this phone. Add one in phone settings, or continue with email."
        e is FirebaseNetworkException -> NETWORK
        e is FirebaseAuthException -> forEmailCode(e.errorCode)
        else -> FALLBACK_GOOGLE
    }

    /** Plain message for a Firebase error code from email sign-in or sign-up. */
    fun forEmailCode(code: String?): String = when (code) {
        "ERROR_INVALID_EMAIL" -> "That email address is not valid. Check it and try again."
        "ERROR_WRONG_PASSWORD",
        "ERROR_INVALID_LOGIN_CREDENTIALS",
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_USER_NOT_FOUND",
        -> "Email or password is not correct. Check both and try again."
        "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with this email already exists. Try signing in instead."
        "ERROR_WEAK_PASSWORD" -> "This password is too weak. Use at least 8 characters with a letter and a number."
        "ERROR_USER_DISABLED" -> "This account has been turned off. Please contact support."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Email sign-in is not turned on for this app yet. The app owner needs to enable it in Firebase."
        "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a while and try again."
        "ERROR_NETWORK_REQUEST_FAILED" -> NETWORK
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "This email already has an account that uses a different sign-in method. Try that method instead."
        else -> FALLBACK_EMAIL
    }

    /** Plain message for a Firebase error code from a password reset request. */
    fun forResetCode(code: String?): String = when (code) {
        "ERROR_INVALID_EMAIL" -> "That email address is not valid. Check it and try again."
        "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a while and try again."
        "ERROR_NETWORK_REQUEST_FAILED" -> NETWORK
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Email sign-in is not turned on for this app yet. The app owner needs to enable it in Firebase."
        else -> FALLBACK_RESET
    }

    private fun codeOf(e: Throwable): String? = (e as? FirebaseAuthException)?.errorCode
}
