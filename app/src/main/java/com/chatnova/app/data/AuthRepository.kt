package com.chatnova.app.data

import android.app.Activity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/** Events from Firebase Phone Authentication. Only real SDK callbacks produce these. */
sealed interface PhoneEvent {
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken,
    ) : PhoneEvent

    data class AutoVerified(val credential: PhoneAuthCredential) : PhoneEvent
    data class Failed(val message: String) : PhoneEvent
}

class AuthRepository(private val auth: FirebaseAuth) {

    val currentUid: String?
        get() = auth.currentUser?.uid

    fun currentPhone(): String? = auth.currentUser?.phoneNumber

    fun currentEmail(): String? = auth.currentUser?.email

    /** True when the account signed up with email and password but has not confirmed the address yet. */
    fun emailVerificationPending(): Boolean {
        val user = auth.currentUser ?: return false
        val usesPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        return usesPassword && !user.isEmailVerified
    }

    /** Emits the current user (or null) every time sign-in state changes. Survives app restarts. */
    fun observeUser(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Asks Firebase to send an SMS code to [e164] (for example "+919876543210").
     * The flow stays open until the caller cancels it.
     */
    fun requestCode(
        activity: Activity,
        e164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
    ): Flow<PhoneEvent> = callbackFlow {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                trySend(PhoneEvent.AutoVerified(credential))
            }

            override fun onVerificationFailed(e: FirebaseException) {
                trySend(PhoneEvent.Failed(PhoneAuthErrors.forSend(e)))
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                trySend(PhoneEvent.CodeSent(verificationId, token))
            }
        }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(e164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
        awaitClose()
    }

    suspend fun signInWithCode(verificationId: String, code: String): Outcome = guarded(PhoneAuthErrors::forVerify) {
        auth.signInWithCredential(PhoneAuthProvider.getCredential(verificationId, code)).await()
    }

    suspend fun signInAutomatically(credential: PhoneAuthCredential): Outcome = guarded(PhoneAuthErrors::forVerify) {
        auth.signInWithCredential(credential).await()
    }

    suspend fun signUpWithEmail(email: String, password: String): Outcome = guarded(AuthErrors::forEmail) {
        auth.createUserWithEmailAndPassword(email, password).await()
        // The confirmation email is sent on a best-effort basis. The verify screen can send it again.
        auth.currentUser?.let { user -> runCatching { user.sendEmailVerification().await() } }
    }

    suspend fun signInWithEmail(email: String, password: String): Outcome = guarded(AuthErrors::forEmail) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    /** Sends a reset link. An unknown address still counts as sent, so the app does not reveal which emails have accounts. */
    suspend fun sendPasswordReset(email: String): Outcome = try {
        auth.sendPasswordResetEmail(email).await()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val code = (e as? FirebaseAuthException)?.errorCode
        if (code == "ERROR_USER_NOT_FOUND") Outcome.Ok else Outcome.Error(AuthErrors.forReset(e))
    }

    suspend fun resendVerification(): Outcome = guarded(AuthErrors::forEmail) {
        auth.currentUser?.sendEmailVerification()?.await()
    }

    /** Reloads the account from Firebase and reports whether the email address is now confirmed. */
    suspend fun isEmailVerifiedNow(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.reload().await()
            auth.currentUser?.isEmailVerified == true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    suspend fun signInWithGoogleToken(idToken: String): Outcome = guarded(AuthErrors::forGoogle) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    fun signOut() {
        auth.signOut()
    }

    private suspend fun guarded(messageFor: (Throwable) -> String, block: suspend () -> Unit): Outcome = try {
        block()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(messageFor(e))
    }
}
