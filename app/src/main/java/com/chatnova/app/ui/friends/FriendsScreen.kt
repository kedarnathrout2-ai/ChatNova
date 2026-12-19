package com.chatnova.app.ui.friends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.Countries
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.UserRepository
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.components.ProfileAvatar

private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

private val TAB_TITLES = listOf("Friends", "Requests", "Find", "Blocked")

/** Friends tab: my friends, requests, search and blocked users. Every list is live. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    friendRepo: FriendRepository,
    users: UserRepository,
    selfUid: String,
    onOpenProfile: (String) -> Unit,
    dialCode: String = Countries.default.dialCode,
) {
    val vm: FriendsViewModel = viewModel(
        key = "friends_$selfUid",
        factory = FriendsViewModel.factory(friendRepo, users, selfUid),
    )
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Friends",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        TabRow(selectedTabIndex = tab) {
            TAB_TITLES.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) },
                )
            }
        }
        ErrorLine(text = state.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading && tab != 2 -> FullScreenLoading()
                tab == 0 -> FriendsTab(state, vm, onOpenProfile)
                tab == 1 -> RequestsTab(state, vm, onOpenProfile)
                tab == 2 -> FindTab(state, vm, dialCode, onOpenProfile)
                else -> BlockedTab(state, vm, onOpenProfile)
            }
        }
    }
}

@Composable
private fun FriendsTab(state: FriendsUiState, vm: FriendsViewModel, onOpenProfile: (String) -> Unit) {
    var toRemove by remember { mutableStateOf<PersonRow?>(null) }
    val weekAgo = remember { System.currentTimeMillis() - WEEK_MS }
    val recent = state.friends.filter { (it.sinceMs ?: 0L) >= weekAgo }.take(5)

    if (state.friends.isEmpty()) {
        EmptyState(
            icon = Icons.Filled.Group,
            title = "Abhi koi friend nahi",
            body = "Find tab se username ya phone number se dhoondhiye, phir friend request bhejiye.",
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            if (recent.isNotEmpty()) {
                item { SectionTitle("Haal mein bane") }
                items(recent, key = { "recent_${it.profile.uid}" }) { row ->
                    PersonLine(profile = row.profile, onOpen = { onOpenProfile(row.profile.uid) })
                }
            }
            item { SectionTitle("Sabhi friends") }
            items(state.friends, key = { it.profile.uid }) { row ->
                PersonLine(profile = row.profile, onOpen = { onOpenProfile(row.profile.uid) }) {
                    TextButton(
                        onClick = { toRemove = row },
                        enabled = state.busyUid == null,
                    ) { Text("Hatayein") }
                }
            }
        }
    }

    toRemove?.let { row ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Friend hatayein") },
            text = { Text("${row.profile.fullName} ko friends se hatana hai? Chat bhi band ho jaayegi.") },
            confirmButton = {
                TextButton(onClick = {
                    toRemove = null
                    vm.removeFriend(row.profile.uid)
                }) { Text("Haan") }
            },
            dismissButton = {
                TextButton(onClick = { toRemove = null }) { Text("Nahi") }
            },
        )
    }
}

@Composable
private fun RequestsTab(state: FriendsUiState, vm: FriendsViewModel, onOpenProfile: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item { SectionTitle("Aapko aayi requests") }
        if (state.incoming.isEmpty()) {
            item { Hint("Abhi koi request nahi aayi.") }
        }
        items(state.incoming, key = { "in_${it.profile.uid}" }) { row ->
            PersonLine(profile = row.profile, onOpen = { onOpenProfile(row.profile.uid) }) {
                Row {
                    TextButton(
                        onClick = { vm.accept(row.profile.uid) },
                        enabled = state.busyUid == null,
                    ) { Text("Accept") }
                    TextButton(
                        onClick = { vm.reject(row.profile.uid) },
                        enabled = state.busyUid == null,
                    ) { Text("Reject") }
                }
            }
        }

        item { SectionTitle("Aapki bheji requests") }
        if (state.outgoing.isEmpty()) {
            item { Hint("Abhi koi request pending nahi hai.") }
        }
        items(state.outgoing, key = { "out_${it.profile.uid}" }) { row ->
            PersonLine(profile = row.profile, onOpen = { onOpenProfile(row.profile.uid) }) {
                TextButton(
                    onClick = { vm.cancelRequest(row.profile.uid) },
                    enabled = state.busyUid == null,
                ) { Text("Wapas lo") }
            }
        }
    }
}

@Composable
private fun FindTab(
    state: FriendsUiState,
    vm: FriendsViewModel,
    dialCode: String,
    onOpenProfile: (String) -> Unit,
) {
    var usernameText by rememberSaveable { mutableStateOf("") }
    var phoneText by rememberSaveable { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item { SectionTitle("Username se dhoondhiye") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = usernameText,
                    onValueChange = { usernameText = it.take(30) },
                    label = { Text("Username") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.searchUsername(usernameText) }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { vm.searchUsername(usernameText) },
                    enabled = !state.searching,
                ) { Text("Dhoondhiye") }
            }
        }
        if (state.searching) {
            item { Hint("Dhoondh rahe hain...") }
        }
        if (state.usernameSearched && !state.searching && state.usernameResults.isEmpty()) {
            item { Hint("Ye username se koi user nahi mila.") }
        }
        items(state.usernameResults, key = { "u_${it.uid}" }) { profile ->
            PersonLine(profile = profile, onOpen = { onOpenProfile(profile.uid) })
        }

        item { SectionTitle("Phone number se dhoondhiye") }
        item {
            Hint("Sirf wahi log milenge jinhone phone se dhoondhne ki ijazat di hai. Number kisi ko dikhaya nahi jaata.")
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = phoneText,
                    onValueChange = {
                        phoneText = it.take(20)
                        vm.clearPhoneResult()
                    },
                    label = { Text("Mobile number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { vm.searchPhone(phoneText, dialCode) },
                    enabled = state.phoneResult !is PhoneResult.Searching,
                ) { Text("Dhoondhiye") }
            }
        }
        when (val result = state.phoneResult) {
            PhoneResult.Idle -> Unit
            PhoneResult.Searching -> item { Hint("Dhoondh rahe hain...") }
            is PhoneResult.Message -> item { Hint(result.text) }
            is PhoneResult.Found -> item {
                PersonLine(profile = result.profile, onOpen = { onOpenProfile(result.profile.uid) })
            }
        }

        item { SectionTitle("Suggested (naye users)") }
        if (state.suggested.isEmpty()) {
            item { Hint("Abhi suggest karne ke liye koi user nahi hai.") }
        }
        items(state.suggested, key = { "s_${it.uid}" }) { profile ->
            PersonLine(profile = profile, onOpen = { onOpenProfile(profile.uid) }) {
                TextButton(
                    onClick = { vm.sendRequest(profile.uid) },
                    enabled = state.busyUid == null,
                ) { Text("Request bhejiye") }
            }
        }
    }
}

@Composable
private fun BlockedTab(state: FriendsUiState, vm: FriendsViewModel, onOpenProfile: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (state.blocked.isEmpty()) {
            item { Hint("Koi user block nahi hai. Jinhe aap block karenge, woh yahan dikhenge.") }
        }
        items(state.blocked, key = { "b_${it.profile.uid}" }) { row ->
            PersonLine(profile = row.profile, onOpen = { onOpenProfile(row.profile.uid) }) {
                TextButton(
                    onClick = { vm.unblock(row.profile.uid) },
                    enabled = state.busyUid == null,
                ) { Text("Unblock") }
            }
        }
    }
}

@Composable
private fun PersonLine(
    profile: UserProfile,
    onOpen: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = profile.photoUrl, name = profile.fullName)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = profile.fullName, style = MaterialTheme.typography.titleMedium)
            Text(text = "@${profile.username}", style = MaterialTheme.typography.bodyMedium)
        }
        trailing()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}
