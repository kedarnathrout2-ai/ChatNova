package com.chatnova.app.data

/**
 * Pure story rules: expiry, who may see a story, and the coloured ring.
 * Expiry is checked on read by comparing timestamps. A scheduled Cloud Function
 * deletes expired stories later (see functions/index.js), but the app never shows an expired one.
 */
object StoryRules {
    const val TTL_MS = 24L * 60L * 60L * 1000L
    const val MAX_TEXT = 500

    enum class Visibility {
        /** Any signed-in user may open the story. */
        EVERYONE,

        /** Only friends of the owner may open it. */
        FRIENDS;

        companion object {
            /** Unknown or missing values are treated as the stricter option. */
            fun fromRaw(raw: String?): Visibility = if (raw == "everyone") EVERYONE else FRIENDS
        }
    }

    enum class Ring { NONE, UNSEEN, SEEN }

    fun expiresAtMs(createdAtMs: Long): Long = createdAtMs + TTL_MS

    /** A story is shown only before its expiry and only when the owner has not removed it. */
    fun isActive(expiresAtMs: Long?, removed: Boolean, nowMs: Long): Boolean =
        expiresAtMs != null && !removed && nowMs < expiresAtMs

    fun canView(visibility: Visibility, ownerUid: String, viewerUid: String, viewerIsFriend: Boolean): Boolean =
        viewerUid == ownerUid || visibility == Visibility.EVERYONE || viewerIsFriend

    /** Replies are chat messages, so they need a friendship as well. */
    fun canReply(ownerUid: String, viewerUid: String, viewerIsFriend: Boolean): Boolean =
        viewerUid != ownerUid && viewerIsFriend

    /** Ring around an owner's avatar: none if no active stories, unseen if any story is not yet viewed. */
    fun ring(activeStoryIds: List<String>, seenStoryIds: Set<String>): Ring = when {
        activeStoryIds.isEmpty() -> Ring.NONE
        activeStoryIds.all { it in seenStoryIds } -> Ring.SEEN
        else -> Ring.UNSEEN
    }

    /** Returns an error line, or null when the text may be posted. Used for text stories and captions. */
    fun checkText(text: String, required: Boolean): String? {
        val trimmed = text.trim()
        if (required && trimmed.isEmpty()) return "Kuch likhiye, phir post karein."
        if (trimmed.length > MAX_TEXT) return "Text $MAX_TEXT akshar tak ho sakta hai."
        return null
    }
}
