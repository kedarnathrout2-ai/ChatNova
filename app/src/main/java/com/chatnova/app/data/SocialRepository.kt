package com.chatnova.app.data

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** One notification in my list. */
data class AppNotification(
    val id: String,
    val type: String,
    val fromUid: String,
    val postId: String?,
    val text: String,
    val createdAtMs: Long?,
    val read: Boolean,
)

/** Which kinds of notification I want to see. Applied on my side when the list is shown. */
data class NotifPrefs(
    val like: Boolean = true,
    val comment: Boolean = true,
    val follow: Boolean = true,
    val reaction: Boolean = true,
) {
    fun allows(type: String): Boolean = when (type) {
        "like" -> like
        "comment" -> comment
        "follow" -> follow
        "reaction" -> reaction
        else -> true
    }
}

/** Follows, follower counts, notifications and notification settings. */
class SocialRepository(private val db: FirebaseFirestore) {
    private val follows = db.collection("follows")
    private val privateUsers = db.collection("users_private")

    suspend fun isFollowing(me: String, other: String): Boolean =
        follows.document("${me}_$other").get().await().exists()

    suspend fun follow(me: String, other: String): Outcome = try {
        // Following twice is harmless: the second tap just finds the follow already there.
        if (!isFollowing(me, other)) {
            follows.document("${me}_$other").set(
                mapOf("follower" to me, "followee" to other, "createdAt" to FieldValue.serverTimestamp()),
            ).await()
            notify(other, me, "follow", null, "started following you")
        }
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    suspend fun unfollow(me: String, other: String): Outcome = try {
        follows.document("${me}_$other").delete().await()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    /** Uids I follow. Used to build the home feed. */
    suspend fun followingIds(me: String): List<String> =
        follows.whereEqualTo("follower", me).limit(FOLLOW_LIMIT).get().await()
            .documents.mapNotNull { it.getString("followee") }

    /** Real counts from the server: followers and following. */
    suspend fun followerCount(uid: String): Long =
        follows.whereEqualTo("followee", uid).count().get(AggregateSource.SERVER).await().count

    suspend fun followingCount(uid: String): Long =
        follows.whereEqualTo("follower", uid).count().get(AggregateSource.SERVER).await().count

    /**
     * Adds a notification for the recipient. Best effort: if it fails, the like or follow itself still counts.
     * Nothing is sent when the recipient is me, or when either side has blocked the other (the rules refuse it).
     */
    suspend fun notify(recipient: String, fromUid: String, type: String, postId: String?, text: String) {
        if (recipient == fromUid) return
        try {
            val data = hashMapOf<String, Any>(
                "fromUid" to fromUid,
                "type" to type,
                "text" to text.take(120),
                "createdAt" to FieldValue.serverTimestamp(),
                "read" to false,
            )
            if (postId != null) data["postId"] = postId
            db.collection("notifications").document(recipient).collection("items").add(data).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort. Nothing to show.
        }
    }

    suspend fun notifications(uid: String, prefs: NotifPrefs, limit: Int = NOTIF_LIMIT): List<AppNotification> {
        val snap = db.collection("notifications").document(uid).collection("items")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        return snap.documents.map {
            AppNotification(
                id = it.id,
                type = it.getString("type").orEmpty(),
                fromUid = it.getString("fromUid").orEmpty(),
                postId = it.getString("postId"),
                text = it.getString("text").orEmpty(),
                createdAtMs = it.getTimestamp("createdAt")?.toDate()?.time,
                read = it.getBoolean("read") ?: false,
            )
        }.filter { prefs.allows(it.type) }
    }

    suspend fun markAllRead(uid: String): Outcome = try {
        val unread = db.collection("notifications").document(uid).collection("items")
            .whereEqualTo("read", false)
            .limit(NOTIF_LIMIT.toLong())
            .get()
            .await()
        if (!unread.isEmpty) {
            val batch = db.batch()
            unread.documents.forEach { batch.update(it.reference, "read", true) }
            batch.commit().await()
        }
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    suspend fun notifPrefs(uid: String): NotifPrefs {
        val raw = privateUsers.document(uid).get().await().get("notifPrefs") as? Map<*, *>
            ?: return NotifPrefs()
        return NotifPrefs(
            like = raw["like"] as? Boolean ?: true,
            comment = raw["comment"] as? Boolean ?: true,
            follow = raw["follow"] as? Boolean ?: true,
            reaction = raw["reaction"] as? Boolean ?: true,
        )
    }

    suspend fun saveNotifPrefs(uid: String, prefs: NotifPrefs): Outcome = try {
        privateUsers.document(uid).set(
            mapOf(
                "notifPrefs" to mapOf(
                    "like" to prefs.like,
                    "comment" to prefs.comment,
                    "follow" to prefs.follow,
                    "reaction" to prefs.reaction,
                ),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Error(friendlyError(e))
    }

    private companion object {
        const val FOLLOW_LIMIT = 500L
        const val NOTIF_LIMIT = 50
    }
}
