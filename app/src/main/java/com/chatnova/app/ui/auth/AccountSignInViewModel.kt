package com.chatnova.app.ui.auth

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.chatnova.app.data.AuthErrors
import com.chatnova.app.data.GoogleSignIn
import com.chatnova.app.data.Outcome
import com.chatnova.app.data.Repositories
import com.chatnova.app.util.EmailValidation
import com.chatnova.app.util.PasswordValidation
import com.chatnova.app.util.ValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EmailMode { SIGN_IN, SIGN_UP, RESET }

data class AccountSignInState(
    val mode: EmailMode = EmailMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val info: String? = null,
)

/** Drives Google sign-in and email/password sign-in, sign-up and password reset. */
class AccountSignInViewModel(private val repos: Repositories) : ViewModel() {

    private val _state = MutableStateFlow(AccountSignInState())
    val state: StateFlow<AccountSignInState> = _state.asStateFlow()

    fun onEmailChange(value: String) {
        _state.update { it.copy(email = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, error = null) }
    }

    fun setMode(mode: EmailMode) {
        _state.update {
            it.copy(
                mode = mode,
                password = if (mode == EmailMode.RESET) "" else it.password,
                error = null,
                info = null,
            )
        }
    }

    fun submitEmail() {
        val current = _state.value
        if (current.busy) return

        val emailCheck = EmailValidation.validate(current.email)
        if (emailCheck is ValidationResult.Invalid) {
            _state.update { it.copy(error = emailCheck.message) }
            return
        }
        val email = (emailCheck as ValidationResult.Valid<String>).value

        val passwordCheck = when (current.mode) {
            EmailMode.SIGN_UP -> PasswordValidation.validate(current.password)
            EmailMode.SIGN_IN -> PasswordValidation.checkNotEmpty(current.password)
            EmailMode.RESET -> null
        }
        if (passwordCheck is ValidationResult.Invalid) {
            _state.update { it.copy(error = passwordCheck.message) }
            return
        }

        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val outcome = when (current.mode) {
                EmailMode.SIGN_IN -> repos.auth.signInWithEmail(email, current.password)
                EmailMode.SIGN_UP -> repos.auth.signUpWithEmail(email, current.password)
                EmailMode.RESET -> repos.auth.sendPasswordReset(email)
            }
            _state.update { st ->
                when (outcome) {
                    Outcome.Ok -> if (current.mode == EmailMode.RESET) {
                        st.copy(
                            busy = false,
                            info = "If an account exists for $email, we sent a link to reset the password. Check your inbox and spam folder.",
                        )
                    } else {
                        st.copy(busy = false)
                    }
                    is Outcome.Error -> st.copy(busy = false, error = outcome.message)
                }
            }
        }
    }

    fun signInWithGoogle(activity: Activity) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val clientId = GoogleSignIn.webClientId(activity)
            if (clientId == null) {
                _state.update { it.copy(busy = false, error = AuthErrors.GOOGLE_NOT_SET_UP) }
                return@launch
            }
            try {
                val idToken = GoogleSignIn.fetchIdToken(activity, clientId)
                when (val outcome = repos.auth.signInWithGoogleToken(idToken)) {
                    Outcome.Ok -> _state.update { it.copy(busy = false) }
                    is Outcome.Error -> _state.update { it.copy(busy = false, error = outcome.message) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                // The member closed the account picker. Nothing to show.
                _state.update { it.copy(busy = false) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = AuthErrors.forGoogle(e)) }
            }
        }
    }
}
