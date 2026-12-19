package com.chatnova.app.util

import com.chatnova.app.data.PeerPresence

/** The one line under a chat title: "online", "last seen at 3:05 PM", or nothing. */
object Presence {
    /** "Online" is shown only when the stored last-seen time is this recent. */
    const val ONLINE_WINDOW_MS = 2L * 60L * 1000L

    /** Null when the setting is off or no time is stored, so nothing is shown. */
    fun line(presence: PeerPresence?, nowMs: Long = System.currentTimeMillis()): String? {
        if (presence == null || !presence.showLastSeen) return null
        val seen = presence.lastSeenMs ?: return null
        if (nowMs - seen <= ONLINE_WINDOW_MS) return "online"
        return "last seen at ${TimeFormat.clock(seen)}"
    }
}
