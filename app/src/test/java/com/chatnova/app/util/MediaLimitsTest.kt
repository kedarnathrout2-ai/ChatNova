package com.chatnova.app.util

import com.chatnova.app.util.MediaLimits.MB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLimitsTest {

    @Test
    fun kindForKnownTypes() {
        assertEquals(MediaKind.IMAGE, MediaLimits.kindFor("image/jpeg"))
        assertEquals(MediaKind.IMAGE, MediaLimits.kindFor("IMAGE/PNG"))
        assertEquals(MediaKind.VIDEO, MediaLimits.kindFor("video/mp4; codecs=avc1"))
        assertEquals(MediaKind.FILE, MediaLimits.kindFor("application/pdf"))
        assertEquals(MediaKind.VOICE, MediaLimits.kindFor("audio/mp4"))
    }

    @Test
    fun unknownOrRiskyTypesAreRejected() {
        assertNull(MediaLimits.kindFor(null))
        assertNull(MediaLimits.kindFor("application/x-msdownload"))
        assertNull(MediaLimits.kindFor("text/html"))
        assertNull(MediaLimits.kindFor("image/svg+xml"))
        assertNull(MediaLimits.kindFor("application/javascript"))
    }

    @Test
    fun pickedFilesCannotBecomeVoice() {
        assertEquals(MediaProblem.UNSUPPORTED_TYPE, MediaLimits.checkPicked("audio/mp4", 1000))
        assertNull(MediaLimits.checkPicked("application/pdf", 1000))
    }

    @Test
    fun sizeLimitsPerKind() {
        assertNull(MediaLimits.checkPicked("image/jpeg", MediaLimits.IMAGE_MAX_BYTES))
        assertEquals(MediaProblem.TOO_LARGE, MediaLimits.checkPicked("image/jpeg", MediaLimits.IMAGE_MAX_BYTES + 1))
        assertNull(MediaLimits.checkPicked("video/mp4", 49 * MB))
        assertEquals(MediaProblem.TOO_LARGE, MediaLimits.checkPicked("video/mp4", 51 * MB))
        assertEquals(MediaProblem.TOO_LARGE, MediaLimits.checkPicked("application/pdf", 21 * MB))
        assertEquals(MediaProblem.TOO_LARGE, MediaLimits.checkVoice(11 * MB))
    }

    @Test
    fun emptyAndUnknownSizesAreRejected() {
        assertEquals(MediaProblem.EMPTY, MediaLimits.checkPicked("application/pdf", 0))
        assertEquals(MediaProblem.UNKNOWN_SIZE, MediaLimits.checkPicked("application/pdf", null))
        assertEquals(MediaProblem.UNKNOWN_SIZE, MediaLimits.checkVoice(-1))
    }

    @Test
    fun safeFileNameStripsPathsAndControlChars() {
        assertEquals("passwd.pdf", MediaLimits.safeFileName("../../etc/passwd.pdf"))
        assertEquals("evil.txt", MediaLimits.safeFileName("C:\\temp\\evil.txt"))
        assertEquals("ab.pdf", MediaLimits.safeFileName("a\u0000b.pdf"))
        assertEquals("file", MediaLimits.safeFileName("   "))
        assertEquals("file", MediaLimits.safeFileName(null))
    }

    @Test
    fun safeFileNameCapsLengthAndKeepsExtension() {
        val long = "x".repeat(300) + ".pdf"
        val result = MediaLimits.safeFileName(long)
        assertTrue(result.length <= MediaLimits.MAX_NAME_LENGTH)
        assertTrue(result.endsWith(".pdf"))
    }

    @Test
    fun previewLabelsDoNotShowFileNames() {
        assertEquals("Photo", MediaLimits.previewLabel(MediaKind.IMAGE))
        assertEquals("Voice message", MediaLimits.previewLabel(MediaKind.VOICE))
    }

    @Test
    fun storagePathsKeepSenderAndChat() {
        assertEquals(
            "chat_media/a_b/u1/m1/photo.jpg",
            MediaLimits.chatMediaPath("a_b", "u1", "m1", "photo.jpg"),
        )
        assertEquals("chat_media/a_b/u1/m1/thumb.jpg", MediaLimits.chatThumbPath("a_b", "u1", "m1"))
    }
}
