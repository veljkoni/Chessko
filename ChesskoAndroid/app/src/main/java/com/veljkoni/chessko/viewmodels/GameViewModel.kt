package com.veljkoni.chessko.viewmodels

import android.app.Application
import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veljkoni.chessko.logic.*
import com.veljkoni.chessko.models.*
import com.veljkoni.chessko.online.OnlineResult
import com.veljkoni.chessko.online.replayUci
import kotlinx.coroutines.Job
import java.util.IdentityHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GameMode {
    VS_COMPUTER, LOCAL_FRIEND,

    /** Partija sa prijateljem preko interneta (`OnlineViewModel` drzi vezu). */
    ONLINE
}

/**
 * `saveKey` odredjuje slot u SharedPreferences u koji OVAJ primerak cuva i
 * cita partiju. Podrazumevano [FREE_PLAY_SAVE_KEY] -- tab Igra.
 *
 * Korak `game` Puta pravi sopstveni primerak sa [stepSaveKey]. Sa jednim
 * zajednickim kljucem bi taj primerak pri kreiranju ucitao partiju koju
 * korisnik ima u toku na tabu Igra i prvim potezom je pregazio -- `save()`
 * upisuje celu partiju posle SVAKOG poteza.
 */
class GameViewModel(
    application: Application,
    private val saveKey: String = FREE_PLAY_SAVE_KEY
) : AndroidViewModel(application) {

    companion object {
        const val FREE_PLAY_SAVE_KEY = "saved_game"

        /** Slot online partije -- preziveva gasenje aplikacije dok partija traje. */
        const val ONLINE_SAVE_KEY = "saved_game.online"

        private const val STEP_SAVE_PREFIX = "saved_game.step."

        /**
         * Korak dobija SOPSTVENI slot. Sa jednim kljucem bi drugi primerak
         * modela ucitao partiju koju korisnik ima u toku na tabu Igra i prvim
         * potezom je pregazio -- model snima celu partiju posle SVAKOG poteza.
         */
        fun stepSaveKey(stepId: String) = "$STEP_SAVE_PREFIX$stepId"

        /**
         * Brise sacuvanu partiju KORAKA sa diska, bez potrebe za zivim
         * primerkom modela. Zavrsen `game` korak ostaje klikabilan
         * (`PathView`: `clickable = state != LOCKED`, a `COMPLETED != LOCKED`),
         * pa drugi ulazak u isti korak pravi NOV primerak (`remember(stepId)`)
         * ciji `init` sinhrono ucita staru ZAVRSENU partiju sa diska -- tek
         * asinhroni `LaunchedEffect(stepId)` je posle toga resetuje, pa
         * korisnik nakratko vidi staru gotovu tablu. iOS ovo resava brisanjem
         * ODMAH po zavrsetku koraka (`GameViewModel.clearStepSave()`,
         * `Chessko/ViewModels/GameViewModel.swift:814`, zvano iz
         * `StepGameView.swift:133`) -- isti obrazac ovde, pozvano odmah posle
         * `progressStore.completeStep(stepId)`.
         */
        fun clearStepSave(context: Context, stepId: String) {
            val prefs = context.getSharedPreferences("chessko_save", Context.MODE_PRIVATE)
            prefs.edit().remove(stepSaveKey(stepId)).apply()
        }
    }

    /// Izvedeno iz `saveKey`, ne zasebno stanje -- nema dva izvora istine o
    /// tome da li je ovaj primerak partija koraka Puta ili slobodna partija.
    // Samo kljuc koraka: online primerak (`ONLINE_SAVE_KEY`) NIJE korak Puta.
    val isStepGame: Boolean
        get() = saveKey.startsWith(STEP_SAVE_PREFIX)

    /// Tezina koju propisuje `game` korak Puta (postavlja je `startStepGame`).
    /// Kad je postavljena, ima prednost nad globalnim podesavanjem korisnika
    /// -- bez ovoga bi `startStepGame` morao da pise u `SettingsManager`, a to
    /// bi pregazilo tezinu koju je korisnik izabrao za slobodnu partiju na
    /// tabu Igra (i obrnuto, sledeca slobodna partija bi nasledila tezinu
    /// koraka).
    // `mutableStateOf`, NE obican `var`: `startStepGame` ga postavlja u ISTOM
    // pozivu u kom cesto postavlja i `gameState` na NOVU ALI STRUKTURNO JEDNAKU
    // vrednost (fresh `game` korak bez `startFEN`-a resetuje na `GameState.initial()`,
    // isto kao pocetna vrednost) -- Compose-ov `mutableStateOf` za `gameState`
    // koristi strukturnu jednakost i NE prijavljuje promenu kad je nova vrednost
    // `equals()` staroj, pa se ekran ne bi ponovo iscrtao ni zbog cega. Da je i
    // ovo obican `var`, kartica protivnika bi ostala zaglavljena na globalnoj
    // (pogresnoj) tezini sve dok neka DRUGA, stvarno razlicita promena stanja ne
    // izazove recompose iz nekog drugog razloga.
    /** Lik koga propisuje korak Puta (postavlja ga `startStepGame`). */
    private var stepOpponent: HumanOpponent? by mutableStateOf<HumanOpponent?>(null)

    private var stepDifficultyOverride: GameDifficulty? by mutableStateOf<GameDifficulty?>(null)

    private val soundManager = SoundManager(application)
    private val hapticManager = HapticManager(application)
    private val settings = SettingsManager.getInstance(application)

    // Game state (Observable via Compose state delegation)
    var gameState by mutableStateOf(GameState.initial())
        private set

    var selectedPosition by mutableStateOf<Position?>(null)
        private set

    var legalMovesForSelected by mutableStateOf<List<ChessMove>>(emptyList())
        private set

    var isThinking by mutableStateOf(false)
        private set

    var lastMove by mutableStateOf<ChessMove?>(null)
        private set

    var difficulty: GameDifficulty
        get() = stepDifficultyOverride ?: settings.difficulty
        set(value) {
            settings.updateDifficulty(value)
        }

    /** Lik protiv kog se igra; korak Puta uvek igra racunar. */
    var opponent: HumanOpponent?
        get() = if (stepDifficultyOverride != null || isStepGame) stepOpponent else settings.opponent
        set(value) {
            settings.updateOpponent(value)
        }

    var stockfishLevel: StockfishLevel
        get() = settings.stockfishLevel
        set(value) {
            settings.updateStockfishLevel(value)
        }

    var gameMode by mutableStateOf(GameMode.VS_COMPUTER)
    var playerColor by mutableStateOf(PieceColor.WHITE)

    // ── Online (igra preko interneta) ───────────────────────────────────
    /** Poziva se posle svakog SOPSTVENOG poteza u `ONLINE`: `ply` = broj poteza PRE ovog, `uci` sa slovom promocije. */
    var onLocalMove: ((Int, String) -> Unit)? = null

    /** Poziva se kad je tabla gotova po pravilima (mat, pat, remi) posle bilo kog poteza ili `replaceMoves`. */
    var onBoardFinished: (() -> Unit)? = null

    private var onlineCanMoveState by mutableStateOf(true)

    /** Postavlja ga `OnlineViewModel` iz `OnlineMachine.canAct`; gleda se samo u `ONLINE`. */
    var onlineCanMove: Boolean
        get() = onlineCanMoveState
        set(value) {
            onlineCanMoveState = value
            // Otvoren izbor promocije ne sme ostati mrtav kad masina prestane da dozvoljava poteze.
            if (gameMode == GameMode.ONLINE && !value && showPromotion) cancelPromotion()
        }

    /** Kraj online partije; dok je postavljen, tabla je u `ONLINE` zakljucana. */
    var onlineResult by mutableStateOf<OnlineResult?>(null)
        private set

    /** UCI potezi online partije -- definicija partije (kao na serveru i iOS-u); cuva se u slotu. */
    private var onlineMoves: List<String> = emptyList()

    private var aiJob: Job? = null

    var showPromotion by mutableStateOf(false)
    var promotionMove by mutableStateOf<ChessMove?>(null)

    // Undo history: pair of (gameState, lastMove) before the move was applied
    private val history = mutableStateListOf<Pair<GameState, ChessMove?>>()

    // Game review (move-by-move navigation)
    var viewingMoveIndex by mutableStateOf<Int?>(null)
        private set

    // Evaluation bar
    var evaluationScore by mutableDoubleStateOf(0.0)
        private set
    var evaluationMateIn by mutableStateOf<Int?>(null)
        private set

    val showEvalBar: Boolean
        get() = settings.showEvalBar

    init {
        load()
        updateEvaluation()
    }

    val allHistoryStates: List<Pair<GameState, ChessMove?>>
        get() {
            val list = mutableListOf<Pair<GameState, ChessMove?>>()
            if (history.isNotEmpty()) {
                list.add(Pair(history.first().first, null))
                for (i in 1 until history.size) {
                    val prevMove = history.getOrNull(i)?.second
                    list.add(Pair(history[i].first, prevMove))
                }
                list.add(Pair(gameState, lastMove))
            } else {
                list.add(Pair(gameState, lastMove))
            }
            return list
        }

    /** Partija za ekran analize: potezi se odigravaju ponovo od pocetne pozicije. */
    val analysisInput: AnalysisInput
        get() {
            val moves = playedMoves
            return AnalysisInput(
                replay = GameReplay(allHistoryStates.first().first, moves),
                mine = if (gameMode == GameMode.LOCAL_FRIEND) null else playerColor,
                archiveId = if (isStepGame) null
                else GameArchive.gameId(archivedOpponent, archivedSide, moves.map { it.uci })
            )
        }

    private val opponentPgnName: String
        get() = opponent?.rawValue?.replaceFirstChar { it.uppercase() } ?: HumanOpponent.COMPUTER_NAME

    /** Potezi od pocetne pozicije; staje ako sacuvan zapis negde nema potez. */
    private val playedMoves: List<ChessMove>
        get() = allHistoryStates.drop(1).map { it.second }.takeWhile { it != null }.filterNotNull()

    private val archivedOpponent: ArchivedOpponent
        get() = when (gameMode) {
            GameMode.VS_COMPUTER -> ArchivedOpponent.COMPUTER
            GameMode.LOCAL_FRIEND -> ArchivedOpponent.FRIEND
            GameMode.ONLINE -> ArchivedOpponent.ONLINE
        }

    private val archivedSide: Boolean?
        get() = if (gameMode == GameMode.LOCAL_FRIEND) null else playerColor == PieceColor.WHITE

    /** Upisuje zavrsenu partiju u arhivu. `loser == null` je remi. Koraci Puta ne ulaze. */
    private fun archiveGame(loser: PieceColor?) {
        if (isStepGame) return
        val result = when {
            loser == null -> ArchivedResult.DRAW
            gameMode == GameMode.LOCAL_FRIEND ->
                if (loser == PieceColor.WHITE) ArchivedResult.BLACK_WON else ArchivedResult.WHITE_WON
            loser == playerColor -> ArchivedResult.LOSS
            else -> ArchivedResult.WIN
        }
        GameArchive.getInstance(getApplication())
            .add(
                archivedOpponent, archivedSide, result, playedMoves.map { it.uci },
                person = if (gameMode == GameMode.VS_COMPUTER) opponent else null
            )
    }

    /** Kraj na tabli ili predaja; ne radi nista dok partija traje. */
    private fun archiveIfFinished() {
        when (val status = gameState.status) {
            is GameStatus.Checkmate -> archiveGame(status.color)
            is GameStatus.Resigned -> archiveGame(status.color)
            is GameStatus.Draw -> archiveGame(null)
            is GameStatus.Playing, is GameStatus.Check -> Unit
        }
    }

    val displayState: GameState
        get() {
            val idx = viewingMoveIndex ?: return gameState
            val states = allHistoryStates
            return if (idx in states.indices) states[idx].first else gameState
        }

    val displayLastMove: ChessMove?
        get() {
            val idx = viewingMoveIndex ?: return lastMove
            val states = allHistoryStates
            return if (idx in states.indices) states[idx].second else lastMove
        }

    val isReviewing: Boolean
        get() = viewingMoveIndex != null && viewingMoveIndex != (allHistoryStates.size - 1)

    val currentReviewMoveIndex: Int
        get() = viewingMoveIndex ?: (allHistoryStates.size - 1)

    val totalReviewMoves: Int
        get() = maxOf(0, allHistoryStates.size - 1)

    val canStepBackward: Boolean
        get() = currentReviewMoveIndex > 0

    val canStepForward: Boolean
        get() = viewingMoveIndex != null && viewingMoveIndex!! < (allHistoryStates.size - 1)

    fun goToStart() {
        if (allHistoryStates.isNotEmpty()) {
            viewingMoveIndex = 0
            updateEvaluation()
        }
    }

    fun stepBackward() {
        val current = viewingMoveIndex ?: (allHistoryStates.size - 1)
        if (current > 0) {
            viewingMoveIndex = current - 1
            updateEvaluation()
        }
    }

    fun stepForward() {
        val current = viewingMoveIndex ?: (allHistoryStates.size - 1)
        if (current < allHistoryStates.size - 1) {
            val next = current + 1
            viewingMoveIndex = if (next == allHistoryStates.size - 1) null else next
            updateEvaluation()
        }
    }

    fun goToEnd() {
        viewingMoveIndex = null
        updateEvaluation()
    }

    fun goToMove(moveNumber: Int) {
        val states = allHistoryStates
        if (moveNumber in states.indices) {
            viewingMoveIndex = if (moveNumber == states.size - 1) null else moveNumber
            updateEvaluation()
        }
    }

    fun updateEvaluation() {
        val targetState = displayState
        viewModelScope.launch(Dispatchers.Default) {
            val (score, mate) = ChessAI.evaluatePosition(targetState)
            withContext(Dispatchers.Main) {
                evaluationScore = score
                evaluationMateIn = mate
            }
        }
    }

    val activePlayerColor: PieceColor
        get() = if (gameMode == GameMode.LOCAL_FRIEND) gameState.currentTurn else playerColor

    val isPlayerTurn: Boolean
        get() = if (gameMode == GameMode.ONLINE) {
            onlineResult == null && onlineCanMove && !isGameOver && !isReviewing &&
                gameState.currentTurn == playerColor
        } else if (gameMode == GameMode.LOCAL_FRIEND) {
            !isGameOver && !isThinking && !isReviewing
        } else {
            gameState.currentTurn == playerColor && !isThinking && !isReviewing
        }

    val isGameOver: Boolean
        get() = when (gameState.status) {
            is GameStatus.Checkmate, is GameStatus.Draw, is GameStatus.Resigned -> true
            else -> false
        }

    val canUndo: Boolean
        get() = gameMode != GameMode.ONLINE && history.isNotEmpty() && !isThinking && !isGameOver && !isReviewing

    // Online: predaju vodi OnlineMachine (Task 13/14), ne ovaj model.
    val canResign: Boolean
        get() = gameMode != GameMode.ONLINE && !isGameOver && !isThinking && (history.isNotEmpty() || gameState.moveNotations.isNotEmpty())

    val isFlipped: Boolean
        get() = if (gameMode == GameMode.LOCAL_FRIEND) {
            if (SettingsManager.getInstance(getApplication()).rotateBoardInLocalPlay) {
                // Posle mata niko nije na potezu, pa tabla ostaje okrenuta onome ko je matirao.
                val mated = gameState.status as? GameStatus.Checkmate
                (mated?.color?.opposite ?: gameState.currentTurn) == PieceColor.BLACK
            } else {
                playerColor == PieceColor.BLACK
            }
        } else {
            playerColor == PieceColor.BLACK
        }

    fun resign() {
        if (!canResign) return
        val loser = activePlayerColor
        gameState = gameState.copy(status = GameStatus.Resigned(loser))
        viewingMoveIndex = null
        save()
        soundManager.playCheckmate()
        hapticManager.warning()
        updateEvaluation()

        // Predaja u koraku Puta se NE upisuje u statistiku -- to je jedini
        // predvidjen izlaz iz koraka koji se ne moze dobiti. Odigrana partija
        // u koraku (mat/remi, ispod u `triggerAudioAndHapticFeedback`) se broji
        // normalno, kao i svaka druga partija.
        if (gameMode == GameMode.VS_COMPUTER && !hasRecordedGameEnd && !isStepGame) {
            hasRecordedGameEnd = true
            val stats = StatsManager.getInstance(getApplication())
            if (loser == playerColor) {
                stats.recordGameLost()
            } else {
                stats.recordGameWon(difficulty)
            }
        }
        archiveIfFinished()
    }

    fun tap(position: Position) {
        if (isReviewing) {
            // Auto-return to live game on tap
            goToEnd()
            return
        }
        if (!isPlayerTurn || isGameOver) return

        val selected = selectedPosition
        if (selected != null) {
            val move = legalMovesForSelected.firstOrNull { it.to == position }
            if (move != null) {
                handleMove(move)
                return
            }
        }

        val piece = gameState.board[position.row][position.col]
        if (piece != null && piece.color == activePlayerColor) {
            if (selectedPosition != position) {
                hapticManager.selection()
            }
            selectedPosition = position
            legalMovesForSelected = MoveGenerator.legalMoves(activePlayerColor, gameState)
                .filter { it.from == position }
        } else {
            selectedPosition = null
            legalMovesForSelected = emptyList()
        }
    }

    private fun handleMove(move: ChessMove) {
        val settings = SettingsManager.getInstance(getApplication())
        if (move.flag is MoveFlag.Promotion) {
            if (settings.autoPromoteToQueen) {
                execute(ChessMove(move.from, move.to, MoveFlag.Promotion(PieceType.QUEEN)))
            } else {
                // Wait for player to choose a piece
                promotionMove = move
                showPromotion = true
            }
        } else {
            execute(move)
        }
    }

    fun confirmPromotion(type: PieceType) {
        if (gameMode == GameMode.ONLINE && (!onlineCanMove || onlineResult != null)) {
            cancelPromotion() // nema poteza i nema onLocalMove dok masina ne moze da deluje
            return
        }
        val move = promotionMove ?: return
        promotionMove = null
        showPromotion = false
        execute(ChessMove(move.from, move.to, MoveFlag.Promotion(type)))
    }

    fun cancelPromotion() {
        promotionMove = null
        showPromotion = false
        selectedPosition = null
        legalMovesForSelected = emptyList()
    }

    private fun execute(move: ChessMove, addToHistory: Boolean = true, remote: Boolean = false) {
        val plyBefore = onlineMoves.size
        // Capture details BEFORE state change
        val capturedPiece = when (move.flag) {
            is MoveFlag.EnPassant -> {
                val dir = if (gameState.currentTurn == PieceColor.WHITE) 1 else -1
                gameState.board[move.to.row + dir][move.to.col]
            }
            else -> gameState.board[move.to.row][move.to.col]
        }
        val isCapture = capturedPiece != null

        if (addToHistory) {
            history.add(Pair(gameState, lastMove))
        }

        val newState = gameState.applying(move)
        gameState = newState
        lastMove = move
        viewingMoveIndex = null
        selectedPosition = null
        legalMovesForSelected = emptyList()

        // Play feedback
        triggerAudioAndHapticFeedback(newState, isCapture)

        save()
        updateEvaluation()

        if (gameMode == GameMode.ONLINE) {
            onlineMoves = onlineMoves + move.uci
            save()
            if (!remote) onLocalMove?.invoke(plyBefore, move.uci)
            if (isGameOver) onBoardFinished?.invoke()
            return
        }
        archiveIfFinished()
        if (!isGameOver) {
            triggerAI()
        }
    }

    fun undo() {
        if (!canUndo) return
        viewingMoveIndex = null

        if (gameMode == GameMode.LOCAL_FRIEND) {
            val last = history.removeLastOrNull()
            if (last != null) {
                gameState = last.first
                lastMove = last.second
                selectedPosition = null
                legalMovesForSelected = emptyList()
                soundManager.playMove()
                hapticManager.lightImpact()
                save()
                updateEvaluation()
            }
            return
        }

        // VS Computer: pop until we reach the player's turn
        while (history.isNotEmpty()) {
            val last = history.removeAt(history.lastIndex)
            if (last.first.currentTurn == playerColor) {
                gameState = last.first
                lastMove = last.second
                selectedPosition = null
                legalMovesForSelected = emptyList()
                soundManager.playMove()
                hapticManager.lightImpact()
                save()
                updateEvaluation()
                return
            }
        }
    }

    fun resetGame() {
        gameState = GameState.initial()
        selectedPosition = null
        legalMovesForSelected = emptyList()
        lastMove = null
        history.clear()
        viewingMoveIndex = null
        isThinking = false
        hasRecordedGameEnd = false
        onlineResult = null
        clearSave()
        updateEvaluation()
    }

    // ── Online (igra preko interneta) ───────────────────────────────────

    /**
     * Gradi tablu iz niza UCI poteza bez zvuka i animacije. Staje na prvom potezu koji se ne
     * razresava (nelegalan ili necitljiv) -- bez pada. Istoriju stanja drzi kao i `execute`
     * (`allHistoryStates` je izvor pregleda poteza i analize partije).
     */
    private fun rebuildQuietly(moves: List<String>) {
        val replay = replayUci(moves)
        onlineMoves = replay.applied
        promotionMove = null
        showPromotion = false
        viewingMoveIndex = null
        isThinking = false
        history.clear()
        history.addAll(replay.history)
        gameState = replay.state
        lastMove = replay.lastMove
        selectedPosition = null
        legalMovesForSelected = emptyList()
        save()
        updateEvaluation()
    }

    /** Pocinje (ili nastavlja posle ponovnog povezivanja) online partiju. */
    fun startOnlineGame(color: PieceColor, moves: List<String>) {
        gameMode = GameMode.ONLINE
        playerColor = color
        hasRecordedGameEnd = true // online se nikad ne upisuje u statistiku
        aiJob?.cancel()
        aiJob = null
        onlineResult = null
        rebuildQuietly(moves)
    }

    /**
     * Primenjuje potez protivnika. `false` (bez ikakve promene) ako nije protivnikov red,
     * partija je zakljucana ili potez nije legalan.
     */
    fun applyRemoteMove(uci: String): Boolean {
        if (gameMode != GameMode.ONLINE || onlineResult != null || isGameOver) return false
        if (gameState.currentTurn == playerColor) return false
        val move = ChessMove.fromUCI(uci, gameState) ?: return false
        execute(move, addToHistory = true, remote = true)
        return true
    }

    /** Zamenjuje tablu tacno ovim potezima (stanje sa servera posle sinhronizacije). */
    fun replaceMoves(moves: List<String>) {
        if (gameMode != GameMode.ONLINE || onlineResult != null) return
        rebuildQuietly(moves)
        if (isGameOver) onBoardFinished?.invoke()
    }

    /** Zakljucava online partiju i brise njen slot da je sledece pokretanje ne otvori. */
    fun endOnline(result: OnlineResult) {
        if (gameMode != GameMode.ONLINE) return
        onlineResult = result
        selectedPosition = null
        legalMovesForSelected = emptyList()
        promotionMove = null
        showPromotion = false
        when (result) {
            OnlineResult.DRAW_AGREED -> {
                gameState = gameState.copy(status = GameStatus.Draw(DrawReason.Agreement))
                soundManager.playMove()
                hapticManager.warning()
            }
            OnlineResult.OPPONENT_RESIGNED -> {
                val opponent = if (playerColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
                gameState = gameState.copy(status = GameStatus.Resigned(opponent))
                soundManager.playCheckmate()
                hapticManager.success()
            }
            OnlineResult.I_RESIGNED -> {
                gameState = gameState.copy(status = GameStatus.Resigned(playerColor))
                soundManager.playCheckmate()
                hapticManager.warning()
            }
            // Kraj na vreme: status table se ne menja (prikaz je Task 10).
            OnlineResult.BOARD, OnlineResult.ABORTED,
            OnlineResult.I_FLAGGED, OnlineResult.OPPONENT_FLAGGED, OnlineResult.FIRST_MOVE_EXPIRED -> Unit
        }
        // Istek vremena se na tabli ne vidi, pa se rezultat kaze izricito; prekinuta partija ne ulazi.
        when (result) {
            OnlineResult.I_FLAGGED -> archiveGame(playerColor)
            OnlineResult.OPPONENT_FLAGGED -> archiveGame(playerColor.opposite)
            OnlineResult.ABORTED, OnlineResult.FIRST_MOVE_EXPIRED -> Unit
            OnlineResult.BOARD, OnlineResult.DRAW_AGREED,
            OnlineResult.OPPONENT_RESIGNED, OnlineResult.I_RESIGNED -> archiveIfFinished()
        }
        clearSave()
        updateEvaluation()
    }

    fun generatePGN(): String {
        val sb = StringBuilder()
        sb.appendLine("[Event \"Chessko Game\"]")
        sb.appendLine("[Site \"Chessko App\"]")
        sb.appendLine("[Date \"${java.time.LocalDate.now()}\"]")
        sb.appendLine("[White \"${if (gameMode == GameMode.LOCAL_FRIEND) "Player 1" else if (playerColor == PieceColor.WHITE) "Player" else if (gameMode == GameMode.ONLINE) "Friend" else opponentPgnName}\"]")
        sb.appendLine("[Black \"${if (gameMode == GameMode.LOCAL_FRIEND) "Player 2" else if (playerColor == PieceColor.BLACK) "Player" else if (gameMode == GameMode.ONLINE) "Friend" else opponentPgnName}\"]")

        val result = when (val s = gameState.status) {
            is GameStatus.Checkmate -> if (s.color == PieceColor.WHITE) "0-1" else "1-0"
            is GameStatus.Resigned -> if (s.color == PieceColor.WHITE) "0-1" else "1-0"
            is GameStatus.Draw -> "1/2-1/2"
            else -> "*"
        }
        sb.appendLine("[Result \"$result\"]")
        sb.appendLine()

        val notations = gameState.moveNotations
        for (i in notations.indices) {
            if (i % 2 == 0) {
                sb.append("${i / 2 + 1}. ")
            }
            sb.append("${MoveNotation.english(notations[i])} ")
        }
        if (notations.isNotEmpty()) {
            sb.append(result)
        }

        return sb.toString().trim()
    }

    fun newGame(mode: GameMode, color: PieceColor) {
        gameMode = mode
        playerColor = color
        resetGame()
        if (mode == GameMode.VS_COMPUTER && playerColor == PieceColor.BLACK) {
            triggerAI()
        }
    }

    /** Igrac je dobio partiju (mat ili predaja protivnika). */
    val playerWon: Boolean
        get() = when (val s = gameState.status) {
            is GameStatus.Checkmate -> s.color != playerColor
            is GameStatus.Resigned -> s.color != playerColor
            else -> false
        }

    /**
     * Priprema partiju za `game` korak Puta.
     *
     * NAMERNO ne zove `newGame()`: on tezinu upisuje kroz `SettingsManager`
     * (globalno podesavanje), pa bi njome pregazio tezinu koju bira korisnik
     * za slobodnu partiju na tabu Igra. Ovaj primerak umesto toga postavlja
     * [stepDifficultyOverride] -- slobodna partija ga nikad ne vidi.
     *
     * Zapoceta partija IZ ISTOG koraka (isti `saveKey`) se nastavlja -- `load()`
     * u `init`-u je vec ucitao stanje sa diska. Zavrsena se NE nastavlja:
     * ulazak u vec odigran korak bi inace zavrsio na gotovoj tabli bez ijednog
     * poteza koji se moze odigrati -- korak se moze odigrati ponovo.
     */
    fun startStepGame(difficulty: GameDifficulty, startFEN: String?, opponent: HumanOpponent? = null) {
        stepOpponent = opponent
        stepDifficultyOverride = difficulty
        gameMode = GameMode.VS_COMPUTER

        if (gameState.moveNotations.isNotEmpty() && !isGameOver) {
            return // nastavak vec ucitane, nezavrsene partije koraka
        }

        hasRecordedGameEnd = false
        viewingMoveIndex = null
        history.clear()
        selectedPosition = null
        legalMovesForSelected = emptyList()
        showPromotion = false
        promotionMove = null
        lastMove = null
        isThinking = false

        // Neispravan FEN ne sme da ostavi korak bez table.
        val start = startFEN?.let { GameState.fromFEN(it) } ?: GameState.initial()
        // Igrac vodi stranu koja je na potezu u startnoj poziciji -- bez ovoga
        // bi korak sa startFEN-om u kome je crni na potezu odmah cekao potez
        // igraca koji tu stranu uopste ne igra. Danas su sve pozicije u
        // curriculum.json sa belim na potezu.
        playerColor = start.currentTurn
        gameState = start

        save() // slot koraka postoji od prvog trenutka, ne tek od prvog poteza
        updateEvaluation()

        if (gameMode == GameMode.VS_COMPUTER && gameState.currentTurn != playerColor) {
            triggerAI()
        }
    }

    private fun triggerAI() {
        if (gameMode != GameMode.VS_COMPUTER) return
        if (gameState.currentTurn == playerColor) return
        if (isThinking) return

        isThinking = true

        val capturedState = gameState
        val capturedColor = gameState.currentTurn
        val currentDifficulty = difficulty
        val currentStockfishLevel = stockfishLevel

        val person = opponent
        val ply = history.size

        aiJob = viewModelScope.launch {
            delay(if (person == null) 300L else Random.nextLong(400, 1100))
            
            // Calculate best move on background thread
            val move = withContext(Dispatchers.Default) {
                val human = person?.move(getApplication(), capturedState, ply)
                if (human != null) {
                    human
                } else if (currentDifficulty == GameDifficulty.STOCKFISH) {
                    if (StockfishEngine.engineStarted) {
                        val uciMove = StockfishEngine.getBestMove(capturedState.fen, currentStockfishLevel.depth)
                        if (uciMove != null) {
                            parseUCIMove(uciMove, capturedState)
                        } else {
                            ChessAI(ChessAI.Difficulty.MEDIUM).bestMove(capturedColor, capturedState)
                        }
                    } else {
                        ChessAI(ChessAI.Difficulty.MEDIUM).bestMove(capturedColor, capturedState)
                    }
                } else {
                    val aiDiff = when (currentDifficulty) {
                        GameDifficulty.BEGINNER -> ChessAI.Difficulty.BEGINNER
                        GameDifficulty.EASY -> ChessAI.Difficulty.EASY
                        GameDifficulty.MEDIUM -> ChessAI.Difficulty.MEDIUM
                        GameDifficulty.HARD -> ChessAI.Difficulty.HARD
                        else -> ChessAI.Difficulty.MEDIUM
                    }
                    ChessAI(aiDiff).bestMove(capturedColor, capturedState)
                }
            }

            isThinking = false

            if (move != null && capturedState == gameState && gameMode == GameMode.VS_COMPUTER) {
                execute(move)
            }
        }
    }

    private fun parseUCIMove(uci: String, state: GameState): ChessMove? {
        if (uci.length < 4) return null
        val fromCol = uci[0] - 'a'
        val fromRow = 7 - (uci[1] - '1')
        val toCol = uci[2] - 'a'
        val toRow = 7 - (uci[3] - '1')

        if (fromCol !in 0..7 || fromRow !in 0..7 || toCol !in 0..7 || toRow !in 0..7) return null

        val from = Position(fromRow, fromCol)
        val to = Position(toRow, toCol)
        val legalMoves = MoveGenerator.legalMoves(state.currentTurn, state)

        if (uci.length >= 5) {
            val promType = when (uci[4]) {
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> PieceType.QUEEN
            }
            return legalMoves.firstOrNull { 
                it.from == from && it.to == to && it.flag is MoveFlag.Promotion && (it.flag as MoveFlag.Promotion).pieceType == promType 
            }
        }

        return legalMoves.firstOrNull { it.from == from && it.to == to }
    }

    private val statsManager = StatsManager.getInstance(application)
    private var hasRecordedGameEnd = false

    private fun triggerAudioAndHapticFeedback(state: GameState, isCapture: Boolean) {
        when (val status = state.status) {
            is GameStatus.Checkmate -> {
                soundManager.playCheckmate()
                hapticManager.success()
                if (!hasRecordedGameEnd && gameMode == GameMode.VS_COMPUTER) {
                    hasRecordedGameEnd = true
                    if (status.color != playerColor) {
                        statsManager.recordGameWon(difficulty)
                    } else {
                        statsManager.recordGameLost()
                    }
                }
            }
            is GameStatus.Draw -> {
                soundManager.playMove()
                hapticManager.warning()
                if (!hasRecordedGameEnd && gameMode == GameMode.VS_COMPUTER) {
                    hasRecordedGameEnd = true
                    statsManager.recordGameDrawn()
                }
            }
            is GameStatus.Check -> {
                soundManager.playCheck()
                hapticManager.warning()
            }
            is GameStatus.Playing -> {
                if (isCapture) {
                    soundManager.playCapture()
                    hapticManager.mediumImpact()
                } else {
                    soundManager.playMove()
                    hapticManager.lightImpact()
                }
            }
            is GameStatus.Resigned -> {
                soundManager.playCheckmate()
                hapticManager.warning()
            }
        }
    }

    /**
     * `fen` NEMA polje za status (mat/pat/remi/predaja) -- `GameState.fromFEN`
     * uvek vraca `GameStatus.Playing`, cak i za zavrsenu partiju. Bez ovoga
     * dugme "Analiziraj partiju" (`canAnalyzeGame`, `UiComponents.kt`) posle
     * rekreacije `Activity`-ja (rotacija, promena sistemske teme) nestaje --
     * `isGameOver` cita bas ovo polje. Status se zato serijalizuje ODVOJENO
     * od FEN-a, ne izvodi iz njega.
     */
    private fun statusToJson(status: GameStatus): JSONObject {
        val json = JSONObject()
        when (status) {
            is GameStatus.Playing -> json.put("type", "PLAYING")
            is GameStatus.Check -> {
                json.put("type", "CHECK")
                json.put("color", status.color.name)
            }
            is GameStatus.Checkmate -> {
                json.put("type", "CHECKMATE")
                json.put("color", status.color.name)
            }
            is GameStatus.Draw -> {
                json.put("type", "DRAW")
                json.put("reason", drawReasonToName(status.reason))
            }
            is GameStatus.Resigned -> {
                json.put("type", "RESIGNED")
                json.put("color", status.color.name)
            }
        }
        return json
    }

    private fun drawReasonToName(reason: DrawReason): String = when (reason) {
        is DrawReason.Stalemate -> "STALEMATE"
        is DrawReason.FiftyMoves -> "FIFTY_MOVES"
        is DrawReason.Repetition -> "REPETITION"
        is DrawReason.InsufficientMaterial -> "INSUFFICIENT_MATERIAL"
        is DrawReason.Agreement -> "AGREEMENT"
    }

    private fun drawReasonFromName(name: String): DrawReason? = when (name) {
        "STALEMATE" -> DrawReason.Stalemate
        "FIFTY_MOVES" -> DrawReason.FiftyMoves
        "REPETITION" -> DrawReason.Repetition
        "INSUFFICIENT_MATERIAL" -> DrawReason.InsufficientMaterial
        "AGREEMENT" -> DrawReason.Agreement
        else -> null
    }

    /**
     * `null` kad polje `status` u zapisu ne postoji (save napravljen PRE ove
     * izmene) ili je oblik neocekivan -- pozivalac (`load()`) tada pada na
     * `GameState.statusFromPosition`.
     */
    private fun statusFromJson(json: JSONObject?): GameStatus? {
        if (json == null) return null
        return try {
            when (json.getString("type")) {
                "PLAYING" -> GameStatus.Playing
                "CHECK" -> GameStatus.Check(PieceColor.valueOf(json.getString("color")))
                "CHECKMATE" -> GameStatus.Checkmate(PieceColor.valueOf(json.getString("color")))
                "DRAW" -> drawReasonFromName(json.getString("reason"))?.let { GameStatus.Draw(it) }
                "RESIGNED" -> GameStatus.Resigned(PieceColor.valueOf(json.getString("color")))
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun save() {
        // Posle kraja online partije slot se ne sme ponovo napraviti (relaunch bi je vratio kao zivu).
        if (gameMode == GameMode.ONLINE && onlineResult != null) return
        try {
            val json = JSONObject()
            json.put("fen", gameState.fen)
            json.put("status", statusToJson(gameState.status))
            json.put("gameMode", gameMode.name)
            json.put("playerColor", playerColor.name)

            lastMove?.let {
                val moveJson = JSONObject()
                moveJson.put("fromRow", it.from.row)
                moveJson.put("fromCol", it.from.col)
                moveJson.put("toRow", it.to.row)
                moveJson.put("toCol", it.to.col)
                json.put("lastMove", moveJson)
            }
            
            val notationsArray = JSONArray()
            for (notation in gameState.moveNotations) {
                notationsArray.put(notation)
            }
            json.put("moveNotations", notationsArray)
            if (gameMode == GameMode.ONLINE) json.put("onlineMoves", JSONArray(onlineMoves))
            
            val prefs = getApplication<Application>().getSharedPreferences("chessko_save", Context.MODE_PRIVATE)
            // Istorija se dodaje kao gotov tekst (vidi `savedHistory`).
            val text = json.toString().dropLast(1) + ",\"history\":" + savedHistory() + "}"
            prefs.edit().putString(saveKey, text).apply()
            Log.d("GameViewModel", "Game saved successfully!")
        } catch (e: Exception) {
            Log.e("GameViewModel", "Failed to save game state", e)
        }
    }

    private var historyEntryTexts = IdentityHashMap<Pair<GameState, ChessMove?>, String>()

    /**
     * Istorija kao JSON niz. Cuva se posle svakog poteza, na glavnoj niti, a stari unosi se ne menjaju:
     * svaki se zato prevodi u tekst samo jednom. Bez toga je potez u dugoj partiji kasnio ceo kadar.
     */
    private fun savedHistory(): String {
        val texts = IdentityHashMap<Pair<GameState, ChessMove?>, String>(history.size * 2)
        val array = history.joinToString(",", "[", "]") { entry ->
            val text = historyEntryTexts[entry] ?: JSONObject().apply {
                put("fen", entry.first.fen)
                entry.second?.let {
                    put("lastMove", JSONObject().put("fromRow", it.from.row).put("fromCol", it.from.col)
                        .put("toRow", it.to.row).put("toCol", it.to.col))
                }
            }.toString()
            texts[entry] = text
            text
        }
        historyEntryTexts = texts   // vraceni potezi ispadaju
        return array
    }

    /** Zapis cuva samo polja, pa se vrsta promocije prepoznaje po tabli posle poteza. */
    private fun GameState.moveLeadingTo(next: GameState): ChessMove? =
        MoveGenerator.legalMoves(currentTurn, this).firstOrNull { applyingForSearch(it).board == next.board }

    private fun GameState.moveLeadingTo(next: GameState, from: Position, to: Position): ChessMove? =
        MoveGenerator.legalMoves(currentTurn, this)
            .filter { it.from == from && it.to == to }
            .firstOrNull { applyingForSearch(it).board == next.board }

    private fun load() {
        try {
            val prefs = getApplication<Application>().getSharedPreferences("chessko_save", Context.MODE_PRIVATE)
            val savedString = prefs.getString(saveKey, null) ?: return
            val json = JSONObject(savedString)
            
            val savedFen = json.getString("fen")
            val savedState = GameState.fromFEN(savedFen) ?: return
            
            val savedMode = GameMode.valueOf(json.getString("gameMode"))
            val savedColor = PieceColor.valueOf(json.getString("playerColor"))

            // Online partija je definisana UCI listom: tihim ponavljanjem se vracaju
            // moveHistory, notacije i istorija stanja (analiza partije).
            if (savedMode == GameMode.ONLINE && json.has("onlineMoves")) {
                val arr = json.getJSONArray("onlineMoves")
                val moves = List(arr.length()) { arr.getString(it) }
                gameMode = savedMode
                playerColor = savedColor
                hasRecordedGameEnd = true
                rebuildQuietly(moves)
                return
            }
            
            val historyArray = json.getJSONArray("history")
            val tempHistory = mutableListOf<Pair<GameState, ChessMove?>>()
            
            for (i in 0 until historyArray.length()) {
                val entryJson = historyArray.getJSONObject(i)
                val entryFen = entryJson.getString("fen")
                val entryState = GameState.fromFEN(entryFen) ?: continue
                
                var entryMove: ChessMove? = null
                if (entryJson.has("lastMove")) {
                    val mJson = entryJson.getJSONObject("lastMove")
                    val from = Position(mJson.getInt("fromRow"), mJson.getInt("fromCol"))
                    val to = Position(mJson.getInt("toRow"), mJson.getInt("toCol"))
                    // `lastMove` je potez koji je DOVEO do ove pozicije, pa se razresava u
                    // prethodnoj. Do 2.8 se trazio u ovoj, gde nikad nije legalan, i posle
                    // ponovnog otvaranja aplikacije istorija je ostajala bez poteza.
                    entryMove = tempHistory.lastOrNull()?.first?.moveLeadingTo(entryState, from, to)
                }
                // Zapisi starijih verzija su ostajali bez poteza; nadje se po sledecoj poziciji.
                if (entryMove == null) entryMove = tempHistory.lastOrNull()?.first?.moveLeadingTo(entryState)
                tempHistory.add(Pair(entryState, entryMove))
            }
            
            var savedLastMove: ChessMove? = null
            if (json.has("lastMove")) {
                val lmJson = json.getJSONObject("lastMove")
                val from = Position(lmJson.getInt("fromRow"), lmJson.getInt("fromCol"))
                val to = Position(lmJson.getInt("toRow"), lmJson.getInt("toCol"))
                
                val prevState = if (tempHistory.isNotEmpty()) tempHistory.last().first else null
                if (prevState != null) {
                    savedLastMove = prevState.moveLeadingTo(savedState, from, to)
                }
            }

            if (savedLastMove == null) savedLastMove = tempHistory.lastOrNull()?.first?.moveLeadingTo(savedState)

            val savedMoveNotations = mutableListOf<String>()
            if (json.has("moveNotations")) {
                val notationsArray = json.getJSONArray("moveNotations")
                for (i in 0 until notationsArray.length()) {
                    savedMoveNotations.add(notationsArray.getString(i))
                }
            }
            
            // Fallback SAMO za zapise sacuvane PRE ove izmene, koji nemaju
            // polje "status". `GameState.statusFromPosition` prepoznaje mat i
            // pat, ali NE i `Draw(FiftyMoves)`/`Draw(Repetition)` -- ta dva
            // stanja se ne vide iz gole pozicije nego iz brojaca, koje
            // `statusFromPosition` namerno ne gleda (a `fromFEN` ionako ne
            // vraca punu `positionHistory`). Polutez SE od Faze 7 nosi kroz
            // FEN (`GameState.kt`, polje 5), pa ucitana partija bar nastavlja
            // da broji ka 50 poteza tamo gde je stala; samo prepoznavanje
            // vec ZAVRSENOG remija po tom pravilu ostaje na eksplicitnom
            // polju "status". Ni `Draw(InsufficientMaterial)` (pozicija
            // MOZE imati legalne poteze, npr. kralj+kralj, pa
            // `legalMoves.isEmpty()` ne pogadja) ni `Resigned` (predaja nema
            // trag na tabli). Takav stari zapis ostaje na tim ishodima
            // neprepoznat -- isto ponasanje kao PRE ove izmene, nije
            // regresija. Nov zapis uvek nosi eksplicitan "status", pa ovaj
            // fallback pogadja iskljucivo partije sacuvane starijom verzijom
            // aplikacije -- opadajuci skup.
            val savedStatus = statusFromJson(json.optJSONObject("status"))
                ?: GameState.statusFromPosition(savedState)

            gameState = savedState.copy(status = savedStatus, moveNotations = savedMoveNotations)
            gameMode = savedMode
            if (savedMode == GameMode.ONLINE) hasRecordedGameEnd = true // online se nikad ne upisuje u statistiku
            playerColor = savedColor
            lastMove = savedLastMove
            history.clear()
            history.addAll(tempHistory)
            
            Log.d("GameViewModel", "Game loaded successfully!")
            
            // Trigger AI if it's their turn
            if (gameMode == GameMode.VS_COMPUTER && gameState.currentTurn != playerColor && !isGameOver) {
                triggerAI()
            }
        } catch (e: Exception) {
            Log.e("GameViewModel", "Failed to load game state", e)
        }
    }

    private fun clearSave() {
        val prefs = getApplication<Application>().getSharedPreferences("chessko_save", Context.MODE_PRIVATE)
        prefs.edit().remove(saveKey).apply()
    }

    /**
     * Oslobadja `SoundPool`. Postoji kao javna metoda (ne samo `onCleared()`)
     * zato sto `StepGameView` pravi ovaj model kroz `remember`, NE kroz
     * `ViewModelStore` -- `onCleared()` mu se zato nikad ne izvrsi, a
     * `SoundManager` nije singleton (svaki `GameViewModel` pravi SVOJ
     * `SoundPool` koji niko drugi ne deli). Ekran ga zove iz
     * `DisposableEffect(Unit) { onDispose { ... } }` pri izlasku; `onCleared()`
     * ispod zove ISTO mesto da se `soundManager.release()` ne duplira.
     */
    fun releaseSounds() {
        soundManager.release()
    }

    override fun onCleared() {
        super.onCleared()
        releaseSounds()
    }
}
