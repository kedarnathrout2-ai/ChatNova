package com.chatnova.app.ui.chat

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Pure chat rules used by the screen and by the unit tests.
 * Nothing here touches Android or Firebase. The same limits are enforced in firestore.rules.
 */

/** Edit is allowed only for my plain text message, within 15 minutes of sending. */
object EditRules {
    const val WINDOW_MS: Long = 15L * 60L * 1000L

    fun canEdit(
        isMine: Boolean,
        isPlainText: Boolean,
        deletedForAll: Boolean,
        createdAtMs: Long?,
        nowMs: Long,
    ): Boolean {
        if (!isMine || !isPlainText || deletedForAll || createdAtMs == null) return false
        return nowMs < createdAtMs + WINDOW_MS
    }

    /** Text the edit box may hold: not blank and not longer than the message limit. */
    fun validEditText(text: String, maxLength: Int): Boolean {
        val t = text.trim()
        return t.isNotEmpty() && t.length <= maxLength
    }
}

/** Checks a scheduled message before it is saved. Limits match the scheduled rule in firestore.rules. */
object ScheduleRules {
    const val MIN_LEAD_MS: Long = 60L * 1000L
    const val MAX_AHEAD_MS: Long = 30L * 24L * 60L * 60L * 1000L

    /** Returns null when valid, otherwise a short message for the user. */
    fun validate(text: String, sendAtMs: Long, nowMs: Long, maxLength: Int): String? {
        val t = text.trim()
        if (t.isEmpty()) return "The message is empty. Type something."
        if (t.length > maxLength) return "The message is too long. Keep it to $maxLength characters."
        if (sendAtMs <= nowMs + MIN_LEAD_MS) return "Choose a time at least 1 minute from now."
        if (sendAtMs >= nowMs + MAX_AHEAD_MS) return "The time cannot be more than 30 days ahead."
        return null
    }
}

/** Reactions: one per member per message, from a fixed set. Tapping the same one again removes it. */
object ReactionRules {
    val ALLOWED: List<String> = listOf("like", "love", "laugh", "wow", "sad")

    fun isAllowed(key: String): Boolean = key in ALLOWED

    /** Short text labels (no emoji). */
    fun label(key: String): String = when (key) {
        "like" -> "Like"
        "love" -> "Love"
        "laugh" -> "Haha"
        "wow" -> "Wow"
        "sad" -> "Sad"
        else -> ""
    }

    /** The value after a tap: the same reaction clears it, a different one replaces it. */
    fun toggle(current: String?, picked: String): String? = if (current == picked) null else picked
}

/** Turns the model's answer into up to three short reply lines. */
object SmartReplyParser {
    const val MAX_REPLIES = 3
    const val MAX_CHARS = 80

    private val leadingMarker = Regex("^([-*•]|\\d+[.)])\\s*")

    fun parse(raw: String): List<String> = raw.lines()
        .map { line ->
            line.trim()
                .replace(leadingMarker, "")
                .trim()
                .trim('"', '\'', '“', '”')
                .trim()
        }
        .filter { it.isNotEmpty() }
        .map { if (it.length > MAX_CHARS) it.take(MAX_CHARS).trimEnd() else it }
        .distinct()
        .take(MAX_REPLIES)
}

/** One line of an exported chat. Built from the messages already loaded on the screen. */
data class ExportItem(
    val sentAtMs: Long?,
    val sender: String,
    val text: String,
    val edited: Boolean,
    val deleted: Boolean,
    /** Shown instead of the text for files and shared items, for example "Photo" or "Location". */
    val kindLabel: String?,
)

object ChatExport {
    private val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)

    /** Plain text, one message per line: [time] sender: text. */
    fun toText(items: List<ExportItem>): String = buildString {
        for (item in items) {
            val time = item.sentAtMs?.let { synchronized(stamp) { stamp.format(Date(it)) } } ?: "--"
            val body = when {
                item.deleted -> "(message deleted)"
                item.kindLabel != null && item.text.isEmpty() -> "[${item.kindLabel}]"
                else -> item.text
            } + if (item.edited && !item.deleted) " (edited)" else ""
            append('[').append(time).append("] ").append(item.sender).append(": ").append(body).append('\n')
        }
    }

    /** JSON array of the same items. Strings are escaped by hand, so no JSON library is needed. */
    fun toJson(items: List<ExportItem>): String = buildString {
        append('[')
        items.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"sentAtMs\":").append(item.sentAtMs?.toString() ?: "null")
            append(",\"sender\":\"").append(escapeJson(item.sender)).append('"')
            append(",\"text\":\"").append(escapeJson(if (item.deleted) "" else item.text)).append('"')
            append(",\"kind\":").append(item.kindLabel?.let { "\"${escapeJson(it)}\"" } ?: "null")
            append(",\"edited\":").append(item.edited)
            append(",\"deleted\":").append(item.deleted)
            append('}')
        }
        append(']')
    }

    fun escapeJson(s: String): String {
        val out = StringBuilder(s.length + 8)
        for (c in s) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (c < ' ') out.append(String.format(Locale.US, "\\u%04x", c.code)) else out.append(c)
            }
        }
        return out.toString()
    }
}

/** Wallpapers are built-in only: a solid colour or gradient per key. The key is what gets saved. */
data class Wallpaper(val key: String, val label: String, val colors: List<Long>)

object Wallpapers {
    val ALL: List<Wallpaper> = listOf(
        Wallpaper("default", "Default", listOf(0xFFF6F1E7, 0xFFF6F1E7)),
        Wallpaper("rose", "Rose", listOf(0xFFFBE4E4, 0xFFF3C1C1)),
        Wallpaper("sunset", "Sunset", listOf(0xFFFFF3C4, 0xFFF2A3A3)),
        Wallpaper("ocean", "Ocean", listOf(0xFFE3F2FD, 0xFFB3D7F2)),
        Wallpaper("sand", "Sand", listOf(0xFFFFF8E1, 0xFFE8D8B0)),
        Wallpaper("mint", "Mint", listOf(0xFFE8F8EF, 0xFFBFE8D2)),
        Wallpaper("night", "Night", listOf(0xFF2B2B2B, 0xFF121212)),
    )

    fun byKey(key: String): Wallpaper = ALL.firstOrNull { it.key == key } ?: ALL.first()
}
