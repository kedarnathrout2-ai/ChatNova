package com.chatnova.app.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * A shared location. Only the coordinates are in the message. The map link is built here
 * from those numbers when the user taps the button.
 */
@Composable
fun LocationBubble(lat: Double?, lng: Double?) {
    val openUri = LocalUriHandler.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(text = "Location", style = MaterialTheme.typography.titleSmall)
        }
        if (lat != null && lng != null) {
            Text(
                text = String.format(Locale.US, "%.5f, %.5f", lat, lng),
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(
                onClick = {
                    openUri.openUri(String.format(Locale.US, "https://www.google.com/maps?q=%.5f,%.5f", lat, lng))
                },
            ) { Text("Map kholein") }
        } else {
            Text(text = "Location ki jaankari adhoori hai.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A shared friend card: name and username, with a button to open that profile. */
@Composable
fun ContactBubble(name: String?, username: String?, contactUid: String?, onOpenProfile: (String) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(text = "Contact", style = MaterialTheme.typography.titleSmall)
        }
        Text(text = name.orEmpty().ifEmpty { "Naam nahi hai" }, style = MaterialTheme.typography.bodyLarge)
        if (!username.isNullOrEmpty()) {
            Text(text = "@$username", style = MaterialTheme.typography.bodySmall)
        }
        if (contactUid != null) {
            TextButton(onClick = { onOpenProfile(contactUid) }) { Text("Profile dekhein") }
        }
    }
}
