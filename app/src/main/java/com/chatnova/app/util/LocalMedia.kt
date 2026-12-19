package com.chatnova.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File

/** Name, MIME type and size of a picked file, read from the content provider. */
data class LocalFileInfo(val name: String, val mime: String?, val sizeBytes: Long?)

/** Helpers that read picked files and make thumbnails. Everything runs on the caller's thread: call from Dispatchers.IO. */
object LocalMedia {

    fun info(context: Context, uri: Uri): LocalFileInfo {
        val resolver = context.contentResolver
        var name: String? = null
        var size: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
        return LocalFileInfo(
            name = MediaLimits.safeFileName(name),
            mime = resolver.getType(uri),
            sizeBytes = size,
        )
    }

    /** JPEG thumbnail of a picked image, longest side at most THUMB_MAX_SIDE. Null if it cannot be decoded. */
    fun imageThumb(context: Context, uri: Uri): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight)
        val decode = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decode)
        } ?: return null
        return scaledJpeg(bitmap)
    }

    /** JPEG of the first second of a video, and its length. */
    fun videoThumbAndDuration(context: Context, uri: Uri): Pair<ByteArray?, Long?> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            Pair(frame?.let { scaledJpeg(it) }, duration)
        } catch (e: RuntimeException) {
            Pair(null, null)
        } finally {
            retriever.release()
        }
    }

    private fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= MediaLimits.THUMB_MAX_SIDE && h / 2 >= MediaLimits.THUMB_MAX_SIDE) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    private fun scaledJpeg(source: Bitmap): ByteArray {
        val max = MediaLimits.THUMB_MAX_SIDE
        val scale = minOf(1f, max.toFloat() / maxOf(source.width, source.height).toFloat())
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            source
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return out.toByteArray()
    }
}

/**
 * Records a voice note to an AAC file in the app cache. Stops by itself at VOICE_MAX_MS.
 * Needs the RECORD_AUDIO permission, which the caller asks for first.
 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    /** Starts recording. Returns false if the microphone could not be opened. */
    fun start(onLimitReached: () -> Unit): Boolean {
        val target = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(64_000)
            rec.setAudioSamplingRate(44_100)
            rec.setMaxDuration(MediaLimits.VOICE_MAX_MS.toInt())
            rec.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimitReached()
            }
            rec.setOutputFile(target.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            file = target
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            runCatching { rec.release() }
            target.delete()
            false
        }
    }

    /** Stops and returns the clip, or null when nothing usable was recorded. */
    fun stop(): VoiceClip? {
        val rec = recorder ?: return null
        val target = file
        val elapsed = System.currentTimeMillis() - startedAt
        recorder = null
        file = null
        val ok = try {
            rec.stop()
            true
        } catch (e: RuntimeException) {
            false
        } finally {
            rec.release()
        }
        if (!ok || target == null || !target.exists() || target.length() == 0L) {
            target?.delete()
            return null
        }
        return VoiceClip(target, elapsed.coerceAtMost(MediaLimits.VOICE_MAX_MS))
    }

    /** Stops and throws the recording away. */
    fun cancel() {
        val rec = recorder
        val target = file
        recorder = null
        file = null
        if (rec != null) {
            runCatching { rec.stop() }
            rec.release()
        }
        target?.delete()
    }

    data class VoiceClip(val file: File, val durationMs: Long)
}
