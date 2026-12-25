package com.veljkoni.chessko

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.veljkoni.chessko.logic.BoardCoordinateStyle
import com.veljkoni.chessko.ui.BoardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Koordinate moraju da se citaju na svakoj temi table, u obe teme aplikacije. */
class BoardCoordinateStyleTest {
    @Test
    fun sizeFollowsTheSquare() {
        assertEquals(11f, BoardCoordinateStyle.fontSize(40f))
        assertEquals(18f, BoardCoordinateStyle.fontSize(94f))
    }

    @Test
    fun labelsMeetAAOnEverySquare() {
        for (theme in BoardTheme.values()) for (dark in listOf(false, true)) {
            for (square in listOf(theme.lightColor(dark), theme.darkColor(dark))) {
                val ink = if (BoardCoordinateStyle.prefersWhite(square.luminance())) Color.White
                    else Color(BoardCoordinateStyle.DARK_INK)
                val (hi, lo) = listOf(ink.luminance(), square.luminance()).sortedDescending()
                val contrast = (hi + 0.05f) / (lo + 0.05f)
                assertTrue("${theme.rawValue} tamna=$dark: $contrast", contrast >= 4.5f)
            }
        }
    }
}
