package com.veljkoni.chessko

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GreatGame
import com.veljkoni.chessko.models.GreatGameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Isto sto i `GreatGameTests.swift`, sa pravim `org.json`-om i nasim motorom na uredjaju. */
@RunWith(AndroidJUnit4::class)
class GreatGameTest {

    private val assets get() = InstrumentationRegistry.getInstrumentation().targetContext.assets
    private fun read(name: String) = assets.open("games/$name.json").bufferedReader().use { it.readText() }

    @Test
    fun everyGameReplaysAndAsksOnlyTheMastersMoves() {
        val games = GreatGameParser.games(read("index"))
        assertEquals(12, games.size)
        for (game in games) {
            val replay = game.replay()
            assertEquals("${game.id}: nelegalan potez", game.moves.size, replay.moves.size)
            for (moment in game.moments) {
                val state = replay.states[moment.ply]
                assertEquals("${game.id} ${moment.ply}", game.master, state.currentTurn)
                moment.also.forEach { assertNotNull("${game.id} ${moment.ply} $it", ChessMove.fromUCI(it, state)) }
            }
        }
    }

    @Test
    fun textsCoverEveryMomentInEightLanguages() {
        val games = GreatGameParser.games(read("index"))
        for (language in listOf("sr", "en", "fr", "de", "it", "ru", "zh-Hans", "hi")) {
            val texts = GreatGameParser.texts(read(language))
            for (game in games) {
                val text = texts.getValue(game.id)
                assertEquals("$language ${game.id}", game.moments.size, text.notes.size)
                assertTrue("$language ${game.id}", (text.notes + text.title + text.story + text.ending).none { it.isBlank() })
            }
        }
    }

    @Test
    fun longStretchesPlayFasterButNeverTooLong() {
        assertEquals(750L, GreatGame.stepInterval(1))
        assertEquals(300L, GreatGame.stepInterval(20))
        assertEquals(140L, GreatGame.stepInterval(80))
    }
}
