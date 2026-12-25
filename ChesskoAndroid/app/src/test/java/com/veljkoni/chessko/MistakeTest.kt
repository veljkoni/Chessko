package com.veljkoni.chessko

import com.veljkoni.chessko.logic.ArchiveSnapshot
import com.veljkoni.chessko.logic.ArchivedOpponent
import com.veljkoni.chessko.logic.ArchivedResult
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.GameReplay
import com.veljkoni.chessko.logic.MistakeSchedule
import com.veljkoni.chessko.logic.MoveGenerator
import com.veljkoni.chessko.logic.SavedMistake
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.EngineScore
import com.veljkoni.chessko.models.GameAnalysis
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MistakeExplainer
import com.veljkoni.chessko.models.MistakeReason
import com.veljkoni.chessko.models.MistakeTheme
import com.veljkoni.chessko.models.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Isti slucajevi i isti FEN-ovi kao `Tests/ChesskoEngineTests/MistakeTests.swift`. */
class MistakeTest {

    private fun state(fen: String): GameState = GameState.fromFEN(fen)!!

    private fun reason(
        fen: String, played: String, better: String, reply: String?,
        before: EngineScore = EngineScore.Cp(0), after: EngineScore = EngineScore.Cp(400)
    ): MistakeReason? {
        val state = state(fen)
        val mine = ChessMove.fromUCI(played, state)!!
        val next = state.applyingForSearch(mine)
        return MistakeExplainer.reason(
            before = state, played = mine, better = ChessMove.fromUCI(better, state)!!,
            reply = reply?.let { ChessMove.fromUCI(it, next)!! }, scoreBefore = before, scoreAfter = after
        )
    }

    @Test
    fun pieceLeftWithoutDefenderIsNamed() = assertEquals(
        MistakeReason.Undefended(PieceType.KNIGHT, "d4"),
        reason("3qk3/8/8/8/8/5N2/PPP5/2K5 w - - 0 1", played = "f3d4", better = "c1b1", reply = "d8d4")
    )

    @Test
    fun defendedPieceStillLostInTheExchange() = assertEquals(
        MistakeReason.Underdefended(PieceType.QUEEN, "d4"),
        reason("3rk3/8/8/8/8/2P5/3Q4/K7 w - - 0 1", played = "d2d4", better = "d2d8", reply = "d8d4")
    )

    @Test
    fun equalTradeIsNotAHangingPiece() = assertNull(
        reason("4k3/8/2p5/3n4/8/4N3/8/4K3 w - - 0 1", played = "e3d5", better = "e1d2", reply = "c6d5")
    )

    @Test
    fun forkIsRecognisedOnBothSides() {
        assertEquals(
            MistakeReason.AllowedFork("Sc2+"),
            reason("4k3/8/8/8/1n6/8/7P/R3K3 w - - 0 1", played = "h2h3", better = "e1d2", reply = "b4c2")
        )
        assertEquals(
            MistakeReason.MissedFork,
            reason("r3k3/8/8/1N6/8/8/7P/4K3 w - - 0 1", "h2h3", "b5c7", "e8d8", after = EngineScore.Cp(0))
        )
    }

    @Test
    fun forkThatCanBeTakenIsNotAFork() {
        val state = state("r2qk3/8/8/1N6/8/8/8/4K3 w - - 0 1")
        assertFalse(MistakeExplainer.isFork(ChessMove.fromUCI("b5c7", state)!!, state)) // dama uzima na c7
    }

    @Test
    fun freePieceThatWasNotTaken() = assertEquals(
        MistakeReason.MissedCapture(PieceType.BISHOP, "d5"),
        reason("4k3/8/8/3b4/8/2N5/7P/4K3 w - - 0 1", "h2h3", "c3d5", "e8d7", after = EngineScore.Cp(0))
    )

    @Test
    fun mateComesBeforeEverythingElse() {
        val fen = "4k3/8/8/3b4/8/2N5/7P/4K3 w - - 0 1"
        assertEquals(
            MistakeReason.AllowedMate(2),
            reason(fen, "h2h3", "c3d5", "e8d7", after = EngineScore.Mate(2))
        )
        assertEquals(
            MistakeReason.MissedMate(3),
            reason(fen, "h2h3", "c3d5", "e8d7", before = EngineScore.Mate(3), after = EngineScore.Cp(-200))
        )
    }

    @Test
    fun pinnedDefenderDoesNotDefend() {
        // Skakac e7 je vezan topom e1 za kralja e8.
        val state = state("4k3/4n3/8/3b4/8/2N5/8/2K1R3 w - - 0 1")
        assertEquals(
            PieceType.BISHOP.materialValue,
            MistakeExplainer.captureGain(ChessMove.fromUCI("c3d5", state)!!, state)
        )
    }

    // MARK: - Raspored i arhiva

    private fun sample(box: Int = 0) = SavedMistake(
        id = "g:1", fen = "x", played = "a2a3", better = "a2a4", theme = MistakeTheme.FORK,
        scoreBefore = 0, box = box, due = "2026-12-25", learned = false
    )

    @Test
    fun correctAnswersSpreadOutAndThenItIsLearned() {
        var m = sample()
        var today = "2026-12-25"
        for (expected in listOf("2026-12-26", "2026-12-29", "2027-01-05", "2027-01-19", "2027-02-18")) {
            m = MistakeSchedule.answered(m, correct = true, today = today)
            assertEquals(expected, m.due)
            today = m.due
        }
        assertFalse(m.learned)
        assertTrue(MistakeSchedule.answered(m, correct = true, today = today).learned)
    }

    @Test
    fun aMissComesBackTomorrow() {
        val m = MistakeSchedule.answered(sample(box = 4), correct = false, today = "2026-12-31")
        assertEquals("2027-01-01", m.due)
        assertEquals(1, m.box)
        assertFalse(m.learned)
    }

    @Test
    fun archiveKeepsGamesOnceAndCollectsOnlyMyMistakes() {
        var saved = ArchiveSnapshot()
        val archive = GameArchive { saved = it }
        val today = "2026-12-25"
        // Legalov mat: crni gresi sa 6…Lxd1.
        val uci = "e2e4 e7e5 g1f3 b8c6 f1c4 d7d6 b1c3 c8g4 h2h3 g4h5 f3e5 h5d1 c4f7 e8e7 c3d5".split(" ")
        archive.add(ArchivedOpponent.COMPUTER, true, ArchivedResult.WIN, uci.take(4), today)
        assertTrue(archive.snapshot.games.isEmpty()) // prekratka
        repeat(2) { archive.add(ArchivedOpponent.COMPUTER, false, ArchivedResult.LOSS, uci, today) }
        assertEquals(1, archive.snapshot.games.size)

        val id = archive.snapshot.games.first().id
        val replay = GameReplay.fromUci(uci)
        assertEquals(uci.size, replay.moves.size)
        assertEquals("Sd5#", replay.notations.last())
        val scores = MutableList<EngineScore>(uci.size + 1) { EngineScore.Cp(0) }
        scores[10] = EngineScore.Cp(300)
        scores[12] = EngineScore.Mate(2) // posle 6…Lxd1 beli matira u dva
        val best = replay.states.mapIndexed { i, s ->
            when {
                i == 11 -> ChessMove.fromUCI("d6e5", s)
                i < uci.size -> MoveGenerator.legalMoves(s.currentTurn, s).first()
                else -> null
            }
        }
        val analysis = GameAnalysis.build(replay.notations, scores, List(uci.size) { false })!!
        val details = MistakeExplainer.details(analysis, replay.states, replay.moves, best)
        val queen = details.first { it.ply == 11 }
        assertEquals(MistakeReason.AllowedMate(2), queen.reason)
        assertEquals("dxe5", queen.betterNotation)

        archive.record(analysis, details, replay, id, today)
        assertTrue(archive.snapshot.games[0].analyzed)
        assertTrue(archive.snapshot.mistakes.isNotEmpty())
        assertTrue(archive.snapshot.mistakes.all { " b " in it.fen }) // samo crni
        val count = archive.snapshot.mistakes.size
        archive.record(analysis, details, replay, id, today)
        assertEquals(count, archive.snapshot.mistakes.size)

        val first = archive.due(today).first()
        archive.answer(first.id, correct = true, today = today)
        assertTrue(archive.due(today).none { it.id == first.id })
        assertTrue(archive.due("2026-12-26").any { it.id == first.id })

        assertEquals(archive.snapshot, saved) // svaka izmena ide na cuvanje
        archive.delete(id)
        assertEquals(ArchiveSnapshot(), archive.snapshot)
    }

    /** `id` mora biti isti kao na iOS-u: FNV-1a 64 nad istim tekstom (vrednost iz nezavisnog racuna). */
    @Test
    fun gameIdIsTheSharedHash() {
        assertEquals(EXPECTED_ID, GameArchive.gameId(ArchivedOpponent.COMPUTER, true, listOf("e2e4", "e7e5")))
    }

    private companion object { const val EXPECTED_ID = "e8778039c35b9ad5" }
}
