package com.chatnova.app.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRulesTest {

    private val now = 1_800_000_000_000L
    private val minute = 60L * 1000L

    // Edit window

    @Test
    fun editAllowedInsideFifteenMinutes() {
        assertTrue(EditRules.canEdit(true, true, false, now - 14 * minute, now))
    }

    @Test
    fun editNotAllowedAtExactlyFifteenMinutes() {
        assertFalse(EditRules.canEdit(true, true, false, now - 15 * minute, now))
    }

    @Test
    fun editNotAllowedAfterWindow() {
        assertFalse(EditRules.canEdit(true, true, false, now - 16 * minute, now))
    }

    @Test
    fun editNotAllowedForOthersMediaOrDeleted() {
        assertFalse(EditRules.canEdit(false, true, false, now, now))
        assertFalse(EditRules.canEdit(true, false, false, now, now))
        assertFalse(EditRules.canEdit(true, true, true, now, now))
    }

    @Test
    fun editNotAllowedWithoutSendTime() {
        assertFalse(EditRules.canEdit(true, true, false, null, now))
    }

    @Test
    fun editTextMustBeNonBlankAndWithinLimit() {
        assertFalse(EditRules.validEditText("   ", 4000))
        assertTrue(EditRules.validEditText("hello", 4000))
        assertFalse(EditRules.validEditText("abcd", 3))
    }

    // Scheduling

    @Test
    fun scheduleRejectsBlankText() {
        assertEquals("The message is empty. Type something.", ScheduleRules.validate("  ", now + 10 * minute, now, 4000))
    }

    @Test
    fun scheduleRejectsTooLongText() {
        assertTrue(ScheduleRules.validate("x".repeat(4001), now + 10 * minute, now, 4000) != null)
    }

    @Test
    fun scheduleRejectsTimeLessThanOneMinuteAhead() {
        assertTrue(ScheduleRules.validate("hi", now + 30_000L, now, 4000) != null)
        assertTrue(ScheduleRules.validate("hi", now + ScheduleRules.MIN_LEAD_MS, now, 4000) != null)
    }

    @Test
    fun scheduleAcceptsTwoMinutesAhead() {
        assertNull(ScheduleRules.validate("hi", now + 2 * minute, now, 4000))
    }

    @Test
    fun scheduleRejectsMoreThanThirtyDaysAhead() {
        assertTrue(ScheduleRules.validate("hi", now + ScheduleRules.MAX_AHEAD_MS, now, 4000) != null)
    }

    @Test
    fun scheduleAcceptsTwentyNineDaysAhead() {
        assertNull(ScheduleRules.validate("hi", now + 29L * 24 * 60 * minute, now, 4000))
    }

    // Reactions

    @Test
    fun reactionTogglesOnAndOff() {
        assertEquals("like", ReactionRules.toggle(null, "like"))
        assertNull(ReactionRules.toggle("like", "like"))
    }

    @Test
    fun reactionReplacesADifferentOne() {
        assertEquals("love", ReactionRules.toggle("like", "love"))
    }

    @Test
    fun onlyFixedReactionsAreAllowed() {
        assertTrue(ReactionRules.isAllowed("sad"))
        assertFalse(ReactionRules.isAllowed("angry"))
    }

    // Smart reply parsing

    @Test
    fun smartReplyStripsBulletsNumbersAndQuotes() {
        val raw = "1. Sure, sounds good\n- \"See you then\"\n* Thanks!"
        assertEquals(listOf("Sure, sounds good", "See you then", "Thanks!"), SmartReplyParser.parse(raw))
    }

    @Test
    fun smartReplySkipsBlankLinesDuplicatesAndExtras() {
        val raw = "Yes\n\nYes\nNo\nMaybe\nLater"
        assertEquals(listOf("Yes", "No", "Maybe"), SmartReplyParser.parse(raw))
    }

    @Test
    fun smartReplyCutsLongLines() {
        val long = "a".repeat(200)
        val parsed = SmartReplyParser.parse(long)
        assertEquals(1, parsed.size)
        assertEquals(SmartReplyParser.MAX_CHARS, parsed[0].length)
    }

    @Test
    fun smartReplyEmptyAnswerGivesNothing() {
        assertTrue(SmartReplyParser.parse("   \n  ").isEmpty())
    }

    // Export

    @Test
    fun exportTextMarksDeletedEditedAndMedia() {
        val items = listOf(
            ExportItem(null, "Me", "hello", edited = true, deleted = false, kindLabel = null),
            ExportItem(null, "Them", "", edited = false, deleted = true, kindLabel = null),
            ExportItem(null, "Me", "", edited = false, deleted = false, kindLabel = "Photo"),
        )
        val text = ChatExport.toText(items)
        assertTrue(text.contains("Me: hello (edited)"))
        assertTrue(text.contains("Them: (message deleted)"))
        assertTrue(text.contains("Me: [Photo]"))
    }

    @Test
    fun exportJsonEscapesQuotesAndNewlines() {
        val items = listOf(ExportItem(1234L, "Me", "say \"hi\"\nnow \\ ok", false, false, null))
        val json = ChatExport.toJson(items)
        assertEquals(
            "[{\"sentAtMs\":1234,\"sender\":\"Me\",\"text\":\"say \\\"hi\\\"\\nnow \\\\ ok\",\"kind\":null,\"edited\":false,\"deleted\":false}]",
            json,
        )
    }

    @Test
    fun exportJsonHidesTextOfDeletedMessage() {
        val json = ChatExport.toJson(listOf(ExportItem(null, "Them", "secret", false, true, null)))
        assertFalse(json.contains("secret"))
    }

    @Test
    fun wallpaperFallsBackToDefault() {
        assertEquals("default", Wallpapers.byKey("unknown-key").key)
        assertEquals("rose", Wallpapers.byKey("rose").key)
    }
}
