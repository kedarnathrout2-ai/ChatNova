package com.chatnova.app.ui.assistant

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.AssistantMessage
import com.chatnova.app.data.AssistantRepository
import com.chatnova.app.data.assistantError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssistantUiState(
    val messages: List<AssistantMessage> = emptyList(),
    val loading: Boolean = true,
    val sending: Boolean = false,
    val error: String? = null,
)

class AssistantViewModel(
    private val repo: AssistantRepository,
    private val myUid: String,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.observeMessages(myUid)
                .catch { e ->
                    if (e is CancellationException) throw e
                    _state.update { it.copy(loading = false, error = assistantError(e)) }
                }
                .collect { list ->
                    _state.update { it.copy(messages = list, loading = false) }
                }
        }
    }

    fun sendText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.sending) return
        // History is taken before the new question is added, so the question is not sent twice.
        val history = _state.value.messages
            .filter { it.kind == "text" && it.text.isNotBlank() && (it.role == "user" || it.role == "assistant") }
            .takeLast(20)
            .map { it.role to it.text }
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                repo.ask(myUid, clean, history)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = assistantError(e)) }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun editPhoto(uri: Uri, instruction: String) {
        val clean = instruction.trim()
        if (clean.isEmpty() || _state.value.sending) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                repo.editPhoto(appContext, uri, myUid, clean)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = assistantError(e)) }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    companion object {
        fun factory(repo: AssistantRepository, myUid: String, appContext: Context) = viewModelFactory {
            initializer { AssistantViewModel(repo, myUid, appContext) }
        }
    }
}
