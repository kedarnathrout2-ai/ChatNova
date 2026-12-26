package com.chatnova.app.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clipToBounds
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chatnova.app.game.PuzzleLogic
import com.chatnova.app.game.PuzzleState
import com.chatnova.app.ui.components.ChatNovaLogo
import kotlinx.coroutines.delay

/**
 * Slide puzzle: the ChatNova logo is cut into square tiles and mixed up.
 * Tap a tile next to the empty space to slide it. Put the logo back in order to win.
 */
@Composable
fun PuzzleGame() {
    var size by rememberSaveable { mutableIntStateOf(PuzzleLogic.MIN_SIZE) }
    var state by remember { mutableStateOf(PuzzleLogic.newGame(PuzzleLogic.MIN_SIZE)) }
    var gameId by rememberSaveable { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(0) }

    // The timer runs for the current game and stops when the board is solved.
    LaunchedEffect(gameId) {
        seconds = 0
        while (!state.isSolved) {
            delay(1000L)
            if (!state.isSolved) seconds++
        }
    }

    fun startGame(newSize: Int) {
        size = newSize
        state = PuzzleLogic.newGame(newSize)
        gameId++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChatNovaLogo(logoSize = 44.dp)
            Column {
                Text(text = "Goal", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Slide the tiles back into the ChatNova logo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3, 4).forEach { n ->
                FilterChip(
                    selected = size == n,
                    onClick = { startGame(n) },
                    label = { Text("$n x $n") },
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Moves: ${state.moves}", style = MaterialTheme.typography.titleMedium)
            Text(text = "Time: ${formatTime(seconds)}", style = MaterialTheme.typography.titleMedium)
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val boardSize = minOf(maxWidth, 340.dp)
            PuzzleBoard(
                state = state,
                boardSize = boardSize,
                onTileTap = { index ->
                    PuzzleLogic.slide(state, index)?.let { state = it }
                },
            )
        }

        if (state.isSolved) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(text = "You solved it!", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Moves: ${state.moves}   Time: ${formatTime(seconds)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = { startGame(size) }) { Text("Play again") }
                }
            }
        } else {
            OutlinedButton(onClick = { startGame(size) }, modifier = Modifier.fillMaxWidth()) {
                Text("New shuffle")
            }
        }
    }
}

@Composable
private fun PuzzleBoard(
    state: PuzzleState,
    boardSize: Dp,
    onTileTap: (Int) -> Unit,
) {
    val n = state.size
    val tile = boardSize / n
    val borderColor = MaterialTheme.colorScheme.outline
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = Modifier.size(boardSize)) {
        for (row in 0 until n) {
            Row(modifier = Modifier.size(width = boardSize, height = tile)) {
                for (col in 0 until n) {
                    val index = row * n + col
                    val value = state.tiles[index]
                    Box(
                        modifier = Modifier
                            .size(tile)
                            .clickable(enabled = value != 0) { onTileTap(index) },
                    ) {
                        if (value == 0) {
                            Box(modifier = Modifier.fillMaxSize().background(emptyColor))
                        } else {
                            // A tile shows its own piece of the logo: the piece for solved position value-1.
                            val home = value - 1
                            val homeRow = home / n
                            val homeCol = home % n
                            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                                ChatNovaLogo(
                                    logoSize = boardSize,
                                    modifier = Modifier
                                        .requiredSize(boardSize)
                                        .offset(x = -(tile * homeCol.toFloat()), y = -(tile * homeRow.toFloat())),
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize().border(BorderStroke(1.dp, borderColor)))
                    }
                }
            }
        }
    }
}

private fun formatTime(totalSeconds: Int): String =
    "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
