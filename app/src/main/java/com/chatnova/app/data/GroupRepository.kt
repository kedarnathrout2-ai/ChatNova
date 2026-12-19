package com.chatnova.app.data

import android.net.Uri
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** One line in the groups list. The name is copied onto each member's membership entry. */
data class GroupListItem(
    val groupId: String,
    val name: String,
    val joinedAtMs: Long?,
)

data class GroupDoc(
    val id: String,
    val name: String,
    val pictureUrl: String?,
    val createdBy: String,
    val memberCount: Long,
)

data class GroupMember(
    val uid: String,
    /** Null when the stored role is not a known value. Such a member cannot manage the group. */
    val role: GroupRules.Role?,
    val addedBy: String?,
    val joinedAtMs: Long?,
)

/** Result of creating a group. The group still exists when the optional picture upload fails. */
data class CreatedGroup(
    val groupId: String,
    val pictureSaved: Boolean,
)

/**
 * Groups: creating, membership, roles, renaming, group messages and group media.
 * Every write follows the order the rules need (see firestore.rules, groups section).
 * Clients cannot edit or delete group messages, so deleting a group leaves old messages unreadable.
 */
class GroupRepository(
    private val db: FirebaseFirestore,
    private val media: MediaRepository,
) {
    private val groups = db.collection("groups")
    private val memberships = db.collection("group_memberships")

    /** My groups, newest first. Rules only allow reading my own membership entries. */
    fun observeMyGroups(myUid: String): Flow<List<GroupListItem>> = observeQuery(
        memberships
            .whereEqualTo("uid", myUid)
            .orderBy("joinedAt", Query.Direction.DESCENDING)
            .limit(GROUP_LIST_LIMIT),
    ) { snap ->
        snap.documents.mapNotNull { doc ->
            val groupId = doc.getString("groupId") ?: return@mapNotNull null
            GroupListItem(
                groupId = groupId,
                name = doc.getString("groupName")?.takeIf { it.isNotBlank() } ?: "Group",
                joinedAtMs = doc.getTimestamp("joinedAt")?.toDate()?.time,
            )
        }
    }

    /** One group, live. Null when it no longer exists. */
    fun observeGroup(groupId: String): Flow<GroupDoc?> = observeDoc(groups.document(groupId)) { doc ->
        if (!doc.exists()) {
            null
        } else {
            GroupDoc(
                id = doc.id,
                name = doc.getString("name").orEmpty(),
                pictureUrl = doc.getString("pictureUrl"),
                createdBy = doc.getString("createdBy").orEmpty(),
                memberCount = doc.getLong("memberCount") ?: 0L,
            )
        }
    }

    /** Members of one group, oldest first, live. */
    fun observeMembers(groupId: String): Flow<List<GroupMember>> = observeQuery(
        groups.document(groupId).collection("members")
            .orderBy("joinedAt", Query.Direction.ASCENDING)
            .limit(MEMBER_LIMIT),
    ) { snap ->
        snap.documents.map { doc ->
            GroupMember(
                uid = doc.id,
                role = GroupRules.Role.fromRaw(doc.getString("role")),
                addedBy = doc.getString("addedBy"),
                joinedAtMs = doc.getTimestamp("joinedAt")?.toDate()?.time,
            )
        }
    }

    /** Group messages, oldest first, live. Pending local writes are flagged. */
    fun observeMessages(groupId: String): Flow<List<ChatMessage>> = observeQuery(
        groups.document(groupId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(MESSAGE_LIMIT),
    ) { snap -> snap.documents.mapNotNull { groupMessageFrom(it) } }

    fun newMessageId(groupId: String): String = groups.document(groupId).collection("messages").document().id

    /**
     * Creates a group. Order matters: the group doc first, then the creator's member and membership docs
     * (the rules read the group doc), then the optional picture (the upload needs the creator as admin).
     */
    suspend fun createGroup(myUid: String, name: String, pictureJpeg: ByteArray?): CreatedGroup {
        GroupRules.validateName(name)?.let { throw IllegalArgumentException(it) }
        val trimmed = name.trim()
        val groupRef = groups.document()
        val groupId = groupRef.id
        groupRef.set(
            mapOf(
                "name" to trimmed,
                "createdBy" to myUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
                "memberCount" to 1L,
            ),
        ).await()
        db.batch()
            .set(
                groupRef.collection("members").document(myUid),
                mapOf(
                    "role" to "admin",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "addedBy" to myUid,
                ),
            )
            .set(
                memberships.document(membershipId(myUid, groupId)),
                mapOf(
                    "uid" to myUid,
                    "groupId" to groupId,
                    "groupName" to trimmed,
                    "joinedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .commit()
            .await()
        var pictureSaved = false
        if (pictureJpeg != null) {
            pictureSaved = try {
                uploadPicture(groupId, pictureJpeg)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
        return CreatedGroup(groupId = groupId, pictureSaved = pictureSaved)
    }

    /** Admin only. Replaces the group picture. */
    suspend fun changePicture(groupId: String, role: GroupRules.Role?, jpeg: ByteArray) {
        if (!GroupRules.canEditInfo(role)) throw IllegalStateException(NOT_ADMIN)
        uploadPicture(groupId, jpeg)
    }

    private suspend fun uploadPicture(groupId: String, jpeg: ByteArray) {
        val uploaded = media.uploadBytes(groupPicturePath(groupId), jpeg, "image/jpeg")
        groups.document(groupId)
            .update(mapOf("pictureUrl" to uploaded.downloadUrl, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
    }

    /**
     * Admin only. Changes the group name and the copy on every member's list entry in one batch.
     * Admins cannot read other members' entries, so the entries are written by uid from [memberUids].
     */
    suspend fun rename(groupId: String, role: GroupRules.Role?, newName: String, memberUids: List<String>) {
        if (!GroupRules.canEditInfo(role)) throw IllegalStateException(NOT_ADMIN)
        GroupRules.validateName(newName)?.let { throw IllegalArgumentException(it) }
        val trimmed = newName.trim()
        val batch = db.batch()
        batch.update(groups.document(groupId), mapOf("name" to trimmed, "updatedAt" to FieldValue.serverTimestamp()))
        memberUids.distinct().forEach { uid ->
            batch.update(memberships.document(membershipId(uid, groupId)), "groupName", trimmed)
        }
        batch.commit().await()
    }

    /**
     * Admin only. Adds friends as members. Each one gets a member doc, a membership entry,
     * and the member count goes up in the same batch.
     */
    suspend fun addMembers(
        groupId: String,
        myUid: String,
        groupName: String,
        actorRole: GroupRules.Role?,
        currentMembers: Set<String>,
        friendUids: Set<String>,
        targets: List<String>,
    ) {
        val uniqueTargets = targets.distinct()
        if (uniqueTargets.isEmpty()) throw IllegalArgumentException("Pehle kisi friend ko chuniye.")
        if (currentMembers.size + uniqueTargets.size > GroupRules.MAX_MEMBERS) {
            throw IllegalStateException("Group mein ${GroupRules.MAX_MEMBERS} log tak ho sakte hain.")
        }
        for (uid in uniqueTargets) {
            if (!GroupRules.canAddMember(actorRole, uid, myUid, currentMembers)) {
                throw IllegalStateException("Ye person group mein add nahi ho sakta.")
            }
            if (uid !in friendUids) throw IllegalStateException("Sirf friends ko group mein add kar sakte hain.")
        }
        val groupRef = groups.document(groupId)
        val batch = db.batch()
        uniqueTargets.forEach { uid ->
            batch.set(
                groupRef.collection("members").document(uid),
                mapOf(
                    "role" to "member",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "addedBy" to myUid,
                ),
            )
            batch.set(
                memberships.document(membershipId(uid, groupId)),
                mapOf(
                    "uid" to uid,
                    "groupId" to groupId,
                    "groupName" to groupName,
                    "joinedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        batch.update(
            groupRef,
            mapOf(
                "memberCount" to FieldValue.increment(uniqueTargets.size.toLong()),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.commit().await()
    }

    /** Admin only. Removes one member from the group. */
    suspend fun removeMember(groupId: String, myUid: String, actorRole: GroupRules.Role?, targetUid: String) {
        if (!GroupRules.canRemoveMember(actorRole, myUid, targetUid)) throw IllegalStateException(NOT_ADMIN)
        removeEntries(groupId, targetUid)
    }

    /** Leaves the group. The last admin must make another admin first. */
    suspend fun leave(groupId: String, myUid: String, role: GroupRules.Role?, adminCount: Int) {
        if (!GroupRules.canLeave(role, adminCount)) throw IllegalStateException(LAST_ADMIN)
        removeEntries(groupId, myUid)
    }

    private suspend fun removeEntries(groupId: String, uid: String) {
        val groupRef = groups.document(groupId)
        db.batch()
            .delete(groupRef.collection("members").document(uid))
            .delete(memberships.document(membershipId(uid, groupId)))
            .update(
                groupRef,
                mapOf(
                    "memberCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .commit()
            .await()
    }

    /** Admin only. Makes a member an admin. */
    suspend fun promote(groupId: String, myUid: String, actorRole: GroupRules.Role?, targetUid: String, targetRole: GroupRules.Role?) {
        if (!GroupRules.canPromote(actorRole, myUid, targetUid, targetRole)) throw IllegalStateException(NOT_ADMIN)
        setRole(groupId, targetUid, "admin")
    }

    /** Admin only. Makes another admin a member. At least one admin stays. */
    suspend fun demote(
        groupId: String,
        myUid: String,
        actorRole: GroupRules.Role?,
        targetUid: String,
        targetRole: GroupRules.Role?,
        adminCount: Int,
    ) {
        if (!GroupRules.canDemote(actorRole, myUid, targetUid, targetRole, adminCount)) {
            throw IllegalStateException(NOT_ADMIN)
        }
        setRole(groupId, targetUid, "member")
    }

    private suspend fun setRole(groupId: String, uid: String, role: String) {
        groups.document(groupId).collection("members").document(uid).update("role", role).await()
    }

    /**
     * Admin only. Deletes the group for everyone, best effort. Other members are removed in chunks first,
     * then the admin's own entries and the group doc go in the last batch, so every rule check still sees
     * the admin. Group messages cannot be deleted by a client, so they stay in the database, unreadable.
     */
    suspend fun deleteGroup(groupId: String, myUid: String, role: GroupRules.Role?, memberUids: List<String>) {
        if (!GroupRules.canDeleteGroup(role)) throw IllegalStateException(NOT_ADMIN)
        val groupRef = groups.document(groupId)
        memberUids.filter { it != myUid }.distinct().chunked(DELETE_CHUNK).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { uid ->
                batch.delete(groupRef.collection("members").document(uid))
                batch.delete(memberships.document(membershipId(uid, groupId)))
            }
            batch.commit().await()
        }
        db.batch()
            .delete(memberships.document(membershipId(myUid, groupId)))
            .delete(groupRef.collection("members").document(myUid))
            .delete(groupRef)
            .commit()
            .await()
    }

    /** A text message to the group. Plain text only, 1 to 4000 characters. */
    suspend fun sendText(groupId: String, myUid: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("Message khali nahi ho sakta.")
        if (trimmed.length > MAX_TEXT) throw IllegalArgumentException("Message $MAX_TEXT akshar tak ho sakta hai.")
        writeMessage(groupId, newMessageId(groupId), myUid, mapOf("text" to trimmed))
    }

    /**
     * Sends one attachment to the group: checks the limits, uploads the file (and thumbnail)
     * under the group media path, then writes the message. The file goes up first.
     */
    suspend fun sendAttachment(
        groupId: String,
        myUid: String,
        attachment: Attachment,
        onProgress: (Int) -> Unit,
    ) {
        MediaLimits.checkSize(attachment.kind, attachment.sizeBytes)?.let {
            throw IllegalArgumentException("attachment rejected: $it")
        }
        val messageId = newMessageId(groupId)
        val name = MediaLimits.safeFileName(attachment.name)
        val main = media.uploadFile(
            path = groupMediaPath(groupId, myUid, messageId, name),
            uri = attachment.uri,
            contentType = attachment.contentType,
            onProgress = onProgress,
        )
        val thumbUrl = attachment.thumb?.let { bytes ->
            media.uploadBytes(
                path = groupThumbPath(groupId, myUid, messageId),
                bytes = bytes,
                contentType = MediaLimits.THUMB_CONTENT_TYPE,
            ).downloadUrl
        }
        val fields = buildMap<String, Any> {
            put("text", "")
            put("kind", attachment.kind.name.lowercase())
            put("mediaUrl", main.downloadUrl)
            put("storagePath", main.storagePath)
            put("mediaName", name)
            put("mediaSize", attachment.sizeBytes)
            put("mediaType", attachment.contentType)
            thumbUrl?.let { put("thumbUrl", it) }
            attachment.durationMs?.let { put("durationMs", it) }
        }
        writeMessage(groupId, messageId, myUid, fields)
    }

    private suspend fun writeMessage(groupId: String, messageId: String, myUid: String, fields: Map<String, Any>) {
        val data = HashMap<String, Any>(fields)
        data["senderUid"] = myUid
        data["createdAt"] = FieldValue.serverTimestamp()
        groups.document(groupId).collection("messages").document(messageId).set(data).await()
    }

    private fun <T> observeQuery(query: Query, map: (QuerySnapshot) -> T): Flow<T> = callbackFlow {
        val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snap != null) trySend(map(snap))
        }
        awaitClose { registration.remove() }
    }

    private fun <T> observeDoc(ref: DocumentReference, map: (DocumentSnapshot) -> T): Flow<T> = callbackFlow {
        val registration = ref.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snap != null) trySend(map(snap))
        }
        awaitClose { registration.remove() }
    }

    companion object {
        const val GROUP_LIST_LIMIT = 200L
        const val MEMBER_LIMIT = 300L
        const val MESSAGE_LIMIT = 300L
        const val MAX_TEXT = 4000
        private const val DELETE_CHUNK = 200
        private const val NOT_ADMIN = "Sirf admin ye kar sakte hain."
        private const val LAST_ADMIN = "Group chhodne se pehle kisi aur ko admin banaiye."

        /** Membership entries use "<uid>_<groupId>", the same id the rules check. */
        fun membershipId(uid: String, groupId: String): String = "${uid}_$groupId"

        fun groupPicturePath(groupId: String): String = "group_pictures/$groupId/picture.jpg"

        fun groupMediaPath(groupId: String, senderUid: String, messageId: String, fileName: String): String =
            "group_media/$groupId/$senderUid/$messageId/$fileName"

        fun groupThumbPath(groupId: String, senderUid: String, messageId: String): String =
            "group_media/$groupId/$senderUid/$messageId/thumb.jpg"
    }
}

/** Same fields as a chat message, so the chat bubbles can show group messages too. */
private fun groupMessageFrom(doc: DocumentSnapshot): ChatMessage? {
    val sender = doc.getString("senderUid") ?: return null
    return ChatMessage(
        id = doc.id,
        senderUid = sender,
        text = doc.getString("text").orEmpty(),
        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
        pending = doc.metadata.hasPendingWrites(),
        kind = doc.getString("kind")?.let { raw -> MediaKind.entries.firstOrNull { it.name.lowercase() == raw } },
        mediaUrl = doc.getString("mediaUrl"),
        thumbUrl = doc.getString("thumbUrl"),
        mediaName = doc.getString("mediaName"),
        mediaSize = doc.getLong("mediaSize"),
        mediaType = doc.getString("mediaType"),
        durationMs = doc.getLong("durationMs"),
    )
}
