package com.chatnova.app.data

import com.chatnova.app.util.Hashtags
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** A home-feed post. Counts are kept by the app with increments, so they are not a hard server total. */
data class Post(
    val id: String,
    val authorUid: String,
    val text: String,
    val imageUrl: String?,
    val hashtags: List<String>,
    val createdAtMs: Long?,
    val likeCount: Long,
    val commentCount: Long,
)

data class Comment(val id: String, val authorUid: String, val text: String, val createdAtMs: Long?)

data class PostDetail(
    val post: Post,
    val liked: Boolean,
    val saved: Boolean,
    val myReaction: String?,
    val reactionCounts: Map<String, Int>,
)

/** Posts, likes, emoji reactions, comments and saved posts. Collections: posts (+ subcollections), saved_posts. */
class PostRepository(
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage,
) {
    private val posts = db.collection("posts")
    private val saved = db.collection("saved_posts")

    suspend fun createPost(uid: String, text: String, jpeg: ByteArray?): Outcome {
        val clean = text.trim()
        if (clean.isEmpty() && jpeg == null) return Outcome.Error("Write something or add a photo first.")
        if (clean.length > MAX_TEXT) return Outcome.Error("Keep the post under $MAX_TEXT characters.")
        return try {
            val ref = posts.document()
            val data = hashMapOf<String, Any>(
                "authorUid" to uid,
                "text" to clean,
                "hashtags" to Hashtags.extract(clean),
                "createdAt" to FieldValue.serverTimestamp(),
                "likeCount" to 0L,
                "commentCount" to 0L,
            )
            if (jpeg != null) {
                val path = "post_media/$uid/${ref.id}/photo.jpg"
                val fileRef = storage.reference.child(path)
                fileRef.putBytes(jpeg, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
                data["imageUrl"] = fileRef.downloadUrl.await().toString()
                data["storagePath"] = path
            }
            ref.set(data).await()
            Outcome.Ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Error(friendlyError(e))
        }
    }

    /** Posts by the given authors (the people I follow, plus me), newest first. Authors are queried in groups of 10. */
    suspend fun feed(authorUids: List<String>, limit: Int = FEED_LIMIT): List<Post> {
        val authors = authorUids.distinct()
        if (authors.isEmpty()) return emptyList()
        val result = mutableListOf<Post>()
        authors.chunked(10).forEach { chunk ->
            val snap = posts
                .whereIn("authorUid", chunk)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .get()
                .await()
            result += snap.documents.map { toPost(it) }
        }
        return result.sortedByDescending { it.createdAtMs ?: Long.MAX_VALUE }.take(limit)
    }

    /** The newest posts from everyone. Used to work out trending hashtags. */
    suspend fun recent(limit: Int = TRENDING_SAMPLE): List<Post> {
        val snap = posts.orderBy("createdAt", Query.Direction.DESCENDING).limit(limit.toLong()).get().await()
        return snap.documents.map { toPost(it) }
    }

    suspend fun withHashtag(tag: String, limit: Int = FEED_LIMIT): List<Post> {
        val snap = posts
            .whereArrayContains("hashtags", tag)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        return snap.documents.map { toPost(it) }
    }

    suspend fun getPost(postId: String): Post? {
        val snap = posts.document(postId).get().await()
        return if (snap.exists()) toPost(snap) else null
    }

    suspend fun detail(postId: String, uid: String): PostDetail? {
        val post = getPost(postId) ?: return null
        val ref = posts.document(postId)
        val liked = ref.collection("likes").document(uid).get().await().exists()
        val savedNow = saved.document("${uid}_$postId").get().await().exists()
        val reactions = ref.collection("reactions").limit(REACTION_SAMPLE).get().await().documents
        val mine = reactions.firstOrNull { it.id == uid }?.getString("emoji")
        val counts = reactions.groupingBy { it.getString("emoji").orEmpty() }.eachCount()
            .filterKeys { it.isNotEmpty() }
        return PostDetail(post, liked, savedNow, mine, counts)
    }

    /** Likes or unlikes. The caller checks the current state first, so the count moves once per change. */
    suspend fun setLiked(postId: String, uid: String, like: Boolean): Outcome = try {
        val postRef = posts.document(postId)
        val likeRef = postRef.collection("likes").document(uid)
        val batch = db.batch()
        if (like) {
            batch.set(likeRef, mapOf("createdAt" to FieldValue.serverTimestamp()))
            batch.update(postRef, "likeCount", FieldValue.increment(1L))
        } else {
            batch.delete(likeRef)
            batch.update(postRef, "likeCount", FieldValue.increment(-1L))
        }
        batch.commit().await()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    /** One emoji reaction per member. Pass null to remove it. */
    suspend fun setReaction(postId: String, uid: String, emoji: String?): Outcome = try {
        val ref = posts.document(postId).collection("reactions").document(uid)
        if (emoji == null) {
            ref.delete().await()
        } else {
            ref.set(mapOf("emoji" to emoji, "createdAt" to FieldValue.serverTimestamp())).await()
        }
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    suspend fun setSaved(postId: String, uid: String, save: Boolean): Outcome = try {
        val ref = saved.document("${uid}_$postId")
        if (save) {
            ref.set(
                mapOf("uid" to uid, "postId" to postId, "createdAt" to FieldValue.serverTimestamp()),
            ).await()
        } else {
            ref.delete().await()
        }
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    /** Posts I saved, newest save first. Posts that were deleted are left out. */
    suspend fun savedPosts(uid: String, limit: Int = FEED_LIMIT): List<Post> {
        val ids = saved
            .whereEqualTo("uid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
            .documents
            .mapNotNull { it.getString("postId") }
        return ids.mapNotNull { getPost(it) }
    }

    suspend fun comments(postId: String): List<Comment> {
        val snap = posts.document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(COMMENT_LIMIT)
            .get()
            .await()
        return snap.documents.map {
            Comment(
                id = it.id,
                authorUid = it.getString("authorUid").orEmpty(),
                text = it.getString("text").orEmpty(),
                createdAtMs = it.getTimestamp("createdAt")?.toDate()?.time,
            )
        }
    }

    suspend fun addComment(postId: String, uid: String, text: String): Outcome {
        val clean = text.trim()
        if (clean.isEmpty()) return Outcome.Error("Write a comment first.")
        if (clean.length > MAX_COMMENT) return Outcome.Error("Keep the comment under $MAX_COMMENT characters.")
        return try {
            val postRef = posts.document(postId)
            val batch = db.batch()
            batch.set(
                postRef.collection("comments").document(),
                mapOf("authorUid" to uid, "text" to clean, "createdAt" to FieldValue.serverTimestamp()),
            )
            batch.update(postRef, "commentCount", FieldValue.increment(1L))
            batch.commit().await()
            Outcome.Ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Error(friendlyError(e))
        }
    }

    /** Deletes my post. Its likes, reactions and comments stay in the database (no cascade yet). */
    suspend fun deletePost(postId: String): Outcome = try {
        posts.document(postId).delete().await()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    private fun toPost(snap: DocumentSnapshot): Post = Post(
        id = snap.id,
        authorUid = snap.getString("authorUid").orEmpty(),
        text = snap.getString("text").orEmpty(),
        imageUrl = snap.getString("imageUrl"),
        hashtags = (snap.get("hashtags") as? List<*>)?.filterIsInstance<String>().orEmpty(),
        createdAtMs = snap.getTimestamp("createdAt")?.toDate()?.time,
        likeCount = snap.getLong("likeCount") ?: 0L,
        commentCount = snap.getLong("commentCount") ?: 0L,
    )

    companion object {
        const val MAX_TEXT = 500
        const val MAX_COMMENT = 300
        const val FEED_LIMIT = 30
        const val TRENDING_SAMPLE = 200
        private const val REACTION_SAMPLE = 300L
        private const val COMMENT_LIMIT = 200L
    }
}
