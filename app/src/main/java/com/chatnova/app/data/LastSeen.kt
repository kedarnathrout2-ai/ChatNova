package com.chatnova.app.data

/** What one person's profile says about when they were last in the app. */
data class PeerPresence(
    /** Null when nothing is stored (never opened, or the setting is off). */
    val lastSeenMs: Long?,
    /** False when that person has turned "last seen" off. Then the time is never shown. */
    val showLastSeen: Boolean,
    /** False when the stored value could not be read. Then nothing is shown and the setting is not changed. */
    val known: Boolean = true,
)

/**
 * Writes my own last-seen time at most once every [MIN_INTERVAL_MS].
 * Used when the app opens and when it goes to the background.
 * A write that falls inside the window is skipped, so the stored time can be up to two minutes old.
 */
object LastSeenWriter {
    const val MIN_INTERVAL_MS = 2L * 60L * 1000L

    @Volatile
    private var lastWriteMs: Long = 0L

    suspend fun touch(users: UserRepository, uid: String, nowMs: Long = System.currentTimeMillis()) {
        synchronized(this) {
            if (nowMs - lastWriteMs < MIN_INTERVAL_MS) return
            lastWriteMs = nowMs
        }
        users.touchLastSeen(uid)
    }
}
