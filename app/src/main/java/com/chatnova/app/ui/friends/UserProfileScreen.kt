package com.chatnova.app.ui.friends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.FriendAction
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.FriendRules
import com.chatnova.app.data.RelationState
import com.chatnova.app.data.UserRepository
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.components.ProfileAvatar

/** Report reasons. The code is what gets stored; the label is what the member sees. */
data class ReportReason(val code: String, val label: String)

val REPORT_REASONS = listOf(
    ReportReason("spam", "Spam ya fake account"),
    ReportReason("harassment", "Dhamki ya pareshan karna"),
    ReportReason("hate", "Gaali ya nafrat wali baat"),
    ReportReason("inappropriate", "Galat ya aapatti wala content"),
    ReportReason("other", "Kuch aur"),
)

private fun actionLabel(action: FriendAction): String = when (action) {
    FriendAction.SEND_REQUEST -> "Friend request bhejiye"
    FriendAction.CANCEL_REQUEST -> "Request wapas lijiye"
    FriendAction.ACCEPT -> "Accept karein"
    FriendAction.REJECT -> "Reject karein"
    FriendAction.REMOVE -> "Friend hatayein"
    FriendAction.BLOCK -> "Block karein"
    FriendAction.UNBLOCK -> "Unblock karein"
}

private fun relationText(state: RelationState): String = when (state) {
    RelationState.NONE -> "Aap abhi friends nahi hain."
    RelationState.OUTGOING_REQUEST -> "Aapki friend request bheji ja chuki hai."
    RelationState.INCOMING_REQUEST -> "Is user ne aapko friend request bheji hai."
    RelationState.FRIENDS -> "Aap friends hain."
    RelationState.BLOCKED -> "Aapne is user ko block kiya hai."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    friendRepo: FriendRepository,
    users: UserRepository,
    selfUid: String,
    peerUid: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
) {
    val vm: PersonViewModel = viewModel(
        key = "person_${selfUid}_$peerUid",
        factory = PersonViewModel.factory(friendRepo, users, selfUid, peerUid),
    )
    val state by vm.state.collectAsState()
    var confirm by remember { mutableStateOf<FriendAction?>(null) }
    var showReport by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.profile?.fullName ?: "Profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> FullScreenLoading()
            state.profile == null -> EmptyState(
                icon = Icons.Filled.Person,
                title = "Profile nahi mili",
                body = state.error ?: "Ye user ab available nahi hai.",
                modifier = Modifier.padding(padding),
            )
            else -> {
                val profile = state.profile ?: return@Scaffold
                val actions = FriendRules.available(state.relation)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ProfileAvatar(photoUrl = profile.photoUrl, name = profile.fullName, avatarSize = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(text = profile.fullName, style = MaterialTheme.typography.titleLarge)
                    Text(text = "@${profile.username}", style = MaterialTheme.typography.bodyMedium)
                    if (profile.bio.isNotBlank()) {
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Text(
                        text = relationText(state.relation),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    ErrorLine(text = state.error, modifier = Modifier.padding(top = 8.dp))
                    state.notice?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    if (FriendRules.canMessage(state.relation)) {
                        Button(
                            onClick = { onOpenChat(peerUid) },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        ) {
                            Text("Message karein")
                        }
                    }
                    actions.forEach { action ->
                        val isDanger = action == FriendAction.BLOCK || action == FriendAction.REMOVE
                        OutlinedButton(
                            onClick = {
                                if (isDanger) confirm = action else vm.perform(action)
                            },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text(actionLabel(action))
                        }
                    }
                    OutlinedButton(
                        onClick = { showReport = true },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Text("Report karein")
                    }
                }
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(actionLabel(action)) },
            text = {
                Text(
                    if (action == FriendAction.BLOCK) {
                        "Block karne par ye user aapko message nahi kar paayega aur friendship bhi hat jaayegi."
                    } else {
                        "Kya aap is friend ko hatana chahte hain?"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    vm.perform(action)
                }) { Text("Haan") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Nahi") }
            },
        )
    }

    if (showReport) {
        ReportDialog(
            onDismiss = { showReport = false },
            onSubmit = { reason, details ->
                showReport = false
                vm.report(reason.code, details)
            },
        )
    }
}

@Composable
private fun ReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (ReportReason, String) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(REPORT_REASONS.first().code) }
    var details by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report karein") },
        text = {
            Column {
                REPORT_REASONS.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = reason.code }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        RadioButton(selected = selected == reason.code, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(reason.label)
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(MAX_DETAILS) },
                    label = { Text("Kuch aur batana chahein (zaroori nahi)") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(REPORT_REASONS.first { it.code == selected }, details.trim())
            }) { Text("Report bhejiye") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Rehne dein") }
        },
    )
}

private const val MAX_DETAILS = 500
