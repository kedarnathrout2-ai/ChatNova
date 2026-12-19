package com.chatnova.app.ui.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.Attachment
import com.chatnova.app.data.ChatDoc
import com.chatnova.app.data.ChatMessage
import com.chatnova.app.data.ChatRepository
import com.chatnova.app.data.ChatSummary
import com.chatnova.app.data.FriendRules
import com.chatnova.app.data.ReplyRef
import com.chatnova.app.data.RelationState
import com.chatnova.app.data.ScheduledMessage
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.assistantError
import com.chatnova.app.data.friendlyError
import com.chatnova.app.util.DeviceLocation
import com.chatnova.app.util.LatLng
import com.chatnova.app.util.LocalMedia
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.chatnova.app.util.MediaProblem
import com.chatnova.app.util.VoiceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class UiMessage(
    val id: String,
    val text: String,
    val mine: Boolean,
    val timeMs: Long?,
    val pending: Boolean,
    /** Only for my messages: the other person has read up to this message. */
    val read: Boolean,
    /** Null for a plain text message. */
    val kind: MediaKind? = null,
    val mediaUrl: String? = null,
    val thumbUrl: String? = null,
    val mediaName: String? = null,
    val mediaSize: Long? = null,
    val durationMs: Long? = null,
    /** "location" or "contact" for shared items, otherwise null. */
    val shareKind: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val contactUid: String? = null,
    val contactName: String? = null,
    val contactUsername: String? = null,
    val senderUid: String = "",
    /** True when the message was edited after sending. */
    val edited: Boolean = false,
    /** True when the message was deleted for everyone. The text is gone. */
    val deleted: Boolean = false,
    val forwarded: Boolean = false,
    /** Short copy of the message this one replies to, or null. */
    val replyPreview: String? = null,
    /** Count per reaction key, for example "like" to 2. */
    val reactionCounts: Map<String, Int> = emptyMap(),
    /** My reaction on this message, or null. */
    val myReaction: String? = null,
    /** True for a text message (no file and no shared item). */
    val plainText: Boolean = true,
)

/** A file that is still uploading from this phone. Removed when done, kept with [error] when it fails. */
data class UploadItem(
    val id: String,
    val kind: MediaKind,
    val label: String,
    val progress: Int,
    val error: String? = null,
)

/** Text to share from the export action. The screen opens the share sheet, then clears it. */
data class ExportShare(val body: String, val mime: String)

data class ChatUiState(
    val loading: Boolean = true,
    /** My relation with the peer. Sending is allowed only when it is FRIENDS. */
    val relation: RelationState = RelationState.NONE,
    val messages: List<UiMessage> = emptyList(),
    val input: String = "",
    val sending: Boolean = false,
    val uploads: List<UploadItem> = emptyList(),
    val recording: Boolean = false,
    val error: String? = null,
    /** A short confirmation such as "Forward ho gaya." Cleared on the next action. */
    val notice: String? = null,
    /** A location read from the phone, waiting for the user to tap Send. Nothing is sent before that. */
    val pendingLocation: LatLng? = null,
    val locating: Boolean = false,
    /** Friends to pick from when sharing a contact. Null means the picker is closed. */
    val contactChoices: List<UserProfile>? = null,
    val contactLoading: Boolean = false,
    /** The message I am replying to (shown above the input), or null. */
    val replyingTo: UiMessage? = null,
    /** The message I am editing (the input holds its text), or null. */
    val editing: UiMessage? = null,
    /** The message whose action sheet is open (long press), or null. */
    val actionFor: UiMessage? = null,
    /** The message to delete after confirmation, or null. */
    val confirmDelete: UiMessage? = null,
    /** True when the confirmation is for deleting for everyone (otherwise for me only). */
    val confirmDeleteForAll: Boolean = false,
    /** The message being forwarded (chat list open), or null. */
    val forwardFor: UiMessage? = null,
    /** Chats to forward to. Null means the list is closed. */
    val forwardChoices: List<ChatSummary>? = null,
    /** The other person is typing right now (a recent typing marker). */
    val peerTyping: Boolean = false,
    /** Smart reply suggestions for one incoming message, shown as chips above the input. */
    val suggestions: List<String> = emptyList(),
    val suggestionsFor: String? = null,
    val suggesting: Boolean = false,
    /** Translations per message id. */
    val translations: Map<String, String> = emptyMap(),
    /** The message being translated right now, or null. */
    val translating: String? = null,
    /** My scheduled messages in this chat, soonest first. */
    val scheduled: List<ScheduledMessage> = emptyList(),
    val scheduleOpen: Boolean = false,
    /** My wallpaper key for this chat. "default" when none is saved. */
    val wallpaper: String = "default",
    val wallpaperOpen: Boolean = false,
    /** A share payload for export, or null. */
    val exportShare: ExportShare? = null,
    /** Voice to text is listening. The result goes into the input box, not sent. */
    val dictating: Boolean = false,
    /** Which writing helper is open: "caption" or "write", or null when closed. */
    val writingMode: String? = null,
    val writingBusy: Boolean = false,
    val writingResult: String? = null,
)

/**
 * Live messages for one chat. Updates come from Firestore listeners, so a message
 * from the other person shows up without refreshing.
 * Files are checked against MediaLimits before upload, then uploaded with progress.
 * Edits, deletes, reactions, typing and scheduling use the same chat rules as the server.
 */
class ChatViewModel(
    private val repos: Repositories,
    private val myUid: String,
    private val peerUid: String,
    private val appContext: Context,
) : ViewModel() {

    val chatId: String = ChatRepository.chatIdFor(myUid, peerUid)

    private val recorder = VoiceRecorder(appContext)

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    /** Id of the newest message in the chat, including ones hidden for me. Used to keep the chat preview right. */
    private var newestRawId: String? = null
    private var typingResetJob: Job? = null
    private var lastTypingWriteMs = 0L
    private var typingActive = false

    init {
        viewModelScope.launch {
            repos.friends.observeRelation(myUid, peerUid)
                .catch { /* Relation is re-checked by the server on send. Keep the last known value. */ }
                .collect { relation -> _state.update { it.copy(relation = relation) } }
        }
        viewModelScope.launch {
            combine(repos.chats.observeMessages(chatId), repos.chats.observeChat(chatId)) { messages, chat ->
                messages to chat
            }
                .catch { e -> _state.update { it.copy(loading = false, error = friendlyError(e)) } }
                .collect { (messages, chat) -> onData(messages, chat) }
        }
        viewModelScope.launch {
            repos.chats.observeWallpaper(chatId, myUid)
                .catch { /* Keep the default wallpaper if the setting cannot be read. */ }
                .collect { key -> _state.update { it.copy(wallpaper = key) } }
        }
        viewModelScope.launch {
            repos.chats.observeScheduled(chatId, myUid)
                .catch { e -> _state.update { it.copy(error = friendlyError(e)) } }
                .collect { list -> _state.update { it.copy(scheduled = list) } }
        }
    }

    private suspend fun onData(messages: List<ChatMessage>, chat: ChatDoc?) {
        val peerRead = chat?.lastReadMs?.get(peerUid)
        val myRead = chat?.lastReadMs?.get(myUid)
        newestRawId = messages.lastOrNull()?.id
        val ui = messages
            .filterNot { myUid in it.hiddenFor }
            .map { m ->
                val mine = m.senderUid == myUid
                UiMessage(
                    id = m.id,
                    text = m.text,
                    mine = mine,
                    timeMs = m.createdAtMs,
                    pending = m.pending,
                    read = mine && m.createdAtMs != null && peerRead != null && peerRead >= m.createdAtMs,
                    kind = m.kind,
                    mediaUrl = m.mediaUrl,
                    thumbUrl = m.thumbUrl,
                    mediaName = m.mediaName,
                    mediaSize = m.mediaSize,
                    durationMs = m.durationMs,
                    shareKind = m.shareKind,
                    lat = m.lat,
                    lng = m.lng,
                    contactUid = m.contactUid,
                    contactName = m.contactName,
                    contactUsername = m.contactUsername,
                    senderUid = m.senderUid,
                    edited = m.editedAtMs != null,
                    deleted = m.deletedForAll,
                    forwarded = m.forwarded,
                    replyPreview = m.replyToPreview,
                    reactionCounts = m.reactions.values.groupingBy { it }.eachCount(),
                    myReaction = m.reactions[myUid],
                    plainText = m.kind == null && m.shareKind == null,
                )
            }
        _state.update { it.copy(loading = false, messages = ui) }

        // Peer typing: a marker counts for a few seconds after the last write, then it clears by itself.
        val typingAt = chat?.typingMs?.get(peerUid)
        val remaining = typingAt?.let { TYPING_HOLD_MS - (System.currentTimeMillis() - it) } ?: 0L
        if (remaining > 0L) {
            _state.update { it.copy(peerTyping = true) }
            typingResetJob?.cancel()
            typingResetJob = viewModelScope.launch {
                delay(remaining)
                _state.update { it.copy(peerTyping = false) }
            }
        } else {
            typingResetJob?.cancel()
            _state.update { it.copy(peerTyping = false) }
        }

        // Opening the chat clears my unread count, once per newest message from the other person.
        val last = messages.lastOrNull()
        val lastTime = last?.createdAtMs
        if (last != null && last.senderUid == peerUid && !last.pending && lastTime != null &&
            (myRead == null || myRead < lastTime)
        ) {
            repos.chats.markRead(chatId, myUid)
        }
    }

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value.take(MAX_LENGTH + 1), error = null) }
        noteTyping(value.isNotBlank())
    }

    /** Throttled typing marker: at most one write every few seconds while typing, and one clear when done. */
    private fun noteTyping(typing: Boolean) {
        val now = System.currentTimeMillis()
        if (typing) {
            if (now - lastTypingWriteMs >= TYPING_THROTTLE_MS) {
                lastTypingWriteMs = now
                typingActive = true
                viewModelScope.launch { repos.chats.setTyping(chatId, myUid, true) }
            }
        } else if (typingActive) {
            typingActive = false
            lastTypingWriteMs = 0L
            viewModelScope.launch { repos.chats.setTyping(chatId, myUid, false) }
        }
    }

    fun send() {
        val text = _state.value.input.trim()
        if (text.isEmpty() || _state.value.sending) return
        if (!canSend()) return
        if (text.length > MAX_LENGTH) {
            _state.update { it.copy(error = "Message bahut lamba hai. $MAX_LENGTH akshar tak bhejein.") }
            return
        }
        _state.value.editing?.let { target ->
            submitEdit(target, text)
            return
        }
        val reply = _state.value.replyingTo
        _state.update { it.copy(sending = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                repos.chats.sendText(chatId, myUid, peerUid, text, replyTo = reply?.let { replyRefOf(it) })
                noteTyping(false)
                _state.update { current ->
                    // Clear the box only if the user has not typed something new meanwhile.
                    val cleared = if (current.input.trim() == text) "" else current.input
                    current.copy(
                        input = cleared,
                        sending = false,
                        replyingTo = null,
                        suggestions = emptyList(),
                        suggestionsFor = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = friendlyError(e)) }
            }
        }
    }

    private fun submitEdit(target: UiMessage, text: String) {
        val now = System.currentTimeMillis()
        if (!EditRules.canEdit(target.mine, target.plainText, target.deleted, target.timeMs, now)) {
            _state.update { it.copy(editing = null, input = "", error = "Edit ka time khatam ho gaya hai (15 minute).") }
            return
        }
        if (!EditRules.validEditText(text, MAX_LENGTH)) {
            _state.update { it.copy(error = "Message khali nahi ho sakta.") }
            return
        }
        val updatesPreview = newestRawId == target.id
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                repos.chats.editText(chatId, target.id, text, updatesPreview)
                _state.update { it.copy(sending = false, editing = null, input = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = friendlyError(e)) }
            }
        }
    }

    /** Opens the edit mode for my own recent text message. The window is checked again on send. */
    fun startEdit(target: UiMessage) {
        _state.update { it.copy(actionFor = null, replyingTo = null, editing = target, input = target.text, error = null) }
    }

    fun cancelEdit() {
        _state.update { it.copy(editing = null, input = "") }
    }

    fun startReply(target: UiMessage) {
        _state.update { it.copy(actionFor = null, editing = null, replyingTo = target, error = null) }
    }

    fun cancelReply() {
        _state.update { it.copy(replyingTo = null) }
    }

    private fun replyRefOf(m: UiMessage): ReplyRef = ReplyRef(id = m.id, senderUid = m.senderUid, preview = previewOf(m))

    private fun previewOf(m: UiMessage): String = when {
        m.deleted -> ChatRepository.DELETED_PREVIEW
        m.plainText -> m.text
        else -> kindLabelOf(m) ?: ""
    }

    private fun kindLabelOf(m: UiMessage): String? = when {
        m.shareKind == "location" -> "Location"
        m.shareKind == "contact" -> "Contact"
        m.kind != null -> "Attachment"
        else -> null
    }

    fun openActions(target: UiMessage) {
        _state.update { it.copy(actionFor = target) }
    }

    fun closeActions() {
        _state.update { it.copy(actionFor = null) }
    }

    /** Asks before deleting. The message is removed only after the user confirms. */
    fun askDelete(target: UiMessage, forAll: Boolean) {
        _state.update { it.copy(actionFor = null, confirmDelete = target, confirmDeleteForAll = forAll) }
    }

    fun cancelDelete() {
        _state.update { it.copy(confirmDelete = null, confirmDeleteForAll = false) }
    }

    fun confirmDelete() {
        val target = _state.value.confirmDelete ?: return
        val forAll = _state.value.confirmDeleteForAll
        _state.update { it.copy(confirmDelete = null, confirmDeleteForAll = false, error = null) }
        viewModelScope.launch {
            try {
                if (forAll) {
                    if (!target.mine || target.deleted) return@launch
                    repos.chats.deleteForEveryone(chatId, target.id, updatesPreview = newestRawId == target.id)
                } else {
                    repos.chats.deleteForMe(chatId, target.id, myUid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    /** Sets my reaction on a message. The same reaction again clears it. */
    fun react(target: UiMessage, picked: String) {
        if (!ReactionRules.isAllowed(picked) || target.deleted) return
        val next = ReactionRules.toggle(target.myReaction, picked)
        _state.update { it.copy(actionFor = null, error = null) }
        viewModelScope.launch {
            try {
                repos.chats.setReaction(chatId, target.id, myUid, next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    /** Opens the list of my chats to forward a text message to. */
    fun openForward(target: UiMessage) {
        if (!target.plainText || target.deleted) return
        _state.update { it.copy(actionFor = null, forwardFor = target, forwardChoices = emptyList(), error = null) }
        viewModelScope.launch {
            try {
                val chats = repos.chats.observeChats(myUid).first().filter { it.chatId != chatId }
                _state.update { it.copy(forwardChoices = chats) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(forwardFor = null, forwardChoices = null, error = friendlyError(e)) }
            }
        }
    }

    fun closeForward() {
        _state.update { it.copy(forwardFor = null, forwardChoices = null) }
    }

    /** Forwards the text to the chosen chat. The forwarded mark is set on the copy. */
    fun forwardTo(chat: ChatSummary) {
        val target = _state.value.forwardFor ?: return
        _state.update { it.copy(forwardFor = null, forwardChoices = null, error = null, notice = null) }
        viewModelScope.launch {
            try {
                repos.chats.sendText(chat.chatId, myUid, chat.peerUid, target.text, forwarded = true)
                _state.update { it.copy(notice = "Forward ho gaya.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun openSchedule() {
        if (!canSend()) return
        _state.update { it.copy(scheduleOpen = true, error = null) }
    }

    fun closeSchedule() {
        _state.update { it.copy(scheduleOpen = false) }
    }

    /** Saves a message to send at [sendAtMs]. The server sends it when the time comes. */
    fun scheduleMessage(text: String, sendAtMs: Long) {
        if (!canSend()) return
        val problem = ScheduleRules.validate(text, sendAtMs, System.currentTimeMillis(), MAX_LENGTH)
        if (problem != null) {
            _state.update { it.copy(error = problem) }
            return
        }
        _state.update { it.copy(sending = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                repos.chats.scheduleMessage(chatId, myUid, text.trim(), sendAtMs)
                _state.update {
                    it.copy(sending = false, scheduleOpen = false, input = "", notice = "Message schedule ho gaya.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = friendlyError(e)) }
            }
        }
    }

    fun cancelScheduled(item: ScheduledMessage) {
        viewModelScope.launch {
            try {
                repos.chats.cancelScheduled(chatId, item.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun openWallpaper() {
        _state.update { it.copy(wallpaperOpen = true) }
    }

    fun closeWallpaper() {
        _state.update { it.copy(wallpaperOpen = false) }
    }

    /** Saves the wallpaper for this chat. Only built-in keys are accepted. */
    fun setWallpaper(key: String) {
        if (Wallpapers.ALL.none { it.key == key }) return
        _state.update { it.copy(wallpaperOpen = false, wallpaper = key, error = null) }
        viewModelScope.launch {
            try {
                repos.chats.setWallpaper(chatId, myUid, key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    /** Builds a text or JSON copy of the messages on screen and asks the screen to share it. */
    fun exportChat(json: Boolean, peerLabel: String) {
        val items = _state.value.messages.map { m ->
            ExportItem(
                sentAtMs = m.timeMs,
                sender = if (m.mine) "Me" else peerLabel,
                text = m.text,
                edited = m.edited,
                deleted = m.deleted,
                kindLabel = kindLabelOf(m),
            )
        }
        val body = if (json) ChatExport.toJson(items) else ChatExport.toText(items)
        _state.update {
            it.copy(exportShare = ExportShare(body, if (json) "application/json" else "text/plain"))
        }
    }

    fun consumeExport() {
        _state.update { it.copy(exportShare = null) }
    }

    /** Translates one message with the server (the AI key stays on the server). Nothing is saved. */
    fun translate(target: UiMessage, language: String) {
        if (!target.plainText || target.deleted || target.text.isBlank()) return
        _state.update { it.copy(actionFor = null, translating = target.id, error = null) }
        viewModelScope.launch {
            try {
                val out = repos.assistant.chatHelp("translate", target.text, language)
                _state.update { it.copy(translating = null, translations = it.translations + (target.id to out)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(translating = null, error = assistantError(e)) }
            }
        }
    }

    /** Three short reply ideas for one incoming message. They fill the input only when tapped. */
    fun suggestReplies(target: UiMessage) {
        if (target.mine || target.deleted || !target.plainText || target.text.isBlank()) return
        _state.update { it.copy(actionFor = null, suggesting = true, suggestionsFor = target.id, error = null) }
        viewModelScope.launch {
            try {
                val raw = repos.assistant.chatHelp("smartReply", target.text)
                val list = SmartReplyParser.parse(raw)
                _state.update {
                    it.copy(
                        suggesting = false,
                        suggestions = list,
                        error = if (list.isEmpty()) "AI ne koi reply nahi diya. Dobara try karein." else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(suggesting = false, suggestions = emptyList(), error = assistantError(e)) }
            }
        }
    }

    /** Puts a suggestion into the input box. The user still taps Send. */
    fun useSuggestion(text: String) {
        _state.update { it.copy(input = text.take(MAX_LENGTH), suggestions = emptyList(), suggestionsFor = null) }
        noteTyping(true)
    }

    fun dismissSuggestions() {
        _state.update { it.copy(suggestions = emptyList(), suggestionsFor = null) }
    }

    /** Caption ideas ("caption") or a clearer rewrite ("write") of the text in the input box. Shown in a dialog. */
    fun writingHelp(mode: String) {
        val source = _state.value.input.trim()
        if (source.isEmpty()) {
            _state.update { it.copy(error = "Pehle input box mein kuch likhein, phir ye button dabayein.") }
            return
        }
        _state.update { it.copy(writingMode = mode, writingBusy = true, writingResult = null, error = null) }
        viewModelScope.launch {
            try {
                val out = repos.assistant.writingHelp(mode, source)
                _state.update { it.copy(writingBusy = false, writingResult = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(writingBusy = false, writingMode = null, error = assistantError(e)) }
            }
        }
    }

    /** Puts the writing result into the input box. The user still taps Send. */
    fun useWritingResult() {
        val text = _state.value.writingResult ?: return
        _state.update { it.copy(input = text.take(MAX_LENGTH), writingMode = null, writingResult = null) }
        noteTyping(true)
    }

    fun closeWriting() {
        _state.update { it.copy(writingMode = null, writingBusy = false, writingResult = null) }
    }

    /** The screen sets this while the speech recognizer is listening. */
    fun setDictating(on: Boolean) {
        _state.update { it.copy(dictating = on, error = if (on) null else it.error) }
    }

    /** Speech result goes into the input box. Nothing is sent. */
    fun onDictated(text: String) {
        val spoken = text.trim()
        if (spoken.isEmpty()) return
        _state.update {
            val joined = if (it.input.isBlank()) spoken else it.input.trimEnd() + " " + spoken
            it.copy(input = joined.take(MAX_LENGTH), dictating = false)
        }
        noteTyping(true)
    }

    fun onDictationFailed(message: String) {
        _state.update { it.copy(dictating = false, error = message) }
    }

    /** Opens the location preview. Only the chat screen's permission flow calls this. */
    fun shareLocation() {
        if (!canSend()) return
        _state.update { it.copy(locating = true, error = null) }
        viewModelScope.launch {
            DeviceLocation.current(appContext).fold(
                onSuccess = { fix -> _state.update { it.copy(locating = false, pendingLocation = fix) } },
                onFailure = { e -> _state.update { it.copy(locating = false, error = e.message) } },
            )
        }
    }

    /** The location permission was refused: say how to allow it. */
    fun onLocationDenied() {
        _state.update { it.copy(error = "Location ke liye permission chahiye. Phone ki settings mein allow karein.") }
    }

    fun cancelLocation() {
        _state.update { it.copy(pendingLocation = null) }
    }

    /** The user tapped Send on the location preview. */
    fun confirmLocation() {
        val fix = _state.value.pendingLocation ?: return
        if (!canSend()) return
        _state.update { it.copy(pendingLocation = null, sending = true, error = null) }
        viewModelScope.launch {
            try {
                repos.chats.sendLocation(chatId, myUid, peerUid, fix.lat, fix.lng)
                _state.update { it.copy(sending = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = friendlyError(e)) }
            }
        }
    }

    /** Opens the contact picker with my friends (the peer is left out). */
    fun openContactPicker() {
        if (!canSend()) return
        _state.update { it.copy(contactChoices = emptyList(), contactLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val peers = repos.friends.observeFriends(myUid).first()
                    .map { it.peerUid }
                    .filter { it != peerUid }
                val profiles = if (peers.isEmpty()) {
                    emptyList()
                } else {
                    repos.friends.profilesOf(peers).values.sortedBy { it.fullName.lowercase() }
                }
                _state.update { it.copy(contactChoices = profiles, contactLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(contactChoices = null, contactLoading = false, error = friendlyError(e)) }
            }
        }
    }

    fun closeContactPicker() {
        _state.update { it.copy(contactChoices = null, contactLoading = false) }
    }

    /** Sends one friend as a contact card. */
    fun sendContact(profile: UserProfile) {
        if (!canSend()) return
        _state.update { it.copy(contactChoices = null, contactLoading = false, sending = true, error = null) }
        viewModelScope.launch {
            try {
                repos.chats.sendContact(
                    chatId = chatId,
                    myUid = myUid,
                    peerUid = peerUid,
                    contactUid = profile.uid,
                    contactName = profile.fullName,
                    contactUsername = profile.username.takeIf { it.isNotEmpty() },
                )
                _state.update { it.copy(sending = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = friendlyError(e)) }
            }
        }
    }

    /** Checks the friendship, then shows an error if sending is not allowed. */
    private fun canSend(): Boolean {
        if (FriendRules.canMessage(_state.value.relation)) return true
        _state.update { it.copy(error = "Pehle friend baniye, tabhi message ja sakta hai.") }
        return false
    }

    /** Reads a picked photo, video or document, checks it, and uploads it. */
    fun sendPicked(uri: Uri) {
        if (!canSend()) return
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.IO) { prepare(uri) }
            prepared.fold(
                onSuccess = { attachment -> startUpload(attachment) },
                onFailure = { e -> _state.update { it.copy(error = e.message) } },
            )
        }
    }

    private fun prepare(uri: Uri): Result<Attachment> {
        val info = LocalMedia.info(appContext, uri)
        val kind = MediaLimits.kindFor(info.mime)?.takeIf { it != MediaKind.VOICE }
            ?: return Result.failure(IllegalStateException(problemText(MediaProblem.UNSUPPORTED_TYPE)))
        MediaLimits.checkPicked(info.mime, info.sizeBytes)?.let {
            return Result.failure(IllegalStateException(problemText(it)))
        }
        val thumb: ByteArray?
        val duration: Long?
        when (kind) {
            MediaKind.IMAGE -> {
                thumb = LocalMedia.imageThumb(appContext, uri)
                duration = null
            }
            MediaKind.VIDEO -> {
                val pair = LocalMedia.videoThumbAndDuration(appContext, uri)
                thumb = pair.first
                duration = pair.second
            }
            else -> {
                thumb = null
                duration = null
            }
        }
        return Result.success(
            Attachment(
                kind = kind,
                uri = uri,
                name = info.name,
                contentType = info.mime.orEmpty(),
                sizeBytes = info.sizeBytes ?: 0L,
                durationMs = duration,
                thumb = thumb,
            ),
        )
    }

    private fun startUpload(attachment: Attachment) {
        val localId = UUID.randomUUID().toString()
        val label = when (attachment.kind) {
            MediaKind.IMAGE, MediaKind.VIDEO -> MediaLimits.previewLabel(attachment.kind)
            else -> attachment.name
        }
        _state.update {
            it.copy(uploads = it.uploads + UploadItem(localId, attachment.kind, label, progress = 0))
        }
        viewModelScope.launch {
            try {
                repos.media.sendAttachment(chatId, myUid, peerUid, attachment) { percent ->
                    setUpload(localId) { item -> item.copy(progress = percent) }
                }
                _state.update { it.copy(uploads = it.uploads.filterNot { u -> u.id == localId }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setUpload(localId) { item -> item.copy(error = friendlyError(e)) }
            }
        }
    }

    private fun setUpload(localId: String, change: (UploadItem) -> UploadItem) {
        _state.update { s ->
            s.copy(uploads = s.uploads.map { if (it.id == localId) change(it) else it })
        }
    }

    /** Removes a failed upload from the list. */
    fun dismissUpload(localId: String) {
        _state.update { s -> s.copy(uploads = s.uploads.filterNot { it.id == localId }) }
    }

    /** The microphone permission was refused: say why voice notes are not possible. */
    fun onMicDenied() {
        _state.update { it.copy(error = "Voice note ke liye mic ki permission chahiye.") }
    }

    /** Starts a voice note. The screen asks for the microphone permission before calling this. */
    fun startVoice() {
        if (_state.value.recording || !canSend()) return
        val started = recorder.start(onLimitReached = { stopVoice(send = true) })
        if (started) {
            _state.update { it.copy(recording = true, error = null) }
        } else {
            _state.update { it.copy(error = "Mic shuru nahi ho paya. Dobara try karein.") }
        }
    }

    /** Ends the voice note. With send=true it is uploaded, otherwise it is thrown away. */
    fun stopVoice(send: Boolean) {
        if (!_state.value.recording) return
        _state.update { it.copy(recording = false) }
        val clip = recorder.stop() ?: run {
            if (send) _state.update { it.copy(error = "Recording bahut chhoti thi. Dobara try karein.") }
            return
        }
        if (!send) {
            clip.file.delete()
            return
        }
        MediaLimits.checkVoice(clip.file.length())?.let { problem ->
            clip.file.delete()
            _state.update { it.copy(error = problemText(problem)) }
            return
        }
        startUpload(
            Attachment(
                kind = MediaKind.VOICE,
                uri = Uri.fromFile(clip.file),
                name = "voice.m4a",
                contentType = MediaLimits.VOICE_CONTENT_TYPE,
                sizeBytes = clip.file.length(),
                durationMs = clip.durationMs,
                thumb = null,
            ),
        )
    }

    override fun onCleared() {
        super.onCleared()
        recorder.cancel()
    }

    companion object {
        const val MAX_LENGTH = 4000
        /** Typing marker: write at most this often while the user is typing. */
        const val TYPING_THROTTLE_MS = 3_000L
        /** The other person's typing line stays this long after the last marker. */
        const val TYPING_HOLD_MS = 6_000L

        fun problemText(problem: MediaProblem): String = when (problem) {
            MediaProblem.UNSUPPORTED_TYPE -> "Ye file type chat mein allowed nahi hai."
            MediaProblem.UNKNOWN_SIZE -> "File ka size pata nahi chal raha. Dusri file chunein."
            MediaProblem.EMPTY -> "Ye file khali hai."
            MediaProblem.TOO_LARGE ->
                "File bahut badi hai. Limit: photo 10 MB, video 50 MB, voice 10 MB, document 20 MB."
        }

        fun factory(repos: Repositories, myUid: String, peerUid: String, appContext: Context) = viewModelFactory {
            initializer { ChatViewModel(repos, myUid, peerUid, appContext) }
        }
    }
}
