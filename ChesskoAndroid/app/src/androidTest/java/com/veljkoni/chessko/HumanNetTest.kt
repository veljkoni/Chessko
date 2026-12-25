package com.veljkoni.chessko

import androidx.test.platform.app.InstrumentationRegistry
import com.veljkoni.chessko.logic.HumanNet
import com.veljkoni.chessko.logic.HumanOpponent
import com.veljkoni.chessko.logic.MoveGenerator
import com.veljkoni.chessko.logic.OpeningBook
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MoveFlag
import com.veljkoni.chessko.models.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Iste pozicije i brojevi kao `HumanNetTests.swift` (nezavisan racun u numpy-ju). */
class HumanNetTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun matchesTheReference() {
        val cases = listOf(
            Triple("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R b KQkq - 0 5", 1000,
                mapOf("d7d6" to 0.3787, "e8g8" to 0.2422, "f6g4" to 0.1358, "h7h6" to 0.1339)),
            Triple("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R w KQkq - 0 5", 1500,
                mapOf("c1g5" to 0.3932, "c1e3" to 0.1435, "e1g1" to 0.1303, "h2h3" to 0.1181)),
            Triple("8/P5k1/8/8/8/8/6K1/8 w - - 0 1", 1900, mapOf("a7a8q" to 0.8624, "a7a8r" to 0.1219, "g2f3" to 0.0068)),
            Triple("rnbqkbnr/ppp2ppp/4p3/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3", 1300,
                mapOf("d2d4" to 0.5433, "e5d6" to 0.208, "g1f3" to 0.0983)),
            Triple("4k2r/8/8/8/8/8/3p4/R3K3 b k - 0 1", 2100,
                mapOf("h8h1" to 0.3024, "d2d1q" to 0.2644, "h8h2" to 0.124, "e8f7" to 0.0467))
        )
        for ((fen, rating, expected) in cases) {
            val state = GameState.fromFEN(fen)!!
            val result = HumanNet.probabilities(context, state, rating, rating)
            assertEquals(MoveGenerator.legalMoves(state.currentTurn, state).size, result.size)
            assertEquals(1.0, result.sumOf { it.second }, 1e-6)
            for ((uci, p) in expected) assertEquals("$fen $uci", p, result.first { it.first.uci == uci }.second, 0.003)
        }
    }

    @Test
    fun everyBookLineIsLegal() {
        val book = OpeningBook.shared(context)
        assertTrue(book.lines.isNotEmpty())
        for (line in book.lines) {
            var state = GameState.initial()
            for (uci in line.moves) {
                val move = ChessMove.fromUCI(uci, state)
                assertNotNull("$uci u ${line.moves}", move)
                state = state.applying(move!!)
            }
        }
        assertNotNull(book.move(position("e2e4 e7e5 g1f3 b8c6"), HumanOpponent.Temper.OPEN, 0.5))
        // Isti raspored, drugi redosled poteza.
        assertNotNull(book.move(position("g1f3 b8c6 e2e4 e7e5"), HumanOpponent.Temper.OPEN, 0.5))
        assertNull(book.move(position("a2a3"), HumanOpponent.Temper.OPEN, 0.5))
    }

    private fun position(uci: String): GameState =
        uci.split(" ").fold(GameState.initial()) { state, move -> state.applying(ChessMove.fromUCI(move, state)!!) }

    /** Lik se protiv cudnih otvaranja razvija i ne vraca figure kuci. */
    @Test
    fun opponentsOpenSensibly() {
        for (white in listOf("b1c3 e2e4 f1c4 g1f3 d2d3", "e2e3 d2d4 c2c4 b1c3 f1d3")) for (person in HumanOpponent.entries) {
            var state = GameState.initial()
            for (uci in white.split(" ")) {
                state = state.applying(ChessMove.fromUCI(uci, state) ?: break)
                val move = person.move(context, state, state.moveNotations.size, 0.4)!!
                val pawn = state.board[move.from.row][move.from.col]!!.type == PieceType.PAWN
                assertTrue("$person $white ${move.uci}", pawn || move.to.row != 0 || move.flag != MoveFlag.Normal)
                state = state.applying(move)
            }
        }
    }

    @Test
    fun everyOpponentPlaysLegalMoves() {
        val random = Random(7)
        for (person in HumanOpponent.entries) {
            var state = GameState.initial()
            var played = 0
            repeat(24) {
                val move = person.move(context, state, played, random.nextDouble()) ?: return@repeat
                assertTrue(move in MoveGenerator.legalMoves(state.currentTurn, state))
                state = state.applying(move)
                played++
            }
            assertTrue(played >= 10)
        }
    }
}
