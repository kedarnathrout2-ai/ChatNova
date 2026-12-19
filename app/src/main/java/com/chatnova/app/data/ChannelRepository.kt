package com.chatnova.app.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** A broadcast channel. Only the owner posts; subscribers read and react. */
data class Channel(
    val id: String,
    val name: String,
    val description: String,
    val ownerUid: String,
    val subscriberCount: Long,
)

data class ChannelPost(
    val id: String,
    val text: String,
    val ownerUid: String,
    val createdAtMs: Long?,
    /** Map of reader uid to "like", "love" or "laugh". */
    val reactions: Map<String, String>,
)

/** Thrown when a channel ID does not match any channel. */
class ChannelNotFoundException : Exception("channel-not-found")

/**
 * Channels are joined by ID. There is no public directory, so a channel is found only by its ID.
 * Subscriber count is a plain number kept in step by the join and leave transactions.
 */
class ChannelRepository(
    private val db: FirebaseFirestore,
) {
    private val channels = db.collection("channels")
    private val subs = db.collection("channel_subscriptions")

    /** Channel IDs the user follows, newest first. Needs the channel_subscriptions index. */
    fun observeMySubscriptions(uid: String): Flow<List<String>> = callbackFlow {
        val registration = subs
            .whereEqualTo("uid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(SUBSCRIPTION_LIMIT)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { it.getString("channelId") }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    suspend fun getChannel(channelId: String): Channel? {
        val snap = channels.document(channelId).get().await()
        return if (snap.exists()) toChannel(snap) else null
    }

    fun observeChannel(channelId: String): Flow<Channel?> = callbackFlow {
        val registration = channels.document(channelId).addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snap?.takeIf { it.exists() }?.let { toChannel(it) })
        }
        awaitClose { registration.remove() }
    }

    /** Live: is this user subscribed to this channel. */
    fun observeIsSubscribed(channelId: String, uid: String): Flow<Boolean> = callbackFlow {
        val registration = subs.document("${uid}_$channelId").addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snap?.exists() == true)
        }
        awaitClose { registration.remove() }
    }

    /** Posts, newest first. Only the owner and subscribers can read them (rules). */
    fun observePosts(channelId: String): Flow<List<ChannelPost>> = callbackFlow {
        val registration = channels.document(channelId).collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(POST_LIMIT)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { toPost(it) }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    /**
     * Creates the channel, then subscribes the owner. Two steps, because a batch cannot
     * create the subscription: the rules check that the channel already exists.
     */
    suspend fun createChannel(ownerUid: String, name: String, description: String): String {
        val ref = channels.document()
        ref.set(
            mapOf(
                "name" to name,
                "description" to description,
                "ownerUid" to ownerUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "subscriberCount" to 0L,
            ),
        ).await()
        join(ownerUid, ref.id)
        return ref.id
    }

    /** Subscribe in one transaction: the subscription and the count change together. */
    suspend fun join(uid: String, channelId: String) {
        val channelRef = channels.document(channelId)
        val subRef = subs.document("${uid}_$channelId")
        db.runTransaction { tx ->
            val channel = tx.get(channelRef)
            if (!channel.exists()) throw ChannelNotFoundException()
            if (!tx.get(subRef).exists()) {
                val count = channel.getLong("subscriberCount") ?: 0L
                tx.set(
                    subRef,
                    mapOf(
                        "uid" to uid,
                        "channelId" to channelId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.update(channelRef, "subscriberCount", count + 1)
            }
            Unit
        }.await()
    }

    /** Unsubscribe in one transaction. The count never goes below zero. */
    suspend fun leave(uid: String, channelId: String) {
        val channelRef = channels.document(channelId)
        val subRef = subs.document("${uid}_$channelId")
        db.runTransaction { tx ->
            val channel = tx.get(channelRef)
            if (tx.get(subRef).exists()) {
                val count = channel.getLong("subscriberCount") ?: 0L
                tx.delete(subRef)
                if (channel.exists() && count > 0) tx.update(channelRef, "subscriberCount", count - 1)
            }
            Unit
        }.await()
    }

    /** Owner only (rules). */
    suspend fun post(channelId: String, ownerUid: String, text: String) {
        channels.document(channelId).collection("posts").add(
            mapOf(
                "text" to text,
                "ownerUid" to ownerUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "reactions" to emptyMap<String, String>(),
            ),
        ).await()
    }

    /** Sets or removes this user's own reaction on one post. */
    suspend fun react(channelId: String, postId: String, uid: String, reaction: String?) {
        val value: Any = reaction ?: FieldValue.delete()
        channels.document(channelId).collection("posts").document(postId)
            .update("reactions.$uid", value).await()
    }

    private fun toChannel(snap: DocumentSnapshot): Channel? {
        val owner = snap.getString("ownerUid") ?: return null
        return Channel(
            id = snap.id,
            name = snap.getString("name").orEmpty(),
            description = snap.getString("description").orEmpty(),
            ownerUid = owner,
            subscriberCount = snap.getLong("subscriberCount") ?: 0L,
        )
    }

    private fun toPost(snap: DocumentSnapshot): ChannelPost? {
        val text = snap.getString("text") ?: return null
        val raw = snap.get("reactions") as? Map<*, *>
        val reactions = raw?.entries
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap()
            .orEmpty()
        return ChannelPost(
            id = snap.id,
            text = text,
            ownerUid = snap.getString("ownerUid").orEmpty(),
            createdAtMs = snap.getTimestamp("createdAt")?.toDate()?.time,
            reactions = reactions,
        )
    }

    private companion object {
        const val SUBSCRIPTION_LIMIT = 100L
        const val POST_LIMIT = 100L
    }
}
