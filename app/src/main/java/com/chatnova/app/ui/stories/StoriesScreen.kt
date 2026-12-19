package com.chatnova.app.ui.stories

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.Story
import com.chatnova.app.data.StoryDraft
import com.chatnova.app.data.StoryKind
import com.chatnova.app.data.StoryRepository
import com.chatnova.app.data.StoryRules
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.LocalFileInfo
import com.chatnova.app.util.LocalMedia
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.chatnova.app.util.MediaProblem
import kotlinx.coroutines.delay

/** How long a photo or text story stays on screen before the next one. */
private const val PHOTO_MS = 5_000L
private const val TICK_MS = 50L

/** A story list handed to the viewer. Built when the member taps a row. */
private data class Viewing(
    val stories: List<Story>,
    val name: String,
    val photoUrl: String?,
    val mine: Boolean,
    val replyAllowed: Boolean,
)

/** Stories tab: my status, then friends and everyone stories. Data is live from the view model. */
@Composable
fun StoriesScreen(
    repos: Repositories,
    myUid: String,
    myName: String,
    myPhoto: String?,
) {
    val vm: StoriesViewModel = viewModel(factory = StoriesViewModel.factory(repos, myUid))
    val state by vm.state.collectAsState()
    var composerOpen by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Stories", style = MaterialTheme.typography.headlineSmall)
        }
        state.error?.let { ErrorLine(text = it, modifier = Modifier.padding(horizontal = 16.dp)) }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (state.posting) {
                item(key = "posting") {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(text = "Story post ho rahi hai... ${state.postProgress}%")
                    }
                }
            }
            item(key = "mine") {
                MyStatusRow(
                    name = myName,
                    photoUrl = myPhoto,
                    mine = state.mine,
                    onAdd = { composerOpen = true },
                    onOpen = {
                        viewing = Viewing(
                            stories = state.mine,
                            name = myName,
                            photoUrl = myPhoto,
                            mine = true,
                            replyAllowed = false,
                        )
                    },
                )
            }
            if (state.rows.isNotEmpty()) {
                item(key = "label") {
                    Text(
                        text = "Friends aur sabhi ki stories",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
            }
            items(items = state.rows, key = { it.ownerUid }) { row ->
                StoryRowItem(
                    row = row,
                    onClick = {
                        viewing = Viewing(
                            stories = row.stories,
                            name = row.name,
                            photoUrl = row.photoUrl,
                            mine = false,
                            replyAllowed = StoryRules.canReply(row.ownerUid, myUid, row.isFriend),
                        )
                    },
                )
            }
            if (!state.loading && state.mine.isEmpty() && state.rows.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "Abhi koi story nahi. Apni story daalne ke liye + dabaiye.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }

    if (composerOpen) {
        ComposerDialog(vm = vm, state = state, onClose = { composerOpen = false })
    }
    viewing?.let { v ->
        StoryViewer(vm = vm, state = state, viewing = v, onClose = { viewing = null })
    }
}

@Composable
private fun MyStatusRow(
    name: String,
    photoUrl: String?,
    mine: List<Story>,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (mine.isEmpty()) onAdd() else onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            RingAvatar(
                photoUrl = photoUrl,
                name = name,
                ring = if (mine.isEmpty()) StoryRules.Ring.NONE else StoryRules.Ring.UNSEEN,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Story jodiye",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Meri story", style = MaterialTheme.typography.titleMedium)
            val latest = mine.maxOfOrNull { it.createdAtMs }
            Text(
                text = if (latest == null) {
                    "Story daalne ke liye dabaiye"
                } else {
                    "${mine.size} story, ${storyAgeLabel(latest, System.currentTimeMillis())}"
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StoryRowItem(row: StoryRow, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RingAvatar(photoUrl = row.photoUrl, name = row.name, ring = row.ring)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${storyAgeLabel(row.latestMs, System.currentTimeMillis())}, " +
                    if (row.isFriend) "friend" else "sabhi users",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Avatar with a ring: primary colour when a story is unseen, grey when seen, none when there is no story. */
@Composable
private fun RingAvatar(photoUrl: String?, name: String, ring: StoryRules.Ring, avatarSize: Dp = 52.dp) {
    val ringColor = when (ring) {
        StoryRules.Ring.UNSEEN -> MaterialTheme.colorScheme.primary
        StoryRules.Ring.SEEN -> MaterialTheme.colorScheme.outline
        StoryRules.Ring.NONE -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .size(avatarSize + 10.dp)
            .border(width = 3.dp, color = ringColor, shape = CircleShape)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatar(photoUrl = photoUrl, name = name, avatarSize = avatarSize)
    }
}

/** Composer: a photo or video from the gallery, or a text story on a colour. Friends-only is the default. */
@Composable
private fun ComposerDialog(
    vm: StoriesViewModel,
    state: StoriesUiState,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var textMode by remember { mutableStateOf(false) }
    var body by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(StoryRepository.TEXT_COLORS.first()) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedInfo by remember { mutableStateOf<LocalFileInfo?>(null) }
    var pickedKind by remember { mutableStateOf<StoryKind?>(null) }
    var caption by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf(StoryRules.Visibility.FRIENDS) }
    var problem by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val info = LocalMedia.info(context, uri)
        val kind: MediaKind = MediaLimits.kindFor(info.mime)
            ?.takeIf { it == MediaKind.IMAGE || it == MediaKind.VIDEO }
            ?: run {
                problem = "Story ke liye sirf photo ya video chunein."
                return@rememberLauncherForActivityResult
            }
        val sizeProblem = MediaLimits.checkSize(kind, info.sizeBytes)
        if (sizeProblem != null) {
            problem = pickProblemText(sizeProblem)
            return@rememberLauncherForActivityResult
        }
        pickedUri = uri
        pickedInfo = info
        pickedKind = if (kind == MediaKind.VIDEO) StoryKind.VIDEO else StoryKind.PHOTO
        problem = null
    }

    fun buildDraft(): StoryDraft? {
        if (textMode) return StoryDraft.Text(text = body.trim(), bgColor = color)
        val uri = pickedUri
        val info = pickedInfo
        val kind = pickedKind
        return if (uri == null || info == null || kind == null) {
            null
        } else {
            StoryDraft.Media(
                kind = kind,
                uri = uri,
                name = info.name,
                mime = info.mime.orEmpty(),
                caption = caption.trim(),
            )
        }
    }

    val canPost = !state.posting && buildDraft() != null

    Dialog(
        onDismissRequest = { if (!state.posting) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, enabled = !state.posting) {
                        Icon(Icons.Filled.Close, contentDescription = "Band karein")
                    }
                    Text(text = "Nayi story", style = MaterialTheme.typography.headlineSmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !textMode,
                        onClick = { textMode = false },
                        label = { Text("Photo ya video") },
                    )
                    FilterChip(
                        selected = textMode,
                        onClick = { textMode = true },
                        label = { Text("Text") },
                    )
                }
                Spacer(Modifier.height(16.dp))

                if (textMode) {
                    OutlinedTextField(
                        value = body,
                        onValueChange = { if (it.length <= StoryRules.MAX_TEXT) body = it },
                        label = { Text("Kuch likhiye") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.posting,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(storyColor(color))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = body.ifBlank { "Aapka text yahan dikhega" },
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StoryRepository.TEXT_COLORS.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(storyColor(hex))
                                    .border(
                                        width = if (hex == color) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape,
                                    )
                                    .clickable { color = hex },
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        enabled = !state.posting,
                    ) {
                        Text(if (pickedUri == null) "Photo ya video chunein" else "Doosri file chunein")
                    }
                    Spacer(Modifier.height(12.dp))
                    pickedUri?.let { uri ->
                        if (pickedKind == StoryKind.PHOTO) {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                        } else {
                            Text("Video chuni gayi: ${pickedInfo?.name.orEmpty()}")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { if (it.length <= 200) caption = it },
                            label = { Text("Caption (zaroori nahi)") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.posting,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(text = "Kaun dekhega?", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = visibility == StoryRules.Visibility.FRIENDS,
                        onClick = { visibility = StoryRules.Visibility.FRIENDS },
                        label = { Text("Sirf friends") },
                    )
                    FilterChip(
                        selected = visibility == StoryRules.Visibility.EVERYONE,
                        onClick = { visibility = StoryRules.Visibility.EVERYONE },
                        label = { Text("Sabhi users") },
                    )
                }

                Spacer(Modifier.height(16.dp))
                problem?.let { ErrorLine(text = it) }
                state.error?.let { ErrorLine(text = it) }
                if (state.posting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Post ho rahi hai... ${state.postProgress}%")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = {
                        buildDraft()?.let { draft ->
                            problem = null
                            vm.post(draft, visibility) { ok -> if (ok) onClose() }
                        }
                    },
                    enabled = canPost,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Story post karein")
                }
            }
        }
    }
}

/** Full-screen viewer. Taps move between stories. Photo and text stories advance on a timer, video on finish. */
@Composable
private fun StoryViewer(
    vm: StoriesViewModel,
    state: StoriesUiState,
    viewing: Viewing,
    onClose: () -> Unit,
) {
    val stories = viewing.stories
    LaunchedEffect(stories.isEmpty()) {
        if (stories.isEmpty()) onClose()
    }
    DisposableEffect(Unit) {
        onDispose { vm.stopWatchingViewers() }
    }
    if (stories.isEmpty()) return

    var index by remember { mutableStateOf(0) }
    var elapsed by remember { mutableStateOf(0L) }
    var videoDone by remember { mutableStateOf(false) }
    var replyFocused by remember { mutableStateOf(false) }
    var showViewers by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var replyNote by remember { mutableStateOf<String?>(null) }

    val currentIndex = index.coerceIn(0, stories.lastIndex)
    val current = stories[currentIndex]
    val isVideo = current.kind == StoryKind.VIDEO
    val paused = replyFocused || showViewers || confirmDelete

    fun next() {
        if (index < stories.lastIndex) {
            index += 1
            elapsed = 0L
            videoDone = false
        } else {
            onClose()
        }
    }

    fun prev() {
        if (index > 0) {
            index -= 1
            elapsed = 0L
            videoDone = false
        } else {
            elapsed = 0L
        }
    }

    // Photo and text stories advance on a timer, which pauses while typing or a dialog is open.
    LaunchedEffect(current.id, paused) {
        if (paused || isVideo) return@LaunchedEffect
        while (elapsed < PHOTO_MS) {
            delay(TICK_MS)
            elapsed += TICK_MS
        }
        next()
    }
    LaunchedEffect(current.id, videoDone) {
        if (isVideo && videoDone) next()
    }
    LaunchedEffect(current.id) {
        replyNote = null
        if (viewing.mine) vm.watchViewers(current) else vm.markViewed(current)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            key(current.id) {
                StoryMedia(story = current, onVideoDone = { videoDone = true })
            }

            // Tap zones: left goes back, right goes on. They sit under the header and bottom bar.
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable { prev() })
                Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable { next() })
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    stories.forEachIndexed { i, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.35f)),
                        ) {
                            val fraction = when {
                                i < currentIndex -> 1f
                                i > currentIndex -> 0f
                                isVideo -> if (videoDone) 1f else 0f
                                else -> (elapsed.toFloat() / PHOTO_MS.toFloat()).coerceIn(0f, 1f)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(3.dp)
                                    .background(Color.White),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(photoUrl = viewing.photoUrl, name = viewing.name, avatarSize = 32.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = viewing.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = storyAgeLabel(current.createdAtMs, System.currentTimeMillis()),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (viewing.mine) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Story hatayein", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Band karein", tint = Color.White)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                if (current.caption.isNotBlank()) {
                    Text(
                        text = current.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (viewing.mine) {
                    TextButton(onClick = { showViewers = !showViewers }) {
                        Text("Dekhne wale: ${state.viewers.size}", color = Color.White)
                    }
                    if (showViewers) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp),
                            ) {
                                if (state.viewers.isEmpty()) {
                                    Text("Abhi koi nahi dekha.", color = Color.White)
                                }
                                state.viewers.forEach { p ->
                                    Text(
                                        text = p.fullName.ifBlank { "@${p.username}" },
                                        color = Color.White,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                } else if (viewing.replyAllowed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White.copy(alpha = 0.15f),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                if (replyText.isEmpty()) {
                                    Text(
                                        text = "Reply likhiye",
                                        color = Color.White.copy(alpha = 0.7f),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                                BasicTextField(
                                    value = replyText,
                                    onValueChange = { if (it.length <= StoryRules.MAX_TEXT) replyText = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                                    cursorBrush = SolidColor(Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { replyFocused = it.isFocused },
                                )
                            }
                        }
                        IconButton(
                            enabled = replyText.isNotBlank(),
                            onClick = {
                                vm.reply(current, replyText) { problem ->
                                    if (problem == null) {
                                        replyText = ""
                                        replyNote = "Reply bhej di gayi."
                                    } else {
                                        replyNote = problem
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = "Bhejiye", tint = Color.White)
                        }
                    }
                    replyNote?.let { Text(text = it, color = Color.White, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Story hatayein?") },
            text = { Text("Ye story sabhi ke liye hat jayegi.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteMine(current) { ok -> if (ok) onClose() }
                }) { Text("Hatayein") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Rehne dein") }
            },
        )
    }
}

@Composable
private fun StoryMedia(story: Story, onVideoDone: () -> Unit) {
    when (story.kind) {
        StoryKind.TEXT -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(storyColor(story.bgColor)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = story.text,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp),
            )
        }
        StoryKind.PHOTO -> AsyncImage(
            model = story.mediaUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        StoryKind.VIDEO -> VideoPlayer(url = story.mediaUrl, onDone = onVideoDone)
    }
}

/** Plays a story video with the platform player. Calls [onDone] when it ends or fails. */
@Composable
private fun VideoPlayer(url: String?, onDone: () -> Unit) {
    if (url == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            VideoView(context).apply {
                setOnPreparedListener { player -> player.start() }
                setOnCompletionListener { onDone() }
                setOnErrorListener { _, _, _ ->
                    onDone()
                    true
                }
            }
        },
        update = { view ->
            if (view.tag != url) {
                view.tag = url
                view.setVideoURI(Uri.parse(url))
            }
        },
        onRelease = { view -> view.stopPlayback() },
    )
}

/** Background colour for a text story. Falls back to the first palette colour if the stored value is odd. */
private fun storyColor(hex: String?): Color {
    val parsed = hex?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
    return if (parsed != null) Color(parsed) else Color(0xFF6A1B9A)
}

private fun pickProblemText(problem: MediaProblem): String = when (problem) {
    MediaProblem.TOO_LARGE -> "Ye file bahut badi hai. Video 50 MB tak, photo 10 MB tak."
    MediaProblem.UNKNOWN_SIZE, MediaProblem.EMPTY -> "Ye file nahi khul rahi. Dusri file chunein."
    MediaProblem.UNSUPPORTED_TYPE -> "Story ke liye sirf photo ya video chunein."
}
