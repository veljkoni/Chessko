package com.veljkoni.chessko.logic

import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.Position

/**
 * Klizanje figure preko table. `captured` je pojedena figura, koja ostaje na polju dok
 * napadac ne stigne (kao iOS `flyingCapture`).
 *
 * Bez `android.*` i Compose uvoza, pa ga pokriva JVM test (`BoardSlideTest`).
 */
data class BoardSlide(val piece: ChessPiece, val from: Position, val to: Position, val captured: ChessPiece?) {
    companion object {
        /**
         * `null` kad nema sta da klizi: prvi prikaz, vracanje poteza ili nova pozicija.
         * Klizi samo ako je `move` bas ono sto je `before` pretvorilo u `after`.
         */
        fun between(before: List<List<ChessPiece?>>, after: List<List<ChessPiece?>>, move: ChessMove?): BoardSlide? {
            if (move == null) return null
            val piece = before.at(move.from) ?: return null
            if (after.at(move.from) != null || after.at(move.to)?.color != piece.color) return null
            val captured = before.at(move.to)
            if (captured?.color == piece.color) return null
            return BoardSlide(piece, move.from, move.to, captured)
        }

        private fun List<List<ChessPiece?>>.at(p: Position) = this[p.row][p.col]
    }
}
