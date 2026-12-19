package com.chatnova.app.util

/** What a chat attachment is. VOICE only comes from the in-app recorder. */
enum class MediaKind { IMAGE, VIDEO, VOICE, FILE }

enum class MediaProblem { UNSUPPORTED_TYPE, UNKNOWN_SIZE, EMPTY, TOO_LARGE }

/**
 * Size and type limits for chat attachments. The same numbers are enforced in
 * storage.rules (content type and an overall size cap), so a file the client
 * accepts is also accepted by the server, and nothing bigger gets through.
 */
object MediaLimits {
    const val MB = 1024L * 1024L

    const val IMAGE_MAX_BYTES = 10 * MB
    const val VIDEO_MAX_BYTES = 50 * MB
    const val VOICE_MAX_BYTES = 10 * MB
    const val FILE_MAX_BYTES = 20 * MB

    /** Voice notes stop recording at this length. */
    const val VOICE_MAX_MS = 5 * 60 * 1000L

    /** Longest side of a generated thumbnail, in pixels. */
    const val THUMB_MAX_SIDE = 320

    const val MAX_NAME_LENGTH = 120
    const val THUMB_CONTENT_TYPE = "image/jpeg"
    const val VOICE_CONTENT_TYPE = "audio/mp4"

    val imageTypes: Set<String> = setOf("image/jpeg", "image/png", "image/webp")
    val videoTypes: Set<String> = setOf("video/mp4", "video/3gpp", "video/webm")
    val voiceTypes: Set<String> = setOf(VOICE_CONTENT_TYPE)
    val fileTypes: Set<String> = setOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "text/plain",
    )

    /** MIME types the file picker may offer. Audio is never picked from outside the app. */
    val pickableTypes: Array<String> =
        (imageTypes + videoTypes + fileTypes).toTypedArray()

    /** Kind for a MIME type, or null when the type is not allowed in chat at all. */
    fun kindFor(mime: String?): MediaKind? {
        val type = mime?.lowercase()?.substringBefore(';')?.trim() ?: return null
        return when (type) {
            in imageTypes -> MediaKind.IMAGE
            in videoTypes -> MediaKind.VIDEO
            in voiceTypes -> MediaKind.VOICE
            in fileTypes -> MediaKind.FILE
            else -> null
        }
    }

    fun maxBytes(kind: MediaKind): Long = when (kind) {
        MediaKind.IMAGE -> IMAGE_MAX_BYTES
        MediaKind.VIDEO -> VIDEO_MAX_BYTES
        MediaKind.VOICE -> VOICE_MAX_BYTES
        MediaKind.FILE -> FILE_MAX_BYTES
    }

    /** Checks a file the user picked. Returns null when it may be sent. */
    fun checkPicked(mime: String?, sizeBytes: Long?): MediaProblem? {
        val kind = kindFor(mime)?.takeIf { it != MediaKind.VOICE } ?: return MediaProblem.UNSUPPORTED_TYPE
        return checkSize(kind, sizeBytes)
    }

    /** Checks a finished voice recording. Returns null when it may be sent. */
    fun checkVoice(sizeBytes: Long?): MediaProblem? = checkSize(MediaKind.VOICE, sizeBytes)

    fun checkSize(kind: MediaKind, sizeBytes: Long?): MediaProblem? {
        if (sizeBytes == null || sizeBytes < 0) return MediaProblem.UNKNOWN_SIZE
        if (sizeBytes == 0L) return MediaProblem.EMPTY
        if (sizeBytes > maxBytes(kind)) return MediaProblem.TOO_LARGE
        return null
    }

    /**
     * Makes a file name safe to store: keeps only the last path part, drops control
     * characters and path separators, and caps the length while keeping the extension.
     */
    fun safeFileName(raw: String?): String {
        val lastPart = raw.orEmpty().substringAfterLast('/').substringAfterLast('\\')
        val cleaned = lastPart
            .filterNot { it.isISOControl() || it == '/' || it == '\\' }
            .trim()
            .trim('.')
            .ifEmpty { "file" }
        if (cleaned.length <= MAX_NAME_LENGTH) return cleaned
        val dot = cleaned.lastIndexOf('.')
        val ext = if (dot > 0 && cleaned.length - dot <= 10) cleaned.substring(dot) else ""
        return cleaned.take(MAX_NAME_LENGTH - ext.length) + ext
    }

    /** Short label used in chat lists and notifications instead of the file itself. */
    fun previewLabel(kind: MediaKind): String = when (kind) {
        MediaKind.IMAGE -> "Photo"
        MediaKind.VIDEO -> "Video"
        MediaKind.VOICE -> "Voice message"
        MediaKind.FILE -> "Document"
    }

    /** Storage path for a chat attachment. The uploader's uid is part of the path, so storage.rules can check the sender. */
    fun chatMediaPath(chatId: String, senderUid: String, messageId: String, fileName: String): String =
        "chat_media/$chatId/$senderUid/$messageId/$fileName"

    fun chatThumbPath(chatId: String, senderUid: String, messageId: String): String =
        "chat_media/$chatId/$senderUid/$messageId/thumb.jpg"
}
