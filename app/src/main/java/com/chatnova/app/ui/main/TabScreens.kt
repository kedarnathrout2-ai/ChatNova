package com.chatnova.app.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatnova.app.data.MyAccount
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ProfileAvatar

@Composable
private fun TabTitle(title: String, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        trailing()
    }
}

@Composable
fun HomeScreen(
    account: MyAccount,
    onOpenSearch: () -> Unit,
    onOpenAssistant: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TabTitle(title = "Home") {
            IconButton(onClick = onOpenAssistant) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = "AI assistant")
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "Namaste, ${account.profile.fullName}",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(16.dp))
            // Looks like a search box, but it only opens the real username search.
            Surface(
                onClick = onOpenSearch,
                shape = RoundedCornerShape(28.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Username se dhundhiye",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        EmptyState(
            icon = Icons.Filled.Chat,
            title = "Abhi kuch nahi hai",
            body = "Yahan aapki recent chats dikhengi.",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun ProfileScreen(
    account: MyAccount,
    onEdit: () -> Unit,
    onSettings: () -> Unit,
    isAdmin: Boolean = false,
    onOpenAdmin: () -> Unit = {},
) {
    val profile = account.profile
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        TabTitle(title = "Profile") {
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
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
            // Your own number is shown only to you.
            account.phone?.let { phone ->
                Text(
                    text = "Phone: $phone",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Profile edit karein")
            }
            // Shown only when the admin check passed. The rules still decide what the panel can do.
            if (isAdmin) {
                OutlinedButton(
                    onClick = onOpenAdmin,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text("Admin panel")
                }
            }
        }
    }
}
