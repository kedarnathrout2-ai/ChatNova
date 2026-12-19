package com.chatnova.app.ui.chat

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.ChatRepository
import com.chatnova.app.data.FriendRules
import com.chatnova.app.data.PeerPresence
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.util.MediaLimits
import com.chatnova.app.util.Presence
import com.chatnova.app.util.TimeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed interface PeerState {
    data object Loading : PeerState
    data object Missing : PeerState
    data class Found(val profile: UserProfile) : PeerState
}

/** One chat with one person. Messages are live from Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    repos: Repositories,
    peerUid: String,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit = {},
) {
    val myUid = repos.auth.currentUid
    val context = LocalContext.current

    val peerState by produceState<PeerState>(initialValue = PeerState.Loading, key1 = peerUid) {
        value = try {
            val profile = repos.users.getPublicProfile(peerUid)
            if (profile != null) PeerState.Found(profile) else PeerState.Missing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PeerState.Missing
        }
    }

    val title = (peerState as? PeerState.Found)?.profile?.fullName ?: "Chat"

    // Live last-seen data for the peer. Null means hidden (setting off, no data, or an error).
    val presence by produceState<PeerPresence?>(initialValue = null, key1 = peerUid) {
        repos.users.observeLastSeen(peerUid).collect { value = it }
    }
    // Re-check "online" every 30 seconds so it turns to "last seen" without a new write.
    val nowTick by produceState(initialValue = System.currentTimeMillis(), key1 = Unit) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val presenceText = Presence.line(presence, nowTick)

    if (myUid == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                        }
                    },
                )
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    icon = Icons.Filled.Person,
                    title = "Dobara sign in karein",
                    body = "Aapka sign-in khatam ho gaya hai.",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        return
    }

    val vm: ChatViewModel = viewModel(
        key = "chat_${myUid}_$peerUid",
        factory = ChatViewModel.factory(repos, myUid, peerUid, context.applicationContext),
    )
    val state by vm.state.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }

    // Export: hand the text to the phone's share sheet, then clear it so it opens only once.
    LaunchedEffect(state.exportShare) {
        state.exportShare?.let { share ->
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = share.mime
                putExtra(Intent.EXTRA_TEXT, share.body)
                putExtra(Intent.EXTRA_SUBJECT, "ChatNova chat backup")
            }
            context.startActivity(Intent.createChooser(intent, "Chat share karein"))
            vm.consumeExport()
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title)
                        presenceText?.let { line ->
                            Text(text = line, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
                actions = {
                    if (peerState is PeerState.Found) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Aur options")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Message schedule karein") },
                                    onClick = {
                                        menuOpen = false
                                        vm.openSchedule()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Wallpaper badlein") },
                                    onClick = {
                                        menuOpen = false
                                        vm.openWallpaper()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Chat backup (text)") },
                                    onClick = {
                                        menuOpen = false
                                        vm.exportChat(json = false, peerLabel = title)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Chat backup (JSON)") },
                                    onClick = {
                                        menuOpen = false
                                        vm.exportChat(json = true, peerLabel = title)
                                    },
                                )
                            }
                        }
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
            when (peerState) {
                PeerState.Loading -> FullScreenLoading()
                PeerState.Missing -> EmptyState(
                    icon = Icons.Filled.Person,
                    title = "Profile nahi mili",
                    body = "Ye user ab available nahi hai, ya profile abhi load nahi ho saki.",
                    modifier = Modifier.fillMaxSize(),
                )
                is PeerState.Found -> ChatBody(
                    vm = vm,
                    state = state,
                    onOpenProfile = { onOpenProfile(peerUid) },
                    onOpenUser = onOpenProfile,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBody(
    vm: ChatViewModel,
    state: ChatUiState,
    onOpenProfile: () -> Unit,
    onOpenUser: (String) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val canMessage = FriendRules.canMessage(state.relation)
    var attachMenuOpen by remember { mutableStateOf(false) }
    val dictation = remember { DictationController(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { dictation.destroy() }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let(vm::sendPicked) }
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(vm::sendPicked) }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.startVoice() else vm.onMicDenied()
    }
    val dictationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.setDictating(true)
            dictation.start(onText = vm::onDictated, onFail = vm::onDictationFailed)
        } else {
            vm.onDictationFailed("Mic ki permission chahiye bolkar likhne ke liye.")
        }
    }
    // Location: either the precise or the rough permission is enough for a one-time fix.
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) vm.shareLocation() else vm.onLocationDenied()
    }

    // Newest message is shown at the bottom; reverseLayout keeps the list pinned there.
    val newestFirst = state.messages.asReversed()
    val wallpaper = Wallpapers.byKey(state.wallpaper)
    val now = System.currentTimeMillis()

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Brush.verticalGradient(wallpaper.colors.map { Color(it) })),
        ) {
            when {
                state.loading -> FullScreenLoading()
                state.messages.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Chat,
                    title = "Abhi koi message nahi",
                    body = "Pehla message bhejiye. Jab wo jawab denge, yahin dikhega.",
                    modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(newestFirst, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            translation = state.translations[message.id],
                            translating = state.translating == message.id,
                            onOpenUser = onOpenUser,
                            onLongPress = { vm.openActions(message) },
                        )
                    }
                }
            }
        }

        state.uploads.forEach { item ->
            UploadRow(item = item, onDismiss = vm::dismissUpload)
        }

        if (!state.loading && !canMessage) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ye chat sirf friends ke beech hai. Friend bane tabhi message ja sakta hai.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenProfile) { Text("Profile") }
            }
        }

        if (state.peerTyping) {
            Text(
                text = "Likh rahe hain...",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (state.locating) {
            Text(
                text = "Location le rahe hain...",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (state.dictating) {
            Text(
                text = "Sun rahe hain... boliye, phir input box mein text aayega.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (state.suggesting) {
            Text(
                text = "Reply soch rahe hain...",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        state.notice?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
        state.error?.let { ErrorLine(text = it, modifier = Modifier.padding(horizontal = 16.dp)) }

        // Smart reply chips: tapping one only fills the input box. Nothing is sent by itself.
        if (state.suggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.suggestions) { suggestion ->
                        AssistChip(
                            onClick = { vm.useSuggestion(suggestion) },
                            label = { Text(suggestion) },
                        )
                    }
                }
                IconButton(onClick = vm::dismissSuggestions) {
                    Icon(Icons.Filled.Close, contentDescription = "Suggestions band karein")
                }
            }
        }

        state.replyingTo?.let { target ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Reply: " + replySnippet(target),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = vm::cancelReply) {
                    Icon(Icons.Filled.Close, contentDescription = "Reply band karein")
                }
            }
        }

        state.editing?.let {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Message edit kar rahe hain (15 minute ke andar hi ho sakta hai).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = vm::cancelEdit) {
                    Icon(Icons.Filled.Close, contentDescription = "Edit band karein")
                }
            }
        }

        // Writing helpers work on whatever is in the input box. Nothing is sent by them.
        if (canMessage && state.input.isNotBlank() && state.editing == null && !state.recording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { vm.writingHelp("caption") }, enabled = !state.writingBusy) {
                    Text("Caption idea")
                }
                TextButton(onClick = { vm.writingHelp("write") }, enabled = !state.writingBusy) {
                    Text("Behtar likhein")
                }
            }
        }

        // Dialogs (text-only labels, no emoji).
        state.actionFor?.let { target ->
            AlertDialog(
                onDismissRequest = vm::closeActions,
                title = { Text("Message") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (target.pending) {
                            Text("Ye message abhi ja raha hai. Thodi der baad try karein.")
                        } else {
                            if (canMessage && !target.deleted) {
                                TextButton(onClick = { vm.startReply(target) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Reply karein")
                                }
                            }
                            if (canMessage && EditRules.canEdit(target.mine, target.plainText, target.deleted, target.timeMs, now)) {
                                TextButton(onClick = { vm.startEdit(target) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Edit karein")
                                }
                            }
                            if (!target.deleted) {
                                Text("Reaction", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                ) {
                                    ReactionRules.ALLOWED.forEach { key ->
                                        TextButton(onClick = { vm.react(target, key) }) {
                                            val mark = if (target.myReaction == key) " (aap)" else ""
                                            Text(ReactionRules.label(key) + mark)
                                        }
                                    }
                                }
                            }
                            if (!target.deleted && target.plainText) {
                                TextButton(onClick = { vm.openForward(target) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Forward karein")
                                }
                            }
                            if (!target.deleted && target.plainText && target.text.isNotBlank()) {
                                TextButton(onClick = { vm.translate(target, "English") }, modifier = Modifier.fillMaxWidth()) {
                                    Text("English mein translate karein")
                                }
                                TextButton(onClick = { vm.translate(target, "Hindi") }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Hindi mein translate karein")
                                }
                            }
                            if (!target.mine && !target.deleted && target.plainText && target.text.isNotBlank()) {
                                TextButton(onClick = { vm.suggestReplies(target) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Smart reply suggestions")
                                }
                            }
                            TextButton(onClick = { vm.askDelete(target, forAll = false) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Mere liye delete karein")
                            }
                            if (target.mine && !target.deleted) {
                                TextButton(onClick = { vm.askDelete(target, forAll = true) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Sabke liye delete karein")
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = vm::closeActions) { Text("Band karein") } },
            )
        }

        if (state.confirmDelete != null) {
            val forAll = state.confirmDeleteForAll
            AlertDialog(
                onDismissRequest = vm::cancelDelete,
                title = { Text(if (forAll) "Sabke liye delete karein?" else "Mere liye delete karein?") },
                text = {
                    Text(
                        if (forAll) {
                            "Ye message sabke liye hat jayega aur text khatam ho jayega."
                        } else {
                            "Ye message sirf aapki screen se hatega. Doosre ko dikhta rahega."
                        },
                    )
                },
                confirmButton = { TextButton(onClick = vm::confirmDelete) { Text("Delete") } },
                dismissButton = { TextButton(onClick = vm::cancelDelete) { Text("Cancel") } },
            )
        }

        state.forwardChoices?.let { choices ->
            AlertDialog(
                onDismissRequest = vm::closeForward,
                title = { Text("Kis chat mein forward karein?") },
                text = {
                    if (choices.isEmpty()) {
                        Text("Koi aur chat nahi mili. Pehle kisi friend se chat shuru karein.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(choices, key = { it.chatId }) { chat ->
                                TextButton(onClick = { vm.forwardTo(chat) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(text = chat.lastMessage.ifBlank { "Chat" }, maxLines = 1)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = vm::closeForward) { Text("Band karein") } },
            )
        }

        if (state.scheduleOpen) {
            AlertDialog(
                onDismissRequest = vm::closeSchedule,
                title = { Text("Message schedule karein") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = if (state.input.isBlank()) {
                                "Pehle input box mein message likhein, phir time chunein."
                            } else {
                                "Message: " + state.input.trim()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Kab bhejna hai?", style = MaterialTheme.typography.labelLarge)
                        TextButton(
                            onClick = { vm.scheduleMessage(state.input, System.currentTimeMillis() + 10 * 60_000L) },
                            enabled = !state.sending,
                        ) { Text("10 minute baad") }
                        TextButton(
                            onClick = { vm.scheduleMessage(state.input, System.currentTimeMillis() + 60 * 60_000L) },
                            enabled = !state.sending,
                        ) { Text("1 ghante baad") }
                        TextButton(
                            onClick = { vm.scheduleMessage(state.input, tomorrowMorningMs()) },
                            enabled = !state.sending,
                        ) { Text("Kal subah 9 baje") }
                        if (state.scheduled.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Scheduled messages", style = MaterialTheme.typography.labelLarge)
                            state.scheduled.forEach { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = item.text, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                        Text(text = scheduledStamp(item.sendAtMs), style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = { vm.cancelScheduled(item) }) { Text("Cancel") }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Scheduled message us time par server se bheja jaata hai. Der ho sakti hai, lagbhag ek minute tak.",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                confirmButton = { TextButton(onClick = vm::closeSchedule) { Text("Band karein") } },
            )
        }

        if (state.wallpaperOpen) {
            AlertDialog(
                onDismissRequest = vm::closeWallpaper,
                title = { Text("Wallpaper chunein") },
                text = {
                    Column {
                        Wallpapers.ALL.forEach { wp ->
                            TextButton(onClick = { vm.setWallpaper(wp.key) }, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Brush.verticalGradient(wp.colors.map { Color(it) })),
                                    ) {}
                                    Spacer(Modifier.width(12.dp))
                                    Text(if (wp.key == state.wallpaper) "${wp.label} (chuna hua)" else wp.label)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = vm::closeWallpaper) { Text("Band karein") } },
            )
        }

        state.writingMode?.let { mode ->
            AlertDialog(
                onDismissRequest = vm::closeWriting,
                title = { Text(if (mode == "caption") "Caption ideas" else "Behtar likhawat") },
                text = {
                    if (state.writingBusy) {
                        CircularProgressIndicator()
                    } else {
                        Text(state.writingResult.orEmpty())
                    }
                },
                confirmButton = {
                    if (state.writingResult != null) {
                        TextButton(onClick = vm::useWritingResult) { Text("Input mein daalein") }
                    }
                },
                dismissButton = { TextButton(onClick = vm::closeWriting) { Text("Band karein") } },
            )
        }

        // Preview before anything is sent: the coordinates go out only after Send.
        state.pendingLocation?.let { fix ->
            AlertDialog(
                onDismissRequest = vm::cancelLocation,
                title = { Text("Location bhejein?") },
                text = {
                    Text(
                        "Aapki abhi ki location ek map link ke roop mein bheji jayegi:\n" +
                            String.format(Locale.US, "%.5f, %.5f", fix.lat, fix.lng),
                    )
                },
                confirmButton = { TextButton(onClick = vm::confirmLocation) { Text("Send") } },
                dismissButton = { TextButton(onClick = vm::cancelLocation) { Text("Cancel") } },
            )
        }

        // Friends-only contact picker. The list comes from the real friends list.
        state.contactChoices?.let { choices ->
            AlertDialog(
                onDismissRequest = vm::closeContactPicker,
                title = { Text("Friend ka contact bhejein") },
                text = {
                    when {
                        state.contactLoading -> CircularProgressIndicator()
                        choices.isEmpty() -> Text("Is chat ke alawa koi aur friend nahi hai jise share karein.")
                        else -> LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(choices, key = { it.uid }) { profile ->
                                TextButton(
                                    onClick = { vm.sendContact(profile) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = profile.fullName.ifEmpty { "Naam nahi hai" } +
                                            if (profile.username.isNotEmpty()) " (@${profile.username})" else "",
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = vm::closeContactPicker) { Text("Band karein") } },
            )
        }

        if (state.recording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recording ho rahi hai",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.stopVoice(send = false) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Recording hatayein")
                }
                IconButton(onClick = { vm.stopVoice(send = true) }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Voice bhejiye")
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(onClick = { attachMenuOpen = true }, enabled = canMessage && !state.sending) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Attach karein")
                    }
                    DropdownMenu(expanded = attachMenuOpen, onDismissRequest = { attachMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Photo ya video") },
                            onClick = {
                                attachMenuOpen = false
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Document (PDF, Word, Excel)") },
                            onClick = {
                                attachMenuOpen = false
                                documentPicker.launch(MediaLimits.pickableTypes)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Location bhejein") },
                            onClick = {
                                attachMenuOpen = false
                                locationPermission.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Friend ka contact") },
                            onClick = {
                                attachMenuOpen = false
                                vm.openContactPicker()
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = state.input,
                    onValueChange = vm::onInputChange,
                    placeholder = { Text(if (state.editing != null) "Message edit karein" else "Message likhiye") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    enabled = canMessage,
                )
                Spacer(Modifier.width(8.dp))
                if (state.input.isBlank()) {
                    IconButton(
                        onClick = {
                            if (state.dictating) {
                                dictation.stop()
                                vm.setDictating(false)
                            } else {
                                dictationPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = canMessage && !state.sending,
                    ) {
                        Icon(
                            Icons.Filled.Create,
                            contentDescription = if (state.dictating) "Bolna band karein" else "Bolkar likhein",
                        )
                    }
                    IconButton(
                        onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                        enabled = canMessage && !state.sending,
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = "Voice note banaiye")
                    }
                } else {
                    IconButton(
                        onClick = vm::send,
                        enabled = canMessage && !state.sending,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Bhejiye")
                    }
                }
            }
        }
    }
}

private fun replySnippet(target: UiMessage): String = when {
    target.deleted -> ChatRepository.DELETED_PREVIEW
    target.plainText -> target.text
    else -> "Attachment"
}

private fun tomorrowMorningMs(): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun scheduledStamp(ms: Long): String = SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(ms))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: UiMessage,
    translation: String?,
    translating: Boolean,
    onOpenUser: (String) -> Unit,
    onLongPress: () -> Unit,
) {
    val background = if (message.mine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = {}, onLongClick = onLongPress),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                message.replyPreview?.let { preview ->
                    Text(
                        text = "Reply: $preview",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (message.forwarded && !message.deleted) {
                    Text(
                        text = "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                    )
                }
                if (message.deleted) {
                    Text(
                        text = "Ye message delete ho gaya",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                    )
                } else {
                    val hasAttachment = message.shareKind != null || message.kind != null
                    when {
                        message.shareKind == "location" -> LocationBubble(message.lat, message.lng)
                        message.shareKind == "contact" -> ContactBubble(
                            name = message.contactName,
                            username = message.contactUsername,
                            contactUid = message.contactUid,
                            onOpenProfile = onOpenUser,
                        )
                        message.kind != null -> MediaContent(message)
                    }
                    if (hasAttachment && message.text.isNotBlank()) Spacer(Modifier.height(4.dp))
                    if (!hasAttachment || message.text.isNotBlank()) {
                        Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (translating) {
                    Text(text = "Translate ho raha hai...", style = MaterialTheme.typography.labelSmall)
                }
                translation?.let {
                    Text(
                        text = "Translation: $it",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                    )
                }
                if (message.reactionCounts.isNotEmpty()) {
                    Text(
                        text = message.reactionCounts.entries.joinToString("   ") {
                            ReactionRules.label(it.key) + " " + it.value
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (message.edited && !message.deleted) {
                        Text(
                            text = "(edited)",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = TimeFormat.clock(message.timeMs),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.End,
                    )
                    if (message.mine) {
                        Spacer(Modifier.width(4.dp))
                        StatusIcon(message)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(message: UiMessage) {
    when {
        message.pending -> Text(
            text = "...",
            style = MaterialTheme.typography.labelSmall,
        )
        message.read -> Icon(
            Icons.Filled.DoneAll,
            contentDescription = "Padha gaya",
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        else -> Icon(
            Icons.Filled.Done,
            contentDescription = "Bhej diya",
            modifier = Modifier.size(14.dp),
        )
    }
}
