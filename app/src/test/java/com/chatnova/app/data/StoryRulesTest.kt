package com.chatnova.app.data

import com.chatnova.app.data.StoryRules.Ring
import com.chatnova.app.data.StoryRules.Visibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryRulesTest {

    private val created = 1_000_000_000_000L

    @Test
    fun expiresExactlyTwentyFourHoursLater() {
        assertEquals(created + 24L * 60 * 60 * 1000, StoryRules.expiresAtMs(created))
    }

    @Test
    fun storyIsActiveOnlyBeforeExpiryAndNotRemoved() {
        val expires = StoryRules.expiresAtMs(created)
        assertTrue(StoryRules.isActive(expires, removed = false, nowMs = expires - 1))
        assertFalse(StoryRules.isActive(expires, removed = false, nowMs = expires))
        assertFalse(StoryRules.isActive(expires, removed = false, nowMs = expires + 60_000))
        assertFalse(StoryRules.isActive(expires, removed = true, nowMs = created))
        assertFalse(StoryRules.isActive(null, removed = false, nowMs = created))
    }

    @Test
    fun visibilityDefaultsToFriendsForUnknownValues() {
        assertEquals(Visibility.EVERYONE, Visibility.fromRaw("everyone"))
        assertEquals(Visibility.FRIENDS, Visibility.fromRaw("friends"))
        assertEquals(Visibility.FRIENDS, Visibility.fromRaw(null))
        assertEquals(Visibility.FRIENDS, Visibility.fromRaw("public"))
    }

    @Test
    fun friendsOnlyStoryNeedsFriendship() {
        assertFalse(StoryRules.canView(Visibility.FRIENDS, "owner", "stranger", viewerIsFriend = false))
        assertTrue(StoryRules.canView(Visibility.FRIENDS, "owner", "friend", viewerIsFriend = true))
        assertTrue(StoryRules.canView(Visibility.EVERYONE, "owner", "stranger", viewerIsFriend = false))
        assertTrue(StoryRules.canView(Visibility.FRIENDS, "owner", "owner", viewerIsFriend = false))
    }

    @Test
    fun replyNeedsFriendshipAndIsNotToSelf() {
        assertFalse(StoryRules.canReply("owner", "owner", viewerIsFriend = true))
        assertFalse(StoryRules.canReply("owner", "stranger", viewerIsFriend = false))
        assertTrue(StoryRules.canReply("owner", "friend", viewerIsFriend = true))
    }

    @Test
    fun ringStates() {
        assertEquals(Ring.NONE, StoryRules.ring(emptyList(), emptySet()))
        assertEquals(Ring.UNSEEN, StoryRules.ring(listOf("a", "b"), setOf("a")))
        assertEquals(Ring.SEEN, StoryRules.ring(listOf("a", "b"), setOf("a", "b")))
        assertEquals(Ring.UNSEEN, StoryRules.ring(listOf("a"), emptySet()))
    }

    @Test
    fun textLimits() {
        assertNull(StoryRules.checkText("hello", required = true))
        assertEquals("Kuch likhiye, phir post karein.", StoryRules.checkText("   ", required = true))
        assertNull(StoryRules.checkText("", required = false))
        assertEquals(
            "Text ${StoryRules.MAX_TEXT} akshar tak ho sakta hai.",
            StoryRules.checkText("x".repeat(StoryRules.MAX_TEXT + 1), required = false),
        )
    }
}
