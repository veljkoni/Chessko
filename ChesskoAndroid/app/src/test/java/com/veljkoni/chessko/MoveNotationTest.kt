package com.veljkoni.chessko

import com.veljkoni.chessko.logic.MoveNotation
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Isti slucajevi kao iOS `MoveNotationTests`. */
class MoveNotationTest {
    private fun notation(fen: String, uci: String): String {
        val state = GameState.fromFEN(fen)!!
        return state.applying(ChessMove.fromUCI(uci, state)!!).moveNotations.last()
    }

    @Test
    fun pieceLettersFollowTheAppLanguage() {
        mapOf("sr" to "Sf3", "en" to "Nf3", "de" to "Sf3", "fr" to "Cf3", "it" to "Cf3",
              "ru" to "Кf3", "zh-Hans" to "Nf3", "hi" to "Nf3")
            .forEach { (code, text) -> assertEquals(code, text, MoveNotation.localized("Sf3", code)) }
        val all = "Kd1 Dxd5+ Ta1 Lb5 e8=D# O-O-O"
        assertEquals("Rd1 Dxd5+ Ta1 Fb5 e8=D# O-O-O", MoveNotation.localized(all, "fr"))
        assertEquals("Rd1 Dxd5+ Ta1 Ab5 e8=D# O-O-O", MoveNotation.localized(all, "it"))
        assertEquals("Крd1 Фxd5+ Лa1 Сb5 e8=Ф# O-O-O", MoveNotation.localized(all, "ru"))
        assertEquals("Kd1 Qxd5+ Ra1 Bb5 e8=Q# O-O-O", MoveNotation.english(all))
        assertEquals(all, MoveNotation.localized(all, "sr"))
    }

    @Test
    fun twoPiecesForOneSquareAreToldApart() {
        assertEquals("Sbd2", notation("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1", "b1d2"))
        assertEquals("Sbxd2", notation("4k3/8/8/8/8/5N2/3p4/1N2K3 w - - 0 1", "b1d2"))
        assertEquals("T1a3", notation("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1", "a1a3"))
        assertEquals("Dh4e1", notation("8/2k5/8/8/4Q2Q/K7/8/7Q w - - 0 1", "h4e1"))
        assertEquals("Sd2", notation("4k3/8/8/8/8/8/8/1N2K3 w - - 0 1", "b1d2"))
    }

    @Test
    fun pinnedTwinNeedsNoDisambiguation() {
        assertEquals("Sd4", notation("k3r3/8/8/8/8/5N2/4N3/4K3 w - - 0 1", "f3d4"))
    }
}
