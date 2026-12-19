package com.chatnova.app.data

import com.chatnova.app.util.PhoneLookup
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await

/** A friendship, seen from one side. */
data class FriendLink(
    val peerUid: String,
    val sinceMs: Long?,
)

/** A pending request. Incoming means someone asked me. */
data class FriendRequest(
    val fromUid: String,
    val toUid: String,
    val createdAtMs: Long?,
)

/**
 * Friends, requests, blocks, reports and phone search.
 * Collections: friends/{pairId}, friend_requests/{from}_{to}, blocked_users/{blocker}_{blocked},
 * reports/{auto}, phone_lookup/{sha256(E.164)}, users_private (phoneDiscoverable flag).
 * Every write here is checked again by firestore.rules.
 */
class FriendRepository(
    private val db: FirebaseFirestore,
) {
    private val friends = db.collection("friends")
    private val requests = db.collection("friend_requests")
    private val blocks = db.collection("blocked_users")
    private val reports = db.collection("reports")
    private val phoneLookup = db.collection("phone_lookup")
    private val privateUsers = db.collection("users_private")
    private val users = db.collection("users")

    /** My friendships, newest first. Needs the friends index in firestore.indexes.json. */
    fun observeFriends(uid: String): Flow<List<FriendLink>> = callbackFlow {
        val registration = friends
            .whereArrayContains("members", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(MAX_LIST)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val members = (doc.get("members") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val peer = members.firstOrNull { it != uid } ?: return@mapNotNull null
                    FriendLink(peerUid = peer, sinceMs = doc.getTimestamp("createdAt")?.toDate()?.time)
                }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /** Requests other people sent me, newest first. */
    fun observeIncoming(uid: String): Flow<List<FriendRequest>> = observeRequests(
        query = requests.whereEqualTo("to", uid).orderBy("createdAt", Query.Direction.DESCENDING),
    )

    /** Requests I sent that are still pending, newest first. */
    fun observeOutgoing(uid: String): Flow<List<FriendRequest>> = observeRequests(
        query = requests.whereEqualTo("from", uid).orderBy("createdAt", Query.Direction.DESCENDING),
    )

    /** Users I have blocked. */
    fun observeBlocked(uid: String): Flow<List<String>> = callbackFlow {
        val registration = blocks
            .whereEqualTo("blocker", uid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.documents.orEmpty().mapNotNull { it.getString("blocked") })
            }
        awaitClose { registration.remove() }
    }

    /**
     * Live relation between me and one other user. Combines four document listeners,
     * so the buttons on a profile update as soon as anything changes.
     */
    fun observeRelation(me: String, other: String): Flow<RelationState> = combine(
        exists(friends.document(ChatRepository.chatIdFor(me, other))),
        exists(requests.document("${me}_$other")),
        exists(requests.document("${other}_$me")),
        exists(blocks.document("${me}_$other")),
    ) { areFriends, outgoing, incoming, blockedByMe ->
        FriendRules.stateFrom(
            blockedByMe = blockedByMe,
            areFriends = areFriends,
            incomingPending = incoming,
            outgoingPending = outgoing,
        )
    }

    suspend fun sendRequest(me: String, other: String) {
        requests.document("${me}_$other").set(
            mapOf(
                "from" to me,
                "to" to other,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Cancels a request I sent. */
    suspend fun cancelRequest(me: String, other: String) {
        requests.document("${me}_$other").delete().await()
    }

    /** Accepts a request someone sent me. Creates the friendship and removes the request in one batch. */
    suspend fun acceptRequest(me: String, other: String) {
        val batch = db.batch()
        batch.set(
            friends.document(ChatRepository.chatIdFor(me, other)),
            mapOf(
                "members" to listOf(me, other).sorted(),
                "createdAt" to FieldValue.serverTimestamp(),
                // Lets the notification function tell the sender who accepted.
                "acceptedBy" to me,
            ),
        )
        batch.delete(requests.document("${other}_$me"))
        batch.commit().await()
    }

    /** Rejects a request someone sent me. */
    suspend fun rejectRequest(me: String, other: String) {
        requests.document("${other}_$me").delete().await()
    }

    suspend fun removeFriend(me: String, other: String) {
        friends.document(ChatRepository.chatIdFor(me, other)).delete().await()
    }

    /**
     * Blocks a user. Also removes the friendship and any pending request in either direction.
     * Reads happen first, so only documents that exist are deleted.
     */
    suspend fun block(me: String, other: String) {
        val friendRef = friends.document(ChatRepository.chatIdFor(me, other))
        val outRef = requests.document("${me}_$other")
        val inRef = requests.document("${other}_$me")
        val blockRef = blocks.document("${me}_$other")
        db.runTransaction { tx ->
            val blockSnap = tx.get(blockRef)
            val friendSnap = tx.get(friendRef)
            val outSnap = tx.get(outRef)
            val inSnap = tx.get(inRef)
            if (!blockSnap.exists()) {
                tx.set(
                    blockRef,
                    mapOf(
                        "blocker" to me,
                        "blocked" to other,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            if (friendSnap.exists()) tx.delete(friendRef)
            if (outSnap.exists()) tx.delete(outRef)
            if (inSnap.exists()) tx.delete(inRef)
            Unit
        }.await()
    }

    suspend fun unblock(me: String, other: String) {
        blocks.document("${me}_$other").delete().await()
    }

    /** Files a report for an admin to review. Reasons and details are checked by the caller. */
    suspend fun report(me: String, other: String, reason: String, details: String) {
        reports.add(
            mapOf(
                "reporterUid" to me,
                "reportedUid" to other,
                "reason" to reason,
                "details" to details.take(MAX_DETAILS),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /**
     * Turns phone search on or off. When on, the hash of the number is stored with my uid.
     * Returns false when the number is already registered to a different account.
     */
    suspend fun setPhoneDiscoverable(uid: String, e164: String, enabled: Boolean): Boolean {
        val lookupRef = phoneLookup.document(PhoneLookup.hashFor(e164))
        val existing = lookupRef.get().await()
        val ownedByOther = existing.exists() && existing.getString("uid") != uid
        if (enabled && ownedByOther) return false
        if (enabled && !existing.exists()) {
            lookupRef.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
        }
        if (!enabled && existing.exists() && existing.getString("uid") == uid) {
            lookupRef.delete().await()
        }
        privateUsers.document(uid).set(
            mapOf(
                "phoneDiscoverable" to enabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
        return true
    }

    /**
     * Finds the user who opted in to phone search for this number. Only their public profile
     * is returned. The number itself is never returned to the searcher.
     */
    suspend fun findByPhone(e164: String, selfUid: String): UserProfile? {
        val snap = phoneLookup.document(PhoneLookup.hashFor(e164)).get().await()
        val uid = snap.getString("uid") ?: return null
        if (uid == selfUid) return null
        return getProfile(uid)
    }

    /**
     * Suggested people: newest accounts that are not me, not friends, not blocked and
     * have no pending request. Real data only. Mutual-friend suggestions need a server step.
     */
    suspend fun suggested(selfUid: String, excluded: Set<String>): List<UserProfile> {
        val snap = users.orderBy("createdAt", Query.Direction.DESCENDING).limit(SUGGEST_FETCH).get().await()
        return snap.documents
            .map { profileOf(it) }
            .filter { it.uid != selfUid && it.uid !in excluded }
            .take(SUGGEST_LIMIT)
    }

    /** Whether my phone number is set to be found by search (owner only read). */
    suspend fun isPhoneDiscoverable(uid: String): Boolean =
        privateUsers.document(uid).get().await().getBoolean("phoneDiscoverable") == true

    /** Public profiles for these uids, loaded in parallel. Users who no longer exist are left out. */
    suspend fun profilesOf(uids: Collection<String>): Map<String, UserProfile> = coroutineScope {
        val distinct = uids.distinct()
        val loaded = distinct.map { uid -> async { getProfile(uid) } }.awaitAll()
        distinct.zip(loaded).mapNotNull { (uid, profile) -> profile?.let { uid to it } }.toMap()
    }

    private suspend fun getProfile(uid: String): UserProfile? {
        val snap = users.document(uid).get().await()
        return if (snap.exists()) profileOf(snap) else null
    }

    private fun profileOf(snap: DocumentSnapshot): UserProfile = UserProfile(
        uid = snap.id,
        fullName = snap.getString("fullName").orEmpty(),
        username = snap.getString("username").orEmpty(),
        bio = snap.getString("bio").orEmpty(),
        photoUrl = snap.getString("photoUrl"),
    )

    private fun observeRequests(query: Query): Flow<List<FriendRequest>> = callbackFlow {
        val registration: ListenerRegistration = query
            .limit(MAX_LIST)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val from = doc.getString("from") ?: return@mapNotNull null
                    val to = doc.getString("to") ?: return@mapNotNull null
                    FriendRequest(
                        fromUid = from,
                        toUid = to,
                        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
                    )
                }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    private fun exists(ref: DocumentReference): Flow<Boolean> = callbackFlow {
        val registration = ref.addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snap?.exists() == true)
        }
        awaitClose { registration.remove() }
    }

    private companion object {
        const val MAX_LIST = 200L
        const val MAX_DETAILS = 500
        const val SUGGEST_FETCH = 40L
        const val SUGGEST_LIMIT = 20
    }
}
