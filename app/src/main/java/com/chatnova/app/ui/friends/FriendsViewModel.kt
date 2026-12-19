package com.chatnova.app.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.FriendLink
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.FriendRequest
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.UserRepository
import com.chatnova.app.data.friendlyError
import com.chatnova.app.util.PhoneLookup
import com.chatnova.app.util.ValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** One person in a list, with the time the friendship or request was made. */
data class PersonRow(
    val profile: UserProfile,
    val sinceMs: Long? = null,
)

sealed interface PhoneResult {
    data object Idle : PhoneResult
    data object Searching : PhoneResult
    data class Found(val profile: UserProfile) : PhoneResult
    data class Message(val text: String) : PhoneResult
}

data class FriendsUiState(
    val loading: Boolean = true,
    val friends: List<PersonRow> = emptyList(),
    val incoming: List<PersonRow> = emptyList(),
    val outgoing: List<PersonRow> = emptyList(),
    val blocked: List<PersonRow> = emptyList(),
    val suggested: List<UserProfile> = emptyList(),
    val usernameResults: List<UserProfile> = emptyList(),
    val usernameSearched: Boolean = false,
    val searching: Boolean = false,
    val phoneResult: PhoneResult = PhoneResult.Idle,
    /** The user whose row is busy with an action right now. Other actions wait. */
    val busyUid: String? = null,
    val error: String? = null,
)

private data class Lists(
    val friends: List<FriendLink>,
    val incoming: List<FriendRequest>,
    val outgoing: List<FriendRequest>,
    val blocked: List<String>,
)

/**
 * Friends, requests, blocks, suggestions and search. Every list is live from Firestore.
 * Suggestions and search come from real user documents only.
 */
class FriendsViewModel(
    private val friendRepo: FriendRepository,
    private val users: UserRepository,
    private val selfUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()

    init {
        observe(
            combine(
                friendRepo.observeFriends(selfUid),
                friendRepo.observeIncoming(selfUid),
                friendRepo.observeOutgoing(selfUid),
                friendRepo.observeBlocked(selfUid),
            ) { friends, incoming, outgoing, blocked ->
                Lists(friends, incoming, outgoing, blocked)
            },
        ) { lists -> applyLists(lists) }
    }

    private fun <T> observe(flow: Flow<T>, onValue: suspend (T) -> Unit) {
        viewModelScope.launch {
            try {
                flow.collect { onValue(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
    }

    private suspend fun applyLists(lists: Lists) {
        val friendUids = lists.friends.map { it.peerUid }
        val incomingUids = lists.incoming.map { it.fromUid }
        val outgoingUids = lists.outgoing.map { it.toUid }
        val all = friendUids + incomingUids + outgoingUids + lists.blocked
        val profiles = friendRepo.profilesOf(all)
        val suggested = friendRepo.suggested(selfUid, all.toSet() + selfUid)
        _state.update { s ->
            s.copy(
                loading = false,
                error = null,
                friends = lists.friends.mapNotNull { link ->
                    profiles[link.peerUid]?.let { PersonRow(it, link.sinceMs) }
                },
                incoming = lists.incoming.mapNotNull { req ->
                    profiles[req.fromUid]?.let { PersonRow(it, req.createdAtMs) }
                },
                outgoing = lists.outgoing.mapNotNull { req ->
                    profiles[req.toUid]?.let { PersonRow(it, req.createdAtMs) }
                },
                blocked = lists.blocked.mapNotNull { uid -> profiles[uid]?.let { PersonRow(it) } },
                suggested = suggested,
            )
        }
    }

    fun sendRequest(uid: String) = act(uid) { friendRepo.sendRequest(selfUid, uid) }

    fun cancelRequest(uid: String) = act(uid) { friendRepo.cancelRequest(selfUid, uid) }

    fun accept(uid: String) = act(uid) { friendRepo.acceptRequest(selfUid, uid) }

    fun reject(uid: String) = act(uid) { friendRepo.rejectRequest(selfUid, uid) }

    fun removeFriend(uid: String) = act(uid) { friendRepo.removeFriend(selfUid, uid) }

    fun unblock(uid: String) = act(uid) { friendRepo.unblock(selfUid, uid) }

    private fun act(uid: String, action: suspend () -> Unit) {
        if (_state.value.busyUid != null) return
        _state.update { it.copy(busyUid = uid, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            } finally {
                _state.update { it.copy(busyUid = null) }
            }
        }
    }

    /** Username search. The query must be at least 2 characters. */
    fun searchUsername(raw: String) {
        val q = raw.trim().lowercase()
        if (q.length < MIN_USERNAME_QUERY) {
            _state.update { it.copy(error = "Kam se kam 2 letters likhein.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(searching = true, error = null) }
            try {
                val found = users.searchByUsername(q, selfUid)
                _state.update { it.copy(usernameResults = found, usernameSearched = true, searching = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(usernameResults = emptyList(), searching = false, error = friendlyError(e)) }
            }
        }
    }

    /** Phone search. Only users who turned on phone search can be found. The number is never shown. */
    fun searchPhone(raw: String, dialCode: String) {
        when (val parsed = PhoneLookup.toE164(raw, dialCode)) {
            is ValidationResult.Invalid -> _state.update { it.copy(phoneResult = PhoneResult.Message(parsed.message)) }
            is ValidationResult.Valid -> viewModelScope.launch {
                _state.update { it.copy(phoneResult = PhoneResult.Searching) }
                try {
                    val found = friendRepo.findByPhone(parsed.value, selfUid)
                    val result = if (found != null) {
                        PhoneResult.Found(found)
                    } else {
                        PhoneResult.Message(
                            "Is number se koi user nahi mila. Ho sakta hai unhone phone se dhoondhne ki ijazat na di ho.",
                        )
                    }
                    _state.update { it.copy(phoneResult = result) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(phoneResult = PhoneResult.Idle, error = friendlyError(e)) }
                }
            }
        }
    }

    fun clearPhoneResult() {
        _state.update { it.copy(phoneResult = PhoneResult.Idle) }
    }

    companion object {
        const val MIN_USERNAME_QUERY = 2

        fun factory(friendRepo: FriendRepository, users: UserRepository, selfUid: String) = viewModelFactory {
            initializer { FriendsViewModel(friendRepo, users, selfUid) }
        }
    }
}
