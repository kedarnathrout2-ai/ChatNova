package com.chatnova.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.UserRepository
import com.chatnova.app.data.friendlyError
import com.chatnova.app.util.SearchHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<UserProfile> = emptyList(),
    val searching: Boolean = false,
    val searchedFor: String? = null,
    val error: String? = null,
    val history: List<String> = emptyList(),
)

/** Username prefix search. Results come from Firestore only; nothing is made up. */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val users: UserRepository,
    private val selfUid: String,
    private val history: SearchHistory,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState(history = history.all()))
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val queries = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queries
                .debounce(350L)
                .map { it.trim().lowercase() }
                .distinctUntilChanged()
                .collectLatest { q -> runSearch(q) }
        }
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        queries.value = value
    }

    /** Saves the typed term to recent searches. */
    fun submit() {
        val term = _state.value.query.trim()
        if (term.isEmpty()) return
        history.add(term)
        _state.update { it.copy(history = history.all()) }
    }

    fun useHistory(term: String) {
        onQueryChange(term)
    }

    fun removeHistory(term: String) {
        history.remove(term)
        _state.update { it.copy(history = history.all()) }
    }

    fun clearHistory() {
        history.clear()
        _state.update { it.copy(history = emptyList()) }
    }

    private suspend fun runSearch(q: String) {
        if (q.length < MIN_QUERY) {
            _state.update { it.copy(results = emptyList(), searching = false, searchedFor = null, error = null) }
            return
        }
        _state.update { it.copy(searching = true, error = null) }
        try {
            val found = users.searchByUsername(q, selfUid)
            _state.update { it.copy(results = found, searching = false, searchedFor = q) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(results = emptyList(), searching = false, searchedFor = q, error = friendlyError(e)) }
        }
    }

    private companion object {
        const val MIN_QUERY = 2
    }
}
