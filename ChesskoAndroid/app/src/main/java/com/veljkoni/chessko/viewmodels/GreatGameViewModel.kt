package com.veljkoni.chessko.viewmodels

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veljkoni.chessko.logic.GreatGameLibrary
import com.veljkoni.chessko.logic.HapticManager
import com.veljkoni.chessko.logic.MoveGenerator
import com.veljkoni.chessko.logic.SoundManager
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.GreatGame
import com.veljkoni.chessko.models.GreatGameText
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.Position
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// MARK: - Tok jedne poznate partije
//
// Potezi izmedju kljucnih mesta igraju se sami; na kljucnom mestu igrac trazi potez majstora.
// Jednako dobar potez se prima. „Iz prve" je bez promasaja i bez pomoci.
// iOS: `ViewModels/GreatGameViewModel.swift`.

enum class GreatGamePhase { INTRO, PLAYING, ASKING, CHECKING, WRONG, SOLVED, SHOWN, FINISHED, REVIEW }

class GreatGameViewModel(
    application: Application,
    val game: GreatGame,
    val text: GreatGameText
) : AndroidViewModel(application) {

    private val library = GreatGameLibrary.getInstance(application)
    private val soundManager = SoundManager(application)
    private val hapticManager = HapticManager(application)
    private val states: List<GameState>
    private val moves: List<ChessMove>

    init {
        val replay = game.replay()
        states = replay.states
        moves = replay.moves
    }

    var phase by mutableStateOf(GreatGamePhase.INTRO)
        private set
    /** Broj polupoteza na tabli. */
    var ply by mutableIntStateOf(game.cover)
        private set
    var index by mutableIntStateOf(0)
        private set
    /** Po jedan ishod za svako predjeno pitanje: `true` = iz prve. */
    var marks by mutableStateOf<List<Boolean>>(emptyList())
        private set
    /** Igrac je nasao drugi, jednako dobar potez. */
    var foundAlternative by mutableStateOf(false)
        private set
    var hinted by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Position?>(null)
        private set
    var legalMoves by mutableStateOf<List<ChessMove>>(emptyList())
        private set
    /** Pokusaj koji se kratko vidi na tabli pre nego sto se vrati. */
    private var attempt by mutableStateOf<Pair<GameState, ChessMove>?>(null)

    private var clean = true
    private var job: Job? = null

    val state: GameState get() = attempt?.first ?: states[ply]
    val lastMove: ChessMove? get() = attempt?.second ?: moves.getOrNull(ply - 1)
    val isFlipped: Boolean get() = game.master == PieceColor.BLACK
    val canMove: Boolean get() = phase == GreatGamePhase.ASKING || phase == GreatGamePhase.WRONG
    val hits: Int get() = marks.count { it }
    val total: Int get() = game.moments.size
    val length: Int get() = moves.size
    val note: String get() = text.notes[index]

    /** Zapis poslednjeg poteza partije (srpska slova; prikaz ih prevodi). */
    val notation: String get() = if (ply > 0) states[ply].moveNotations.lastOrNull() ?: "" else ""

    /** „14. Td1" / „14… De6" za polupotez na tabli. */
    val moveLabel: String?
        get() {
            if (ply == 0) return null
            val n = ply - 1
            return "${n / 2 + 1}${if (n % 2 == 0) "." else "…"} ${locMove(notation)}"
        }

    /** Objasnjenje uz potez koji se gleda u pregledu. */
    val reviewNote: String?
        get() = if (ply == length) text.ending
        else game.moments.indexOfFirst { it.ply + 1 == ply }.takeIf { it >= 0 }?.let { text.notes[it] }

    private val target: Int get() = if (index < total) game.moments[index].ply else length

    // MARK: Tok

    fun begin() {
        ply = game.start
        index = 0
        marks = emptyList()
        run()
    }

    fun next() {
        index += 1
        run()
    }

    private fun run() {
        clearSelection()
        foundAlternative = false
        hinted = false
        clean = true
        phase = GreatGamePhase.PLAYING
        val interval = GreatGame.stepInterval(target - ply)
        job?.cancel()
        job = viewModelScope.launch {
            delay(350)
            while (ply < target) {
                step(sound = interval > 300)
                delay(interval)
            }
            arrive()
        }
    }

    fun skip() {
        if (phase != GreatGamePhase.PLAYING) return
        job?.cancel()
        ply = target
        arrive()
    }

    private fun arrive() {
        if (index < total) {
            phase = GreatGamePhase.ASKING
        } else {
            library.record(game, hits)
            phase = GreatGamePhase.FINISHED
            hapticManager.success()
        }
    }

    /** Sledeci potez partije na tabli; klizanje figure radi sama tabla (`lastMove`). */
    private fun step(sound: Boolean) {
        val move = moves[ply]
        if (sound) {
            if (states[ply].board[move.to.row][move.to.col] == null) soundManager.playMove() else soundManager.playCapture()
        }
        ply += 1
    }

    // MARK: Pogadjanje

    fun tap(position: Position) {
        if (!canMove) return
        val move = legalMoves.firstOrNull { it.to == position }
        val piece = state.board[position.row][position.col]
        if (move != null) {
            guess(move)
        } else if (piece != null && piece.color == game.master) {
            select(position)
            hapticManager.selection()
        } else {
            clearSelection()
        }
    }

    private fun select(position: Position) {
        selected = position
        legalMoves = MoveGenerator.legalMoves(game.master, states[ply]).filter { it.from == position }
    }

    private fun clearSelection() {
        selected = null
        legalMoves = emptyList()
    }

    private fun guess(move: ChessMove) {
        clearSelection()
        if (move.uci == moves[ply].uci) {
            step(sound = true)
            settle(clean, GreatGamePhase.SOLVED)
            return
        }
        val isGood = move.uci in game.moments[index].also
        attempt = states[ply].applying(move) to move
        phase = GreatGamePhase.CHECKING
        soundManager.playMove()
        if (!isGood) {
            clean = false
            hapticManager.warning()
        }
        job?.cancel()
        job = viewModelScope.launch {
            delay(650)
            attempt = null
            if (isGood) {
                foundAlternative = true
                step(sound = true)
                settle(clean, GreatGamePhase.SOLVED)
            } else {
                phase = GreatGamePhase.WRONG
            }
        }
    }

    private fun settle(hit: Boolean, newPhase: GreatGamePhase) {
        marks = marks + hit
        phase = newPhase
        if (newPhase == GreatGamePhase.SOLVED) hapticManager.success()
    }

    /** Prvo pokaze koja figura igra, pa tek onda ceo potez. */
    fun help() {
        if (!canMove) return
        clean = false
        if (hinted) {
            clearSelection()
            step(sound = true)
            settle(false, GreatGamePhase.SHOWN)
        } else {
            hinted = true
            select(moves[ply].from)
        }
    }

    // MARK: Pregled

    fun review() {
        job?.cancel()
        clearSelection()
        phase = GreatGamePhase.REVIEW
        ply = 0
    }

    fun show(newPly: Int) {
        if (phase == GreatGamePhase.REVIEW) ply = newPly.coerceIn(0, length)
    }

    /** Pravi se kroz `remember`, pa se zvuk i tok oslobadjaju kad se ekran zatvori. */
    fun close() {
        job?.cancel()
        soundManager.release()
    }
}
