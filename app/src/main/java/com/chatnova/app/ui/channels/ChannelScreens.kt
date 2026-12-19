package com.chatnova.app.ui.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.Channel
import com.chatnova.app.data.ChannelNotFoundException
import com.chatnova.app.data.ChannelPost
import com.chatnova.app.data.ChannelRepository
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.friendlyError
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.util.TimeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Reactions are fixed: a reader sets one of these or removes it. */
private val REACTIONS = listOf("like" to "Like", "love" to "Love", "laugh" to "Laugh")

private const val NAME_MAX = 60
private const val DESCRIPTION_MAX = 300
private const val POST_MAX = 4000

data class ChannelsUiState(
    val loading: Boolean = true,
    val channels: List<Channel> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

/** Channels the user follows. Built only from real subscription documents. */
class ChannelsViewModel(
    private val repo: ChannelRepository,
    private val myUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(ChannelsUiState())
    val state: StateFlow<ChannelsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repo.observeMySubscriptions(myUid).collectLatest { ids ->
                    val list = ids.mapNotNull { id -> repo.getChannel(id) }
                    _state.update { it.copy(loading = false, channels = list) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
    }

    fun create(name: String, description: String, onCreated: (String) -> Unit) {
        val cleanName = name.trim()
        val cleanDescription = description.trim()
        if (cleanName.isEmpty() || cleanName.length > NAME_MAX) {
            _state.update { it.copy(error = "Channel ka naam 1 se $NAME_MAX letters mein likhiye.") }
            return
        }
        if (cleanDescription.length > DESCRIPTION_MAX) {
            _state.update { it.copy(error = "Description $DESCRIPTION_MAX letters se kam rakhiye.") }
            return
        }
        action(success = { id -> onCreated(id) }) { repo.createChannel(myUid, cleanName, cleanDescription) }
    }

    /** Join by ID. The ID must belong to an existing channel. */
    fun join(channelId: String, onJoined: (String) -> Unit) {
        val id = channelId.trim()
        if (id.isEmpty()) {
            _state.update { it.copy(error = "Channel ID likhiye.") }
            return
        }
        action(success = { onJoined(id) }) { repo.join(myUid, id) }
    }

    private fun <T> action(success: (T) -> Unit, block: suspend () -> T) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val result = block()
                _state.update { it.copy(busy = false) }
                success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ChannelNotFoundException) {
                _state.update { it.copy(busy = false, error = "Ye channel nahi mila. ID dobara check karein.") }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = friendlyError(e)) }
            }
        }
    }

    companion object {
        fun factory(repo: ChannelRepository, myUid: String) = viewModelFactory {
            initializer { ChannelsViewModel(repo, myUid) }
        }
    }
}

data class ChannelUiState(
    val loading: Boolean = true,
    val channel: Channel? = null,
    val missing: Boolean = false,
    val subscribed: Boolean = false,
    val posts: List<ChannelPost> = emptyList(),
    val input: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

private data class Access(val channel: Channel?, val subscribed: Boolean)

/** One channel: details, join or leave, posts (owner writes), reactions. */
class ChannelViewModel(
    private val repo: ChannelRepository,
    private val myUid: String,
    private val channelId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(ChannelUiState())
    val state: StateFlow<ChannelUiState> = _state.asStateFlow()

    private val access: Flow<Access> = combine(
        repo.observeChannel(channelId),
        repo.observeIsSubscribed(channelId, myUid),
    ) { channel, subscribed -> Access(channel, subscribed) }

    init {
        observe(access) { a ->
            _state.update {
                it.copy(loading = false, channel = a.channel, missing = a.channel == null, subscribed = a.subscribed)
            }
        }
        // Posts are read only by the owner and subscribers. Others never open the posts listener.
        observe(
            access.flatMapLatest { a ->
                val channel = a.channel
                if (channel != null && (a.subscribed || channel.ownerUid == myUid)) {
                    repo.observePosts(channelId)
                } else {
                    flowOf(emptyList<ChannelPost>())
                }
            },
        ) { posts -> _state.update { it.copy(posts = posts) } }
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

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value.take(POST_MAX + 1)) }
    }

    /** Owner only. The rules refuse anyone else. */
    fun post() {
        val channel = _state.value.channel ?: return
        if (channel.ownerUid != myUid) {
            _state.update { it.copy(error = "Sirf channel owner post kar sakta hai.") }
            return
        }
        val text = _state.value.input.trim()
        if (text.isEmpty() || text.length > POST_MAX) {
            _state.update { it.copy(error = "Post 1 se $POST_MAX letters ka hona chahiye.") }
            return
        }
        action(success = { _state.update { it.copy(input = "") } }) { repo.post(channelId, myUid, text) }
    }

    fun join() = action(success = {}) { repo.join(myUid, channelId) }

    fun leave() {
        if (_state.value.channel?.ownerUid == myUid) {
            _state.update { it.copy(error = "Owner channel chhod nahi sakta.") }
            return
        }
        action(success = {}) { repo.leave(myUid, channelId) }
    }

    /** Tapping the same reaction again removes it. */
    fun react(post: ChannelPost, reaction: String) {
        val next = if (post.reactions[myUid] == reaction) null else reaction
        action(success = {}) { repo.react(channelId, post.id, myUid, next) }
    }

    private fun <T> action(success: (T) -> Unit, block: suspend () -> T) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val result = block()
                _state.update { it.copy(busy = false) }
                success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ChannelNotFoundException) {
                _state.update { it.copy(busy = false, error = "Ye channel nahi mila.") }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = friendlyError(e)) }
            }
        }
    }

    companion object {
        fun factory(repo: ChannelRepository, myUid: String, channelId: String) = viewModelFactory {
            initializer { ChannelViewModel(repo, myUid, channelId) }
        }
    }
}

/** Channels the user follows, with join by ID and create. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsListScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
    onOpenChannel: (String) -> Unit,
) {
    val vm: ChannelsViewModel = viewModel(
        key = "channels_$myUid",
        factory = ChannelsViewModel.factory(repos.channels, myUid),
    )
    val state by vm.state.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var joinId by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Channels") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    text = "Channel mein sirf owner post karta hai. Subscribers padh sakte hain aur reaction de sakte hain. Channel public list mein nahi hai, sirf ID se milta hai.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { showCreate = true }, enabled = !state.busy) {
                    Text("Naya channel banaiye")
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = joinId,
                    onValueChange = { joinId = it.trim() },
                    label = { Text("Channel ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { vm.join(joinId) { id -> onOpenChannel(id) } },
                    enabled = joinId.isNotBlank() && !state.busy,
                ) {
                    Text("ID se join karein")
                }
                ErrorLine(text = state.error)
            }
            if (state.loading) {
                item { CircularProgressIndicator() }
            } else if (state.channels.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Notifications,
                        title = "Abhi koi channel nahi",
                        body = "Naya channel banaiye, ya kisi owner se Channel ID lekar join karein.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                items(state.channels, key = { it.id }) { channel ->
                    ChannelRow(
                        channel = channel,
                        isOwner = channel.ownerUid == myUid,
                        onClick = { onOpenChannel(channel.id) },
                    )
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Naya channel") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(NAME_MAX + 1) },
                        label = { Text("Naam (1 se $NAME_MAX letters)") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(DESCRIPTION_MAX + 1) },
                        label = { Text("Description (optional)") },
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.create(name, description) { id ->
                            showCreate = false
                            onOpenChannel(id)
                        }
                    },
                    enabled = name.isNotBlank() && !state.busy,
                ) { Text("Banaiye") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChannelRow(channel: Channel, isOwner: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        TextButton(onClick = onClick) {
            Text(text = channel.name, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            text = "Subscribers: ${channel.subscriberCount}" + if (isOwner) " | Aap owner hain" else "",
            style = MaterialTheme.typography.bodySmall,
        )
        if (isOwner) {
            Text(
                text = "Channel ID (doosron ko dene ke liye): ${channel.id}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** One channel. Posts show only to the owner and subscribers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    repos: Repositories,
    myUid: String,
    channelId: String,
    onBack: () -> Unit,
) {
    val vm: ChannelViewModel = viewModel(
        key = "channel_${myUid}_$channelId",
        factory = ChannelViewModel.factory(repos.channels, myUid, channelId),
    )
    val state by vm.state.collectAsState()
    val channel = state.channel
    val isOwner = channel != null && channel.ownerUid == myUid
    val canRead = isOwner || state.subscribed

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(channel?.name ?: "Channel") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.loading -> FullScreenLoading()
                state.missing || channel == null -> EmptyState(
                    icon = Icons.Filled.Notifications,
                    title = "Channel nahi mila",
                    body = "ID check karein. Ho sakta hai channel hata diya gaya ho.",
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    Text(
                        text = channel.description.ifEmpty { "Is channel ki koi description nahi hai." },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(text = "Subscribers: ${channel.subscriberCount}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = when {
                            isOwner -> "Aap is channel ke owner hain. Post yahin likhiye."
                            state.subscribed -> "Aap subscribe hain. Sirf owner post karta hai."
                            else -> "Posts dekhne ke liye join karein."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (isOwner) {
                        Text(
                            text = "Channel ID: ${channel.id}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!isOwner) {
                        Row(modifier = Modifier.padding(top = 4.dp)) {
                            if (state.subscribed) {
                                OutlinedButton(onClick = vm::leave, enabled = !state.busy) { Text("Chhod dein") }
                            } else {
                                Button(onClick = vm::join, enabled = !state.busy) { Text("Join karein") }
                            }
                        }
                    }
                    ErrorLine(text = state.error)

                    if (canRead) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.posts, key = { it.id }) { post ->
                                PostCard(
                                    post = post,
                                    myUid = myUid,
                                    busy = state.busy,
                                    onReact = { reaction -> vm.react(post, reaction) },
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    if (isOwner) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = state.input,
                                onValueChange = vm::onInputChange,
                                placeholder = { Text("Post likhiye") },
                                modifier = Modifier.weight(1f),
                                maxLines = 4,
                            )
                            IconButton(
                                onClick = vm::post,
                                enabled = state.input.isNotBlank() && !state.busy,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Post bhejiye")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCard(post: ChannelPost, myUid: String, busy: Boolean, onReact: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = post.text, style = MaterialTheme.typography.bodyLarge)
        Text(text = TimeFormat.listTime(post.createdAtMs), style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            REACTIONS.forEach { (key, label) ->
                val count = post.reactions.values.count { it == key }
                val mine = post.reactions[myUid] == key
                val text = "$label ($count)"
                if (mine) {
                    FilledTonalButton(onClick = { onReact(key) }, enabled = !busy) { Text(text) }
                } else {
                    TextButton(onClick = { onReact(key) }, enabled = !busy) { Text(text) }
                }
            }
        }
    }
}
