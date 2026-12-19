package com.chatnova.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.SearchHistory
import com.chatnova.app.util.SharedPrefsHistoryStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    repos: Repositories,
    uid: String,
    onBack: () -> Unit,
    onOpenProfile: (UserProfile) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val vm: SearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    users = repos.users,
                    selfUid = uid,
                    history = SearchHistory(SharedPrefsHistoryStore(context, "search_history_$uid")),
                )
            }
        },
    )
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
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
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                label = { Text("Username se dhundhiye") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.submit() }),
                modifier = Modifier.fillMaxWidth(),
            )

            val typed = state.query.trim()
            when {
                typed.length < 2 && state.history.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Search,
                    title = "Kisi ko dhundhiye",
                    body = "Kam se kam 2 letters likhein. Abhi search sirf username se hota hai.",
                    modifier = Modifier.weight(1f),
                )
                typed.length < 2 -> HistoryList(
                    history = state.history,
                    onUse = vm::useHistory,
                    onRemove = vm::removeHistory,
                    onClear = vm::clearHistory,
                )
                else -> {
                    ErrorLine(text = state.error, modifier = Modifier.padding(top = 12.dp))
                    when {
                        state.searching -> Text(
                            text = "Dhoondh rahe hain...",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        state.searchedFor != null && state.results.isEmpty() && state.error == null -> Text(
                            text = "Ye username se koi user nahi mila",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(state.results, key = { it.uid }) { profile ->
                            ResultRow(profile = profile, onClick = {
                                vm.submit()
                                onOpenProfile(profile)
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(profile: UserProfile, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = profile.photoUrl, name = profile.fullName)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(text = profile.fullName, style = MaterialTheme.typography.titleMedium)
            Text(text = "@${profile.username}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ColumnScope.HistoryList(
    history: List<String>,
    onUse: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Pichli searches", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onClear) { Text("Sab hatayein") }
    }
    LazyColumn(modifier = Modifier.weight(1f)) {
        items(history) { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUse(term) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = term,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                )
                IconButton(onClick = { onRemove(term) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Hatayein")
                }
            }
        }
    }
}
