package com.veljkoni.chessko.models

import org.json.JSONArray
import org.json.JSONObject

// MARK: - Poznate partije
//
// Sadrzaj je u `assets/games`, bajt-identican iOS-u (`Content/games`): `index.json` (potezi,
// kljucna mesta) i po jedan fajl tekstova na jezik. iOS: `Models/GreatGame.swift`.

data class GreatGame(
    val id: String,
    val year: Int,
    /** Strana majstora cije poteze igrac pogadja. */
    val master: PieceColor,
    /** Polupotez od kog partija pocinje; duga uvodna faza se preskace. */
    val start: Int,
    /** Pozicija na korici. */
    val cover: Int,
    /** UCI potezi. */
    val moves: List<String>,
    val moments: List<Moment>
) {
    /** Mesto na kom igrac pogadja; `also` su drugi, jednako dobri potezi. */
    data class Moment(val ply: Int, val also: List<String>)

    data class Replay(val states: List<GameState>, val moves: List<ChessMove>)

    /** Pozicije (jedna vise nego poteza) i potezi do `limit` polupoteza; staje na nelegalnom. */
    fun replay(limit: Int = Int.MAX_VALUE): Replay {
        val states = mutableListOf(GameState.initial())
        val played = mutableListOf<ChessMove>()
        for (uci in moves.take(limit)) {
            val move = ChessMove.fromUCI(uci, states[states.size - 1]) ?: break
            states += states[states.size - 1].applying(move)
            played += move
        }
        return Replay(states, played)
    }

    companion object {
        /** Razmak (ms) izmedju poteza koji se sami igraju: dug niz ide brze, da ne traje vise od ~6 s. */
        fun stepInterval(gap: Int): Long = (6000L / maxOf(gap, 1)).coerceIn(140L, 750L)
    }
}

data class GreatGameText(
    val title: String,
    val white: String,
    val black: String,
    /** Ime u pitanju „Šta bi odigrao …?". */
    val master: String,
    val place: String,
    val story: String,
    /** Objasnjenje za svako kljucno mesto, istim redom kao `GreatGame.moments`. */
    val notes: List<String>,
    val ending: String
)

object GreatGameParser {
    fun games(json: String): List<GreatGame> = JSONObject(json).getJSONArray("games").objects().map { g ->
        GreatGame(
            id = g.getString("id"),
            year = g.getInt("year"),
            master = if (g.getString("master") == "black") PieceColor.BLACK else PieceColor.WHITE,
            start = g.getInt("start"),
            cover = g.getInt("cover"),
            moves = g.getString("moves").split(" "),
            moments = g.getJSONArray("moments").objects().map {
                GreatGame.Moment(it.getInt("ply"), it.getJSONArray("also").strings())
            }
        )
    }

    fun texts(json: String): Map<String, GreatGameText> {
        val games = JSONObject(json).getJSONObject("games")
        return games.keys().asSequence().associateWith { id ->
            val t = games.getJSONObject(id)
            GreatGameText(
                title = t.getString("title"),
                white = t.getString("white"),
                black = t.getString("black"),
                master = t.getString("master"),
                place = t.getString("place"),
                story = t.getString("story"),
                notes = t.getJSONArray("notes").strings(),
                ending = t.getString("ending")
            )
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
