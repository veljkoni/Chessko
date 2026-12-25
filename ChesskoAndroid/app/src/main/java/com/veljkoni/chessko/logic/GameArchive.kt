package com.veljkoni.chessko.logic

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.veljkoni.chessko.models.AnalyzedMove
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameAnalysis
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MistakeDetail
import com.veljkoni.chessko.models.MistakeTheme
import com.veljkoni.chessko.models.MoveClass
import com.veljkoni.chessko.models.PieceColor
import java.io.File
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

// MARK: - Arhiva partija i „Moje greške"
//
// Prenosi `Chessko/Logic/GameArchive.swift`: isti oblik `archive.json`, isti raspored, iste
// granice. Sve je na uredjaju. Jezgro (`GameArchive`, `MistakeSchedule`, `GameReplay`) ne zna
// za fajl ni za `org.json` — cuvanje mu se prosledjuje, pa se testira JVM testom; citanje i
// pisanje JSON-a je u `ArchiveJson` i pokriva ga instrumentisani `GameArchiveFileTest`.

/** Partija kao pocetna pozicija i potezi; pozicije i zapis se izvode. */
class GameReplay(start: GameState = GameState.initial(), val moves: List<ChessMove>) {
    // Partija nastavljena posle otvaranja aplikacije ume da ima zapis samo za deo poteza;
    // ponovno odigravanje ga pravi celog.
    val states: List<GameState> = moves.runningFold(start.copy(moveNotations = emptyList())) { s, m -> s.applying(m) }
    val notations: List<String> get() = states.last().moveNotations

    companion object {
        /** Staje na prvom potezu koji se ne razresava. */
        fun fromUci(uci: List<String>): GameReplay {
            var state = GameState.initial()
            val parsed = mutableListOf<ChessMove>()
            for (text in uci) {
                val move = ChessMove.fromUCI(text, state) ?: break
                parsed.add(move)
                state = state.applyingForSearch(move)
            }
            return GameReplay(moves = parsed)
        }
    }
}

/** Ulaz ekrana analize, isti za partiju sa table i partiju iz arhive. */
class AnalysisInput(
    val replay: GameReplay,
    /** Cije greske ekran lista; `null` u igri u dvoje (obe strane). */
    val mine: PieceColor?,
    /** Partija u arhivi, ako je tamo. */
    val archiveId: String?
)

enum class ArchivedOpponent(val rawValue: String) { COMPUTER("computer"), FRIEND("friend"), ONLINE("online") }

enum class ArchivedResult(val rawValue: String) {
    WIN("win"), LOSS("loss"), DRAW("draw"), WHITE_WON("whiteWon"), BLACK_WON("blackWon")
}

data class ArchivedGame(
    val id: String,
    /** „yyyy-MM-dd". */
    val day: String,
    val opponent: ArchivedOpponent,
    /** `null` u igri u dvoje. */
    val playerIsWhite: Boolean?,
    val result: ArchivedResult,
    val moves: List<String>,
    /** Tacnost igraca posle analize; `null` dok nije analizirana ili je prekratka. */
    val accuracy: Double? = null,
    val analyzed: Boolean = false,
    /** Lik protiv kog je igrano; nema ga u partijama sa racunarom i prijateljem. */
    val person: HumanOpponent? = null
) {
    val mine: PieceColor? get() = playerIsWhite?.let { if (it) PieceColor.WHITE else PieceColor.BLACK }
}

data class SavedMistake(
    val id: String,
    val fen: String,
    val played: String,
    val better: String,
    val theme: MistakeTheme,
    /** Ocena pozicije iz ugla igraca (cp), da vezba prizna i drugi dobar potez. */
    val scoreBefore: Int,
    /** Koliko je puta zaredom pogodjena (0…5). */
    val box: Int,
    /** „yyyy-MM-dd". */
    val due: String,
    val learned: Boolean
)

/** Raspored ponavljanja: posle tacnog odgovora 1, 3, 7, 14, 30 dana, pa nauceno. */
object MistakeSchedule {
    val intervals = listOf(1, 3, 7, 14, 30)

    fun answered(mistake: SavedMistake, correct: Boolean, today: String): SavedMistake = when {
        !correct -> mistake.copy(box = 1, due = day(today, intervals[0]))
        mistake.box >= intervals.size -> mistake.copy(learned = true)
        else -> mistake.copy(box = mistake.box + 1, due = day(today, intervals[maxOf(0, mistake.box)]))
    }

    fun day(key: String, plus: Int): String =
        runCatching { LocalDate.parse(key).plusDays(plus.toLong()).toString() }.getOrDefault(key)
}

data class ArchiveSnapshot(
    /** Najnovija partija je prva. */
    val games: List<ArchivedGame> = emptyList(),
    val mistakes: List<SavedMistake> = emptyList()
)

class GameArchive(initial: ArchiveSnapshot = ArchiveSnapshot(), private val persist: (ArchiveSnapshot) -> Unit = {}) {

    var snapshot by mutableStateOf(initial)
        private set

    private fun mutate(change: (ArchiveSnapshot) -> ArchiveSnapshot) {
        snapshot = change(snapshot)
        persist(snapshot)
    }

    // MARK: Partije

    fun add(
        opponent: ArchivedOpponent,
        playerIsWhite: Boolean?,
        result: ArchivedResult,
        moves: List<String>,
        day: String = today(),
        person: HumanOpponent? = null
    ) {
        val own = if (playerIsWhite == false) moves.size / 2 else (moves.size + 1) / 2
        if (own < MIN_OWN_MOVES) return
        val id = gameId(opponent, playerIsWhite, moves)
        if (game(id) != null) return
        mutate {
            it.copy(games = (listOf(ArchivedGame(id, day, opponent, playerIsWhite, result, moves, person = person)) + it.games).take(MAX_GAMES))
        }
    }

    fun game(id: String): ArchivedGame? = snapshot.games.firstOrNull { it.id == id }

    fun delete(gameId: String) = mutate { s ->
        s.copy(games = s.games.filter { it.id != gameId }, mistakes = s.mistakes.filter { !it.id.startsWith("$gameId:") })
    }

    // MARK: Greske

    /**
     * Upisuje rezultat analize: tacnost i najvise pet najgorih gresaka igraca. Pozicija koja
     * je vec na spisku se ne duplira; ponovljena greska krece ispocetka.
     */
    fun record(
        analysis: GameAnalysis,
        details: List<MistakeDetail>,
        replay: GameReplay,
        gameId: String,
        today: String = today()
    ) {
        val game = game(gameId) ?: return
        val mine = game.mine
        if (mine == null) {
            mutate { s -> s.copy(games = s.games.map { if (it.id == gameId) it.copy(analyzed = true) else it }) }
            return
        }
        val white = mine == PieceColor.WHITE
        val worst = analysis.moves
            .filter { it.byWhite == white && (it.moveClass == MoveClass.MISTAKE || it.moveClass == MoveClass.BLUNDER) }
            .sortedWith(compareByDescending<AnalyzedMove> { it.cpLoss }.thenBy { it.ply })
            .take(MAX_MISTAKES_PER_GAME)
        mutate { s ->
            val list = s.mistakes.toMutableList()
            for (move in worst) {
                val detail = details.firstOrNull { it.ply == move.ply } ?: continue
                val fen = replay.states[move.ply].fen
                val existing = list.indexOfFirst { samePosition(it.fen, fen) }
                if (existing >= 0) {
                    if (!game.analyzed && !list[existing].id.startsWith("$gameId:")) {
                        list[existing] = list[existing].copy(box = 0, due = today, learned = false)
                    }
                    continue
                }
                list.add(
                    SavedMistake(
                        id = "$gameId:${move.ply}", fen = fen, played = detail.played.uci, better = detail.better.uci,
                        theme = detail.theme, scoreBefore = move.scoreBefore.centipawns, box = 0, due = today, learned = false
                    )
                )
            }
            ArchiveSnapshot(
                games = s.games.map {
                    if (it.id == gameId) it.copy(analyzed = true, accuracy = analysis.reliableAccuracy(white)) else it
                },
                mistakes = list
            )
        }
    }

    /** Raspored, strana na potezu, rokade i en passant; brojaci poteza ne menjaju poziciju. */
    private fun samePosition(a: String, b: String): Boolean = a.split(" ").take(4) == b.split(" ").take(4)

    fun due(today: String = today()): List<SavedMistake> =
        snapshot.mistakes.filter { !it.learned && it.due <= today }.sortedWith(compareBy({ it.due }, { it.id }))

    val learnedCount: Int get() = snapshot.mistakes.count { it.learned }

    fun answer(id: String, correct: Boolean, today: String = today()) = mutate { s ->
        s.copy(mistakes = s.mistakes.map { if (it.id == id) MistakeSchedule.answered(it, correct, today) else it })
    }

    /** Najcesci razlog, tek od tri ista; „ostalo" se ne prikazuje jer nista ne govori. */
    val topTheme: MistakeTheme?
        get() = MistakeTheme.entries.filter { it != MistakeTheme.OTHER }
            .map { theme -> theme to snapshot.mistakes.count { it.theme == theme } }
            .maxByOrNull { it.second }
            ?.takeIf { it.second >= 3 }?.first

    companion object {
        const val MAX_GAMES = 200
        /** Kraca partija nema sta da nauci. */
        const val MIN_OWN_MOVES = 5
        const val MAX_MISTAKES_PER_GAME = 5

        fun today(): String = LocalDate.now().toString()

        /**
         * Ista partija (isti potezi, ista strana) ima isti `id`, pa ponovno otvaranje zavrsene
         * partije ne pravi duplikat. FNV-1a, isti racun kao iOS.
         */
        fun gameId(opponent: ArchivedOpponent, playerIsWhite: Boolean?, moves: List<String>): String {
            val side = when (playerIsWhite) { true -> "w"; false -> "b"; null -> "-" }
            var hash = 0xcbf29ce484222325uL
            for (byte in "${opponent.rawValue} $side ${moves.joinToString(" ")}".toByteArray()) {
                hash = (hash xor byte.toUByte().toULong()) * 0x100000001b3uL
            }
            return hash.toString(16)
        }

        @Volatile
        private var instance: GameArchive? = null

        fun getInstance(context: Context): GameArchive = instance ?: synchronized(this) {
            instance ?: ofFile(File(context.applicationContext.filesDir, "archive.json")).also { instance = it }
        }

        /** Ostecen fajl se sklanja, ne brise; aplikacija krece sa praznom arhivom. */
        fun ofFile(file: File): GameArchive {
            val initial = if (!file.exists()) ArchiveSnapshot() else try {
                ArchiveJson.decode(file.readText())
            } catch (e: Exception) {
                Log.e("GameArchive", "archive.json se ne cita, sklonjen u stranu", e)
                file.renameTo(File(file.path + ".corrupt"))
                ArchiveSnapshot()
            }
            return GameArchive(initial) { snapshot ->
                try {
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(ArchiveJson.encode(snapshot))
                    if (!tmp.renameTo(file)) throw java.io.IOException("renameTo nije uspeo")
                } catch (e: Exception) {
                    Log.e("GameArchive", "arhiva nije sacuvana", e)
                }
            }
        }
    }
}

/** Isti oblik kao iOS `JSONEncoder` nad `ArchiveSnapshot`-om; `null` polja se izostavljaju. */
internal object ArchiveJson {
    fun encode(s: ArchiveSnapshot): String = JSONObject()
        .put("games", JSONArray(s.games.map { g ->
            JSONObject().put("id", g.id).put("day", g.day).put("opponent", g.opponent.rawValue)
                .putOpt("playerIsWhite", g.playerIsWhite).put("result", g.result.rawValue)
                .put("moves", JSONArray(g.moves)).putOpt("accuracy", g.accuracy).put("analyzed", g.analyzed)
                .putOpt("person", g.person?.rawValue)
        }))
        .put("mistakes", JSONArray(s.mistakes.map { m ->
            JSONObject().put("id", m.id).put("fen", m.fen).put("played", m.played).put("better", m.better)
                .put("theme", m.theme.rawValue).put("scoreBefore", m.scoreBefore).put("box", m.box)
                .put("due", m.due).put("learned", m.learned)
        }))
        .toString()

    fun decode(text: String): ArchiveSnapshot {
        val root = JSONObject(text)
        return ArchiveSnapshot(
            games = root.getJSONArray("games").objects().map { g ->
                val moves = g.getJSONArray("moves")
                ArchivedGame(
                    id = g.getString("id"),
                    day = g.getString("day"),
                    opponent = ArchivedOpponent.entries.first { it.rawValue == g.getString("opponent") },
                    playerIsWhite = if (g.isNull("playerIsWhite")) null else g.getBoolean("playerIsWhite"),
                    result = ArchivedResult.entries.first { it.rawValue == g.getString("result") },
                    moves = List(moves.length()) { moves.getString(it) },
                    accuracy = if (g.isNull("accuracy")) null else g.getDouble("accuracy"),
                    analyzed = g.getBoolean("analyzed"),
                    person = HumanOpponent.from(g.optString("person"))
                )
            },
            mistakes = root.getJSONArray("mistakes").objects().map { m ->
                SavedMistake(
                    id = m.getString("id"), fen = m.getString("fen"), played = m.getString("played"),
                    better = m.getString("better"), theme = MistakeTheme.from(m.getString("theme")),
                    scoreBefore = m.getInt("scoreBefore"), box = m.getInt("box"),
                    due = m.getString("due"), learned = m.getBoolean("learned")
                )
            }
        )
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
}
