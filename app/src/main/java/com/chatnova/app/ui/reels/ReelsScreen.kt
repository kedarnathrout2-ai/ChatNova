package com.chatnova.app.ui.reels

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatnova.app.ui.components.EmptyState

/** Reels tab. Reels are not built yet, so this screen says so and shows nothing fake. */
@Composable
fun ReelsScreen() {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Reels",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        EmptyState(
            icon = Icons.Filled.PlayArrow,
            title = "Reels are coming in a future update",
            body = "This feature is not ready yet.",
            modifier = Modifier.fillMaxSize(),
        )
    }
}
