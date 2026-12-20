package com.chatnova.app.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Stats kept per member for the Fun Zone. Points are reported by the app, so they are not server-checked. */
data class FunStats(
    val totalPoints: Long = 0L,
    val totalCorrect: Int = 0,
    val gamesPlayed: Int = 0,
    val perfectRounds: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastPlayDay: Long? = null,
)

data class BadgeDef(val id: String, val title: String, val description: String)

data class RankedEntry(val uid: String, val points: Long, val rank: Int)

object FunZoneLogic {
    const val POINTS_PER_CORRECT = 10
    const val PERFECT_BONUS = 20
    private const val MILLIS_PER_DAY = 86_400_000L

    val BADGES: List<BadgeDef> = listOf(
        BadgeDef("first_win", "First Win", "Get your first correct answer"),
        BadgeDef("streak_3", "On Fire", "Play 3 days in a row"),
        BadgeDef("streak_7", "Unstoppable", "Play 7 days in a row"),
        BadgeDef("perfect_round", "Flawless", "Get every answer right in one round"),
        BadgeDef("points_500", "Point Collector", "Reach 500 points"),
        BadgeDef("games_25", "Quiz Regular", "Finish 25 rounds"),
    )

    /** Points for one round. A perfect round gets a bonus. */
    fun roundPoints(correct: Int, total: Int): Int {
        if (total <= 0 || correct <= 0) return 0
        val safeCorrect = correct.coerceAtMost(total)
        val bonus = if (safeCorrect == total) PERFECT_BONUS else 0
        return safeCorrect * POINTS_PER_CORRECT + bonus
    }

    /** Level goes up every 100 points, starting at level 1. */
    fun level(totalPoints: Long): Int = (totalPoints.coerceAtLeast(0L) / 100L).toInt() + 1

    /** Whole days since the epoch, counted in the given time zone. Used for streaks and daily picks. */
    fun dayNumber(epochMillis: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val local = epochMillis + tz.getOffset(epochMillis)
        return Math.floorDiv(local, MILLIS_PER_DAY)
    }

    /** Calendar date as yyyy-MM-dd in the given zone. Used in document ids. */
    fun dayKey(epochMillis: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = epochMillis }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** ISO week key such as 2026-W51. Weeks start on Monday, and week 1 is the week with the first Thursday. */
    fun weekKey(epochMillis: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(tz).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = epochMillis
        }
        return String.format(Locale.US, "%04d-W%02d", cal.weekYear, cal.get(Calendar.WEEK_OF_YEAR))
    }

    /** Index into a question bank for a given day. Same day gives the same question for everyone. */
    fun dailyIndex(dayNumber: Long, size: Int, salt: Long = 0L): Int {
        require(size > 0) { "Question bank must not be empty" }
        val n = size.toLong()
        return ((((dayNumber + salt) % n) + n) % n).toInt()
    }

    /** New streak after playing today, given the day of the previous play. */
    fun nextStreak(currentStreak: Int, lastPlayDay: Long?, today: Long): Int = when {
        lastPlayDay == null -> 1
        lastPlayDay >= today -> currentStreak.coerceAtLeast(1)
        lastPlayDay == today - 1 -> currentStreak + 1
        else -> 1
    }

    /** Streak as shown to the member: it is lost if the last play was more than one day ago. */
    fun visibleStreak(stats: FunStats, today: Long): Int {
        val last = stats.lastPlayDay ?: return 0
        return if (today - last <= 1L) stats.streak else 0
    }

    /** Stats after one finished round. The caller makes sure a game is only scored once per day. */
    fun applyRound(stats: FunStats, correct: Int, total: Int, today: Long): FunStats {
        val gained = roundPoints(correct, total)
        val newStreak = nextStreak(stats.streak, stats.lastPlayDay, today)
        val safeCorrect = correct.coerceIn(0, total.coerceAtLeast(0))
        val perfect = total > 0 && safeCorrect == total
        return stats.copy(
            totalPoints = stats.totalPoints + gained,
            totalCorrect = stats.totalCorrect + safeCorrect,
            gamesPlayed = stats.gamesPlayed + 1,
            perfectRounds = stats.perfectRounds + if (perfect) 1 else 0,
            streak = newStreak,
            bestStreak = maxOf(stats.bestStreak, newStreak),
            lastPlayDay = today,
        )
    }

    fun earnedBadgeIds(stats: FunStats): Set<String> {
        val ids = mutableSetOf<String>()
        if (stats.totalCorrect >= 1) ids += "first_win"
        if (stats.bestStreak >= 3) ids += "streak_3"
        if (stats.bestStreak >= 7) ids += "streak_7"
        if (stats.perfectRounds >= 1) ids += "perfect_round"
        if (stats.totalPoints >= 500L) ids += "points_500"
        if (stats.gamesPlayed >= 25) ids += "games_25"
        return ids
    }

    /**
     * Ranks by points, highest first. Ties get the same rank (1, 1, 3),
     * and are listed by uid so the order does not change between loads.
     */
    fun rank(entries: List<Pair<String, Long>>): List<RankedEntry> {
        val sorted = entries.sortedWith(
            compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first },
        )
        val out = ArrayList<RankedEntry>(sorted.size)
        var previousPoints: Long? = null
        var currentRank = 0
        sorted.forEachIndexed { index, entry ->
            if (entry.second != previousPoints) {
                currentRank = index + 1
                previousPoints = entry.second
            }
            out += RankedEntry(entry.first, entry.second, currentRank)
        }
        return out
    }
}
