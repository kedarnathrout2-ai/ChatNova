package com.chatnova.app.ui.groups

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.Attachment
import com.chatnova.app.data.ChatMessage
import com.chatnova.app.data.GroupDoc
import com.chatnova.app.data.GroupListItem
import com.chatnova.app.data.GroupMember
import com.chatnova.app.data.GroupRepository
import com.chatnova.app.data.GroupRules
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.friendlyError
import com.chatnova.app.ui.chat.ChatViewModel
import com.chatnova.app.ui.chat.UiMessage
import com.chatnova.app.ui.chat.UploadItem
import com.chatnova.app.util.ImageUtils
import com.chatnova.app.util.LocalMedia
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.chatnova.app.util.MediaProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Shows an error text. Our own checks give a readable message; anything else gets the friendly text. */
private fun errorText(e: Exception): String =
    if (e is IllegalArgumentException || e is IllegalStateException) e.message ?: friendlyError(e) else friendlyError(e)

/** Names are looked up from the people's public profiles. Unknown people show as "Member". */
private suspend fun lookupName(repos: Repositories, uid: String): String? =
    try {
        repos.users.getPublicProfile(uid)?.fullName?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

// ---------------------------------------------------------------- list

data class GroupListState(
    val loading: Boolean = true,
    val items: List<GroupListItem> = emptyList(),
    val error: String? = null,
)

/** My groups, live. Only my own membership entries are read. */
class GroupListViewModel(
    private val repos: Repositories,
    private val myUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupListState())
    val state: StateFlow<GroupListState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repos.groups.observeMyGroups(myUid)
                .catch { e -> _state.update { it.copy(loading = false, error = friendlyError(e)) } }
                .collect { items -> _state.update { GroupListState(loading = false, items = items) } }
        }
    }

    companion object {
        fun factory(repos: Repositories, myUid: String) = viewModelFactory {
            initializer { GroupListViewModel(repos, myUid) }
        }
    }
}

// ---------------------------------------------------------------- create

data class CreateGroupState(
    val name: String = "",
    val picture: ByteArray? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** Set when the group exists. The screen opens it. */
    val createdGroupId: String? = null,
    /** Set when the group was made but the picture did not save. The screen says so before opening it. */
    val notice: String? = null,
)

class CreateGroupViewModel(
    private val repos: Repositories,
    private val myUid: String,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(CreateGroupState())
    val state: StateFlow<CreateGroupState> = _state.asStateFlow()

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value.take(GroupRules.NAME_MAX + 1), error = null) }
    }

    fun onPictureChosen(uri: Uri) {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { ImageUtils.compressForProfile(appContext, uri) }
            if (bytes == null) {
                _state.update { it.copy(error = "Photo nahi khul paayi. Dusri photo chunein.") }
            } else {
                _state.update { it.copy(picture = bytes, error = null) }
            }
        }
    }

    fun clearPicture() {
        _state.update { it.copy(picture = null) }
    }

    fun create() {
        val current = _state.value
        if (current.busy) return
        GroupRules.validateName(current.name)?.let { problem ->
            _state.update { it.copy(error = problem) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val created = repos.groups.createGroup(myUid, current.name, current.picture)
                val notice = if (current.picture != null && !created.pictureSaved) {
                    "Group ban gaya, lekin photo save nahi ho payi. Group info se photo dobara laga sakte hain."
                } else {
                    null
                }
                _state.update { it.copy(busy = false, createdGroupId = created.groupId, notice = notice) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = errorText(e)) }
            }
        }
    }

    companion object {
        fun factory(repos: Repositories, myUid: String, appContext: Context) = viewModelFactory {
            initializer { CreateGroupViewModel(repos, myUid, appContext) }
        }
    }
}

// ---------------------------------------------------------------- group chat

/** A group message plus the sender, so the screen can show whose message it is. */
data class GroupBubble(val message: UiMessage, val senderUid: String)

data class GroupChatState(
    val loading: Boolean = true,
    val groupName: String = "",
    /** False when the group no longer exists. */
    val exists: Boolean = true,
    /** True when reading the group failed, which happens after I am removed. */
    val removed: Boolean = false,
    val membersLoaded: Boolean = false,
    val role: GroupRules.Role? = null,
    val messages: List<GroupBubble> = emptyList(),
    val senderNames: Map<String, String> = emptyMap(),
    val input: String = "",
    val sending: Boolean = false,
    val uploads: List<UploadItem> = emptyList(),
    val error: String? = null,
)

/**
 * One group chat, live. Text and files go through the group repository.
 * Voice notes are not part of group chat yet.
 */
class GroupChatViewModel(
    private val repos: Repositories,
    private val myUid: String,
    private val groupId: String,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupChatState())
    val state: StateFlow<GroupChatState> = _state.asStateFlow()

    private val requestedNames = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repos.groups.observeGroup(groupId)
                .catch { _state.update { it.copy(loading = false, removed = true) } }
                .collect { group -> onGroup(group) }
        }
        viewModelScope.launch {
            repos.groups.observeMembers(groupId)
                .catch { _state.update { it.copy(loading = false, removed = true) } }
                .collect { members -> onMembers(members) }
        }
        viewModelScope.launch {
            repos.groups.observeMessages(groupId)
                .catch { e -> _state.update { it.copy(loading = false, error = friendlyError(e)) } }
                .collect { messages -> onMessages(messages) }
        }
    }

    private fun onGroup(group: GroupDoc?) {
        if (group == null) {
            _state.update { it.copy(loading = false, exists = false) }
        } else {
            _state.update { it.copy(loading = false, exists = true, groupName = group.name) }
        }
    }

    private fun onMembers(members: List<GroupMember>) {
        val me = members.firstOrNull { it.uid == myUid }
        _state.update { it.copy(membersLoaded = true, role = me?.role) }
    }

    private fun onMessages(messages: List<ChatMessage>) {
        val ui = messages.map { m ->
            GroupBubble(
                message = UiMessage(
                    id = m.id,
                    text = m.text,
                    mine = m.senderUid == myUid,
                    timeMs = m.createdAtMs,
                    pending = m.pending,
                    read = false,
                    kind = m.kind,
                    mediaUrl = m.mediaUrl,
                    thumbUrl = m.thumbUrl,
                    mediaName = m.mediaName,
                    mediaSize = m.mediaSize,
                    durationMs = m.durationMs,
                ),
                senderUid = m.senderUid,
            )
        }
        _state.update { it.copy(loading = false, messages = ui) }
        messages.map { it.senderUid }.distinct().filter { it != myUid }.forEach { loadName(it) }
    }

    private fun loadName(uid: String) {
        if (!requestedNames.add(uid)) return
        viewModelScope.launch {
            val name = lookupName(repos, uid)
            if (name == null) {
                requestedNames.remove(uid)
            } else {
                _state.update { it.copy(senderNames = it.senderNames + (uid to name)) }
            }
        }
    }

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value.take(GroupRepository.MAX_TEXT + 1), error = null) }
    }

    fun send() {
        val text = _state.value.input.trim()
        if (text.isEmpty() || _state.value.sending) return
        if (!canPost()) return
        if (text.length > GroupRepository.MAX_TEXT) {
            _state.update { it.copy(error = "Message bahut lamba hai. ${GroupRepository.MAX_TEXT} akshar tak bhejein.") }
            return
        }
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                repos.groups.sendText(groupId, myUid, text)
                _state.update { current ->
                    val cleared = if (current.input.trim() == text) "" else current.input
                    current.copy(input = cleared, sending = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, error = errorText(e)) }
            }
        }
    }

    /** Only members can post. Shows the reason when they cannot. */
    private fun canPost(): Boolean {
        val s = _state.value
        val reason = when {
            !s.exists -> "Ye group ab available nahi hai."
            s.removed -> "Aap ab is group mein nahi hain."
            !s.membersLoaded -> "Group ki jaankari load ho rahi hai. Thodi der baad try karein."
            !GroupRules.canPost(s.role) -> "Aap ab is group mein nahi hain."
            else -> null
        }
        if (reason != null) {
            _state.update { it.copy(error = reason) }
            return false
        }
        return true
    }

    /** Reads a picked photo, video or document, checks it, and uploads it to the group. */
    fun sendPicked(uri: Uri) {
        if (!canPost()) return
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
            ?: return Result.failure(IllegalStateException(ChatViewModel.problemText(MediaProblem.UNSUPPORTED_TYPE)))
        MediaLimits.checkPicked(info.mime, info.sizeBytes)?.let {
            return Result.failure(IllegalStateException(ChatViewModel.problemText(it)))
        }
        val (thumb, duration) = when (kind) {
            MediaKind.IMAGE -> LocalMedia.imageThumb(appContext, uri) to null
            MediaKind.VIDEO -> LocalMedia.videoThumbAndDuration(appContext, uri).let { it.first to it.second }
            else -> null to null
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
                repos.groups.sendAttachment(groupId, myUid, attachment) { percent ->
                    setUpload(localId) { item -> item.copy(progress = percent) }
                }
                _state.update { it.copy(uploads = it.uploads.filterNot { u -> u.id == localId }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setUpload(localId) { item -> item.copy(error = errorText(e)) }
            }
        }
    }

    private fun setUpload(localId: String, change: (UploadItem) -> UploadItem) {
        _state.update { s ->
            s.copy(uploads = s.uploads.map { if (it.id == localId) change(it) else it })
        }
    }

    fun dismissUpload(localId: String) {
        _state.update { s -> s.copy(uploads = s.uploads.filterNot { it.id == localId }) }
    }

    companion object {
        fun factory(repos: Repositories, myUid: String, groupId: String, appContext: Context) = viewModelFactory {
            initializer { GroupChatViewModel(repos, myUid, groupId, appContext) }
        }
    }
}

// ---------------------------------------------------------------- info

data class GroupInfoState(
    val loading: Boolean = true,
    val group: GroupDoc? = null,
    /** False when the group no longer exists. */
    val exists: Boolean = true,
    /** True when reading the group failed, which happens after I am removed. */
    val removed: Boolean = false,
    val myRole: GroupRules.Role? = null,
    val members: List<GroupMember> = emptyList(),
    /** Display names by uid, filled in as profiles load. */
    val names: Map<String, String> = emptyMap(),
    val friendUids: Set<String> = emptySet(),
    val selected: Set<String> = emptySet(),
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** Set after I leave or the group is deleted. The screen goes back. */
    val closed: Boolean = false,
)

/**
 * Group info and admin actions. Each action re-checks the role through [GroupRules]
 * before it writes, and the rules check again on the server.
 */
class GroupInfoViewModel(
    private val repos: Repositories,
    private val myUid: String,
    private val groupId: String,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupInfoState())
    val state: StateFlow<GroupInfoState> = _state.asStateFlow()

    private val requestedNames = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repos.groups.observeGroup(groupId)
                .catch { _state.update { it.copy(loading = false, removed = true) } }
                .collect { doc ->
                    if (doc == null) {
                        _state.update { it.copy(loading = false, exists = false, group = null) }
                    } else {
                        _state.update { it.copy(loading = false, exists = true, group = doc) }
                    }
                }
        }
        viewModelScope.launch {
            repos.groups.observeMembers(groupId)
                .catch { _state.update { it.copy(loading = false, removed = true) } }
                .collect { members -> onMembers(members) }
        }
        viewModelScope.launch {
            repos.friends.observeFriends(myUid)
                .catch { e -> _state.update { it.copy(error = friendlyError(e)) } }
                .collect { links ->
                    val uids = links.map { it.peerUid }.toSet()
                    _state.update { it.copy(friendUids = uids) }
                    uids.forEach { loadName(it) }
                }
        }
    }

    private fun onMembers(members: List<GroupMember>) {
        val me = members.firstOrNull { it.uid == myUid }
        _state.update { it.copy(loading = false, members = members, myRole = me?.role) }
        members.map { it.uid }.forEach { loadName(it) }
    }

    private fun loadName(uid: String) {
        if (uid == myUid || !requestedNames.add(uid)) return
        viewModelScope.launch {
            val name = lookupName(repos, uid)
            if (name == null) {
                requestedNames.remove(uid)
            } else {
                _state.update { it.copy(names = it.names + (uid to name)) }
            }
        }
    }

    fun toggleSelected(uid: String) {
        _state.update { s ->
            s.copy(selected = if (uid in s.selected) s.selected - uid else s.selected + uid, error = null)
        }
    }

    fun addSelected() {
        val s = _state.value
        val group = s.group ?: return
        val targets = s.selected.toList()
        runAction {
            repos.groups.addMembers(
                groupId = groupId,
                myUid = myUid,
                groupName = group.name,
                actorRole = s.myRole,
                currentMembers = s.members.map { it.uid }.toSet(),
                friendUids = s.friendUids,
                targets = targets,
            )
            _state.update { it.copy(selected = emptySet(), notice = "Friends group mein add ho gaye.") }
        }
    }

    fun rename(newName: String) {
        val s = _state.value
        runAction {
            repos.groups.rename(groupId, s.myRole, newName, s.members.map { it.uid })
            _state.update { it.copy(notice = "Group ka naam badal gaya.") }
        }
    }

    fun onPictureChosen(uri: Uri) {
        val role = _state.value.myRole
        runAction {
            val bytes = withContext(Dispatchers.IO) { ImageUtils.compressForProfile(appContext, uri) }
                ?: throw IllegalArgumentException("Photo nahi khul paayi. Dusri photo chunein.")
            repos.groups.changePicture(groupId, role, bytes)
            _state.update { it.copy(notice = "Group photo badal gayi.") }
        }
    }

    fun removeMember(uid: String) {
        val role = _state.value.myRole
        runAction {
            repos.groups.removeMember(groupId, myUid, role, uid)
            _state.update { it.copy(notice = "Member group se hata diya gaya.") }
        }
    }

    fun promote(uid: String) {
        val s = _state.value
        val target = s.members.firstOrNull { it.uid == uid }?.role
        runAction {
            repos.groups.promote(groupId, myUid, s.myRole, uid, target)
            _state.update { it.copy(notice = "Member ko admin bana diya.") }
        }
    }

    fun demote(uid: String) {
        val s = _state.value
        val target = s.members.firstOrNull { it.uid == uid }?.role
        val admins = s.members.count { it.role == GroupRules.Role.ADMIN }
        runAction {
            repos.groups.demote(groupId, myUid, s.myRole, uid, target, admins)
            _state.update { it.copy(notice = "Admin ko member bana diya.") }
        }
    }

    fun leave() {
        val s = _state.value
        val admins = s.members.count { it.role == GroupRules.Role.ADMIN }
        runAction {
            repos.groups.leave(groupId, myUid, s.myRole, admins)
            _state.update { it.copy(closed = true) }
        }
    }

    fun deleteGroup() {
        val s = _state.value
        runAction {
            repos.groups.deleteGroup(groupId, myUid, s.myRole, s.members.map { it.uid })
            _state.update { it.copy(closed = true) }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(error = null, notice = null) }
    }

    /** Runs one action, with a busy flag and a readable error when it fails. */
    private fun runAction(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = errorText(e)) }
            }
        }
    }

    companion object {
        fun factory(repos: Repositories, myUid: String, groupId: String, appContext: Context) = viewModelFactory {
            initializer { GroupInfoViewModel(repos, myUid, groupId, appContext) }
        }
    }
}
