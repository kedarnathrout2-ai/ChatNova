package com.chatnova.app.data

import android.net.Uri
import com.chatnova.app.util.MediaKind
import com.chatnova.app.util.MediaLimits
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await

/** A file the user chose or recorded, ready to upload. Size and type are checked before this exists. */
data class Attachment(
    val kind: MediaKind,
    val uri: Uri,
    val name: String,
    val contentType: String,
    val sizeBytes: Long,
    val durationMs: Long?,
    /** JPEG thumbnail for images and videos. Null for voice notes and documents. */
    val thumb: ByteArray?,
)

/**
 * Uploads chat attachments to Firebase Storage, then writes the message that points at them.
 * The file goes up first, so a message never points at a missing file.
 * Storage rules allow the upload only under the sender's own uid, and only for members of the chat.
 */
class MediaRepository(
    private val storage: FirebaseStorage,
    private val chats: ChatRepository,
) {
    data class Uploaded(val storagePath: String, val downloadUrl: String)

    /** Uploads one file and reports progress from 0 to 100. Throws on failure (StorageException and friends). */
    suspend fun uploadFile(
        path: String,
        uri: Uri,
        contentType: String,
        onProgress: (Int) -> Unit,
    ): Uploaded {
        val ref = storage.reference.child(path)
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        ref.putFile(uri, metadata)
            .addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0) onProgress(((snap.bytesTransferred * 100) / total).toInt().coerceIn(0, 100))
            }
            .await()
        return Uploaded(path, ref.downloadUrl.await().toString())
    }

    /** Uploads bytes (thumbnails, group pictures). Storage rules decide who may write to [path]. */
    suspend fun uploadBytes(path: String, bytes: ByteArray, contentType: String): Uploaded {
        val ref = storage.reference.child(path)
        ref.putBytes(bytes, StorageMetadata.Builder().setContentType(contentType).build()).await()
        return Uploaded(path, ref.downloadUrl.await().toString())
    }

    /**
     * Sends one attachment: re-checks the limits, uploads the file (and thumbnail),
     * then writes the chat message. Progress covers the main file only.
     */
    suspend fun sendAttachment(
        chatId: String,
        myUid: String,
        peerUid: String,
        attachment: Attachment,
        onProgress: (Int) -> Unit,
    ) {
        MediaLimits.checkSize(attachment.kind, attachment.sizeBytes)?.let {
            throw IllegalArgumentException("attachment rejected: $it")
        }
        val messageId = chats.newMessageId(chatId)
        val name = MediaLimits.safeFileName(attachment.name)
        val main = uploadFile(
            path = MediaLimits.chatMediaPath(chatId, myUid, messageId, name),
            uri = attachment.uri,
            contentType = attachment.contentType,
            onProgress = onProgress,
        )
        val thumbUrl = attachment.thumb?.let { bytes ->
            uploadBytes(
                path = MediaLimits.chatThumbPath(chatId, myUid, messageId),
                bytes = bytes,
                contentType = MediaLimits.THUMB_CONTENT_TYPE,
            ).downloadUrl
        }
        val fields = buildMap<String, Any> {
            put("kind", attachment.kind.name.lowercase())
            put("mediaUrl", main.downloadUrl)
            put("storagePath", main.storagePath)
            put("mediaName", name)
            put("mediaSize", attachment.sizeBytes)
            put("mediaType", attachment.contentType)
            thumbUrl?.let { put("thumbUrl", it) }
            attachment.durationMs?.let { put("durationMs", it) }
        }
        chats.sendMedia(
            chatId = chatId,
            myUid = myUid,
            peerUid = peerUid,
            messageId = messageId,
            fields = fields,
            preview = MediaLimits.previewLabel(attachment.kind),
        )
    }
}
