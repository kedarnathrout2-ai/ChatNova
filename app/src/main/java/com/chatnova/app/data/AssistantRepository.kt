package com.chatnova.app.data

import android.content.Context
import android.net.Uri
import com.chatnova.app.util.ImageUtils
import com.chatnova.app.util.MediaLimits
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/** A message for the user to read. Text is shown as is, a photo is loaded from storage. */
data class AssistantMessage(
    val id: String,
    val role: String,
    val kind: String,
    val text: String,
    val storagePath: String?,
    val createdAtMillis: Long,
)

/** Errors the app wrote itself. Their text is safe to show. */
class AssistantException(message: String) : Exception(message)

/**
 * AI assistant data access.
 * - Chat history: assistant_chats/{uid}/messages. The app writes only the user's messages.
 *   The server writes the assistant's replies and edited photos (the app cannot write them).
 * - Answers and photo edits come from the askAssistant and editPhoto Cloud Functions.
 * The app never talks to the AI provider and never holds an API key.
 */
class AssistantRepository(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions,
    private val storage: FirebaseStorage,
    private val media: MediaRepository,
) {
    private fun messages(uid: String) =
        db.collection("assistant_chats").document(uid).collection("messages")

    /** Live list of the latest 200 messages, oldest first. */
    fun observeMessages(uid: String): Flow<List<AssistantMessage>> = callbackFlow {
        val registration = messages(uid)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(200)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(snapshot.documents.map { it.toAssistantMessage() })
                }
            }
        awaitClose { registration.remove() }
    }

    private suspend fun addUserText(uid: String, text: String) {
        messages(uid).add(
            mapOf(
                "role" to "user",
                "kind" to "text",
                "text" to text,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Saves the user's question, then asks the server for an answer. The answer appears by itself through observeMessages. */
    suspend fun ask(uid: String, text: String, history: List<Pair<String, String>>) {
        addUserText(uid, text)
        val payload = hashMapOf<String, Any>(
            "text" to text,
            "history" to history.map { (role, content) -> hashMapOf("role" to role, "text" to content) },
        )
        functions.getHttpsCallable("askAssistant").call(payload).await()
    }

    /**
     * Uploads the photo to the member's own folder, saves the request in the chat,
     * then asks the server to edit it. The member must confirm consent before this is called.
     */
    suspend fun editPhoto(context: Context, uri: Uri, uid: String, instruction: String) {
        val bytes = withContext(Dispatchers.IO) {
            ImageUtils.compressForProfile(context, uri, maxSide = 2048, quality = 90)
        } ?: throw AssistantException("Could not open the photo. Choose another photo.")
        if (bytes.size.toLong() > MediaLimits.IMAGE_MAX_BYTES) {
            throw AssistantException("The photo is too large. Choose a smaller photo.")
        }
        val path = "assistant_media/$uid/${UUID.randomUUID()}/source.jpg"
        media.uploadBytes(path, bytes, "image/jpeg")
        addUserText(uid, "Photo edit: $instruction")
        functions.getHttpsCallable("editPhoto")
            .call(hashMapOf("storagePath" to path, "instruction" to instruction, "consent" to true))
            .await()
    }

    /**
     * Caption ideas or a clearer rewrite of a message, from the askAssistant function in "caption" or "write" mode.
     * Nothing is saved to the assistant chat. The server returns the text; it is never made up on the phone.
     */
    suspend fun writingHelp(mode: String, text: String): String {
        val result = functions.getHttpsCallable("askAssistant")
            .call(hashMapOf<String, Any>("text" to text, "mode" to mode))
            .await()
        return (result.getData() as? Map<*, *>)?.get("reply") as? String
            ?: throw AssistantException("No answer from the AI. Try again.")
    }

    /**
     * Translates a chat message ("translate", with [targetLanguage]) or suggests three short replies ("smartReply").
     * Uses the chatHelp function. Nothing is saved. Throws AssistantException-style errors through [assistantError].
     */
    suspend fun chatHelp(mode: String, text: String, targetLanguage: String? = null): String {
        val payload = hashMapOf<String, Any>("mode" to mode, "text" to text)
        if (!targetLanguage.isNullOrBlank()) payload["targetLanguage"] = targetLanguage
        val result = functions.getHttpsCallable("chatHelp").call(payload).await()
        val out = (result.getData() as? Map<*, *>)?.get("text") as? String
            ?: throw AssistantException("No answer from the AI. Try again.")
        return out
    }

    /** Download link for a photo the member owns (edited photos are saved under their own folder). */
    suspend fun imageUrl(storagePath: String): String =
        storage.reference.child(storagePath).downloadUrl.await().toString()

    private fun DocumentSnapshot.toAssistantMessage(): AssistantMessage = AssistantMessage(
        id = id,
        role = getString("role").orEmpty(),
        kind = getString("kind") ?: "text",
        text = getString("text").orEmpty(),
        storagePath = getString("storagePath"),
        createdAtMillis = getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
    )
}

/** Turns an error from the assistant into a short English line. Never shows raw server text. */
fun assistantError(e: Throwable): String {
    if (e is CancellationException) throw e
    if (e is AssistantException) return e.message.orEmpty()
    if (e is FirebaseFunctionsException) {
        return when (e.code) {
            FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                "The AI is not set up yet. The app owner needs to add the AI key."
            FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ->
                if (e.message?.contains("Daily limit") == true) {
                    "Today's limit has been reached. Try again tomorrow."
                } else {
                    "The AI is busy right now. Try again in a minute."
                }
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Please sign in first."
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> "You do not have permission to do this."
            FirebaseFunctionsException.Code.NOT_FOUND -> "Photo not found. Upload it again."
            FirebaseFunctionsException.Code.INVALID_ARGUMENT -> "This request is not valid. Check the text or photo."
            FirebaseFunctionsException.Code.UNAVAILABLE -> "The AI could not answer right now. Try again."
            else -> "The AI could not answer right now. Try again."
        }
    }
    return friendlyError(e)
}
