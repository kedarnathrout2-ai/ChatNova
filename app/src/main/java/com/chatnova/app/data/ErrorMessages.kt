package com.chatnova.app.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseTooManyRequestsException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException

/**
 * Turns any error into a short line that is safe to show. Raw error text and
 * anything from error links never reach the screen.
 */
fun friendlyError(e: Throwable): String = when (e) {
    is FirebaseAuthInvalidCredentialsException -> "Code galat hai. Dobara check karein."
    is FirebaseTooManyRequestsException -> "Bahut zyada koshish ho gayi. Thodi der baad try karein."
    is FirebaseNetworkException -> "Internet connection check karein aur dobara try karein."
    is FirebaseAuthInvalidUserException -> "Ye account ab available nahi hai."
    is FirebaseFirestoreException -> when (e.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Aapko ye karne ki permission nahi hai."
        FirebaseFirestoreException.Code.UNAVAILABLE -> "Server se connect nahi ho paya. Internet check karein."
        else -> "Data save ya load nahi ho paya. Dobara try karein."
    }
    is StorageException -> when (e.errorCode) {
        StorageException.ERROR_NOT_AUTHORIZED -> "Aapko ye file bhejne ki permission nahi hai."
        StorageException.ERROR_QUOTA_EXCEEDED -> "Storage ki limit poori ho gayi hai. Baad mein try karein."
        StorageException.ERROR_RETRY_LIMIT_EXCEEDED, StorageException.ERROR_NOT_AUTHENTICATED ->
            "File upload nahi ho paya. Internet check karein aur dobara try karein."
        else -> "File upload nahi ho paya. Dobara try karein."
    }
    is IllegalArgumentException -> "Ye file bheji nahi ja sakti. Size ya type check karein."
    else -> "Kuch gadbad ho gayi. Thodi der baad dobara try karein."
}
