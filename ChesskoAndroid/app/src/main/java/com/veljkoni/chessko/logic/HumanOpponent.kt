package com.veljkoni.chessko.logic

import android.content.Context
import android.util.Log
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MoveFlag
import com.veljkoni.chessko.models.PieceType
import org.json.JSONArray
import kotlin.math.pow
import kotlin.random.Random

// MARK: - Protivnici
//
// Sest likova iste mreze (`HumanNet`), razlicite jacine i naravi. Otvaranje igraju iz
// `openings.json` (mreza je ucena bez prvih deset poteza), a posle toga potez biraju po
// verovatnoci, pa grese kao ljudi. iOS: `Logic/HumanOpponent.swift`, ista pravila.

enum class HumanOpponent(
    val rawValue: String,
    /** Lichess rejting koji mreza oponasa. */
    val rating: Int,
    val temper: Temper,
    /** Iznad 1 bira i manje verovatne poteze, ispod 1 se drzi najverovatnijih. */
    val looseness: Double,
    /** Avatar je figura, od pesaka do kralja, kao na Putu. */
    val piece: PieceType
) {
    MILA("mila", 900, Temper.OPEN, 1.35, PieceType.PAWN),
    STOJAN("stojan", 1100, Temper.ATTACK, 1.1, PieceType.KNIGHT),
    VERA("vera", 1300, Temper.SOLID, 1.0, PieceType.BISHOP),
    LUKA("luka", 1500, Temper.OPEN, 1.0, PieceType.ROOK),
    NINA("nina", 1700, Temper.SOLID, 0.85, PieceType.QUEEN),
    VIKTOR("viktor", 2000, Temper.ATTACK, 0.35, PieceType.KING);

    enum class Temper(val tag: String) { ATTACK("attack"), SOLID("solid"), OPEN("open") }

    /** Potez lika; `null` kad mreze nema. `roll` (0..<1) dolazi spolja radi testa. */
    fun move(context: Context, state: GameState, ply: Int, roll: Double = Random.nextDouble()): ChessMove? {
        OpeningBook.shared(context).move(state, temper, roll)
            ?.let { ChessMove.fromUCI(it, state) }?.let { return it }
        if (ply < OPENING_PLIES) return ChessAI(ChessAI.Difficulty.MEDIUM).bestMove(state.currentTurn, state)
        return pick(HumanNet.probabilities(context, state, rating, rating), state, roll)
    }

    /** Narav pomera verovatnoce malo, jacinu ne menja; sasvim neverovatni potezi otpadaju. */
    fun pick(options: List<Pair<ChessMove, Double>>, state: GameState, roll: Double): ChessMove? {
        val shaped = options.map { (move, p) -> move to p.pow(1 / looseness) * bias(move, state) }
        val top = shaped.maxOfOrNull { it.second } ?: return null
        if (top <= 0) return options.first().first
        val kept = shaped.filter { it.second >= top * 0.06 }
        var left = roll * kept.sumOf { it.second }
        for ((move, w) in kept) {
            left -= w
            if (left < 0) return move
        }
        return kept[kept.lastIndex].first
    }

    private fun bias(move: ChessMove, state: GameState): Double {
        val next = state.applyingForSearch(move)
        val check = MoveGenerator.isInCheck(next.currentTurn, next)
        val capture = state.board[move.to.row][move.to.col] != null
        val castles = move.flag == MoveFlag.CastleKingside || move.flag == MoveFlag.CastleQueenside
        return when (temper) {
            Temper.ATTACK -> (if (check) 1.6 else 1.0) * (if (capture) 1.25 else 1.0)
            Temper.SOLID -> (if (castles) 2.0 else 1.0) * (if (check) 0.85 else 1.0)
            Temper.OPEN -> if (castles) 1.3 else 1.0
        }
    }

    companion object {
        /**
         * Mreza je ucena bez prvih deset poluteza i u njima bi, recimo, vracala skakaca kuci.
         * Do tada van knjige igra racunar.
         */
        const val OPENING_PLIES = 10

        /** Protivnik bez lika, na bilo kom nivou, zove se kao aplikacija. Ime se ne prevodi. */
        const val COMPUTER_NAME = "Chessko"

        fun from(raw: String?): HumanOpponent? = entries.firstOrNull { it.rawValue == raw }
    }
}

class OpeningBook(val lines: List<Line>) {
    data class Line(val weight: Int, val tags: List<String>, val moves: List<String>)

    /** Potezi po poziciji, pa knjiga vazi i kad se do iste pozicije dodje drugim redom. */
    private val positions = HashMap<String, LinkedHashMap<String, MutableList<Line>>>().also { all ->
        for (line in lines) {
            var state = GameState.initial()
            for (uci in line.moves) {
                val move = ChessMove.fromUCI(uci, state) ?: break
                all.getOrPut(key(state)) { LinkedHashMap() }.getOrPut(uci) { mutableListOf() }.add(line)
                state = state.applyingForSearch(move)
            }
        }
    }

    /** Raspored figura i ko je na potezu. */
    private fun key(state: GameState): String = state.fen.split(" ").take(2).joinToString(" ")

    /**
     * Potez iz knjige za poziciju, ili `null`. Linije koje odgovaraju naravi vaze trostruko.
     * `roll` je 0..<1.
     */
    fun move(state: GameState, temper: HumanOpponent.Temper, roll: Double): String? {
        val options = positions[key(state)]?.map { (uci, lines) ->
            uci to lines.sumOf { it.weight * if (temper.tag in it.tags) 3.0 else 1.0 }
        } ?: return null
        var left = roll * options.sumOf { it.second }
        for ((uci, w) in options) {
            left -= w
            if (left < 0) return uci
        }
        return options[options.lastIndex].first
    }

    companion object {
        @Volatile private var instance: OpeningBook? = null

        fun shared(context: Context): OpeningBook = instance ?: try {
            parse(context.assets.open("openings.json").bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            Log.e("OpeningBook", "openings.json nije ucitan", e)
            OpeningBook(emptyList())
        }.also { instance = it }

        fun parse(text: String): OpeningBook {
            val root = JSONArray(text)
            return OpeningBook(List(root.length()) { i ->
                val line = root.getJSONObject(i)
                val tags = line.getJSONArray("tags")
                Line(line.getInt("weight"), List(tags.length()) { tags.getString(it) }, line.getString("moves").split(" "))
            })
        }
    }
}
