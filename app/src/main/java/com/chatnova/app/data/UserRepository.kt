package com.chatnova.app.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Profiles, usernames and profile photos.
 * Collections: users (public), users_private (owner only), usernames (username -> uid).
 */
class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
) {
    private val users = db.collection("users")
    private val privateUsers = db.collection("users_private")
    private val usernames = db.collection("usernames")

    /** Null when the user has not finished profile setup yet (no users document). */
    suspend fun getMyAccount(uid: String): MyAccount? {
        val snap = users.document(uid).get().await()
        if (!snap.exists()) return null
        val phone = privateUsers.document(uid).get().await().getString("phone")
        return MyAccount(profile = toProfile(snap), phone = phone)
    }

    suspend fun getPublicProfile(uid: String): UserProfile? {
        val snap = users.document(uid).get().await()
        return if (snap.exists()) toProfile(snap) else null
    }

    /** Prefix search on the username field only. Name search is not supported yet. */
    suspend fun searchByUsername(query: String, selfUid: String): List<UserProfile> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val snap = users
            .whereGreaterThanOrEqualTo("username", q)
            .whereLessThan("username", q + "")
            .limit(SEARCH_LIMIT)
            .get()
            .await()
        return snap.documents.map { toProfile(it) }.filter { it.uid != selfUid }
    }

    /**
     * Saves the profile and claims the username in one transaction, so two people
     * cannot take the same name. All reads happen before any write.
     */
    suspend fun saveProfile(
        uid: String,
        fullName: String,
        username: String,
        bio: String,
        photoUrl: String?,
        phone: String?,
    ): SaveResult = try {
        val saved = db.runTransaction { tx ->
            val userRef = users.document(uid)
            val newRef = usernames.document(username)

            // Reads first.
            val userSnap = tx.get(userRef)
            val newSnap = tx.get(newRef)
            val oldName = userSnap.getString("username")
            val oldRef = oldName?.takeIf { it != username }?.let { usernames.document(it) }
            val oldSnap = oldRef?.let { tx.get(it) }

            if (newSnap.exists() && newSnap.getString("uid") != uid) {
                return@runTransaction false
            }

            // Writes after all reads.
            if (!newSnap.exists()) {
                tx.set(newRef, mapOf("uid" to uid))
            }
            if (oldRef != null && oldSnap != null && oldSnap.exists() && oldSnap.getString("uid") == uid) {
                tx.delete(oldRef)
            }

            val data = hashMapOf<String, Any>(
                "fullName" to fullName,
                "username" to username,
                "bio" to bio,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!userSnap.exists()) data["createdAt"] = FieldValue.serverTimestamp()
            if (photoUrl != null) data["photoUrl"] = photoUrl
            tx.set(userRef, data, SetOptions.merge())

            if (phone != null) {
                tx.set(
                    privateUsers.document(uid),
                    mapOf("phone" to phone, "updatedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge(),
                )
            }
            true
        }.await()
        if (saved) SaveResult.Saved else SaveResult.UsernameTaken
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SaveResult.Failed(friendlyError(e))
    }

    /** Uploads a JPEG to profile_pictures/<uid>.jpg and returns its download link. */
    suspend fun uploadProfilePhoto(uid: String, jpeg: ByteArray): String {
        val ref = storage.reference.child("profile_pictures/$uid.jpg")
        val metadata = StorageMetadata.Builder().setContentType("image/jpeg").build()
        ref.putBytes(jpeg, metadata).await()
        return ref.downloadUrl.await().toString()
    }

    suspend fun saveFcmToken(uid: String, token: String) {
        privateUsers.document(uid).set(
            mapOf(
                "fcmTokens" to FieldValue.arrayUnion(token),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    /**
     * Writes my last-seen time. The rules refuse this when I have turned the setting off,
     * so a failed write here just means nothing is recorded. Callers throttle the calls.
     */
    suspend fun touchLastSeen(uid: String) {
        try {
            users.document(uid).update("lastSeen", FieldValue.serverTimestamp()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not recorded (setting off, or no profile yet). Nothing to show the user.
        }
    }

    /**
     * Turns my "show last seen" setting on or off. Turning it off also removes the stored time
     * in the same write, so nobody can read it afterwards.
     */
    suspend fun setShowLastSeen(uid: String, show: Boolean) {
        val data = if (show) {
            mapOf<String, Any>("showLastSeen" to true)
        } else {
            mapOf<String, Any>("showLastSeen" to false, "lastSeen" to FieldValue.delete())
        }
        users.document(uid).update(data).await()
    }

    /** Live last-seen state of one user. Missing setting counts as visible. */
    fun observeLastSeen(uid: String): Flow<PeerPresence> = callbackFlow {
        val registration: ListenerRegistration = users.document(uid)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    // Presence is extra information: on error, show nothing instead of failing the chat.
                    trySend(PeerPresence(lastSeenMs = null, showLastSeen = false, known = false))
                    return@addSnapshotListener
                }
                val seen = snap?.getTimestamp("lastSeen")?.toDate()?.time
                val show = snap?.getBoolean("showLastSeen") ?: true
                trySend(PeerPresence(lastSeenMs = seen, showLastSeen = show))
            }
        awaitClose { registration.remove() }
    }

    private fun toProfile(snap: DocumentSnapshot): UserProfile = UserProfile(
        uid = snap.id,
        fullName = snap.getString("fullName").orEmpty(),
        username = snap.getString("username").orEmpty(),
        bio = snap.getString("bio").orEmpty(),
        photoUrl = snap.getString("photoUrl"),
    )

    private companion object {
        const val SEARCH_LIMIT = 20L
    }
}
