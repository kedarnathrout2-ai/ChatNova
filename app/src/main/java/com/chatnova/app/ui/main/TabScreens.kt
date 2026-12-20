package com.chatnova.app.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatnova.app.data.MyAccount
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
fun ProfileScreen(
    account: MyAccount,
    onEdit: () -> Unit,
    onSettings: () -> Unit,
    isAdmin: Boolean = false,
    onOpenAdmin: () -> Unit = {},
    followers: Long? = null,
    following: Long? = null,
    onOpenFriends: () -> Unit = {},
    onOpenStories: () -> Unit = {},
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
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = followers?.toString() ?: "-", style = MaterialTheme.typography.titleMedium)
                    Text(text = "Followers", style = MaterialTheme.typography.bodySmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = following?.toString() ?: "-", style = MaterialTheme.typography.titleMedium)
                    Text(text = "Following", style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Profile edit karein")
            }
            Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenFriends) { Text("Friends") }
                OutlinedButton(onClick = onOpenStories) { Text("Stories") }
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
