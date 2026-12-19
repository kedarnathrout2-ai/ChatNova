package com.chatnova.app.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException

/**
 * Turns Firebase phone sign-in failures into short English messages for the member.
 * Raw SDK text is never shown, because it can contain internal details.
 */
object PhoneAuthErrors {

    private const val FALLBACK_SEND = "We could not send the code right now. Please try again in a minute."
    private const val FALLBACK_VERIFY = "We could not sign you in right now. Please try again."

    /** Message for a failure while asking Firebase to send the SMS code. */
    fun forSend(e: Throwable): String = messageFor(e, FALLBACK_SEND)

    /** Message for a failure while checking the code or signing in. */
    fun forVerify(e: Throwable): String = messageFor(e, FALLBACK_VERIFY)

    private fun messageFor(e: Throwable, fallback: String): String {
        if (e is FirebaseNetworkException) {
            return "No internet connection. Check your connection and try again."
        }
        // Firebase reports a missing project setup for this app as CONFIGURATION_NOT_FOUND inside the message text.
        if (e.message.orEmpty().contains("CONFIGURATION_NOT_FOUND")) {
            return "Phone sign-in is not set up for this app yet. The app owner needs to check the sign-in setup in Firebase."
        }
        val code = (e as? FirebaseAuthException)?.errorCode
        return when (code) {
            "ERROR_INVALID_VERIFICATION_CODE" -> "That code is not correct. Check the 6 digits and try again."
            "ERROR_SESSION_EXPIRED" -> "This code has expired. Please request a new code."
            "ERROR_INVALID_PHONE_NUMBER" -> "This phone number is not valid. Check it and try again."
            "ERROR_USER_DISABLED" -> "This account has been turned off. Please contact support."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Phone sign-in is not turned on for this app yet. The app owner needs to enable it in Firebase."
            "ERROR_APP_NOT_AUTHORIZED", "ERROR_INVALID_APP_CREDENTIAL", "ERROR_MISSING_CLIENT_IDENTIFIER" ->
                "This app build is not set up for phone sign-in yet. The app owner needs to add the app's fingerprint in Firebase."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a while and try again."
            "ERROR_QUOTA_EXCEEDED" -> "The daily limit for SMS codes has been reached. Please try again later."
            "ERROR_BILLING_NOT_ENABLED" ->
                "SMS codes to this number need a paid Firebase plan. The app owner decides on this."
            "ERROR_NETWORK_REQUEST_FAILED" -> "No internet connection. Check your connection and try again."
            else -> fallback
        }
    }
}
