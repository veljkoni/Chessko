package com.veljkoni.chessko

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.ui.BoardTheme
import com.veljkoni.chessko.ui.BoardView
import com.veljkoni.chessko.ui.PieceStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Figura u pokretu mora biti u sloju iznad table, od prvog kadra na polaznom polju. Ranije se
 * crtala u ciljnom polju, ispod kasnijih polja, pa je u pola poteza nije bilo na tabli.
 */
@RunWith(AndroidJUnit4::class)
class BoardSlideAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun movingPieceTravelsAboveTheBoard() {
        val start = GameState.initial()
        val move = ChessMove.fromUCI("e2e4", start)!!
        var state by mutableStateOf(start)
        var last by mutableStateOf<ChessMove?>(null)
        composeRule.setContent {
            BoardView(
                board = state.board, isFlipped = false, selectedPosition = null, legalMoves = emptyList(),
                lastMove = last, boardTheme = BoardTheme.CLASSIC, pieceStyle = PieceStyle.CLASSIC,
                onTap = {}, modifier = Modifier.size(320.dp)
            )
        }
        fun node(tag: String) = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
        fun top() = node("board.slide").fetchSemanticsNode().boundsInRoot.top
        node("board.slide").assertDoesNotExist()

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { state = start.applying(move); last = move }
        composeRule.mainClock.advanceTimeByFrame()
        val square = with(composeRule.density) { 40.dp.toPx() }
        assertEquals("prvi kadar je na e2", 6 * square, top(), 2f)
        node("board.piece.4.4").assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(110)
        assertTrue("na pola puta je izmedju e2 i e4", top() in 4.1f * square..5.9f * square)

        composeRule.mainClock.advanceTimeBy(300)
        node("board.slide").assertDoesNotExist()
        node("board.piece.4.4").assertExists()
    }

    /** Figura spustena prstom je vec stigla; ranije se vracala na polazno polje i klizila ponovo. */
    @Test
    fun droppedPieceStaysWhereItWasDropped() {
        val start = GameState.initial()
        val move = ChessMove.fromUCI("e2e4", start)!!
        var state by mutableStateOf(start)
        var last by mutableStateOf<ChessMove?>(null)
        composeRule.setContent {
            BoardView(
                board = state.board, isFlipped = false, selectedPosition = null, legalMoves = emptyList(),
                lastMove = last, boardTheme = BoardTheme.CLASSIC, pieceStyle = PieceStyle.CLASSIC,
                onTap = { if (it == move.to) { state = start.applying(move); last = move } },
                modifier = Modifier.size(320.dp).testTag("board")
            )
        }
        fun node(tag: String) = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
        val board = composeRule.onNodeWithTag("board")
        board.performTouchInput { down(Offset(width * 4.5f / 8, height * 6.5f / 8)) }
        repeat(4) { board.performTouchInput { moveBy(Offset(0f, -height / 16f)) } }
        composeRule.waitForIdle()
        node("board.dragOverlay").assertExists()

        composeRule.mainClock.autoAdvance = false
        board.performTouchInput { up() }
        repeat(6) {
            composeRule.mainClock.advanceTimeByFrame()
            node("board.slide").assertDoesNotExist()
        }
        assertEquals("potez mora biti odigran", move, last)
        node("board.dragOverlay").assertDoesNotExist()
        node("board.piece.4.4").assertExists()
        node("board.piece.6.4").assertDoesNotExist()
    }
}
