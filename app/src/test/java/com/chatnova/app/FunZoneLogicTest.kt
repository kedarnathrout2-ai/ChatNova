package com.chatnova.app

import com.chatnova.app.util.FunStats
import com.chatnova.app.util.FunZoneLogic
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FunZoneLogicTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun noonUtc(year: Int, month: Int, day: Int): Long =
        GregorianCalendar(utc).apply {
            clear()
            set(year, month - 1, day, 12, 0)
        }.timeInMillis

    @Test
    fun roundPointsGivesBonusForPerfectRound() {
        assertEquals(0, FunZoneLogic.roundPoints(0, 0))
        assertEquals(0, FunZoneLogic.roundPoints(0, 3))
        assertEquals(20, FunZoneLogic.roundPoints(2, 3))
        assertEquals(50, FunZoneLogic.roundPoints(3, 3))
        assertEquals(50, FunZoneLogic.roundPoints(9, 3))
    }

    @Test
    fun levelGoesUpEvery100Points() {
        assertEquals(1, FunZoneLogic.level(0L))
        assertEquals(1, FunZoneLogic.level(99L))
        assertEquals(2, FunZoneLogic.level(100L))
        assertEquals(6, FunZoneLogic.level(550L))
    }

    @Test
    fun weekKeyFollowsIsoWeeks() {
        assertEquals("2026-W01", FunZoneLogic.weekKey(noonUtc(2026, 1, 1), utc))
        assertEquals("2026-W51", FunZoneLogic.weekKey(noonUtc(2026, 12, 20), utc))
        assertEquals("2026-W53", FunZoneLogic.weekKey(noonUtc(2026, 12, 28), utc))
        // 1 Jan 2027 is a Friday and belongs to the last ISO week of 2026.
        assertEquals("2026-W53", FunZoneLogic.weekKey(noonUtc(2027, 1, 1), utc))
    }

    @Test
    fun dayKeyAndDayNumberUseTheGivenZone() {
        assertEquals("2026-12-20", FunZoneLogic.dayKey(noonUtc(2026, 12, 20), utc))
        assertEquals(0L, FunZoneLogic.dayNumber(0L, utc))
        assertEquals(1L, FunZoneLogic.dayNumber(86_400_000L, utc))
        // 23:30 UTC on 1 Jan is still 2 Jan in Kolkata (UTC+5:30).
        val kolkata = TimeZone.getTimeZone("Asia/Kolkata")
        val lateUtc = GregorianCalendar(utc).apply {
            clear()
            set(2026, 0, 1, 23, 30)
        }.timeInMillis
        assertEquals("2026-01-02", FunZoneLogic.dayKey(lateUtc, kolkata))
    }

    @Test
    fun dailyIndexWrapsAndHandlesNegativeDays() {
        assertEquals(0, FunZoneLogic.dailyIndex(0L, 5))
        assertEquals(2, FunZoneLogic.dailyIndex(7L, 5))
        assertEquals(4, FunZoneLogic.dailyIndex(-1L, 5))
        assertEquals(1, FunZoneLogic.dailyIndex(0L, 5, salt = 1L))
    }

    @Test
    fun nextStreakCountsConsecutiveDays() {
        assertEquals(1, FunZoneLogic.nextStreak(0, null, 10L))
        assertEquals(4, FunZoneLogic.nextStreak(3, 9L, 10L))
        assertEquals(1, FunZoneLogic.nextStreak(3, 8L, 10L))
        // Playing again on the same day does not change the streak.
        assertEquals(3, FunZoneLogic.nextStreak(3, 10L, 10L))
    }

    @Test
    fun visibleStreakDropsAfterAMissedDay() {
        val stats = FunStats(streak = 4, lastPlayDay = 10L)
        assertEquals(4, FunZoneLogic.visibleStreak(stats, 11L))
        assertEquals(0, FunZoneLogic.visibleStreak(stats, 12L))
        assertEquals(0, FunZoneLogic.visibleStreak(FunStats(), 12L))
    }

    @Test
    fun applyRoundUpdatesTotalsStreakAndBest() {
        val first = FunZoneLogic.applyRound(FunStats(), correct = 3, total = 3, today = 5L)
        assertEquals(50L, first.totalPoints)
        assertEquals(3, first.totalCorrect)
        assertEquals(1, first.gamesPlayed)
        assertEquals(1, first.perfectRounds)
        assertEquals(1, first.streak)
        assertEquals(5L, first.lastPlayDay)

        val second = FunZoneLogic.applyRound(first, correct = 1, total = 3, today = 6L)
        assertEquals(60L, second.totalPoints)
        assertEquals(2, second.streak)
        assertEquals(2, second.bestStreak)
        assertEquals(1, second.perfectRounds)
    }

    @Test
    fun badgesFollowStats() {
        val stats = FunStats(totalPoints = 120L, totalCorrect = 1, gamesPlayed = 3, bestStreak = 3)
        val ids = FunZoneLogic.earnedBadgeIds(stats)
        assertTrue("first_win" in ids)
        assertTrue("streak_3" in ids)
        assertFalse("streak_7" in ids)
        assertFalse("perfect_round" in ids)
        assertFalse("points_500" in ids)
    }

    @Test
    fun badgeIdsAllExistInBadgeList() {
        val known = FunZoneLogic.BADGES.map { it.id }.toSet()
        val all = FunStats(
            totalPoints = 1000L,
            totalCorrect = 5,
            gamesPlayed = 30,
            perfectRounds = 2,
            bestStreak = 9,
        )
        assertEquals(known, FunZoneLogic.earnedBadgeIds(all))
    }

    @Test
    fun rankGivesTiesTheSameRank() {
        val ranked = FunZoneLogic.rank(listOf("c" to 30L, "b" to 50L, "a" to 50L, "d" to 10L))
        assertEquals(listOf("a", "b", "c", "d"), ranked.map { it.uid })
        assertEquals(listOf(1, 1, 3, 4), ranked.map { it.rank })
    }

    @Test
    fun rankOfEmptyListIsEmpty() {
        assertTrue(FunZoneLogic.rank(emptyList()).isEmpty())
    }
}
