package com.chatnova.app.ui.assistant

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.chatnova.app.data.AssistantMessage
import com.chatnova.app.data.AssistantRepository
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import kotlinx.coroutines.CancellationException

/** AI assistant: questions in any language and photo edits. Opened from the Home header. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val vm: AssistantViewModel = viewModel(
        factory = AssistantViewModel.factory(repos.assistant, myUid, context.applicationContext),
    )
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()

    var input by rememberSaveable { mutableStateOf("") }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    val canSend = !state.sending &&
        input.isNotBlank() &&
        (!editMode || (pickedUri != null && consent))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ChatNova AI") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = editMode,
                    onClick = { editMode = !editMode },
                    label = { Text("Photo edit") },
                    leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                )
                if (editMode) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !state.sending,
                    ) {
                        Text(if (pickedUri == null) "Photo chunein" else "Doosri photo chunein")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it })
                        Text(
                            text = "Ye meri photo hai, ya mujhe ise edit karne ki permission hai.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                if (editMode) "Kya badalna hai? (jaise: background blue karo)"
                                else "Kuch bhi poochhein, kisi bhi bhasha mein",
                            )
                        },
                        maxLines = 4,
                        enabled = !state.sending,
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val text = input
                            input = ""
                            if (editMode) {
                                pickedUri?.let { vm.editPhoto(it, text) }
                            } else {
                                vm.sendText(text)
                            }
                        },
                        enabled = canSend,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Bhejiye")
                    }
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Text(
                text = "AI ke jawab galat ho sakte hain. Zaroori baat ko doosre source se check karein. " +
                    "Ye ek AI assistant hai, insaan nahi.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ErrorLine(
                text = state.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                state.messages.isEmpty() -> EmptyState(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Kuch bhi poochhein",
                    body = "Kisi bhi bhasha mein sawal likhein, ya photo edit karwayein.",
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageBubble(repo = repos.assistant, message = message)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(repo: AssistantRepository, message: AssistantMessage) {
    val mine = message.role == "user"
    val background = if (mine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            shape = RoundedCornerShape(16.dp),
            color = background,
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                val path = message.storagePath
                if (message.kind == "image" && path != null) {
                    AssistantImage(repo = repo, storagePath = path)
                } else if (message.text.isNotBlank()) {
                    Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Loads the image link from storage. "" means loading, null means it could not be loaded. */
@Composable
private fun AssistantImage(repo: AssistantRepository, storagePath: String) {
    val url by produceState<String?>(initialValue = "", key1 = storagePath) {
        value = try {
            repo.imageUrl(storagePath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    val link = url
    when (link) {
        "" -> Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        null -> Text(
            text = "Photo abhi load nahi hui. Thodi der baad dekhein.",
            style = MaterialTheme.typography.bodyMedium,
        )
        else -> AsyncImage(
            model = link,
            contentDescription = "Edited photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(220.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
    }
}
