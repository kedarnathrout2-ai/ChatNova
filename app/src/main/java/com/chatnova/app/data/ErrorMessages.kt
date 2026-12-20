package com.chatnova.app.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException

/**
 * Turns any error into a short line that is safe to show. Raw error text and
 * anything from error links never reach the screen.
 */
fun friendlyError(e: Throwable): String = when (e) {
    is FirebaseAuthInvalidCredentialsException -> "That code is wrong. Check it and try again."
    is FirebaseTooManyRequestsException -> "Too many attempts. Try again later."
    is FirebaseNetworkException -> "Check your internet connection and try again."
    is FirebaseAuthInvalidUserException -> "This account is no longer available."
    is FirebaseFirestoreException -> when (e.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "You do not have permission to do this."
        FirebaseFirestoreException.Code.UNAVAILABLE -> "Could not connect to the server. Check your internet connection."
        else -> "Could not save or load the data. Try again."
    }
    is StorageException -> when (e.errorCode) {
        StorageException.ERROR_NOT_AUTHORIZED -> "You do not have permission to send this file."
        StorageException.ERROR_QUOTA_EXCEEDED -> "Storage limit reached. Try again later."
        StorageException.ERROR_RETRY_LIMIT_EXCEEDED, StorageException.ERROR_NOT_AUTHENTICATED ->
            "The file could not be uploaded. Check your internet connection and try again."
        else -> "The file could not be uploaded. Try again."
    }
    is IllegalArgumentException -> "This file cannot be sent. Check its size or type."
    else -> "Something went wrong. Try again in a little while."
}
