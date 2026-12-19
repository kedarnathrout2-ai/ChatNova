@file:OptIn(ExperimentalMaterial3Api::class)

package com.chatnova.app.ui.groups

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.GroupListItem
import com.chatnova.app.data.GroupMember
import com.chatnova.app.data.GroupRules
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.chat.MediaContent
import com.chatnova.app.ui.chat.UploadRow
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.MediaLimits
import com.chatnova.app.util.TimeFormat

// ---------------------------------------------------------------- list

@Composable
fun GroupListScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onCreate: () -> Unit,
) {
    val vm: GroupListViewModel = viewModel(
        key = "groups_$myUid",
        factory = GroupListViewModel.factory(repos, myUid),
    )
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Groups") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreate) {
                Icon(Icons.Filled.Add, contentDescription = "Naya group banayein")
            }
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.padding(padding)) { FullScreenLoading() }
            state.items.isEmpty() -> EmptyState(
                icon = Icons.Filled.Group,
                title = if (state.error != null) "Groups nahi khul paaye" else "Abhi koi group nahi",
                body = state.error ?: "Naya group banayein, ya friends ko group mein jodiye.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(modifier = Modifier.padding(padding)) {
                items(state.items, key = { it.groupId }) { item ->
                    GroupRow(item = item, onClick = { onOpenGroup(item.groupId) })
                }
            }
        }
    }
}

@Composable
private fun GroupRow(item: GroupListItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = null, name = item.name)
        Spacer(Modifier.width(12.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------- create

@Composable
fun CreateGroupScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
) {
    val context = LocalContext.current
    val vm: CreateGroupViewModel = viewModel(
        key = "create_group_$myUid",
        factory = CreateGroupViewModel.factory(repos, myUid, context.applicationContext),
    )
    val state by vm.state.collectAsState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onPictureChosen(uri)
    }

    // Open the group only when nothing needs to be read first.
    LaunchedEffect(state.createdGroupId, state.notice) {
        val id = state.createdGroupId
        if (id != null && state.notice == null) onCreated(id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Naya group") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileAvatar(
                photoUrl = null,
                name = state.name.ifBlank { "G" },
                avatarSize = 96.dp,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !state.busy,
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.picture == null) "Group photo chunein" else "Photo badlein")
                }
                if (state.picture != null) {
                    TextButton(onClick = vm::clearPicture, enabled = !state.busy) {
                        Text("Hata dein")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.name,
                onValueChange = vm::onNameChange,
                label = { Text("Group ka naam") },
                singleLine = true,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Naam ${GroupRules.NAME_MAX} akshar tak. Group banane ke baad aap hi admin honge.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start,
            )
            ErrorLine(state.error, Modifier.padding(top = 8.dp))
            if (state.notice != null) {
                Spacer(Modifier.height(12.dp))
                Text(state.notice ?: "", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { state.createdGroupId?.let(onCreated) }) {
                    Text("Group kholiye")
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = vm::create,
                enabled = !state.busy && state.notice == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.busy) "Ban raha hai..." else "Group banayein")
            }
        }
    }
}

// ---------------------------------------------------------------- group chat

@Composable
fun GroupChatScreen(
    repos: Repositories,
    myUid: String,
    groupId: String,
    onBack: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    val context = LocalContext.current
    val vm: GroupChatViewModel = viewModel(
        key = "group_chat_${myUid}_$groupId",
        factory = GroupChatViewModel.factory(repos, myUid, groupId, context.applicationContext),
    )
    val state by vm.state.collectAsState()
    var showAttach by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendPicked(uri)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.sendPicked(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.groupName.ifBlank { "Group" }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenInfo) {
                        Icon(Icons.Filled.Info, contentDescription = "Group ki jaankari")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.padding(padding)) { FullScreenLoading() }
            !state.exists -> EmptyState(
                icon = Icons.Filled.Group,
                title = "Group available nahi hai",
                body = "Ye group ab nahi hai.",
                modifier = Modifier.padding(padding),
            )
            state.removed -> EmptyState(
                icon = Icons.Filled.Group,
                title = "Aap ab is group mein nahi hain",
                body = "Purane messages ab nahi dikhenge.",
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    reverseLayout = true,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.messages.reversed(), key = { it.message.id }) { bubble ->
                        GroupBubbleRow(
                            bubble = bubble,
                            senderName = state.senderNames[bubble.senderUid],
                        )
                    }
                }
                state.uploads.forEach { upload ->
                    UploadRow(item = upload, onDismiss = vm::dismissUpload)
                }
                ErrorLine(state.error, Modifier.padding(horizontal = 12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box {
                        IconButton(onClick = { showAttach = true }) {
                            Icon(Icons.Filled.AttachFile, contentDescription = "File bhejein")
                        }
                        DropdownMenu(expanded = showAttach, onDismissRequest = { showAttach = false }) {
                            DropdownMenuItem(
                                text = { Text("Photo ya video") },
                                onClick = {
                                    showAttach = false
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Document") },
                                onClick = {
                                    showAttach = false
                                    documentPicker.launch(MediaLimits.pickableTypes)
                                },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = state.input,
                        onValueChange = vm::onInputChange,
                        placeholder = { Text("Message likhein") },
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = vm::send,
                        enabled = state.input.isNotBlank() && !state.sending,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Bhejein")
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupBubbleRow(bubble: GroupBubble, senderName: String?) {
    val message = bubble.message
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
    ) {
        if (!message.mine) {
            Text(
                text = senderName ?: "Member",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Surface(
            color = if (message.mine) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (message.kind != null) {
                    MediaContent(message)
                }
                if (message.text.isNotBlank()) {
                    Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    text = if (message.pending) "${TimeFormat.clock(message.timeMs)} ..." else TimeFormat.clock(message.timeMs),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- info

@Composable
fun GroupInfoScreen(
    repos: Repositories,
    myUid: String,
    groupId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val vm: GroupInfoViewModel = viewModel(
        key = "group_info_${myUid}_$groupId",
        factory = GroupInfoViewModel.factory(repos, myUid, groupId, context.applicationContext),
    )
    val state by vm.state.collectAsState()

    var menuFor by remember { mutableStateOf<String?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var showLeave by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onPictureChosen(uri)
    }

    LaunchedEffect(state.closed) {
        if (state.closed) onBack()
    }

    val group = state.group
    val admins = state.members.count { it.role == GroupRules.Role.ADMIN }
    val isAdmin = state.myRole == GroupRules.Role.ADMIN
    val memberUids = state.members.map { it.uid }.toSet()
    val candidates = state.friendUids.filter { it !in memberUids && it != myUid }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Group ki jaankari") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding)) { FullScreenLoading() }
            return@Scaffold
        }
        if (!state.exists || state.removed || group == null) {
            EmptyState(
                icon = Icons.Filled.Group,
                title = "Group available nahi hai",
                body = "Ye group ab aapke liye nahi khulta.",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ProfileAvatar(photoUrl = group.pictureUrl, name = group.name, avatarSize = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${state.members.size} members",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (isAdmin) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { showRename = true }, enabled = !state.busy) {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Naam badlein")
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                enabled = !state.busy,
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Photo badlein")
                            }
                        }
                    }
                }
            }
            state.notice?.let { notice ->
                item { Text(notice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            }
            item { ErrorLine(state.error) }

            if (isAdmin) {
                item {
                    Text("Friends ko add karein", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                if (candidates.isEmpty()) {
                    item {
                        Text(
                            "Jo friends abhi group mein nahi hain, woh yahan dikhenge.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    items(candidates.toList(), key = { "cand_$it" }) { uid ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.busy) { vm.toggleSelected(uid) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = uid in state.selected, onCheckedChange = { vm.toggleSelected(uid) })
                            Text(state.names[uid] ?: "Friend")
                        }
                    }
                    item {
                        Button(
                            onClick = vm::addSelected,
                            enabled = state.selected.isNotEmpty() && !state.busy,
                        ) {
                            Text("Chune hue friends add karein")
                        }
                    }
                }
            }

            item {
                Text(
                    "Members (${state.members.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(state.members, key = { "m_${it.uid}" }) { member ->
                MemberRow(
                    member = member,
                    name = if (member.uid == myUid) "Aap" else state.names[member.uid] ?: "Member",
                    isMe = member.uid == myUid,
                    canManage = GroupRules.canRemoveMember(state.myRole, myUid, member.uid) ||
                        GroupRules.canPromote(state.myRole, myUid, member.uid, member.role) ||
                        GroupRules.canDemote(state.myRole, myUid, member.uid, member.role, admins),
                    menuOpen = menuFor == member.uid,
                    onMenuOpen = { menuFor = member.uid },
                    onMenuClose = { menuFor = null },
                    canPromote = GroupRules.canPromote(state.myRole, myUid, member.uid, member.role),
                    canDemote = GroupRules.canDemote(state.myRole, myUid, member.uid, member.role, admins),
                    canRemove = GroupRules.canRemoveMember(state.myRole, myUid, member.uid),
                    busy = state.busy,
                    onPromote = { menuFor = null; vm.promote(member.uid) },
                    onDemote = { menuFor = null; vm.demote(member.uid) },
                    onRemove = { menuFor = null; vm.removeMember(member.uid) },
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                val leaveAllowed = GroupRules.canLeave(state.myRole, admins)
                OutlinedButton(
                    onClick = { showLeave = true },
                    enabled = leaveAllowed && !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Group chhodein")
                }
                if (!leaveAllowed) {
                    Text(
                        "Group chhodne se pehle kisi aur ko admin banaiye.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (GroupRules.canDeleteGroup(state.myRole)) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showDelete = true },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Group delete karein")
                    }
                }
            }
        }
    }

    if (showRename && group != null) {
        var newName by remember(group.name) { mutableStateOf(group.name) }
        val problem = GroupRules.validateName(newName)
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Group ka naam") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(GroupRules.NAME_MAX + 1) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ErrorLine(problem, Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (problem == null) {
                            vm.rename(newName.trim())
                            showRename = false
                        }
                    },
                    enabled = problem == null,
                ) { Text("Save karein") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Rehne dein") }
            },
        )
    }

    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text("Group chhodein?") },
            text = { Text("Aap is group ke messages ab nahi dekh paayenge.") },
            confirmButton = {
                TextButton(onClick = { showLeave = false; vm.leave() }) { Text("Haan, chhodein") }
            },
            dismissButton = {
                TextButton(onClick = { showLeave = false }) { Text("Nahi") }
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Group delete karein?") },
            text = { Text("Group sabke liye band ho jayega. Ye wapas nahi hoga.") },
            confirmButton = {
                TextButton(onClick = { showDelete = false; vm.deleteGroup() }) { Text("Haan, delete karein") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Nahi") }
            },
        )
    }
}

@Composable
private fun MemberRow(
    member: GroupMember,
    name: String,
    isMe: Boolean,
    canManage: Boolean,
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuClose: () -> Unit,
    canPromote: Boolean,
    canDemote: Boolean,
    canRemove: Boolean,
    busy: Boolean,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = null, name = name, avatarSize = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (member.role == GroupRules.Role.ADMIN) {
                Text("Admin", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (canManage && !isMe) {
            Box {
                IconButton(onClick = onMenuOpen, enabled = !busy) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = onMenuClose) {
                    if (canPromote) {
                        DropdownMenuItem(text = { Text("Admin banaiye") }, onClick = onPromote)
                    }
                    if (canDemote) {
                        DropdownMenuItem(text = { Text("Admin se hatayein") }, onClick = onDemote)
                    }
                    if (canRemove) {
                        DropdownMenuItem(text = { Text("Group se hatayein") }, onClick = onRemove)
                    }
                }
            }
        }
    }
}
