package com.veljkoni.chessko

import com.veljkoni.chessko.logic.ComputerStrength
import com.veljkoni.chessko.logic.GameDifficulty
import com.veljkoni.chessko.logic.StockfishLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputerStrengthTest {
    @Test
    fun strengthsOnlyGrow() {
        val ratings = ComputerStrength.all.map { it.rating ?: Int.MAX_VALUE }
        assertEquals(ratings.sorted().distinct(), ratings)
    }

    @Test
    fun everySavedChoiceHasAPlaceOnTheSlider() {
        for ((i, s) in ComputerStrength.all.withIndex())
            assertEquals(i, ComputerStrength.index(s.difficulty, s.level ?: StockfishLevel.MAXIMUM))
        // Nivoi koji se vise ne nude padaju na prvi Stockfish.
        assertEquals(4, ComputerStrength.index(GameDifficulty.STOCKFISH, StockfishLevel.BEGINNER))
        assertEquals(4, ComputerStrength.index(GameDifficulty.STOCKFISH, StockfishLevel.CASUAL))
    }
}
