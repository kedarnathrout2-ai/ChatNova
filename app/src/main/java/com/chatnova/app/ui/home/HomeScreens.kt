package com.chatnova.app.ui.home

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.chatnova.app.data.Comment
import com.chatnova.app.data.MyAccount
import com.chatnova.app.data.Outcome
import com.chatnova.app.data.Post
import com.chatnova.app.data.PostDetail
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.friendlyError
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.Hashtags
import com.chatnova.app.util.ImageUtils
import com.chatnova.app.util.TagCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The six reactions. The key is what is stored; the label is what is shown. */
val REACTIONS: List<Pair<String, String>> = listOf(
    "love" to "❤️",
    "laugh" to "😂",
    "wow" to "😮",
    "sad" to "😢",
    "fire" to "🔥",
    "clap" to "👏",
)

fun timeLabel(ms: Long?): String {
    if (ms == null) return ""
    return SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))
}

/** Looks up display names and photos for a list of uids. Each uid is fetched once. */
@Composable
fun rememberProfiles(repos: Repositories, uids: List<String>): Map<String, UserProfile> {
    val cache = remember { mutableStateMapOf<String, UserProfile>() }
    val missing = uids.distinct().filter { it !in cache.keys }
    LaunchedEffect(missing.joinToString(",")) {
        for (uid in missing) {
            try {
                repos.users.getPublicProfile(uid)?.let { cache[uid] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Shown with a generic name instead.
            }
        }
    }
    return cache
}

@Composable
fun HomeScreen(
    repos: Repositories,
    account: MyAccount,
    onOpenSearch: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenScanner: () -> Unit,
    onCompose: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (String) -> Unit,
) {
    val uid = account.profile.uid
    var posts by remember(uid) { mutableStateOf<List<Post>>(emptyList()) }
    var trending by remember(uid) { mutableStateOf<List<TagCount>>(emptyList()) }
    var loaded by remember(uid) { mutableStateOf(false) }
    var loadError by remember(uid) { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(uid, tick) {
        try {
            val authors = (repos.social.followingIds(uid) + uid).distinct()
            posts = repos.posts.feed(authors)
            trending = Hashtags.trending(repos.posts.recent().map { it.hashtags }, limit = 5)
            loadError = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = friendlyError(e)
        }
        loaded = true
    }

    val profiles = rememberProfiles(repos, posts.map { it.authorUid })

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "ChatNova", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onOpenSearch) { Icon(Icons.Filled.Search, contentDescription = "Search") }
                IconButton(onClick = onOpenScanner) { Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scanner and Puzzle") }
                IconButton(onClick = onOpenNotifications) { Icon(Icons.Filled.Notifications, contentDescription = "Notifications") }
                IconButton(onClick = onOpenAssistant) { Icon(Icons.Filled.AutoAwesome, contentDescription = "AI assistant") }
            }
        }
        item {
            Surface(
                onClick = onCompose,
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(text = "Share something, ${account.profile.fullName.substringBefore(' ')}...", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (trending.isNotEmpty()) {
            item {
                Column {
                    Text(text = "Trending now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        trending.forEach { t ->
                            AssistChip(
                                onClick = { onOpenTag(t.tag) },
                                label = { Text("#${t.tag} (${t.count})") },
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        if (!loaded) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (loadError != null) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = loadError.orEmpty(), textAlign = TextAlign.Center)
                    OutlinedButton(onClick = { loaded = false; tick++ }, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Try again")
                    }
                }
            }
        } else if (posts.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(text = "Follow people to see posts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Follow someone or search for people. Their posts will show up here.",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Button(onClick = onOpenSearch, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Find people")
                    }
                }
            }
        } else {
            items(posts, key = { it.id }) { post ->
                PostCard(
                    repos = repos,
                    uid = uid,
                    post = post,
                    author = profiles[post.authorUid],
                    onOpen = { onOpenPost(post.id) },
                    onOpenAuthor = onOpenAuthor,
                    onOpenTag = onOpenTag,
                )
            }
        }
    }
}

/** A list of posts for one hashtag. */
@Composable
fun TagScreen(repos: Repositories, uid: String, tag: String, onBack: () -> Unit, onOpenPost: (String) -> Unit, onOpenAuthor: (String) -> Unit, onOpenTag: (String) -> Unit) {
    var posts by remember(tag) { mutableStateOf<List<Post>?>(null) }
    LaunchedEffect(tag) {
        posts = try {
            repos.posts.withHashtag(tag)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    val list = posts
    val profiles = rememberProfiles(repos, list.orEmpty().map { it.authorUid })
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(title = "#$tag", onBack = onBack) }
        when {
            list == null -> item { CircularProgressIndicator(modifier = Modifier.padding(16.dp)) }
            list.isEmpty() -> item { Text("There are no posts with this tag yet.") }
            else -> items(list, key = { it.id }) { post ->
                PostCard(repos, uid, post, profiles[post.authorUid], { onOpenPost(post.id) }, onOpenAuthor, onOpenTag)
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
        Text(text = title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun PostCard(
    repos: Repositories,
    uid: String,
    post: Post,
    author: UserProfile?,
    onOpen: () -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var detail by remember(post.id, uid) { mutableStateOf<PostDetail?>(null) }
    LaunchedEffect(post.id, uid) {
        detail = try {
            repos.posts.detail(post.id, uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    val liked = detail?.liked ?: false
    val saved = detail?.saved ?: false
    val likes = detail?.post?.likeCount ?: post.likeCount
    val comments = detail?.post?.commentCount ?: post.commentCount
    val myReaction = detail?.myReaction

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onOpenAuthor(post.authorUid) },
            ) {
                ProfileAvatar(photoUrl = author?.photoUrl, name = author?.fullName ?: "?", avatarSize = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = author?.fullName ?: "ChatNova member", fontWeight = FontWeight.SemiBold)
                    Text(text = timeLabel(post.createdAtMs), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp).clickable { onOpen() },
                )
            }
            post.imageUrl?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = "Post photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpen() },
                )
            }
            if (post.hashtags.isNotEmpty()) {
                Row(modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
                    post.hashtags.take(5).forEach { tag ->
                        AssistChip(onClick = { onOpenTag(tag) }, label = { Text("#$tag") }, modifier = Modifier.padding(end = 6.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = {
                    val d = detail ?: return@IconButton
                    val want = !d.liked
                    scope.launch {
                        val r = repos.posts.setLiked(post.id, uid, want)
                        if (r is Outcome.Ok) {
                            detail = d.copy(liked = want, post = d.post.copy(likeCount = (d.post.likeCount + if (want) 1 else -1).coerceAtLeast(0)))
                        } else if (r is Outcome.Error) {
                            Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Like", tint = if (liked) MaterialTheme.colorScheme.primary else Color.Unspecified)
                }
                Text(text = "$likes")
                IconButton(onClick = onOpen) { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Comments") }
                Text(text = "$comments")
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    val d = detail ?: return@IconButton
                    val want = !d.saved
                    scope.launch {
                        val r = repos.posts.setSaved(post.id, uid, want)
                        if (r is Outcome.Ok) {
                            detail = d.copy(saved = want)
                            Toast.makeText(context, if (want) "Post saved" else "Removed from saved", Toast.LENGTH_SHORT).show()
                        } else if (r is Outcome.Error) {
                            Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Icon(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = "Save")
                }
            }
            ReactionRow(selected = myReaction, counts = detail?.reactionCounts.orEmpty()) { key ->
                scope.launch {
                    val newKey = if (myReaction == key) null else key
                    val r = repos.posts.setReaction(post.id, uid, newKey)
                    if (r is Outcome.Ok) {
                        detail = try { repos.posts.detail(post.id, uid) } catch (e: CancellationException) { throw e } catch (e: Exception) { detail }
                    } else if (r is Outcome.Error) {
                        Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
fun ReactionRow(selected: String?, counts: Map<String, Int>, onPick: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        REACTIONS.forEach { (key, label) ->
            val isSelected = selected == key
            val count = counts[key] ?: 0
            Row(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable { onPick(key) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = label)
                if (count > 0) {
                    Spacer(Modifier.width(4.dp))
                    Text(text = "$count", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun PostDetailScreen(
    repos: Repositories,
    uid: String,
    postId: String,
    onBack: () -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var detail by remember(postId) { mutableStateOf<PostDetail?>(null) }
    var comments by remember(postId) { mutableStateOf<List<Comment>>(emptyList()) }
    var loaded by remember(postId) { mutableStateOf(false) }
    var draft by remember(postId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(postId, tick) {
        detail = try { repos.posts.detail(postId, uid) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        comments = try { repos.posts.comments(postId) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        loaded = true
    }
    val current = detail
    val profiles = rememberProfiles(repos, listOfNotNull(current?.post?.authorUid) + comments.map { it.authorUid })

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            ScreenHeader(
                title = "Post",
                onBack = onBack,
                trailing = {
                    if (current != null && current.post.authorUid == uid) {
                        IconButton(onClick = {
                            scope.launch {
                                val r = repos.posts.deletePost(postId)
                                if (r is Outcome.Ok) onBack()
                                else if (r is Outcome.Error) Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                            }
                        }) { Icon(Icons.Filled.Delete, contentDescription = "Delete post") }
                    }
                },
            )
        }
        if (!loaded) {
            item { CircularProgressIndicator(modifier = Modifier.padding(16.dp)) }
        } else if (current == null) {
            item { Text("This post is no longer available.") }
        } else {
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val author = profiles[current.post.authorUid]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onOpenAuthor(current.post.authorUid) },
                        ) {
                            ProfileAvatar(photoUrl = author?.photoUrl, name = author?.fullName ?: "?", avatarSize = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(text = author?.fullName ?: "ChatNova member", fontWeight = FontWeight.SemiBold)
                                Text(text = timeLabel(current.post.createdAtMs), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (current.post.text.isNotBlank()) {
                            Text(text = current.post.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                        }
                        current.post.imageUrl?.let { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = "Post photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                            )
                        }
                        if (current.post.hashtags.isNotEmpty()) {
                            Row(modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
                                current.post.hashtags.forEach { tag ->
                                    AssistChip(onClick = { onOpenTag(tag) }, label = { Text("#$tag") }, modifier = Modifier.padding(end = 6.dp))
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                val want = !current.liked
                                scope.launch {
                                    val r = repos.posts.setLiked(postId, uid, want)
                                    if (r is Outcome.Ok) {
                                        detail = current.copy(liked = want, post = current.post.copy(likeCount = (current.post.likeCount + if (want) 1 else -1).coerceAtLeast(0)))
                                    } else if (r is Outcome.Error) {
                                        Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) {
                                Icon(if (current.liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Like")
                            }
                            Text("${current.post.likeCount}")
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                val want = !current.saved
                                scope.launch {
                                    val r = repos.posts.setSaved(postId, uid, want)
                                    if (r is Outcome.Ok) detail = current.copy(saved = want)
                                    else if (r is Outcome.Error) Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(if (current.saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = "Save")
                            }
                        }
                        ReactionRow(selected = current.myReaction, counts = current.reactionCounts) { key ->
                            scope.launch {
                                val newKey = if (current.myReaction == key) null else key
                                val r = repos.posts.setReaction(postId, uid, newKey)
                                if (r is Outcome.Ok) tick++
                                else if (r is Outcome.Error) Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            item { Text("Comments (${current.post.commentCount})", style = MaterialTheme.typography.titleMedium) }
            if (comments.isEmpty()) {
                item { Text("No comments yet. Be the first to comment.") }
            }
            items(comments, key = { it.id }) { c ->
                Row(verticalAlignment = Alignment.Top) {
                    ProfileAvatar(photoUrl = profiles[c.authorUid]?.photoUrl, name = profiles[c.authorUid]?.fullName ?: "?", avatarSize = 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(text = profiles[c.authorUid]?.fullName ?: "ChatNova member", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(text = c.text, style = MaterialTheme.typography.bodyMedium)
                        Text(text = timeLabel(c.createdAtMs), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 300) draft = it },
                        placeholder = { Text("Write a comment") },
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                    )
                    IconButton(
                        enabled = !sending && draft.isNotBlank(),
                        onClick = {
                            sending = true
                            scope.launch {
                                val r = repos.posts.addComment(postId, uid, draft.trim())
                                sending = false
                                if (r is Outcome.Ok) {
                                    draft = ""
                                    tick++
                                } else if (r is Outcome.Error) {
                                    Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    ) { Icon(Icons.Filled.Send, contentDescription = "Send comment") }
                }
            }
        }
    }
}

@Composable
fun CreatePostScreen(repos: Repositories, uid: String, onBack: () -> Unit, onPosted: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoUri = uri
            scope.launch {
                photo = withContext(Dispatchers.IO) {
                    ImageUtils.compressForProfile(context, uri, maxSide = 1080, quality = 80)
                }
                if (photo == null) error = "Could not load the photo. Choose again."
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(title = "New post", onBack = onBack) }
        item {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= MAX_POST) text = it },
                placeholder = { Text("What's on your mind?") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
        }
        item { Text("${text.length}/$MAX_POST", style = MaterialTheme.typography.bodySmall) }
        item {
            OutlinedButton(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Filled.Image, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (photoUri == null) "Add photo" else "Change photo")
            }
        }
        photoUri?.let { uri ->
            item {
                AsyncImage(
                    model = uri,
                    contentDescription = "Selected photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),
                )
            }
        }
        error?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error) } }
        item {
            Button(
                enabled = !busy && (text.isNotBlank() || photo != null),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val r = repos.posts.createPost(uid, text.trim(), photo)
                        busy = false
                        if (r is Outcome.Ok) onPosted()
                        else if (r is Outcome.Error) error = r.message
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                else Text("Post")
            }
        }
    }
}

private const val MAX_POST = 500
