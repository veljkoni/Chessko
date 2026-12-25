package com.veljkoni.chessko.models

import com.veljkoni.chessko.logic.MoveGenerator

// MARK: - Zasto je potez greska
//
// Prenosi `Chessko/Models/MistakeExplainer.swift`: ista pravila, istim redom. Cista
// racunica nad pozicijom i tri poteza koja analiza ionako zna: odigranim, najboljim (motor,
// pozicija pre) i najboljim odgovorom protivnika (motor, pozicija posle). Nista se ne
// nagadja: kad nijedno pravilo nije sigurno tacno, razloga nema i ekran kaze samo sta je
// bilo bolje. Bez ijednog `android.*` uvoza (JVM test).

/** Razlog greske. Tekst bira prikaz (8 jezika); polje je „d4", potez je sacuvan zapis. */
sealed interface MistakeReason {
    /** Posle poteza protivnik matira u N. */
    data class AllowedMate(val n: Int) : MistakeReason
    /** Imao je mat u N i nije ga odigrao. */
    data class MissedMate(val n: Int) : MistakeReason
    /** Figura ostaje bez ijedne odbrane i protivnik je uzima. */
    data class Undefended(val piece: PieceType, val square: String) : MistakeReason
    /** Figura je branjena, ali razmena na njenom polju ipak gubi materijal. */
    data class Underdefended(val piece: PieceType, val square: String) : MistakeReason
    /** Protivnikov odgovor je viljuska. */
    data class AllowedFork(val reply: String) : MistakeReason
    /** Mogla je da se osvoji figura. */
    data class MissedCapture(val piece: PieceType, val square: String) : MistakeReason
    /** Bolji potez je bio viljuska. */
    data object MissedFork : MistakeReason

    /** Grupa za „Moje greške". */
    val theme: MistakeTheme
        get() = when (this) {
            is AllowedMate, is MissedMate -> MistakeTheme.MATE
            is Undefended, is Underdefended -> MistakeTheme.HANGING
            is AllowedFork, MissedFork -> MistakeTheme.FORK
            is MissedCapture -> MistakeTheme.CAPTURE
        }
}

/** `rawValue` se cuva na disku i isti je na iOS-u; ne menjati. */
enum class MistakeTheme(val rawValue: String) {
    MATE("mate"), HANGING("hanging"), FORK("fork"), CAPTURE("capture"), OTHER("other");

    companion object {
        fun from(raw: String): MistakeTheme = entries.first { it.rawValue == raw }
    }
}

/** Sve sto ekran pokazuje uz jedan slab potez. */
data class MistakeDetail(
    val ply: Int,
    val played: ChessMove,
    val better: ChessMove,
    /** Zapis boljeg poteza, srpskim slovima kao i ostatak partije. */
    val betterNotation: String,
    val reason: MistakeReason?
) {
    val theme: MistakeTheme get() = reason?.theme ?: MistakeTheme.OTHER
}

object MistakeExplainer {

    /** Najmanji dobitak u materijalu koji se naziva osvajanjem figure: vise od pesaka. */
    const val MIN_GAIN = 200

    private val weak = setOf(MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER)

    /**
     * Objasnjenja za sve poteze od netacnosti navise. `states` je N+1 pozicija, `best[i]`
     * najbolji potez iz pozicije `i`. Razlog dobijaju samo greska i promasaj.
     */
    fun details(
        analysis: GameAnalysis,
        states: List<GameState>,
        played: List<ChessMove>,
        best: List<ChessMove?>
    ): List<MistakeDetail> {
        if (states.size != analysis.moves.size + 1 || played.size != analysis.moves.size ||
            best.size != states.size
        ) return emptyList()
        return analysis.moves.mapNotNull { move ->
            val i = move.ply
            val better = best[i]
            if (move.moveClass !in weak || better == null || better == played[i]) return@mapNotNull null
            MistakeDetail(
                ply = i,
                played = played[i],
                better = better,
                betterNotation = states[i].applying(better).moveNotations.lastOrNull() ?: better.to.algebraic,
                reason = if (move.moveClass == MoveClass.INACCURACY) null else reason(
                    states[i], played[i], better, best[i + 1], move.scoreBefore, move.scoreAfter
                )
            )
        }
    }

    fun reason(
        before: GameState,
        played: ChessMove,
        better: ChessMove,
        reply: ChessMove?,
        scoreBefore: EngineScore,
        scoreAfter: EngineScore
    ): MistakeReason? {
        // Posle poteza je na potezu protivnik: `Mate(n > 0)` znaci da on matira.
        if (scoreAfter is EngineScore.Mate && scoreAfter.n > 0 &&
            !(scoreBefore is EngineScore.Mate && scoreBefore.n <= 0)
        ) return MistakeReason.AllowedMate(scoreAfter.n)
        if (scoreBefore is EngineScore.Mate && scoreBefore.n > 0 &&
            !(scoreAfter is EngineScore.Mate && scoreAfter.n <= 0)
        ) return MistakeReason.MissedMate(scoreBefore.n)

        val after = before.applyingForSearch(played)
        val taken = capturedValue(played, before)
        val playedGain = if (taken > 0) maxOf(0, captureGain(played, before)) else 0

        if (reply != null) {
            val target = after.board[reply.to.row][reply.to.col]
            if (target != null && target.type != PieceType.PAWN) {
                // Uzeto odigranim potezom se odbija: razmena nije ostavljena figura.
                if (captureGain(reply, after) - taken >= MIN_GAIN) {
                    val next = after.applyingForSearch(reply)
                    val recapture = MoveGenerator.legalMoves(next.currentTurn, next).any { it.to == reply.to }
                    val square = reply.to.algebraic
                    return if (recapture) MistakeReason.Underdefended(target.type, square)
                    else MistakeReason.Undefended(target.type, square)
                }
            } else if (isFork(reply, after)) {
                return MistakeReason.AllowedFork(
                    after.applying(reply).moveNotations.lastOrNull() ?: reply.to.algebraic
                )
            }
        }

        val target = before.board[better.to.row][better.to.col]
        if (target != null && target.type != PieceType.PAWN &&
            captureGain(better, before) - playedGain >= MIN_GAIN
        ) return MistakeReason.MissedCapture(target.type, better.to.algebraic)
        if (isFork(better, before)) return MistakeReason.MissedFork
        return null
    }

    // MARK: Razmena

    private fun capturedValue(move: ChessMove, state: GameState): Int =
        if (move.flag is MoveFlag.EnPassant) PieceType.PAWN.materialValue
        else state.board[move.to.row][move.to.col]?.type?.materialValue ?: 0

    /**
     * Cist dobitak uzimanja kad obe strane na tom polju nastave da uzimaju najjeftinijom
     * figurom dok im se isplati. Koristi legalne poteze, pa vezana figura ne brani.
     */
    fun captureGain(move: ChessMove, state: GameState): Int {
        var gain = capturedValue(move, state)
        val flag = move.flag
        if (flag is MoveFlag.Promotion) gain += flag.pieceType.materialValue - PieceType.PAWN.materialValue
        val next = state.applyingForSearch(move)
        val cheapest = MoveGenerator.legalMoves(next.currentTurn, next)
            .filter { it.to == move.to }
            .minByOrNull { attackerValue(it, next) } ?: return gain
        return gain - maxOf(0, captureGain(cheapest, next))
    }

    private fun attackerValue(move: ChessMove, state: GameState): Int {
        val piece = (state.board[move.from.row][move.from.col]?.type?.materialValue ?: 0) * 10
        // Od cetiri promocije uzima se dama: najveci dobitak ide prvi.
        val flag = move.flag
        return if (flag is MoveFlag.Promotion) piece - flag.pieceType.materialValue else piece
    }

    // MARK: Viljuska

    /**
     * Figura posle poteza napada bar dve mete (kralja, ili figuru cije uzimanje donosi bar
     * [MIN_GAIN]), a protivnik ne moze da je uzme bez gubitka.
     */
    fun isFork(move: ChessMove, state: GameState): Boolean {
        val next = state.applyingForSearch(move)
        val piece = next.board[move.to.row][move.to.col] ?: return false
        if (piece.type == PieceType.KING) return false
        val answers = MoveGenerator.legalMoves(next.currentTurn, next).filter { it.to == move.to }
        if (answers.any { captureGain(it, next) > -100 }) return false

        // Isti raspored, ali kao da je napadac opet na potezu.
        val again = next.copy(currentTurn = piece.color, enPassantTarget = null)
        return MoveGenerator.pseudoLegalMoves(piece, move.to, again).filter { hit ->
            val target = again.board[hit.to.row][hit.to.col] ?: return@filter false
            // Vezana figura ne preti.
            if (MoveGenerator.isInCheck(piece.color, again.applyingForSearch(hit))) return@filter false
            target.type == PieceType.KING || captureGain(hit, again) >= MIN_GAIN
        }.map { it.to }.toSet().size >= 2
    }
}
