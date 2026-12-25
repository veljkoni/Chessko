package com.veljkoni.chessko.logic

import android.content.Context
import android.util.Log
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MoveFlag
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.PieceType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp

// MARK: - Mreza koja igra kao covek
//
// Maia-2 (CSSLab, Univerzitet u Torontu, MIT): za poziciju i rejting daje verovatnocu
// svakog poteza koji bi covek te jacine odigrao. Nije pretraga, pa ne dira Stockfish.
// Racun je u `cpp/human_net.cpp`. iOS: `Logic/HumanNet.swift`, isti brojevi.

object HumanNet {
    /** Mapira `human.bin` pravo iz APK-a (zato `noCompress += "bin"`). `null` = mreze nema. */
    @Volatile private var weights: ByteBuffer? = null
    private var moveIndex: Map<Int, Int> = emptyMap()

    private external fun run(weights: ByteBuffer, input: FloatArray, mine: Int, theirs: Int): FloatArray?

    @Synchronized
    private fun load(context: Context): ByteBuffer? = weights ?: try {
        System.loadLibrary("stockfishjni")
        val map = context.assets.openFd("human.bin").use { fd ->
            fd.createInputStream().use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
        }
        val header = map.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val count = header.getInt(4)
        moveIndex = (0 until count).associateBy { header.getShort(8 + it * 2).toInt() and 0xFFFF }
        weights = map
        map
    } catch (e: Throwable) {
        Log.e("HumanNet", "human.bin nije ucitan", e)
        null
    }

    /**
     * Verovatnoca svakog legalnog poteza; prazno ako mreze nema. Rejtinzi su Lichess, a
     * mreza ih razlikuje u koracima od 100, od 1100 do 2000.
     */
    fun probabilities(context: Context, state: GameState, rating: Int, opponent: Int): List<Pair<ChessMove, Double>> {
        val weights = load(context.applicationContext) ?: return emptyList()
        val legal = MoveGenerator.legalMoves(state.currentTurn, state)
        if (legal.isEmpty()) return emptyList()
        val logits = run(weights, input(state), bucket(rating), bucket(opponent)) ?: return emptyList()
        val mirrored = state.currentTurn == PieceColor.BLACK
        val scored = legal.mapNotNull { move -> moveIndex[code(move, mirrored)]?.let { move to logits[it].toDouble() } }
        val top = scored.maxOfOrNull { it.second } ?: return emptyList()
        val sum = scored.sumOf { exp(it.second - top) }
        return scored.map { it.first to exp(it.second - top) / sum }
    }

    fun bucket(rating: Int): Int = if (rating < 1100) 0 else minOf(10, (rating - 1100) / 100 + 1)

    /**
     * Mreza uvek gleda sa strane igraca na potezu: za crnog se tabla ogleda po redovima i
     * boje se zamene. Red 0 mreze je prvi red belog; u `GameState` je to red 7.
     */
    private fun rank(row: Int, mirrored: Boolean): Int = if (mirrored) row else 7 - row

    fun code(move: ChessMove, mirrored: Boolean): Int {
        val from = rank(move.from.row, mirrored) * 8 + move.from.col
        val to = rank(move.to.row, mirrored) * 8 + move.to.col
        val promotion = when ((move.flag as? MoveFlag.Promotion)?.pieceType) {
            null -> 0
            PieceType.KNIGHT -> 1
            PieceType.BISHOP -> 2
            PieceType.ROOK -> 3
            else -> 4
        }
        return from or (to shl 6) or (promotion shl 12)
    }

    private fun input(state: GameState): FloatArray {
        val mine = state.currentTurn
        val mirrored = mine == PieceColor.BLACK
        val x = FloatArray(18 * 64)
        for (row in 0..7) for (col in 0..7) {
            val piece = state.board[row][col] ?: continue
            val kind = when (piece.type) {
                PieceType.PAWN -> 0
                PieceType.KNIGHT -> 1
                PieceType.BISHOP -> 2
                PieceType.ROOK -> 3
                PieceType.QUEEN -> 4
                PieceType.KING -> 5
            }
            x[((if (piece.color == mine) 0 else 6) + kind) * 64 + rank(row, mirrored) * 8 + col] = 1f
        }
        fun fill(plane: Int) = x.fill(1f, plane * 64, plane * 64 + 64)
        fill(12)
        val white = listOf(
            state.whiteCanCastleKingside && state.hasCastlingRook(PieceColor.WHITE, kingside = true),
            state.whiteCanCastleQueenside && state.hasCastlingRook(PieceColor.WHITE, kingside = false)
        )
        val black = listOf(
            state.blackCanCastleKingside && state.hasCastlingRook(PieceColor.BLACK, kingside = true),
            state.blackCanCastleQueenside && state.hasCastlingRook(PieceColor.BLACK, kingside = false)
        )
        (if (mirrored) black + white else white + black).forEachIndexed { i, right -> if (right) fill(13 + i) }
        state.enPassantTarget?.let { x[17 * 64 + rank(it.row, mirrored) * 8 + it.col] = 1f }
        return x
    }
}
