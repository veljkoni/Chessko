package com.veljkoni.chessko

import com.veljkoni.chessko.logic.BoardSlide
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Kad figura klizi preko table, a kad se pozicija samo prikaze. */
class BoardSlideTest {

    private fun GameState.play(uci: String): Pair<GameState, ChessMove> {
        val move = ChessMove.fromUCI(uci, this)!!
        return applying(move) to move
    }

    @Test
    fun playedMoveSlidesFromItsOrigin() {
        val start = GameState.initial()
        val (after, move) = start.play("e2e4")
        val slide = BoardSlide.between(start.board, after.board, move)!!
        assertEquals(PieceType.PAWN, slide.piece.type)
        assertEquals(move.from, slide.from)
        assertEquals(move.to, slide.to)
        assertNull(slide.captured)
    }

    @Test
    fun capturedPieceStaysUntilTheAttackerArrives() {
        val before = GameState.initial().play("e2e4").first.play("d7d5").first
        val (after, move) = before.play("e4d5")
        assertEquals(before.board[3][3], BoardSlide.between(before.board, after.board, move)!!.captured)
    }

    @Test
    fun promotionSlidesThePawnNotTheNewQueen() {
        val before = GameState.fromFEN("7k/P7/8/8/8/8/8/K7 w - - 0 1")!!
        val (after, move) = before.play("a7a8q")
        assertEquals(PieceType.PAWN, BoardSlide.between(before.board, after.board, move)!!.piece.type)
    }

    /** `lastMove` posle vracanja pokazuje raniji potez, pa je on ranije klizio jos jednom. */
    @Test
    fun undoAndFirstDisplayDoNotSlide() {
        val start = GameState.initial()
        val (one, first) = start.play("e2e4")
        val (two, second) = one.play("e7e5")
        assertNull(BoardSlide.between(two.board, one.board, first))
        assertNull(BoardSlide.between(one.board, one.board, first))
        assertNull(BoardSlide.between(two.board, start.board, null))
        assertNull("skok preko dva poteza", BoardSlide.between(two.board, start.board, second))
    }
}
