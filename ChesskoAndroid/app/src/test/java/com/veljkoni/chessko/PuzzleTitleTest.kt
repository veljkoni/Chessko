package com.veljkoni.chessko

import com.veljkoni.chessko.logic.puzzleTitleTheme
import com.veljkoni.chessko.logic.showsNextDayButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/** Naslov zadatka (izgled „Vece", ekran 2). iOS: `LocalFormatTests.swift`. */
class PuzzleTitleTest {
    private val known = setOf("mateIn1", "mateIn2", "sacrifice", "fork", "pin")

    @Test
    fun prefersMateThenTheFirstKnownTheme() {
        assertEquals("mateIn2", puzzleTitleTheme(listOf("sacrifice", "mateIn2"), known))
        assertEquals("fork", puzzleTitleTheme(listOf("fork", "short"), known))
        assertEquals("pin", puzzleTitleTheme(listOf("advantage", "pin", "fork"), known))
        assertNull(puzzleTitleTheme(listOf("xyz"), known))
        assertNull(puzzleTitleTheme(emptyList(), known))
    }

    @Test
    fun nextDayButtonShowsOnlyOnAPastDailyPuzzle() {
        assertTrue(showsNextDayButton(isDaily = true, canGoNext = true))
        assertFalse(showsNextDayButton(isDaily = true, canGoNext = false))
        assertFalse(showsNextDayButton(isDaily = false, canGoNext = true))
    }
}
