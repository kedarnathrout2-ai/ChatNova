package com.chatnova.app.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.FriendAction
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.FriendRules
import com.chatnova.app.data.RelationState
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.UserRepository
import com.chatnova.app.data.friendlyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class PersonUiState(
    val loading: Boolean = true,
    val profile: UserProfile? = null,
    val relation: RelationState = RelationState.NONE,
    val busy: Boolean = false,
    val notice: String? = null,
    val error: String? = null,
)

/** One person's profile, with the buttons that fit my relation with them. */
class PersonViewModel(
    private val friendRepo: FriendRepository,
    private val users: UserRepository,
    private val selfUid: String,
    private val peerUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(PersonUiState())
    val state: StateFlow<PersonUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val profile = users.getPublicProfile(peerUid)
                _state.update { it.copy(loading = false, profile = profile) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
        viewModelScope.launch {
            friendRepo.observeRelation(selfUid, peerUid)
                .catch { /* Keep the last known relation. Buttons stay as they were. */ }
                .collect { relation -> _state.update { it.copy(relation = relation) } }
        }
    }

    /** Runs one relation action. Only actions allowed from the current state run. */
    fun perform(action: FriendAction) {
        val current = _state.value
        if (current.busy || FriendRules.next(current.relation, action) == null) return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                when (action) {
                    FriendAction.SEND_REQUEST -> friendRepo.sendRequest(selfUid, peerUid)
                    FriendAction.CANCEL_REQUEST -> friendRepo.cancelRequest(selfUid, peerUid)
                    FriendAction.ACCEPT -> friendRepo.acceptRequest(selfUid, peerUid)
                    FriendAction.REJECT -> friendRepo.rejectRequest(selfUid, peerUid)
                    FriendAction.REMOVE -> friendRepo.removeFriend(selfUid, peerUid)
                    FriendAction.BLOCK -> friendRepo.block(selfUid, peerUid)
                    FriendAction.UNBLOCK -> friendRepo.unblock(selfUid, peerUid)
                }
                _state.update { it.copy(busy = false, notice = doneText(action)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = friendlyError(e)) }
            }
        }
    }

    /** Files a report. The reason code comes from a fixed list in the screen. */
    fun report(reasonCode: String, details: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                friendRepo.report(selfUid, peerUid, reasonCode, details)
                _state.update { it.copy(busy = false, notice = "Report admin ko bhej di gayi. Dhanyavaad.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = friendlyError(e)) }
            }
        }
    }

    private fun doneText(action: FriendAction): String = when (action) {
        FriendAction.SEND_REQUEST -> "Friend request bhej di gayi."
        FriendAction.CANCEL_REQUEST -> "Request wapas le li gayi."
        FriendAction.ACCEPT -> "Ab aap dono friends hain."
        FriendAction.REJECT -> "Request hata di gayi."
        FriendAction.REMOVE -> "Friend hata diya gaya."
        FriendAction.BLOCK -> "User block ho gaya."
        FriendAction.UNBLOCK -> "Block hata diya gaya."
    }

    companion object {
        fun factory(friendRepo: FriendRepository, users: UserRepository, selfUid: String, peerUid: String) =
            viewModelFactory {
                initializer { PersonViewModel(friendRepo, users, selfUid, peerUid) }
            }
    }
}
