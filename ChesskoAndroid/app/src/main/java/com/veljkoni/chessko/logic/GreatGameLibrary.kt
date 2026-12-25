package com.veljkoni.chessko.logic

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.GreatGame
import com.veljkoni.chessko.models.GreatGameParser
import com.veljkoni.chessko.models.GreatGameText

/** Partije, tekstovi na jeziku aplikacije i najbolji rezultat po partiji. iOS: `GreatGameLibrary`. */
class GreatGameLibrary private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences("chessko_great_games", Context.MODE_PRIVATE)
    private val texts = HashMap<String, Map<String, GreatGameText>>()
    private val covers = HashMap<String, GameState>()

    val games: List<GreatGame> = GreatGameParser.games(read("index"))

    /** Najvise poteza pogodjenih iz prve; partija koje nema ovde jos nije predjena. */
    var best: Map<String, Int> by mutableStateOf(
        prefs.all.mapNotNull { (id, hits) -> (hits as? Int)?.let { id to it } }.toMap()
    )
        private set

    private fun read(name: String): String =
        context.assets.open("games/$name.json").bufferedReader().use { it.readText() }

    fun text(game: GreatGame): GreatGameText {
        val code = Loc.fileLanguageCode()
        return texts.getOrPut(code) { GreatGameParser.texts(read(code)) }.getValue(game.id)
    }

    fun cover(game: GreatGame): GameState =
        covers.getOrPut(game.id) { game.replay(game.cover).states.let { it[it.size - 1] } }

    fun record(game: GreatGame, hits: Int) {
        val value = maxOf(hits, best[game.id] ?: 0)
        best = best + (game.id to value)
        prefs.edit().putInt(game.id, value).apply()
    }

    /** Prva nepredjena partija posle ove, pa ispocetka; `null` kad su sve predjene. */
    fun next(game: GreatGame): GreatGame? {
        val i = games.indexOfFirst { it.id == game.id }
        return (games.drop(i + 1) + games.take(maxOf(i, 0))).firstOrNull { it.id !in best }
    }

    companion object {
        @Volatile private var instance: GreatGameLibrary? = null
        fun getInstance(context: Context): GreatGameLibrary = instance ?: synchronized(this) {
            instance ?: GreatGameLibrary(context.applicationContext).also { instance = it }
        }
    }
}
