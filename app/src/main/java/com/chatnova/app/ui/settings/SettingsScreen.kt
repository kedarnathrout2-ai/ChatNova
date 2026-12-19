package com.chatnova.app.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.produceState
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.PeerPresence
import com.chatnova.app.data.UserRepository
import com.chatnova.app.data.friendlyError
import com.chatnova.app.prefs.ThemeMode
import com.chatnova.app.prefs.ThemePrefs
import com.chatnova.app.ui.components.ErrorLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onOpenBlocked: () -> Unit,
    onEditProfile: () -> Unit,
    friends: FriendRepository,
    uid: String,
    phone: String?,
    users: UserRepository,
) {
    val current by ThemePrefs.mode.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SectionHeader("Account")
            SettingsRow(label = "Profile edit karein", onClick = onEditProfile)

            SectionHeader("Privacy")
            if (phone != null) {
                PhoneSearchSetting(friends = friends, uid = uid, phone = phone)
            }
            LastSeenSetting(users = users, uid = uid)
            SettingsRow(label = "Blocked users", onClick = onOpenBlocked)

            SectionHeader("Theme")
            ThemeOption(label = "Phone ke hisaab se", mode = ThemeMode.SYSTEM, selected = current == ThemeMode.SYSTEM)
            ThemeOption(label = "Light", mode = ThemeMode.LIGHT, selected = current == ThemeMode.LIGHT)
            ThemeOption(label = "Dark", mode = ThemeMode.DARK, selected = current == ThemeMode.DARK)

            SectionHeader("About")
            Text(
                text = "ChatNova. Messages sirf friends ke beech hain. Ye chat end-to-end encrypted nahi hai.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Logout karein")
            }
        }
    }
}

@Composable
private fun PhoneSearchSetting(friends: FriendRepository, uid: String, phone: String) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        try {
            enabled = friends.isPhoneDiscoverable(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(e)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Phone number se dhoondhne dein", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "On karne par dusre log aapka number daal kar aapko dhoondh sakenge. Number kisi ko dikhaya nahi jaayega.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = enabled == true,
            enabled = enabled != null && !busy,
            onCheckedChange = { wanted ->
                scope.launch {
                    busy = true
                    error = null
                    try {
                        val saved = friends.setPhoneDiscoverable(uid, phone, wanted)
                        if (saved) {
                            enabled = wanted
                        } else {
                            error = "Ye number abhi kisi aur account par hai, isliye setting badli nahi ja saki."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }
    ErrorLine(text = error, modifier = Modifier.padding(bottom = 4.dp))
}

/** Turns "last seen" off or on. Off also clears the stored time, so nobody can see it. */
@Composable
private fun LastSeenSetting(users: UserRepository, uid: String) {
    val scope = rememberCoroutineScope()
    val presence by produceState<PeerPresence?>(null, key1 = uid) {
        users.observeLastSeen(uid).collect { value = it }
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val readable = presence?.known == true

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Last seen dikhayein", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Band karne par dusre log aapka aakhri baar app kholne ka time nahi dekh payenge. Online status phir bhi dikhega jab aap active honge.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = presence?.showLastSeen ?: true,
            enabled = readable && !busy,
            onCheckedChange = { wanted ->
                scope.launch {
                    busy = true
                    error = null
                    try {
                        users.setShowLastSeen(uid, wanted)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }
    ErrorLine(text = error, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ThemeOption(label: String, mode: ThemeMode, selected: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { ThemePrefs.set(mode) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
