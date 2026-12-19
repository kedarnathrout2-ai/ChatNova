package com.chatnova.app.ui.contacts

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.Countries
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.ui.friends.FriendsViewModel
import com.chatnova.app.ui.friends.PhoneResult

/**
 * Contacts: friends you can message, plus "Add contact" by username or phone.
 * Adding always sends a real friend request. Nothing is added silently.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val vm: FriendsViewModel = viewModel(
        key = "contacts_$myUid",
        factory = FriendsViewModel.factory(repos.friends, repos.users, myUid),
    )
    val state by vm.state.collectAsState()
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val dialCode = Countries.default.dialCode
    val friendUids = state.friends.map { it.profile.uid }.toSet()
    val outgoingUids = state.outgoing.map { it.profile.uid }.toSet()
    val incomingUids = state.incoming.map { it.profile.uid }.toSet()
    val blockedUids = state.blocked.map { it.profile.uid }.toSet()

    /** Decides what the add button says for one person. Never guesses: it reads the real lists. */
    fun statusFor(profile: UserProfile): AddStatus = when (profile.uid) {
        in friendUids -> AddStatus.Friend
        in outgoingUids -> AddStatus.Sent
        in incomingUids -> AddStatus.Incoming
        in blockedUids -> AddStatus.Blocked
        else -> AddStatus.CanAdd
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contacts") },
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
                Text("Contact add karein", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Username ya phone se dhoondhiye. Add karne par friend request jaati hai, jise saamne wala accept kare tab hi dono friend honge.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim() },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { vm.searchUsername(username) },
                        enabled = username.isNotBlank() && !state.searching,
                    ) { Text("Username se dhoondhein") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number (+$dialCode ke saath ya bina)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { vm.searchPhone(phone, dialCode) },
                        enabled = phone.isNotBlank() && state.phoneResult !is PhoneResult.Searching,
                    ) { Text("Phone se dhoondhein") }
                }
                if (state.searching || state.phoneResult is PhoneResult.Searching) {
                    CircularProgressIndicator()
                }
                ErrorLine(text = state.error)
                val phoneResult = state.phoneResult
                if (phoneResult is PhoneResult.Message) {
                    Text(text = phoneResult.text, style = MaterialTheme.typography.bodySmall)
                }
                if (phoneResult is PhoneResult.Found) {
                    AddRow(
                        profile = phoneResult.profile,
                        status = statusFor(phoneResult.profile),
                        busy = state.busyUid == phoneResult.profile.uid,
                        onAdd = { vm.sendRequest(phoneResult.profile.uid) },
                        onOpenProfile = onOpenProfile,
                    )
                }
                if (state.usernameSearched && state.usernameResults.isEmpty()) {
                    Text(
                        text = "Is username ka koi user nahi mila.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            items(state.usernameResults, key = { "u_${it.uid}" }) { profile ->
                AddRow(
                    profile = profile,
                    status = statusFor(profile),
                    busy = state.busyUid == profile.uid,
                    onAdd = { vm.sendRequest(profile.uid) },
                    onOpenProfile = onOpenProfile,
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
                Text("Aapke friends", style = MaterialTheme.typography.titleMedium)
            }
            if (state.loading) {
                item { CircularProgressIndicator() }
            } else if (state.friends.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Person,
                        title = "Abhi koi friend nahi",
                        body = "Upar username ya phone se kisi ko dhoondhiye aur friend request bhejiye.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                items(state.friends, key = { "f_${it.profile.uid}" }) { row ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { onOpenProfile(row.profile.uid) }) {
                            Text(text = row.profile.fullName.ifBlank { "@${row.profile.username}" })
                        }
                        Text(
                            text = "@${row.profile.username}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(onClick = { onOpenChat(row.profile.uid) }) { Text("Message") }
                    }
                }
            }
        }
    }
}

private enum class AddStatus { Friend, Sent, Incoming, Blocked, CanAdd }

@Composable
private fun AddRow(
    profile: UserProfile,
    status: AddStatus,
    busy: Boolean,
    onAdd: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProfileAvatar(photoUrl = profile.photoUrl, name = profile.fullName, avatarSize = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            TextButton(onClick = { onOpenProfile(profile.uid) }) {
                Text(text = profile.fullName.ifBlank { "@${profile.username}" })
            }
            Text(text = "@${profile.username}", style = MaterialTheme.typography.bodySmall)
        }
        when (status) {
            AddStatus.Friend -> Text("Friend", style = MaterialTheme.typography.labelMedium)
            AddStatus.Sent -> Text("Request bheji ja chuki hai", style = MaterialTheme.typography.labelMedium)
            AddStatus.Incoming -> Text(
                "Unki request aayi hai. Friends screen par accept karein.",
                style = MaterialTheme.typography.labelMedium,
            )
            AddStatus.Blocked -> Text("Block hai", style = MaterialTheme.typography.labelMedium)
            AddStatus.CanAdd -> Button(onClick = onAdd, enabled = !busy) {
                Text("Friend request bhejein")
            }
        }
    }
}
