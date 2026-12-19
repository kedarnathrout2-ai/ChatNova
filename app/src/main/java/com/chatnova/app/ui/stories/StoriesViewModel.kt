package com.chatnova.app.ui.stories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.ChatRepository
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.Story
import com.chatnova.app.data.StoryDraft
import com.chatnova.app.data.StoryRules
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.friendlyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One person's stories in the list. Friends and everyone-stories are shown the same way. */
data class StoryRow(
    val ownerUid: String,
    val name: String,
    val photoUrl: String?,
    val stories: List<Story>,
    val ring: StoryRules.Ring,
    val isFriend: Boolean,
) {
    val latestMs: Long get() = stories.maxOf { it.createdAtMs }
}

data class StoriesUiState(
    val loading: Boolean = true,
    /** My own active stories, oldest first. */
    val mine: List<Story> = emptyList(),
    /** Other people's active stories, unseen first. */
    val rows: List<StoryRow> = emptyList(),
    val friendUids: Set<String> = emptySet(),
    val posting: Boolean = false,
    val postProgress: Int = 0,
    val error: String? = null,
    /** Profiles of people who viewed my current story. Empty unless the viewer is open on my story. */
    val viewers: List<UserProfile> = emptyList(),
)

/**
 * Stories list and actions. Data comes from live Firestore queries. Expiry is re-checked every minute
 * so a story disappears on time even without a new snapshot.
 */
class StoriesViewModel(
    private val repos: Repositories,
    private val myUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(StoriesUiState())
    val state: StateFlow<StoriesUiState> = _state.asStateFlow()

    private var feedItems: List<Story> = emptyList()
    private var everyoneItems: List<Story> = emptyList()
    private var myStories: List<Story> = emptyList()
    private var viewedIds: Set<String> = emptySet()
    private var friends: Set<String> = emptySet()
    private var profiles: Map<String, UserProfile> = emptyMap()
    private val requestedProfiles = HashSet<String>()
    private var nowMs = System.currentTimeMillis()
    private var viewersJob: Job? = null

    init {
        viewModelScope.launch {
            repos.friends.observeFriends(myUid)
                .catch { e -> fail(e) }
                .collect { links ->
                    friends = links.map { it.peerUid }.toSet()
                    _state.update { it.copy(friendUids = friends) }
                    rebuild()
                }
        }
        viewModelScope.launch {
            repos.stories.observeFeed(myUid)
                .catch { e -> fail(e) }
                .collect { list ->
                    feedItems = list
                    loadProfiles(list.map { it.ownerUid })
                    rebuild()
                }
        }
        viewModelScope.launch {
            repos.stories.observeEveryone()
                .catch { e -> fail(e) }
                .collect { list ->
                    everyoneItems = list
                    loadProfiles(list.map { it.ownerUid })
                    rebuild()
                }
        }
        viewModelScope.launch {
            repos.stories.observeMine(myUid)
                .catch { e -> fail(e) }
                .collect { list ->
                    myStories = list
                    rebuild()
                }
        }
        viewModelScope.launch {
            repos.stories.observeViewedIds(myUid)
                .catch { e -> fail(e) }
                .collect { ids ->
                    viewedIds = ids
                    rebuild()
                }
        }
        viewModelScope.launch {
            while (true) {
                delay(TICK_MS)
                nowMs = System.currentTimeMillis()
                rebuild()
            }
        }
    }

    /** Builds the visible lists from the latest snapshots. Expired and removed stories are dropped here. */
    private fun rebuild() {
        val now = nowMs
        val friendSet = friends
        val others = (feedItems.filter { it.ownerUid in friendSet } + everyoneItems)
            .filter { it.ownerUid != myUid && StoryRules.isActive(it.expiresAtMs, it.removed, now) }
            .distinctBy { it.id }
        val rows = others.groupBy { it.ownerUid }.map { (owner, list) ->
            val sorted = list.sortedBy { it.createdAtMs }
            val profile = profiles[owner]
            StoryRow(
                ownerUid = owner,
                name = profile?.fullName?.takeIf { it.isNotBlank() }
                    ?: profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                    ?: "ChatNova user",
                photoUrl = profile?.photoUrl,
                stories = sorted,
                ring = StoryRules.ring(sorted.map { it.id }, viewedIds),
                isFriend = owner in friendSet,
            )
        }.sortedWith(
            compareBy<StoryRow> { it.ring == StoryRules.Ring.SEEN }.thenByDescending { it.latestMs },
        )
        val mine = myStories
            .filter { StoryRules.isActive(it.expiresAtMs, it.removed, now) }
            .sortedBy { it.createdAtMs }
        _state.update { it.copy(loading = false, mine = mine, rows = rows) }
    }

    private fun loadProfiles(uids: List<String>) {
        val missing = uids.filter { it != myUid && it !in requestedProfiles }.distinct()
        if (missing.isEmpty()) return
        requestedProfiles.addAll(missing)
        viewModelScope.launch {
            try {
                profiles = profiles + repos.friends.profilesOf(missing)
                rebuild()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Names fall back to a generic label. The lookup is retried the next time this list loads.
                requestedProfiles.removeAll(missing.toSet())
            }
        }
    }

    private fun fail(e: Throwable) {
        _state.update { it.copy(loading = false, error = friendlyError(e)) }
    }

    /** Posts a text or photo/video story. [onDone] gets true when it is saved. */
    fun post(draft: StoryDraft, visibility: StoryRules.Visibility, onDone: (Boolean) -> Unit) {
        if (_state.value.posting) return
        _state.update { it.copy(posting = true, postProgress = 0, error = null) }
        viewModelScope.launch {
            try {
                repos.stories.post(myUid, friends.toList(), draft, visibility) { percent ->
                    _state.update { s -> s.copy(postProgress = percent) }
                }
                _state.update { it.copy(posting = false, postProgress = 0) }
                onDone(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(posting = false, postProgress = 0, error = (e as? IllegalArgumentException)?.message ?: friendlyError(e))
                }
                onDone(false)
            }
        }
    }

    fun deleteMine(story: Story, onDone: (Boolean) -> Unit) {
        if (story.ownerUid != myUid) return
        viewModelScope.launch {
            try {
                repos.stories.delete(story, friends.toList())
                onDone(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = friendlyError(e)) }
                onDone(false)
            }
        }
    }

    /** Records that I viewed someone else's story. Writes once per story. */
    fun markViewed(story: Story) {
        if (story.ownerUid == myUid) return
        viewModelScope.launch { repos.stories.markViewed(story, myUid) }
    }

    /** Sends a reply as a chat message. [onDone] gets null on success, or the line to show. */
    fun reply(story: Story, text: String, onDone: (String?) -> Unit) {
        val trimmed = text.trim()
        StoryRules.checkText(trimmed, required = true)?.let { problem ->
            onDone(problem)
            return
        }
        if (!StoryRules.canReply(story.ownerUid, myUid, friends.contains(story.ownerUid))) {
            onDone("Reply sirf friends ko bhej sakte hain.")
            return
        }
        viewModelScope.launch {
            try {
                repos.chats.sendStoryReply(
                    chatId = ChatRepository.chatIdFor(myUid, story.ownerUid),
                    myUid = myUid,
                    peerUid = story.ownerUid,
                    storyId = story.id,
                    text = trimmed,
                )
                onDone(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onDone(friendlyError(e))
            }
        }
    }

    /** Live list of who viewed one of my stories. Only the owner can read it. */
    fun watchViewers(story: Story) {
        if (story.ownerUid != myUid) return
        viewersJob?.cancel()
        viewersJob = viewModelScope.launch {
            repos.stories.observeViewers(story.id, myUid)
                .catch { _state.update { it.copy(viewers = emptyList()) } }
                .collect { uids ->
                    try {
                        val loaded = if (uids.isEmpty()) emptyMap() else repos.friends.profilesOf(uids)
                        _state.update { it.copy(viewers = uids.mapNotNull { uid -> loaded[uid] }) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _state.update { it.copy(viewers = emptyList()) }
                    }
                }
        }
    }

    fun stopWatchingViewers() {
        viewersJob?.cancel()
        viewersJob = null
        _state.update { it.copy(viewers = emptyList()) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    companion object {
        const val TICK_MS = 60_000L

        fun factory(repos: Repositories, myUid: String) = viewModelFactory {
            initializer { StoriesViewModel(repos, myUid) }
        }
    }
}

/** Short "how long ago" label for a story. Pure, so it can be unit tested. */
fun storyAgeLabel(createdAtMs: Long, nowMs: Long): String {
    val minutes = ((nowMs - createdAtMs) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> "Abhi abhi"
        minutes < 60L -> "$minutes min pehle"
        else -> "${minutes / 60L} ghante pehle"
    }
}
