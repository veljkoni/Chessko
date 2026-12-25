package com.veljkoni.chessko.viewmodels

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.HapticManager
import com.veljkoni.chessko.logic.MoveGenerator
import com.veljkoni.chessko.logic.PositionEval
import com.veljkoni.chessko.logic.SavedMistake
import com.veljkoni.chessko.logic.SoundManager
import com.veljkoni.chessko.logic.StockfishEngine
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.EngineScore
import com.veljkoni.chessko.models.GameAnalysis
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MoveFlag
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.models.Position
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// MARK: - Vezba sopstvenih gresaka
//
// Pozicija pre greske; igrac trazi bolji potez. Potez motora je tacan odmah, a drugi potez
// proverava motor i prima ga ako je skoro isto dobar. U raspored ulazi PRVI pokusaj; posle
// promasaja se i dalje trazi resenje, ali se ne broji ponovo.
// iOS: `ViewModels/MistakePracticeViewModel.swift`.

enum class MistakePhase { PLAYING, CHECKING, UNVERIFIED, WRONG, SOLVED, SHOWN, FINISHED }

class MistakePracticeViewModel(application: Application) : AndroidViewModel(application) {

    private val archive = GameArchive.getInstance(application)
    private val soundManager = SoundManager(application)
    private val hapticManager = HapticManager(application)

    /** Pozicije i potezi koji se citaju; pokvaren zapis se preskace umesto da zaustavi vezbu. */
    val queue: List<SavedMistake> = archive.due().filter { mistake ->
        GameState.fromFEN(mistake.fen)?.let { ChessMove.fromUCI(mistake.better, it) } != null
    }

    var index by mutableIntStateOf(0)
        private set
    var phase by mutableStateOf(MistakePhase.PLAYING)
        private set
    var state by mutableStateOf(GameState.initial())
        private set
    var lastMove by mutableStateOf<ChessMove?>(null)
        private set
    var selected by mutableStateOf<Position?>(null)
        private set
    var legalMoves by mutableStateOf<List<ChessMove>>(emptyList())
        private set
    /** Resenje je bilo drugi dobar potez, ne potez motora. */
    var foundAlternative by mutableStateOf(false)
        private set
    var correctCount by mutableIntStateOf(0)
        private set
    var playerColor by mutableStateOf(PieceColor.WHITE)
        private set
    /** Zapis odigranog i boljeg poteza (srpska slova; prikaz ih prevodi). */
    var playedNotation by mutableStateOf("")
        private set
    var betterNotation by mutableStateOf("")
        private set

    val canMove: Boolean get() = phase == MistakePhase.PLAYING || phase == MistakePhase.WRONG || phase == MistakePhase.UNVERIFIED

    private val current: SavedMistake? get() = queue.getOrNull(index)
    private var recorded = false
    private var job: Job? = null

    init {
        load()
    }

    private fun load() {
        job?.cancel()
        clearSelection()
        lastMove = null
        recorded = false
        foundAlternative = false
        val mistake = current
        val start = mistake?.let { GameState.fromFEN(it.fen) }
        if (start == null) {
            phase = MistakePhase.FINISHED
            return
        }
        fun notation(uci: String) =
            ChessMove.fromUCI(uci, start)?.let { start.applying(it).moveNotations.lastOrNull() } ?: ""
        state = start
        playerColor = start.currentTurn
        playedNotation = notation(mistake.played)
        betterNotation = notation(mistake.better)
        phase = MistakePhase.PLAYING
    }

    fun next() {
        index += 1
        load()
    }

    fun tap(position: Position) {
        if (!canMove) return
        val move = legalMoves.firstOrNull { it.to == position && !isUnderpromotion(it) }
        val piece = state.board[position.row][position.col]
        if (move != null) {
            attempt(move)
        } else if (piece != null && piece.color == state.currentTurn) {
            phase = MistakePhase.PLAYING
            selected = position
            legalMoves = MoveGenerator.legalMoves(piece.color, state).filter { it.from == position }
            hapticManager.selection()
        } else {
            clearSelection()
        }
    }

    private fun clearSelection() {
        selected = null
        legalMoves = emptyList()
    }

    /** Promocija ide u damu, osim kad je bas slabija promocija bolji potez. */
    private fun isUnderpromotion(move: ChessMove): Boolean {
        val flag = move.flag as? MoveFlag.Promotion ?: return false
        val better = current?.better
        if (better != null && better.startsWith(move.uci.take(4))) return move.uci != better
        return flag.pieceType != PieceType.QUEEN
    }

    private fun attempt(move: ChessMove) {
        val mistake = current ?: return
        val before = state
        val after = before.applying(move)
        state = after
        lastMove = move
        clearSelection()
        soundManager.playMove()

        if (move.uci == mistake.better) return finish()
        if (move.uci == mistake.played) return reject(before)

        phase = MistakePhase.CHECKING
        job = viewModelScope.launch {
            val eval = evaluate(after)
            if (eval == null) {
                // Motor nije odgovorio: potez nije ni tacan ni pogresan, pa se nista ne upisuje.
                state = before
                lastMove = null
                phase = MistakePhase.UNVERIFIED
            } else if (GameAnalysis.cpLoss(EngineScore.Cp(mistake.scoreBefore), eval.score) < ACCEPTED_LOSS) {
                foundAlternative = true
                finish()
            } else {
                reject(before)
            }
        }
    }

    /** Pretraga pre nego sto motor ucita mrezu gasi proces, pa se prvo ceka spremnost. */
    private suspend fun evaluate(position: GameState): PositionEval? = withContext(Dispatchers.Default) {
        if (!StockfishEngine.engineStarted || !StockfishEngine.waitUntilReady()) null
        else StockfishEngine.evaluate(position.fen)
    }

    private fun finish() {
        if (!recorded) correctCount += 1
        record(correct = true)
        phase = MistakePhase.SOLVED
        hapticManager.success()
    }

    private fun reject(before: GameState) {
        record(correct = false)
        phase = MistakePhase.CHECKING // potez se kratko vidi, pa se vraca
        hapticManager.warning()
        job = viewModelScope.launch {
            delay(650)
            state = before
            lastMove = null
            phase = MistakePhase.WRONG
        }
    }

    private fun record(correct: Boolean) {
        val mistake = current ?: return
        if (recorded) return
        archive.answer(mistake.id, correct)
        recorded = true
    }

    fun showSolution() {
        val mistake = current ?: return
        if (!canMove) return
        val start = GameState.fromFEN(mistake.fen) ?: return
        val move = ChessMove.fromUCI(mistake.better, start) ?: return
        record(correct = false)
        clearSelection()
        state = start.applying(move)
        lastMove = move
        soundManager.playMove()
        phase = MistakePhase.SHOWN
    }

    /** Zove se kad se ekran zatvori: provera ne sme da drzi motor ni da upise zakasneo ishod. */
    fun close() {
        job?.cancel()
        soundManager.release()
    }

    private companion object {
        /** Najveci gubitak (cp) sa kojim je i drugi potez dobar. Isti prag kao klasa „dobar". */
        const val ACCEPTED_LOSS = 50
    }
}
