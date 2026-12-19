package com.chatnova.app.data

import android.net.Uri
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

enum class StoryKind {
    PHOTO, VIDEO, TEXT;

    companion object {
        fun fromRaw(raw: String?): StoryKind? = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

data class Story(
    val id: String,
    val ownerUid: String,
    val kind: StoryKind,
    val text: String,
    val caption: String,
    val mediaUrl: String?,
    val storagePath: String?,
    val bgColor: String?,
    val visibility: StoryRules.Visibility,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val removed: Boolean,
)

/** What the member wants to post. Media is uploaded first, then the story is written. */
sealed interface StoryDraft {
    val caption: String

    data class Media(
        val kind: StoryKind,
        val uri: Uri,
        val name: String,
        val mime: String,
        override val caption: String,
    ) : StoryDraft

    data class Text(
        val text: String,
        val bgColor: String,
        override val caption: String = "",
    ) : StoryDraft
}

/**
 * Stories. Layout in Firestore:
 * - stories/{id}: the owner's copy, with the visibility setting. Anyone signed in can read "everyone" stories.
 * - story_feed/{viewerUid}/items/{id}: a copy for each friend, written when a friends-only story is posted.
 *   The app reads its own feed, so it never needs a query that friendship rules cannot check.
 * - story_views/{storyId}_{viewerUid}: one view per viewer, written once.
 * Expiry is checked on read (24 hours). A scheduled Cloud Function removes old documents and files.
 */
class StoryRepository(
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val media: MediaRepository,
) {
    private val stories = db.collection("stories")

    /** Stories in my friends' feed that have not expired yet. */
    fun observeFeed(myUid: String): Flow<List<Story>> = observeStoryQuery(
        db.collection("story_feed").document(myUid).collection("items")
            .whereGreaterThan("expiresAt", Timestamp.now()),
    )

    /** "Everyone" stories from any user that have not expired yet. */
    fun observeEveryone(): Flow<List<Story>> = observeStoryQuery(
        stories.whereEqualTo("visibility", "everyone").whereGreaterThan("expiresAt", Timestamp.now()),
    )

    /** My own stories that have not expired yet. */
    fun observeMine(myUid: String): Flow<List<Story>> = observeStoryQuery(
        stories.whereEqualTo("ownerUid", myUid).whereGreaterThan("expiresAt", Timestamp.now()),
    )

    /** Story ids I have viewed. Used for the unseen ring. */
    fun observeViewedIds(myUid: String): Flow<Set<String>> = callbackFlow {
        val registration = db.collection("story_views")
            .whereEqualTo("viewerUid", myUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.documents.orEmpty().mapNotNull { it.getString("storyId") }.toSet())
            }
        awaitClose { registration.remove() }
    }

    /** Viewer ids of one of my stories. Only the owner can run this query (rules check ownerUid). */
    fun observeViewers(storyId: String, ownerUid: String): Flow<List<String>> = callbackFlow {
        val registration = db.collection("story_views")
            .whereEqualTo("storyId", storyId)
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.documents.orEmpty().mapNotNull { it.getString("viewerUid") })
            }
        awaitClose { registration.remove() }
    }

    /**
     * Posts a story. Uploads the media first (if any), then writes the story and, for friends-only
     * stories, one feed copy per friend in a single batch. Returns the posted story.
     */
    suspend fun post(
        myUid: String,
        friendUids: List<String>,
        draft: StoryDraft,
        visibility: StoryRules.Visibility,
        onProgress: (Int) -> Unit,
    ): Story {
        val storyId = stories.document().id
        val nowMs = System.currentTimeMillis()
        val caption = draft.caption.trim().take(200)

        val kind: StoryKind
        var text = ""
        var mediaUrl: String? = null
        var storagePath: String? = null
        var bgColor: String? = null
        when (draft) {
            is StoryDraft.Text -> {
                val problem = StoryRules.checkText(draft.text, required = true)
                if (problem != null) throw IllegalArgumentException(problem)
                kind = StoryKind.TEXT
                text = draft.text.trim()
                bgColor = draft.bgColor
            }
            is StoryDraft.Media -> {
                val mediaKind = MediaLimits.kindFor(draft.mime)
                if (mediaKind != MediaKind.IMAGE && mediaKind != MediaKind.VIDEO) {
                    throw IllegalArgumentException("Story ke liye sirf photo ya video chunein.")
                }
                kind = draft.kind
                val path = "story_media/$myUid/$storyId/${MediaLimits.safeFileName(draft.name)}"
                val uploaded = media.uploadFile(path, draft.uri, draft.mime, onProgress)
                mediaUrl = uploaded.downloadUrl
                storagePath = uploaded.storagePath
            }
        }

        val fields = HashMap<String, Any>()
        fields["ownerUid"] = myUid
        fields["kind"] = kind.name.lowercase()
        fields["visibility"] = if (visibility == StoryRules.Visibility.EVERYONE) "everyone" else "friends"
        fields["createdAt"] = FieldValue.serverTimestamp()
        // The client sets the expiry; rules allow up to 25 hours from the server time so small clock differences are fine.
        fields["expiresAt"] = Timestamp(Date(nowMs + StoryRules.TTL_MS))
        fields["removed"] = false
        if (text.isNotEmpty()) fields["text"] = text
        if (caption.isNotEmpty()) fields["caption"] = caption
        mediaUrl?.let { fields["mediaUrl"] = it }
        storagePath?.let { fields["storagePath"] = it }
        bgColor?.let { fields["bgColor"] = it }

        try {
            val batch = db.batch()
            batch.set(stories.document(storyId), fields)
            if (visibility == StoryRules.Visibility.FRIENDS) {
                val copyFields = HashMap(fields)
                copyFields["visibility"] = "friends"
                friendUids.take(MAX_FEED_COPIES).forEach { friend ->
                    batch.set(
                        db.collection("story_feed").document(friend).collection("items").document(storyId),
                        copyFields,
                    )
                }
            }
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The uploaded file would otherwise stay without a story. Remove it on a best-effort basis.
            storagePath?.let { runCatching { storage.reference.child(it).delete().await() } }
            throw e
        }

        return Story(
            id = storyId,
            ownerUid = myUid,
            kind = kind,
            text = text,
            caption = caption,
            mediaUrl = mediaUrl,
            storagePath = storagePath,
            bgColor = bgColor,
            visibility = visibility,
            createdAtMs = nowMs,
            expiresAtMs = nowMs + StoryRules.TTL_MS,
            removed = false,
        )
    }

    /** Records that I viewed a story. Written once; a second call is ignored. */
    suspend fun markViewed(story: Story, myUid: String) {
        try {
            val ref = db.collection("story_views").document("${story.id}_$myUid")
            val data = mapOf(
                "storyId" to story.id,
                "viewerUid" to myUid,
                "ownerUid" to story.ownerUid,
                "viewedAt" to FieldValue.serverTimestamp(),
            )
            db.runTransaction { tx ->
                if (!tx.get(ref).exists()) {
                    tx.set(ref, data)
                }
                null
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Already viewed, or offline. Nothing to show the user.
        }
    }

    /** Deletes my story: the story document, its feed copies (best effort) and the uploaded file. */
    suspend fun delete(story: Story, friendUids: List<String>) {
        stories.document(story.id).delete().await()
        friendUids.take(MAX_FEED_COPIES).forEach { friend ->
            runCatching {
                db.collection("story_feed").document(friend).collection("items").document(story.id).delete().await()
            }
        }
        story.storagePath?.let { runCatching { storage.reference.child(it).delete().await() } }
    }

    private fun observeStoryQuery(query: Query): Flow<List<Story>> = callbackFlow {
        val registration = query.limit(STORY_LIMIT).addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            // Stories an admin took down (removed = true) are hidden everywhere on the client.
            trySend(snap?.documents.orEmpty().mapNotNull { toStory(it) }.filter { !it.removed })
        }
        awaitClose { registration.remove() }
    }

    private fun toStory(doc: DocumentSnapshot): Story? {
        val owner = doc.getString("ownerUid") ?: return null
        val kind = StoryKind.fromRaw(doc.getString("kind")) ?: return null
        val created = doc.getTimestamp("createdAt")?.toDate()?.time ?: return null
        val expires = doc.getTimestamp("expiresAt")?.toDate()?.time ?: return null
        return Story(
            id = doc.id,
            ownerUid = owner,
            kind = kind,
            text = doc.getString("text").orEmpty(),
            caption = doc.getString("caption").orEmpty(),
            mediaUrl = doc.getString("mediaUrl"),
            storagePath = doc.getString("storagePath"),
            bgColor = doc.getString("bgColor"),
            visibility = StoryRules.Visibility.fromRaw(doc.getString("visibility")),
            createdAtMs = created,
            expiresAtMs = expires,
            removed = doc.getBoolean("removed") == true,
        )
    }

    companion object {
        const val STORY_LIMIT = 200L

        /** Friends who get a feed copy of one friends-only story. Keeps each batch well under Firestore's limit. */
        const val MAX_FEED_COPIES = 400

        /** Palette for text stories. Hex values, validated by the rules (max 10 characters). */
        val TEXT_COLORS = listOf("#6A1B9A", "#1565C0", "#00897B", "#EF6C00")
    }
}
