package com.chatnova.app.ui.chat

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.chatnova.app.util.MediaKind

/** The media part of a message bubble. Text under it is shown by the caller. */
@Composable
fun MediaContent(message: UiMessage) {
    val url = message.mediaUrl ?: return
    when (message.kind) {
        MediaKind.IMAGE -> ImageBubble(url = url, thumb = message.thumbUrl)
        MediaKind.VIDEO -> VideoBubble(url = url, thumb = message.thumbUrl, durationMs = message.durationMs)
        MediaKind.VOICE -> VoiceBubble(url = url, durationMs = message.durationMs)
        MediaKind.FILE -> FileBubble(url = url, name = message.mediaName, sizeBytes = message.mediaSize)
        null -> Unit
    }
}

@Composable
private fun ImageBubble(url: String, thumb: String?) {
    val openUri = LocalUriHandler.current
    AsyncImage(
        model = thumb ?: url,
        contentDescription = "Photo",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(width = 220.dp, height = 170.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { openUri.openUri(url) },
    )
}

@Composable
private fun VideoBubble(url: String, thumb: String?, durationMs: Long?) {
    val openUri = LocalUriHandler.current
    Box(
        modifier = Modifier
            .size(width = 220.dp, height = 170.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { openUri.openUri(url) },
    ) {
        AsyncImage(
            model = thumb ?: url,
            contentDescription = "Video",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(170.dp),
        )
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        durationMs?.let {
            Text(
                text = formatDuration(it),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            )
        }
    }
}

@Composable
private fun VoiceBubble(url: String, durationMs: Long?) {
    var playing by remember(url) { mutableStateOf(false) }
    val player = remember(url) { VoicePlayer(url) { playing = false } }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {
                if (playing) {
                    player.pause()
                    playing = false
                } else {
                    playing = true
                    player.play()
                }
            },
        ) {
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "Roko" else "Suniye",
            )
        }
        Text(
            text = "Voice message" + (durationMs?.let { " · ${formatDuration(it)}" } ?: ""),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun FileBubble(url: String, name: String?, sizeBytes: Long?) {
    val openUri = LocalUriHandler.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { openUri.openUri(url) },
    ) {
        Icon(Icons.Filled.InsertDriveFile, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(text = name ?: "Document", style = MaterialTheme.typography.bodyMedium)
            sizeBytes?.let {
                Text(text = formatSize(it), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** One upload from this phone: progress while it runs, the error with a dismiss button if it fails. */
@Composable
fun UploadRow(item: UploadItem, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = "Upload ho raha hai: ${item.label}",
            style = MaterialTheme.typography.bodySmall,
        )
        if (item.error == null) {
            LinearProgressIndicator(
                progress = { item.progress / 100f },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onDismiss(item.id) }) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hatayein")
                }
            }
        }
    }
}

/**
 * Plays one voice note from its download link. Preparation runs in the background,
 * so the chat never stops while the clip loads.
 */
private class VoicePlayer(private val url: String, private val onStopped: () -> Unit) {
    private var player: MediaPlayer? = null
    private var ready = false
    private var wantPlay = false

    fun play() {
        wantPlay = true
        val current = player ?: createPlayer().also { player = it }
        if (ready) current.start()
    }

    fun pause() {
        wantPlay = false
        if (ready) runCatching { player?.pause() }
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        ready = false
        wantPlay = false
    }

    private fun createPlayer(): MediaPlayer = MediaPlayer().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        setOnPreparedListener {
            ready = true
            if (wantPlay) it.start()
        }
        setOnCompletionListener {
            wantPlay = false
            it.seekTo(0)
            onStopped()
        }
        setOnErrorListener { _, _, _ ->
            wantPlay = false
            onStopped()
            true
        }
        try {
            setDataSource(url)
            prepareAsync()
        } catch (e: Exception) {
            wantPlay = false
            onStopped()
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%d KB".format(bytes / 1024L)
    else -> "$bytes B"
}
