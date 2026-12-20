package com.chatnova.app

import com.chatnova.app.data.games.FunGame
import com.chatnova.app.data.games.QuestionBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionBankTest {

    @Test
    fun every_scored_game_has_enough_questions() {
        FunGame.values().filter { it.scored }.forEach { game ->
            assertTrue("${game.id} has too few questions", QuestionBank.bank(game).size >= QuestionBank.ROUND_SIZE)
        }
    }

    @Test
    fun every_question_is_well_formed() {
        FunGame.values().forEach { game ->
            QuestionBank.bank(game).forEach { q ->
                assertTrue("blank prompt in ${game.id}", q.prompt.isNotBlank())
                assertEquals("options in ${game.id}: ${q.prompt}", 4, q.options.size)
                assertEquals("distinct options in ${game.id}: ${q.prompt}", 4, q.options.toSet().size)
                assertTrue("answer index in ${game.id}: ${q.prompt}", q.answer in q.options.indices)
                assertTrue("blank option in ${game.id}", q.options.all { it.isNotBlank() })
            }
        }
    }

    @Test
    fun prompts_are_unique_within_each_bank() {
        FunGame.values().forEach { game ->
            val prompts = QuestionBank.bank(game).map { it.prompt }
            assertEquals("duplicate prompt in ${game.id}", prompts.size, prompts.toSet().size)
        }
    }

    @Test
    fun todays_round_has_distinct_questions_of_the_right_size() {
        FunGame.values().filter { it.scored }.forEach { game ->
            for (day in 0L..40L) {
                val round = QuestionBank.todaysRound(game, day)
                assertEquals("round size for ${game.id} day $day", QuestionBank.ROUND_SIZE, round.size)
                assertEquals("distinct round for ${game.id} day $day", round.size, round.map { it.prompt }.toSet().size)
            }
        }
    }

    @Test
    fun this_or_that_has_pairs_and_no_scored_bank() {
        assertTrue(QuestionBank.thisOrThatPairs.size >= 5)
        assertTrue(QuestionBank.thisOrThatPairs.all { it.first.isNotBlank() && it.second.isNotBlank() })
        assertTrue(QuestionBank.todaysRound(FunGame.THIS_OR_THAT, 10L).isEmpty())
    }
}
