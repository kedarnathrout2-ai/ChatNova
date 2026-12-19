package com.chatnova.app.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.ChatSummary
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.friendlyError
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.TimeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatListItem(val summary: ChatSummary, val peer: UserProfile?)

data class ChatsListState(
    val loading: Boolean = true,
    val items: List<ChatListItem> = emptyList(),
    val error: String? = null,
)

/** Live list of my chats. Peer profiles are loaded once and cached in memory. */
class ChatsListViewModel(
    private val repos: Repositories,
    private val myUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatsListState())
    val state: StateFlow<ChatsListState> = _state.asStateFlow()

    private val profiles = mutableMapOf<String, UserProfile>()

    init {
        viewModelScope.launch {
            repos.chats.observeChats(myUid)
                .catch { e -> _state.update { it.copy(loading = false, error = friendlyError(e)) } }
                .collect { chats ->
                    for (uid in chats.map { it.peerUid }.distinct()) {
                        if (!profiles.containsKey(uid)) loadProfile(uid)
                    }
                    _state.update {
                        it.copy(
                            loading = false,
                            error = null,
                            items = chats.map { c -> ChatListItem(c, profiles[c.peerUid]) },
                        )
                    }
                }
        }
    }

    private suspend fun loadProfile(uid: String) {
        try {
            repos.users.getPublicProfile(uid)?.let { profiles[uid] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not cached, so the next update tries again.
        }
    }

    companion object {
        fun factory(repos: Repositories, myUid: String) = viewModelFactory {
            initializer { ChatsListViewModel(repos, myUid) }
        }
    }
}

/** Chats tab. Shows real chats only; the empty state appears when there are none. */
@Composable
fun ChatsListScreen(
    repos: Repositories,
    myUid: String,
    onOpenSearch: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenGroups: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    onOpenChannels: () -> Unit = {},
) {
    val vm: ChatsListViewModel = viewModel(
        key = "chats_list_$myUid",
        factory = ChatsListViewModel.factory(repos, myUid),
    )
    val state by vm.state.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "Chats", style = MaterialTheme.typography.headlineSmall)
            Row {
                IconButton(onClick = onOpenContacts) {
                    Icon(Icons.Filled.Person, contentDescription = "Contacts")
                }
                IconButton(onClick = onOpenChannels) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Channels")
                }
                IconButton(onClick = onOpenGroups) {
                    Icon(Icons.Filled.Group, contentDescription = "Groups")
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            }
        }

        state.error?.let { ErrorLine(text = it, modifier = Modifier.padding(horizontal = 16.dp)) }

        when {
            state.loading -> FullScreenLoading()
            state.items.isEmpty() -> EmptyState(
                icon = Icons.Filled.Chat,
                title = "Koi chat nahi",
                body = "Search se kisi user ko dhundhiye, uska profile kholiye aur message bhejiye.",
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.items, key = { it.summary.chatId }) { item ->
                    ChatRow(item = item, onClick = { onOpenChat(item.summary.peerUid) })
                }
            }
        }
    }
}

@Composable
private fun ChatRow(item: ChatListItem, onClick: () -> Unit) {
    val name = item.peer?.fullName?.takeIf { it.isNotBlank() } ?: "User"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = item.peer?.photoUrl, name = name, avatarSize = 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.summary.lastMessage,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = TimeFormat.listTime(item.summary.lastMessageAtMs),
                style = MaterialTheme.typography.labelSmall,
            )
            if (item.summary.unread > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp).size(22.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = if (item.summary.unread > 99) "99+" else item.summary.unread.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
