package com.chatnova.app.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzleLogicTest {

    @Test
    fun solvedBoardIsInOrderWithEmptyCellLast() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 0), PuzzleLogic.solvedTiles(3))
        assertEquals((1..15).toList() + 0, PuzzleLogic.solvedTiles(4))
    }

    @Test
    fun solvedBoardIsDetectedAsWin() {
        assertTrue(PuzzleState(3, PuzzleLogic.solvedTiles(3)).isSolved)
        assertFalse(PuzzleState(3, listOf(2, 1, 3, 4, 5, 6, 7, 8, 0)).isSolved)
    }

    @Test
    fun lastMoveThatSolvesTheBoardIsDetectedAsWin() {
        // One slide away from solved: the tile 8 sits above the empty cell.
        val almost = PuzzleState(3, listOf(1, 2, 3, 4, 5, 6, 7, 0, 8))
        assertFalse(almost.isSolved)
        val solved = PuzzleLogic.slide(almost, 8)
        assertTrue(solved != null && solved.isSolved)
        assertEquals(1, solved!!.moves)
    }

    @Test
    fun slideOnlyMovesTileNextToEmptyCell() {
        // Not solved (first two tiles swapped), empty cell at index 8.
        val state = PuzzleState(3, listOf(2, 1, 3, 4, 5, 6, 7, 8, 0))
        // Tile 2 (index 0) is far from the empty cell.
        assertNull(PuzzleLogic.slide(state, 0))
        // Tile 5 (index 4) is diagonal to the empty cell, so it is not allowed either.
        assertNull(PuzzleLogic.slide(state, 4))
        // Tile 6 (index 5) is directly above the empty cell.
        val moved = PuzzleLogic.slide(state, 5)
        assertEquals(listOf(2, 1, 3, 4, 5, 0, 7, 8, 6), moved!!.tiles)
        assertEquals(1, moved.moves)
    }

    @Test
    fun slideDoesNothingOnFinishedBoard() {
        val solved = PuzzleState(3, PuzzleLogic.solvedTiles(3))
        assertNull(PuzzleLogic.slide(solved, 7))
    }

    @Test
    fun neighbourCheckHandlesRowEnds() {
        // Index 2 (end of row 0) and index 3 (start of row 1) are not neighbours.
        assertFalse(PuzzleLogic.areNeighbours(3, 2, 3))
        assertTrue(PuzzleLogic.areNeighbours(3, 2, 5))
        assertTrue(PuzzleLogic.areNeighbours(4, 3, 2))
    }

    @Test
    fun knownSolvableAndUnsolvableThreeByThreeBoards() {
        assertTrue(PuzzleLogic.isSolvable(listOf(1, 2, 3, 4, 5, 6, 7, 8, 0), 3))
        // Swapping tiles 7 and 8 from the solved board is impossible to undo by sliding.
        assertFalse(PuzzleLogic.isSolvable(listOf(1, 2, 3, 4, 5, 6, 8, 7, 0), 3))
    }

    @Test
    fun knownSolvableAndUnsolvableFourByFourBoards() {
        assertTrue(PuzzleLogic.isSolvable((1..15).toList() + 0, 4))
        // Swapping tiles 14 and 15 is the classic impossible puzzle.
        assertFalse(PuzzleLogic.isSolvable((1..13).toList() + listOf(15, 14, 0), 4))
    }

    @Test
    fun everyShuffleIsSolvableAndNotAlreadySolved() {
        val random = Random(42)
        repeat(300) {
            for (size in PuzzleLogic.MIN_SIZE..PuzzleLogic.MAX_SIZE) {
                val game = PuzzleLogic.newGame(size, random)
                assertEquals(size * size, game.tiles.size)
                assertTrue(PuzzleLogic.isSolvable(game.tiles, size))
                assertFalse(game.isSolved)
                assertEquals(0, game.moves)
            }
        }
    }

    @Test
    fun legalSlidesNeverMakeABoardUnsolvable() {
        // Every legal slide keeps the parity rule true, so the board stays solvable.
        var state = PuzzleLogic.newGame(3, Random(7))
        repeat(500) {
            assertTrue(PuzzleLogic.isSolvable(state.tiles, 3))
            val blank = state.blankIndex
            val neighbour = (0 until 9).first { PuzzleLogic.areNeighbours(3, it, blank) }
            state = PuzzleLogic.slide(state, neighbour) ?: return
        }
    }

    @Test
    fun shuffleChangesTheBoard() {
        val game = PuzzleLogic.newGame(4, Random(1))
        assertNotEquals(PuzzleLogic.solvedTiles(4), game.tiles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun sizeOutsideSupportedRangeIsRejected() {
        PuzzleLogic.newGame(5)
    }
}
