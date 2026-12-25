package com.veljkoni.chessko

import com.veljkoni.chessko.logic.ReviewPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pregled partije ide po istoriji stanja, ne po spisku notacija: posle ponovnog otvaranja
 * aplikacije i „Vrati potez" notacija ima manje nego poteza (ili nijedna), a strelice i
 * dalje moraju da rade.
 */
class ReviewPositionTest {

    @Test
    fun withAllNotationsThePositionIsTheSame() {
        for (position in 0..6) {
            assertEquals(position, ReviewPosition.toNotation(position, total = 6, notations = 6))
            assertEquals(position, ReviewPosition.toHistory(position, total = 6, notations = 6))
        }
    }

    @Test
    fun notationsAfterAReloadBelongToTheEndOfTheHistory() {
        // 6 poteza u istoriji, posle vracanja su odigrana jos 2: zapisana su samo ta dva.
        assertEquals(2, ReviewPosition.toNotation(8, total = 8, notations = 2))
        assertEquals(1, ReviewPosition.toNotation(7, total = 8, notations = 2))
        assertEquals(0, ReviewPosition.toNotation(3, total = 8, notations = 2))
        assertEquals(7, ReviewPosition.toHistory(1, total = 8, notations = 2))
    }

    @Test
    fun withoutNotationsNothingIsSelected() {
        for (position in 0..4) assertEquals(0, ReviewPosition.toNotation(position, total = 4, notations = 0))
    }

    @Test
    fun listOpensAtTheSelectedMove() {
        assertEquals(3, ReviewPosition.listRow(selected = null, notations = 8)) // ziva partija
        assertEquals(0, ReviewPosition.listRow(selected = 0, notations = 8))    // pocetna pozicija
        assertEquals(0, ReviewPosition.listRow(selected = 2, notations = 8))
        assertEquals(1, ReviewPosition.listRow(selected = 3, notations = 8))
        assertEquals(0, ReviewPosition.listRow(selected = null, notations = 0))
    }

    /** Provera IZVORA: komponente su Compose, a model je `AndroidViewModel`. */
    @Test
    fun arrowsFollowTheHistoryNotTheNotations() {
        val root = "src/main/java/com/veljkoni/chessko/"
        val activity = File(root + "MainActivity.kt").readText()
        fun call(name: String) = activity.substringAfter("$name(\n").substringBefore("\n                    }")
        val ribbon = call("MoveRibbon")
        val sheet = call("MoveListSheet")
        for (block in listOf(ribbon, sheet)) {
            assertTrue("canStepBackward = gameViewModel.canStepBackward" in block)
            assertTrue("canStepForward = gameViewModel.canStepForward" in block)
        }
        assertTrue("onBack = { gameViewModel.stepBackward() }" in ribbon)
        assertTrue("onForward = { gameViewModel.stepForward() }" in ribbon)
        assertTrue("onStart = { gameViewModel.goToStart() }" in sheet)
        assertTrue("onEnd = { gameViewModel.goToEnd() }" in sheet)

        for (file in listOf("ui/GameComponents.kt", "ui/MoveHistoryView.kt")) {
            val steps = File(root + file).readLines().filter { "StepButton(loc(" in it }
            assertTrue(file, steps.isNotEmpty())
            for (line in steps) {
                assertTrue(line, "canStepBackward" in line || "canStepForward" in line)
                assertFalse(line, "notations" in line)
            }
        }
    }
}
