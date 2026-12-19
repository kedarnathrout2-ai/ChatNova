package com.chatnova.app.ui.auth

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatnova.app.data.Country
import com.chatnova.app.data.Countries
import com.chatnova.app.data.Outcome
import com.chatnova.app.data.PhoneEvent
import com.chatnova.app.data.Repositories
import com.chatnova.app.util.PhoneValidation
import com.chatnova.app.util.ValidationResult
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthStep { PHONE, CODE }

data class AuthUiState(
    val step: AuthStep = AuthStep.PHONE,
    val country: Country = Countries.default,
    val nationalInput: String = "",
    val codeInput: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val resendSecondsLeft: Int = 0,
) {
    /** True only when the typed number is complete and valid, so "Send code" can be pressed. */
    val canSendCode: Boolean
        get() = PhoneValidation.validate(country.dialCode, nationalInput) is ValidationResult.Valid<*>

    /** Hint under the number box while the number is incomplete. Null when the number is valid. */
    val numberHint: String?
        get() = PhoneValidation.hint(country.dialCode, nationalInput)
}

/** Drives the phone sign-in. Codes and results come only from Firebase Phone Auth callbacks. */
class AuthViewModel(private val repos: Repositories) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var requestJob: Job? = null
    private var cooldownJob: Job? = null

    fun onCountryChange(country: Country) {
        _state.update {
            it.copy(
                country = country,
                nationalInput = PhoneValidation.cleanNationalInput(country.dialCode, it.nationalInput),
                error = null,
            )
        }
    }

    fun onNationalChange(value: String) {
        _state.update {
            it.copy(nationalInput = PhoneValidation.cleanNationalInput(it.country.dialCode, value), error = null)
        }
    }

    fun onCodeChange(value: String) {
        _state.update { it.copy(codeInput = value.filter { c -> c.isDigit() }.take(6), error = null) }
    }

    fun sendCode(activity: Activity) {
        if (_state.value.busy) return
        val current = _state.value
        val result = PhoneValidation.validate(current.country.dialCode, current.nationalInput)
        if (result is ValidationResult.Invalid) {
            _state.update { it.copy(error = result.message) }
            return
        }
        val e164 = (result as ValidationResult.Valid<String>).value
        requestCode(activity, e164, resendToken)
    }

    fun resendCode(activity: Activity) {
        if (_state.value.busy || _state.value.resendSecondsLeft > 0) return
        val checked = PhoneValidation.validate(
            _state.value.country.dialCode,
            _state.value.nationalInput,
        )
        val e164 = (checked as? ValidationResult.Valid<String>)?.value ?: return
        requestCode(activity, e164, resendToken)
    }

    fun backToPhone() {
        requestJob?.cancel()
        cooldownJob?.cancel()
        verificationId = null
        resendToken = null
        _state.update {
            it.copy(step = AuthStep.PHONE, codeInput = "", busy = false, error = null, info = null, resendSecondsLeft = 0)
        }
    }

    fun verifyCode() {
        if (_state.value.busy) return
        val id = verificationId
        val code = _state.value.codeInput
        if (id == null) {
            _state.update { it.copy(error = "Please request a code first.") }
            return
        }
        if (code.length != 6) {
            _state.update { it.copy(error = "Enter the 6-digit code.") }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val outcome = repos.auth.signInWithCode(id, code)
            handleOutcome(outcome)
        }
    }

    private fun requestCode(activity: Activity, e164: String, token: PhoneAuthProvider.ForceResendingToken?) {
        requestJob?.cancel()
        _state.update { it.copy(busy = true, error = null, info = null) }
        requestJob = viewModelScope.launch {
            repos.auth.requestCode(activity, e164, token).collect { event ->
                when (event) {
                    is PhoneEvent.CodeSent -> {
                        verificationId = event.verificationId
                        resendToken = event.resendToken
                        _state.update {
                            it.copy(
                                step = AuthStep.CODE,
                                busy = false,
                                codeInput = "",
                                info = "We sent a 6-digit code by SMS to +${it.country.dialCode} ${it.nationalInput}.",
                            )
                        }
                        startCooldown()
                    }
                    is PhoneEvent.AutoVerified -> {
                        val outcome = repos.auth.signInAutomatically(event.credential)
                        handleOutcome(outcome)
                    }
                    is PhoneEvent.Failed -> {
                        _state.update { it.copy(busy = false, error = event.message) }
                    }
                }
            }
        }
    }

    private fun handleOutcome(outcome: Outcome) {
        when (outcome) {
            Outcome.Ok -> _state.update { it.copy(busy = false) }
            is Outcome.Error -> _state.update { it.copy(busy = false, error = outcome.message, codeInput = "") }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (left in RESEND_WAIT_SECONDS downTo 1) {
                _state.update { it.copy(resendSecondsLeft = left) }
                delay(1_000L)
            }
            _state.update { it.copy(resendSecondsLeft = 0) }
        }
    }

    private companion object {
        const val RESEND_WAIT_SECONDS = 30
    }
}
