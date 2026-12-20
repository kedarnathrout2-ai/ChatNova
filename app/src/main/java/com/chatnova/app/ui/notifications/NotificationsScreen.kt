package com.chatnova.app.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatnova.app.data.AppNotification
import com.chatnova.app.data.NotifPrefs
import com.chatnova.app.data.Outcome
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.friendlyError
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.home.ScreenHeader
import com.chatnova.app.ui.home.rememberProfiles
import com.chatnova.app.ui.home.timeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Notifications list, plus the four switches that decide which kinds I want to see. */
@Composable
fun NotificationsScreen(
    repos: Repositories,
    uid: String,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenAuthor: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf(NotifPrefs()) }
    var notes by remember { mutableStateOf<List<AppNotification>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showPrefs by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        try {
            prefs = repos.social.notifPrefs(uid)
            notes = repos.social.notifications(uid, prefs)
            // The list above keeps its unread marks; the marks are cleared on the server after it loads.
            repos.social.markAllRead(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        loading = false
    }

    val profiles = rememberProfiles(repos, notes.map { it.fromUid }.distinct())

    fun changePref(newPrefs: NotifPrefs) {
        prefs = newPrefs
        scope.launch {
            try {
                when (val saved = repos.social.saveNotifPrefs(uid, newPrefs)) {
                    is Outcome.Error -> { error = saved.message }
                    Outcome.Ok -> { notes = repos.social.notifications(uid, newPrefs) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Notifications",
            onBack = onBack,
            trailing = {
                TextButton(onClick = { showPrefs = !showPrefs }) {
                    Text(if (showPrefs) "Band karein" else "Settings")
                }
            },
        )
        if (showPrefs) {
            PrefRow("Likes", prefs.like) { changePref(prefs.copy(like = it)) }
            PrefRow("Comments", prefs.comment) { changePref(prefs.copy(comment = it)) }
            PrefRow("Follow", prefs.follow) { changePref(prefs.copy(follow = it)) }
            PrefRow("Reactions", prefs.reaction) { changePref(prefs.copy(reaction = it)) }
            HorizontalDivider()
        }
        ErrorLine(error, modifier = Modifier.padding(horizontal = 16.dp))
        if (!loading && notes.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Notifications,
                title = "Abhi koi notification nahi",
                body = "Likes, comments aur follow yahan dikhenge.",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(notes, key = { it.id }) { note ->
                    val name = profiles[note.fromUid]?.fullName ?: "Ek member"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val postId = note.postId
                                if (postId != null) onOpenPost(postId) else onOpenAuthor(note.fromUid)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "$name ${note.text}", style = MaterialTheme.typography.bodyLarge)
                            Text(text = timeLabel(note.createdAtMs), style = MaterialTheme.typography.bodySmall)
                        }
                        if (!note.read) {
                            Text(text = "Naya", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrefRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
