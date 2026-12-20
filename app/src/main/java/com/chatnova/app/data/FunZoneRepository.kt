package com.chatnova.app.data

import com.chatnova.app.util.FunStats
import com.chatnova.app.util.FunZoneLogic
import com.chatnova.app.util.RankedEntry
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** What happened when a finished round was saved. */
sealed interface RoundResult {
    data class Saved(val stats: FunStats, val points: Int, val weekPoints: Long) : RoundResult
    data object AlreadyPlayed : RoundResult
    data class Failed(val message: String) : RoundResult
}

/**
 * Fun Zone scores. Collections: daily_plays (one per game per day, create only),
 * fun_progress (totals per member), weekly_scores (leaderboard rows, id "<weekKey>_<uid>").
 * Points are reported by the app, so they are not checked against the games on the server.
 */
class FunZoneRepository(private val db: FirebaseFirestore) {
    private val dailyPlays = db.collection("daily_plays")
    private val progress = db.collection("fun_progress")
    private val weekly = db.collection("weekly_scores")

    /** True when this member has already scored this game today. */
    suspend fun alreadyPlayed(uid: String, gameId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val id = playId(uid, gameId, nowMs)
        return dailyPlays.document(id).get().await().exists()
    }

    /** Saves one finished round: the daily play, the totals and this week's points, in one transaction. */
    suspend fun recordRound(
        uid: String,
        gameId: String,
        correct: Int,
        total: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): RoundResult {
        if (total < 1 || total > MAX_TOTAL || correct < 0 || correct > total) {
            return RoundResult.Failed("Could not check the score. Play the game again.")
        }
        val today = FunZoneLogic.dayNumber(nowMs)
        val week = FunZoneLogic.weekKey(nowMs)
        val points = FunZoneLogic.roundPoints(correct, total)
        val playRef = dailyPlays.document(playId(uid, gameId, nowMs))
        val progressRef = progress.document(uid)
        val weekRef = weekly.document("${week}_$uid")
        return try {
            db.runTransaction<RoundResult> { tx ->
                // All reads come before any write, as transactions require.
                if (tx.get(playRef).exists()) return@runTransaction RoundResult.AlreadyPlayed
                val progressSnap = tx.get(progressRef)
                val weekSnap = tx.get(weekRef)
                val current = if (progressSnap.exists()) statsFrom(progressSnap) else FunStats()
                val next = FunZoneLogic.applyRound(current, correct, total, today)
                val weekTotal = (weekSnap.getLong("points") ?: 0L) + points

                tx.set(
                    playRef,
                    mapOf(
                        "uid" to uid,
                        "gameId" to gameId,
                        "dayKey" to FunZoneLogic.dayKey(nowMs),
                        "points" to points,
                        "correct" to correct,
                        "total" to total,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(progressRef, progressMap(next))
                tx.set(
                    weekRef,
                    mapOf(
                        "uid" to uid,
                        "weekKey" to week,
                        "points" to weekTotal,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                RoundResult.Saved(next, points, weekTotal)
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RoundResult.Failed(friendlyError(e))
        }
    }

    /** My totals, streak and badges source. A new member has zeros. */
    suspend fun myStats(uid: String): FunStats {
        val snap = progress.document(uid).get().await()
        return if (snap.exists()) statsFrom(snap) else FunStats()
    }

    /** Top members for this week, from real saved scores. Names are looked up by the screen. */
    suspend fun weeklyLeaderboard(nowMs: Long = System.currentTimeMillis(), limit: Long = LEADERBOARD_LIMIT): List<RankedEntry> {
        val snap = weekly
            .whereEqualTo("weekKey", FunZoneLogic.weekKey(nowMs))
            .orderBy("points", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
        val pairs = snap.documents.mapNotNull { doc ->
            val uid = doc.getString("uid") ?: return@mapNotNull null
            uid to (doc.getLong("points") ?: 0L)
        }
        return FunZoneLogic.rank(pairs)
    }

    private fun playId(uid: String, gameId: String, nowMs: Long): String =
        "${uid}_${FunZoneLogic.dayKey(nowMs)}_$gameId"

    private fun statsFrom(snap: DocumentSnapshot): FunStats = FunStats(
        totalPoints = snap.getLong("totalPoints") ?: 0L,
        totalCorrect = (snap.getLong("totalCorrect") ?: 0L).toInt(),
        gamesPlayed = (snap.getLong("gamesPlayed") ?: 0L).toInt(),
        perfectRounds = (snap.getLong("perfectRounds") ?: 0L).toInt(),
        streak = (snap.getLong("streak") ?: 0L).toInt(),
        bestStreak = (snap.getLong("bestStreak") ?: 0L).toInt(),
        lastPlayDay = snap.getLong("lastPlayDay"),
    )

    private fun progressMap(s: FunStats): Map<String, Any> {
        val map = hashMapOf<String, Any>(
            "totalPoints" to s.totalPoints,
            "totalCorrect" to s.totalCorrect,
            "gamesPlayed" to s.gamesPlayed,
            "perfectRounds" to s.perfectRounds,
            "streak" to s.streak,
            "bestStreak" to s.bestStreak,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        s.lastPlayDay?.let { map["lastPlayDay"] = it }
        return map
    }

    companion object {
        const val MAX_TOTAL = 50
        const val LEADERBOARD_LIMIT = 50L
    }
}
