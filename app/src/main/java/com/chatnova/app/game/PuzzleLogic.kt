package com.chatnova.app.game

import kotlin.random.Random

/**
 * A sliding-tile puzzle board. Tile 0 is the empty space.
 * [tiles] lists the value of each cell, row by row. The solved board is 1, 2, 3, ... and 0 last.
 */
data class PuzzleState(
    val size: Int,
    val tiles: List<Int>,
    val moves: Int = 0,
) {
    val blankIndex: Int get() = tiles.indexOf(0)
    val isSolved: Boolean get() = tiles == PuzzleLogic.solvedTiles(size)
}

object PuzzleLogic {
    const val MIN_SIZE = 3
    const val MAX_SIZE = 4

    /** The finished board: 1..n*n-1 in order, then the empty space in the last cell. */
    fun solvedTiles(size: Int): List<Int> = (1 until size * size).toList() + 0

    /**
     * A new shuffled board. It starts from the solved board and makes many legal slides,
     * so every board it returns can be solved. It is never already solved.
     */
    fun newGame(size: Int, random: Random = Random.Default): PuzzleState {
        require(size in MIN_SIZE..MAX_SIZE) { "Board size must be between $MIN_SIZE and $MAX_SIZE" }
        var state = PuzzleState(size = size, tiles = solvedTiles(size))
        var previousBlank = -1
        repeat(200 * size) {
            val blank = state.blankIndex
            val options = neighbours(size, blank).filter { it != previousBlank }
            val pick = options[random.nextInt(options.size)]
            // Slide the tile at pick into the empty cell.
            val tiles = state.tiles.toMutableList()
            tiles[blank] = tiles[pick]
            tiles[pick] = 0
            // Do not slide the same tile straight back on the next step.
            previousBlank = blank
            state = state.copy(tiles = tiles)
        }
        return if (state.isSolved) newGame(size, random) else state.copy(moves = 0)
    }

    /**
     * Slides the tile at [index] into the empty cell, if it is next to it.
     * Returns the new board, or null when the move is not allowed (not next to the empty cell, or already solved).
     */
    fun slide(state: PuzzleState, index: Int): PuzzleState? {
        if (state.isSolved || index !in state.tiles.indices) return null
        val blank = state.blankIndex
        if (!areNeighbours(state.size, index, blank)) return null
        val tiles = state.tiles.toMutableList()
        tiles[blank] = tiles[index]
        tiles[index] = 0
        return state.copy(tiles = tiles, moves = state.moves + 1)
    }

    /** True when the tiles can be put back in order by sliding. Uses the standard inversion rule. */
    fun isSolvable(tiles: List<Int>, size: Int): Boolean {
        require(tiles.size == size * size && tiles.sorted() == (0 until size * size).toList()) {
            "Tiles must be the numbers 0 to ${size * size - 1}, each once"
        }
        val values = tiles.filter { it != 0 }
        var inversions = 0
        for (i in values.indices) {
            for (j in i + 1 until values.size) {
                if (values[i] > values[j]) inversions++
            }
        }
        return if (size % 2 == 1) {
            inversions % 2 == 0
        } else {
            // Even board width: the row of the empty cell also counts.
            (inversions + tiles.indexOf(0) / size) % 2 == 1
        }
    }

    fun areNeighbours(size: Int, a: Int, b: Int): Boolean {
        val rowA = a / size
        val colA = a % size
        val rowB = b / size
        val colB = b % size
        return kotlin.math.abs(rowA - rowB) + kotlin.math.abs(colA - colB) == 1
    }

    private fun neighbours(size: Int, index: Int): List<Int> {
        val row = index / size
        val col = index % size
        val result = mutableListOf<Int>()
        if (row > 0) result += index - size
        if (row < size - 1) result += index + size
        if (col > 0) result += index - 1
        if (col < size - 1) result += index + 1
        return result
    }
}
