package com.chatnova.app.ui.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatnova.app.data.MyAccount
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.friendlyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Loading : SessionState
    data object NotConfigured : SessionState
    data object SignedOut : SessionState
    data object NeedsProfile : SessionState
    /** Signed in with email and password, but the address is not confirmed yet. */
    data class NeedsVerification(val email: String?) : SessionState
    data class Ready(val account: MyAccount) : SessionState
    data class LoadFailed(val message: String) : SessionState
}

/**
 * Decides what the app shows: sign-in, profile setup, or the main app.
 * Nothing past sign-in is reachable unless Firebase reports a signed-in user.
 */
class RootViewModel(private val repos: Repositories?) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(
        if (repos == null) SessionState.NotConfigured else SessionState.Loading,
    )
    val state: StateFlow<SessionState> = _state.asStateFlow()

    init {
        if (repos != null) {
            viewModelScope.launch {
                repos.auth.observeUser().collectLatest { user ->
                    // Keep the main app on screen while it is already showing.
                    if (_state.value !is SessionState.Ready) _state.value = SessionState.Loading
                    _state.value = resolve(repos, user?.uid)
                }
            }
        }
    }

    /** Re-reads the profile after it is saved. Does not show the loading screen. */
    fun refresh() {
        val r = repos ?: return
        viewModelScope.launch {
            _state.value = resolve(r, r.auth.currentUid)
        }
    }

    /** Never throws: any failure while reading the session becomes a plain message, not a crash. */
    private suspend fun resolve(r: Repositories, uid: String?): SessionState {
        if (uid == null) return SessionState.SignedOut
        return try {
            if (r.auth.emailVerificationPending()) {
                SessionState.NeedsVerification(r.auth.currentEmail())
            } else {
                val account = r.users.getMyAccount(uid)
                if (account == null) SessionState.NeedsProfile else SessionState.Ready(account)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SessionState.LoadFailed(friendlyError(e))
        }
    }
}
