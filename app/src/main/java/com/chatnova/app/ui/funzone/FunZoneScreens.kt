package com.chatnova.app.ui.funzone

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chatnova.app.data.FunZoneRepository
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.RoundResult
import com.chatnova.app.data.friendlyError
import com.chatnova.app.data.games.FunGame
import com.chatnova.app.data.games.QuestionBank
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.home.ScreenHeader
import com.chatnova.app.util.FunStats
import com.chatnova.app.util.FunZoneLogic
import com.chatnova.app.util.RankedEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Fun Zone tab: points, level, streak, badges, game cards, weekly leaderboard and invite. */
@Composable
fun FunZoneHubScreen(
    repos: Repositories,
    uid: String,
    onOpenGame: (String) -> Unit,
) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(FunStats()) }
    var board by remember { mutableStateOf<List<RankedEntry>>(emptyList()) }
    var names by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var played by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        loading = true
        try {
            val now = System.currentTimeMillis()
            stats = repos.funZone.myStats(uid)
            board = repos.funZone.weeklyLeaderboard(now)
            val found = mutableMapOf<String, String>()
            for (entry in board) {
                found[entry.uid] = repos.users.getPublicProfile(entry.uid)?.fullName ?: "Member"
            }
            names = found
            val done = mutableSetOf<String>()
            for (game in FunGame.values()) {
                if (game.scored && repos.funZone.alreadyPlayed(uid, game.id, now)) done.add(game.id)
            }
            played = done
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        loading = false
    }

    val today = FunZoneLogic.dayNumber(System.currentTimeMillis())
    val streak = FunZoneLogic.visibleStreak(stats, today)
    val earned = FunZoneLogic.earnedBadgeIds(stats)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Fun Zone",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Level ${FunZoneLogic.level(stats.totalPoints)}  |  ${stats.totalPoints} points",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Streak: $streak din  |  Khele: ${stats.gamesPlayed}  |  Sahi jawab: ${stats.totalCorrect}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (loading) {
            item { CircularProgressIndicator() }
        }
        if (error != null) {
            item { ErrorLine(error) }
        }
        item {
            Text(text = "Khelein", style = MaterialTheme.typography.titleMedium)
        }
        items(FunGame.values().toList()) { game ->
            val done = game.scored && game.id in played
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = game.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (game.scored) {
                            "Aaj ke ${QuestionBank.ROUND_SIZE} sawal. Ek din mein ek baar score hota hai."
                        } else {
                            "Bina score wala. Jitni baar chahein khelein."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (done) {
                        Text(
                            text = "Aaj ka round ho chuka hai. Kal phir aayiye.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Button(
                        onClick = { onOpenGame(game.id) },
                        enabled = !done,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(if (done) "Ho gaya" else "Khelein")
                    }
                }
            }
        }
        item {
            Text(text = "Is hafte ka leaderboard", style = MaterialTheme.typography.titleMedium)
        }
        if (!loading && board.isEmpty()) {
            item {
                Text(
                    text = "Is hafte abhi koi score nahi. Pehle khel aap shuru karein.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        items(board) { entry ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "#${entry.rank}", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = names[entry.uid] ?: "Member",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                )
                Text(text = "${entry.points} pts", style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Text(text = "Badges", style = MaterialTheme.typography.titleMedium)
        }
        items(FunZoneLogic.BADGES) { badge ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(text = badge.title, style = MaterialTheme.typography.titleSmall)
                    Text(text = badge.description, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = if (badge.id in earned) "Mil gaya" else "Abhi nahi mila",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { shareInvite(context) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            ) {
                Text("Dost ko invite karein")
            }
        }
    }
}

private fun shareInvite(context: Context) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Main ChatNova ke Fun Zone mein khel raha/rahi hoon. Tum bhi aao aur score dekho!")
    }
    context.startActivity(Intent.createChooser(intent, "Invite bhejein"))
}

/** One game. Scored games play today's five questions once a day; This or That is unscored. */
@Composable
fun GameScreen(
    repos: Repositories,
    uid: String,
    gameId: String,
    onBack: () -> Unit,
) {
    val game = FunGame.values().firstOrNull { it.id == gameId } ?: FunGame.QUIZ
    val scope = rememberCoroutineScope()
    val day = remember(game) { FunZoneLogic.dayNumber(System.currentTimeMillis()) }
    val questions = remember(game) { QuestionBank.todaysRound(game, day) }
    val answers = remember(game) { mutableStateListOf<Int>().apply { repeat(questions.size) { add(-1) } } }
    val pairs = QuestionBank.thisOrThatPairs

    var checking by remember(game) { mutableStateOf(game.scored) }
    var alreadyPlayed by remember(game) { mutableStateOf(false) }
    var submitting by remember(game) { mutableStateOf(false) }
    var resultText by remember(game) { mutableStateOf<String?>(null) }
    var error by remember(game) { mutableStateOf<String?>(null) }
    var pairIndex by remember(game) { mutableStateOf(0) }

    LaunchedEffect(game) {
        if (game.scored) {
            try {
                alreadyPlayed = repos.funZone.alreadyPlayed(uid, game.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e)
            }
            checking = false
        }
    }

    fun submit() {
        val correct = questions.indices.count { answers[it] == questions[it].answer }
        submitting = true
        error = null
        scope.launch {
            val result = repos.funZone.recordRound(uid, game.id, correct, questions.size)
            submitting = false
            when (result) {
                is RoundResult.Saved -> { resultText = "Aapke $correct/${questions.size} sahi jawab. +${result.points} points!" }
                RoundResult.AlreadyPlayed -> { alreadyPlayed = true }
                is RoundResult.Failed -> { error = result.message }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = game.title, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!game.scored) {
                Text(
                    text = "Aap kya chunenge? Bina score wala game hai.",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (pairs.isNotEmpty()) {
                    val pair = pairs[pairIndex % pairs.size]
                    Button(
                        onClick = { pairIndex = (pairIndex + 1) % pairs.size },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(pair.first) }
                    OutlinedButton(
                        onClick = { pairIndex = (pairIndex + 1) % pairs.size },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(pair.second) }
                }
            } else if (checking) {
                CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp))
            } else if (alreadyPlayed && resultText == null) {
                Text(
                    text = "Aaj ka round ho chuka hai. Kal naye sawal milenge.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else if (resultText != null) {
                Text(
                    text = resultText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                questions.forEachIndexed { i, q ->
                    Text(text = "${i + 1}. ${q.prompt}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Sahi jawab: ${q.options[q.answer]}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                questions.forEachIndexed { i, q ->
                    Text(
                        text = "${i + 1}. ${q.prompt}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    q.options.forEachIndexed { o, label ->
                        if (answers[i] == o) {
                            Button(onClick = { answers[i] = o }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { answers[i] = o }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                        }
                    }
                }
                ErrorLine(error)
                Button(
                    onClick = { submit() },
                    enabled = !submitting && answers.none { it < 0 },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(if (submitting) "Score save ho raha hai" else "Score bhejein")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
