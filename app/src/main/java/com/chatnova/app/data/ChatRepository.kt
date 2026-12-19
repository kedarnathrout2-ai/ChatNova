package com.chatnova.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import com.chatnova.app.util.MediaKind

/**
 * One-to-one chats. Collections:
 * - chats/{chatId}: chatId is the two uids sorted and joined with "_", so both people
 *   always get the same id. Holds participants, last message summary, unread counts,
 *   each member's last-read time and a short-lived typing marker per member.
 * - chats/{chatId}/messages/{messageId}: the messages themselves (a subcollection).
 * - chats/{chatId}/scheduled/{id}: messages the sender asked to send later. The server
 *   sends them (see deliverScheduledMessages in functions/index.js).
 * - chat_settings/{uid}_{chatId}: my wallpaper choice for this chat (built-in choices only).
 *
 * Listeners are real Firestore snapshot listeners. Nothing here is simulated.
 * End-to-end encryption is NOT part of this app: the server can read messages.
 */
class ChatRepository(
    private val db: FirebaseFirestore,
) {
    private val chats = db.collection("chats")

    /** Chats the signed-in user is in, newest first. Needs the chats index in firestore.indexes.json. */
    fun observeChats(uid: String): Flow<List<ChatSummary>> = callbackFlow {
        val registration: ListenerRegistration = chats
            .whereArrayContains("participants", uid)
            .orderBy("lastMessageAt", Query.Direction.DESCENDING)
            .limit(CHAT_LIST_LIMIT)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { toSummary(it, uid) }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /** Live state of one chat document (participants, read times, typing markers). Null until the first message. */
    fun observeChat(chatId: String): Flow<ChatDoc?> = callbackFlow {
        val registration = chats.document(chatId).addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snap?.takeIf { it.exists() }?.let { toChatDoc(it) })
        }
        awaitClose { registration.remove() }
    }

    /** Messages in one chat, oldest first, live. Pending local writes are flagged. */
    fun observeMessages(chatId: String): Flow<List<ChatMessage>> = callbackFlow {
        val registration = chats.document(chatId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(MESSAGE_LIMIT)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val sender = doc.getString("senderUid") ?: return@mapNotNull null
                    val reply = doc.get("replyTo") as? Map<*, *>
                    ChatMessage(
                        id = doc.id,
                        senderUid = sender,
                        text = doc.getString("text").orEmpty(),
                        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
                        pending = doc.metadata.hasPendingWrites(),
                        kind = doc.getString("kind")?.let { MediaKind.entries.firstOrNull { k -> k.name.lowercase() == it } },
                        mediaUrl = doc.getString("mediaUrl"),
                        thumbUrl = doc.getString("thumbUrl"),
                        mediaName = doc.getString("mediaName"),
                        mediaSize = doc.getLong("mediaSize"),
                        mediaType = doc.getString("mediaType"),
                        durationMs = doc.getLong("durationMs"),
                        shareKind = doc.getString("kind")?.takeIf { it == "location" || it == "contact" },
                        lat = doc.getDouble("lat"),
                        lng = doc.getDouble("lng"),
                        contactUid = doc.getString("contactUid"),
                        contactName = doc.getString("contactName"),
                        contactUsername = doc.getString("contactUsername"),
                        editedAtMs = doc.getTimestamp("editedAt")?.toDate()?.time,
                        deletedForAll = doc.getBoolean("deletedForAll") == true,
                        forwarded = doc.getBoolean("forwarded") == true,
                        replyToId = reply?.get("id") as? String,
                        replyToSenderUid = reply?.get("senderUid") as? String,
                        replyToPreview = reply?.get("preview") as? String,
                        reactions = (doc.get("reactions") as? Map<*, *>).orEmpty()
                            .mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
                            .toMap(),
                        hiddenFor = (doc.get("hiddenFor") as? List<*>).orEmpty().filterIsInstance<String>(),
                    )
                }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Sends a text message and updates the chat summary in one transaction.
     * The peer's unread count goes up by one. Throws on failure; the caller shows a message.
     * [replyTo] is a small copy of the message being answered. [forwarded] marks a forwarded text.
     */
    suspend fun sendText(
        chatId: String,
        myUid: String,
        peerUid: String,
        text: String,
        replyTo: ReplyRef? = null,
        forwarded: Boolean = false,
    ) {
        val fields = hashMapOf<String, Any>("text" to text)
        if (replyTo != null) {
            fields["replyTo"] = mapOf(
                "id" to replyTo.id,
                "senderUid" to replyTo.senderUid,
                "preview" to replyTo.preview.take(REPLY_PREVIEW_MAX),
            )
        }
        if (forwarded) fields["forwarded"] = true
        writeMessage(
            chatId = chatId,
            myUid = myUid,
            peerUid = peerUid,
            messageId = newMessageId(chatId),
            fields = fields,
            preview = text,
        )
    }

    /**
     * Writes a message whose file is already uploaded. [fields] holds the media keys
     * (kind, mediaUrl, thumbUrl, storagePath, mediaName, mediaSize, mediaType, durationMs).
     * The file must be uploaded before this is called, so no message points at a missing file.
     */
    suspend fun sendMedia(
        chatId: String,
        myUid: String,
        peerUid: String,
        messageId: String,
        fields: Map<String, Any>,
        preview: String,
    ) {
        writeMessage(chatId, myUid, peerUid, messageId, fields + ("text" to ""), preview)
    }

    /** A reply to a story: a normal chat message that also carries the story id. Friends only (rules check it). */
    suspend fun sendStoryReply(chatId: String, myUid: String, peerUid: String, storyId: String, text: String) {
        writeMessage(
            chatId = chatId,
            myUid = myUid,
            peerUid = peerUid,
            messageId = chats.document(chatId).collection("messages").document().id,
            fields = mapOf("text" to text, "storyId" to storyId),
            preview = text,
        )
    }

    /** A shared location: coordinates only. Called only after the user taps Send on the preview. */
    suspend fun sendLocation(chatId: String, myUid: String, peerUid: String, lat: Double, lng: Double) {
        val fields: Map<String, Any> = mapOf("kind" to "location", "text" to "", "lat" to lat, "lng" to lng)
        writeMessage(
            chatId = chatId,
            myUid = myUid,
            peerUid = peerUid,
            messageId = newMessageId(chatId),
            fields = fields,
            preview = "Location",
        )
    }

    /** A shared contact: one friend's uid, name and username. The app offers only friends to share. */
    suspend fun sendContact(
        chatId: String,
        myUid: String,
        peerUid: String,
        contactUid: String,
        contactName: String,
        contactUsername: String?,
    ) {
        val fields = hashMapOf<String, Any>(
            "kind" to "contact",
            "text" to "",
            "contactUid" to contactUid,
            "contactName" to contactName,
        )
        if (!contactUsername.isNullOrEmpty()) fields["contactUsername"] = contactUsername
        writeMessage(
            chatId = chatId,
            myUid = myUid,
            peerUid = peerUid,
            messageId = newMessageId(chatId),
            fields = fields,
            preview = "Contact: $contactName",
        )
    }

    /**
     * Edits my own text message. Only the sender can do this, and the rules allow it for
     * 15 minutes after sending. When this is the newest message, the chat list preview is updated too.
     */
    suspend fun editText(chatId: String, messageId: String, newText: String, updatesPreview: Boolean) {
        val batch = db.batch()
        batch.update(
            chats.document(chatId).collection("messages").document(messageId),
            mapOf("text" to newText, "editedAt" to FieldValue.serverTimestamp()),
        )
        if (updatesPreview) batch.update(chats.document(chatId), mapOf("lastMessage" to newText))
        batch.commit().await()
    }

    /**
     * Deletes my own message for everyone. The text is cleared and the message shows as deleted.
     * When this is the newest message, the chat list preview says so instead of showing the old text.
     */
    suspend fun deleteForEveryone(chatId: String, messageId: String, updatesPreview: Boolean) {
        val batch = db.batch()
        batch.update(
            chats.document(chatId).collection("messages").document(messageId),
            mapOf("deletedForAll" to true, "text" to "", "deletedAt" to FieldValue.serverTimestamp()),
        )
        if (updatesPreview) batch.update(chats.document(chatId), mapOf("lastMessage" to DELETED_PREVIEW))
        batch.commit().await()
    }

    /** Hides a message for me only. The other person still sees it. */
    suspend fun deleteForMe(chatId: String, messageId: String, myUid: String) {
        chats.document(chatId).collection("messages").document(messageId)
            .update("hiddenFor", FieldValue.arrayUnion(myUid))
            .await()
    }

    /** Sets my reaction on a message ("like", "love", "laugh", "wow" or "sad"), or clears it when null. */
    suspend fun setReaction(chatId: String, messageId: String, myUid: String, reaction: String?) {
        val value: Any = reaction ?: FieldValue.delete()
        chats.document(chatId).collection("messages").document(messageId)
            .update("reactions.$myUid", value)
            .await()
    }

    /**
     * Shows my typing state to the other person. Writes are throttled by the caller.
     * Errors are ignored: typing is only a hint, and nothing should be shown for a failed hint.
     */
    suspend fun setTyping(chatId: String, myUid: String, typing: Boolean) {
        try {
            val value: Any = if (typing) FieldValue.serverTimestamp() else FieldValue.delete()
            chats.document(chatId).update("typing.$myUid", value).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing to show the user for a missed typing hint.
        }
    }

    /** Saves a message to be sent at [sendAtMs]. The server sends it (needs Blaze on the Firebase project). */
    suspend fun scheduleMessage(chatId: String, myUid: String, text: String, sendAtMs: Long) {
        chats.document(chatId).collection("scheduled").document()
            .set(
                mapOf(
                    "senderUid" to myUid,
                    "text" to text,
                    "sendAt" to Timestamp(java.util.Date(sendAtMs)),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            .await()
    }

    /** My scheduled messages in this chat, soonest first. */
    fun observeScheduled(chatId: String, myUid: String): Flow<List<ScheduledMessage>> = callbackFlow {
        val registration = chats.document(chatId).collection("scheduled")
            .whereEqualTo("senderUid", myUid)
            .orderBy("sendAt", Query.Direction.ASCENDING)
            .limit(SCHEDULED_LIMIT)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val text = doc.getString("text") ?: return@mapNotNull null
                    val sendAt = doc.getTimestamp("sendAt")?.toDate()?.time ?: return@mapNotNull null
                    ScheduledMessage(id = doc.id, text = text, sendAtMs = sendAt)
                }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /** Cancels a scheduled message that has not been sent yet. */
    suspend fun cancelScheduled(chatId: String, scheduledId: String) {
        chats.document(chatId).collection("scheduled").document(scheduledId).delete().await()
    }

    /** My wallpaper for this chat, live. Returns the built-in key, "default" when none is saved. */
    fun observeWallpaper(chatId: String, myUid: String): Flow<String> = callbackFlow {
        val registration = db.collection("chat_settings").document("${myUid}_$chatId")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.getString("wallpaper") ?: "default")
            }
        awaitClose { registration.remove() }
    }

    /** Saves my wallpaper choice for this chat. [key] must be one of the built-in keys. */
    suspend fun setWallpaper(chatId: String, myUid: String, key: String) {
        db.collection("chat_settings").document("${myUid}_$chatId")
            .set(
                mapOf(
                    "uid" to myUid,
                    "chatId" to chatId,
                    "wallpaper" to key,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .await()
    }

    private suspend fun writeMessage(
        chatId: String,
        myUid: String,
        peerUid: String,
        messageId: String,
        fields: Map<String, Any>,
        preview: String,
    ) {
        val chatRef = chats.document(chatId)
        val messageRef = chatRef.collection("messages").document(messageId)
        db.runTransaction { tx ->
            val chatSnap = tx.get(chatRef)
            val unread = (chatSnap.get("unread") as? Map<*, *>)
                ?.mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toLong() ?: 0L) } }
                ?.toMap()
                .orEmpty()
            val peerCount = (unread[peerUid] ?: 0L) + 1L
            val myCount = unread[myUid] ?: 0L

            val message = HashMap<String, Any>(fields)
            message["senderUid"] = myUid
            message["createdAt"] = FieldValue.serverTimestamp()
            tx.set(messageRef, message)
            tx.set(
                chatRef,
                mapOf(
                    "participants" to listOf(myUid, peerUid).sorted(),
                    "lastMessage" to preview,
                    "lastSenderUid" to myUid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "unread" to mapOf(peerUid to peerCount, myUid to myCount),
                ),
                SetOptions.merge(),
            )
            Unit
        }.await()
    }

    /** A new message id in this chat, chosen before upload so the file path can use it. */
    fun newMessageId(chatId: String): String = chats.document(chatId).collection("messages").document().id

    /** Marks the chat as read for me: clears my unread count and records when I last read it. */
    suspend fun markRead(chatId: String, myUid: String) {
        try {
            chats.document(chatId).set(
                mapOf(
                    "unread" to mapOf(myUid to 0L),
                    "lastRead" to mapOf(myUid to FieldValue.serverTimestamp()),
                ),
                SetOptions.merge(),
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Read state is retried the next time the chat is opened. Nothing to show the user.
        }
    }

    private fun toSummary(doc: DocumentSnapshot, uid: String): ChatSummary? {
        val participants = doc.get("participants") as? List<*> ?: return null
        val peer = participants.filterIsInstance<String>().firstOrNull { it != uid } ?: return null
        val unread = (doc.get("unread") as? Map<*, *>)?.get(uid) as? Number
        return ChatSummary(
            chatId = doc.id,
            peerUid = peer,
            lastMessage = doc.getString("lastMessage").orEmpty(),
            lastMessageAtMs = doc.getTimestamp("lastMessageAt")?.toDate()?.time,
            unread = unread?.toInt() ?: 0,
        )
    }

    private fun toChatDoc(doc: DocumentSnapshot): ChatDoc {
        val participants = (doc.get("participants") as? List<*>).orEmpty().filterIsInstance<String>()
        val lastRead = (doc.get("lastRead") as? Map<*, *>).orEmpty()
            .mapNotNull { (k, v) -> (k as? String)?.let { it to (v as? Timestamp)?.toDate()?.time } }
            .toMap()
        val typing = (doc.get("typing") as? Map<*, *>).orEmpty()
            .mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Timestamp)?.toDate()?.time?.let { key to it } } }
            .toMap()
        return ChatDoc(participants = participants, lastReadMs = lastRead, typingMs = typing)
    }

    companion object {
        const val CHAT_LIST_LIMIT = 100L
        const val MESSAGE_LIMIT = 300L
        const val SCHEDULED_LIMIT = 50L
        const val REPLY_PREVIEW_MAX = 120
        const val DELETED_PREVIEW = "Message deleted"

        /** Deterministic chat id for two users, the same from either side. */
        fun chatIdFor(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"
    }
}

data class ChatSummary(
    val chatId: String,
    val peerUid: String,
    val lastMessage: String,
    val lastMessageAtMs: Long?,
    val unread: Int,
)

data class ChatDoc(
    val participants: List<String>,
    /** Last-read time per user id, in milliseconds. */
    val lastReadMs: Map<String, Long?>,
    /** Typing marker time per user id, in milliseconds. Old markers are ignored by the screen. */
    val typingMs: Map<String, Long> = emptyMap(),
)

/** The part of a message that a reply keeps: which message, who wrote it, and a short preview. */
data class ReplyRef(
    val id: String,
    val senderUid: String,
    val preview: String,
)

data class ScheduledMessage(
    val id: String,
    val text: String,
    val sendAtMs: Long,
)

data class ChatMessage(
    val id: String,
    val senderUid: String,
    val text: String,
    val createdAtMs: Long?,
    /** True while the write is still waiting for the server. */
    val pending: Boolean,
    /** Null for a plain text message. */
    val kind: MediaKind? = null,
    val mediaUrl: String? = null,
    val thumbUrl: String? = null,
    val mediaName: String? = null,
    val mediaSize: Long? = null,
    val mediaType: String? = null,
    val durationMs: Long? = null,
    /** "location" or "contact" for shared items, otherwise null. */
    val shareKind: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val contactUid: String? = null,
    val contactName: String? = null,
    val contactUsername: String? = null,
    val editedAtMs: Long? = null,
    val deletedForAll: Boolean = false,
    val forwarded: Boolean = false,
    val replyToId: String? = null,
    val replyToSenderUid: String? = null,
    val replyToPreview: String? = null,
    /** Reaction per user id: "like", "love", "laugh", "wow" or "sad". */
    val reactions: Map<String, String> = emptyMap(),
    /** User ids that deleted this message for themselves. */
    val hiddenFor: List<String> = emptyList(),
)
