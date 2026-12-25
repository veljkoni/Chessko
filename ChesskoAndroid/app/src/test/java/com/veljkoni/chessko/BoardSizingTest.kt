package com.veljkoni.chessko

import com.veljkoni.chessko.logic.BoardSizing
import com.veljkoni.chessko.ui.theme.DS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Spec § 13 — tabela „Ocekivane vrednosti". Tabela je zadata u velicini PROZORA,
 * pa test zadaje i hrom koji formula oduzima. Te vrednosti spec ne navodi; ovde su
 * one koje uz formulu daju tabelu (i odgovaraju stvarnom hromu):
 *  - Pixel Tablet: chromeTop 88 (status 24 + traka 64), chromeBottom 80 (donja
 *    traka), railWidth 80 u pejzazu (M3 `NavigationRail` od 840 dp).
 *  - iPad: chromeTop 98, chromeBottom 20. 98 je vrednost iz koje formula daje 688
 *    na iPad-u 11" u pejzazu (834 − 98 − 48); iPad Pro 13" daje 800 za svaki
 *    chromeTop <= 184.
 * Isti brojevi su u iOS `BoardSizingTests.swift`.
 */
class BoardSizingTest {

    private fun side(
        w: Float, h: Float, tablet: Boolean = true, landscape: Boolean,
        top: Float = 0f, bottom: Float = 0f, rail: Float = 0f, phoneReserve: Float = 0f,
        inset: Float = 0f
    ) = BoardSizing.boardSide(w, h, tablet, landscape, top, bottom, rail, phoneReserve, inset)

    @Test
    fun pixelTabletPortraitIs760AndLandscapeIs664() {
        assertEquals(760f, side(800f, 1280f, landscape = false, top = 88f, bottom = 80f), 0f)
        assertEquals(664f, side(1280f, 800f, landscape = true, top = 88f, rail = 80f), 0f)
    }

    @Test
    fun iPadPro13Is800BothWays() {
        assertEquals(800f, side(1032f, 1376f, landscape = false, top = 98f, bottom = 20f), 0f)
        assertEquals(800f, side(1376f, 1032f, landscape = true, top = 98f), 0f)
    }

    @Test
    fun iPad11Is794PortraitAnd688Landscape() {
        assertEquals(794f, side(834f, 1194f, landscape = false, top = 98f, bottom = 20f), 0f)
        assertEquals(688f, side(1194f, 834f, landscape = true, top = 98f), 0f)
    }

    // Izgled „Vece": tabla na telefonu u portretu ide od ivice do ivice.
    @Test
    fun phonePortraitBoardIsAsWideAsTheScreen() {
        assertEquals(393f, side(393f, 852f, tablet = false, landscape = false), 0f)
        assertEquals(440f, side(440f, 956f, tablet = false, landscape = false), 0f)
        assertEquals(BoardSizing.PHONE_MAX_SIDE, side(700f, 1000f, tablet = false, landscape = false), 0f)
    }

    @Test
    fun phoneSideInsetNarrowsTheBoardForTheEvalBar() {
        // Eval traka 12 (traka + razmak): pozivalac prosledjuje 6 po strani.
        assertEquals(381f, side(393f, 852f, tablet = false, landscape = false, inset = 6f), 0f)
        // Tablet inset ne koristi: traku vec nosi `EVAL_BAR_RESERVE`.
        assertEquals(760f, side(800f, 1280f, landscape = false, top = 88f, bottom = 80f, inset = 6f), 0f)
    }

    @Test
    fun phoneLandscapeStaysBoundByHeight() {
        // Bez granice po visini tabla bi dobila 560 na ekranu visokom 390.
        assertEquals(374f, side(844f, 390f, tablet = false, landscape = true, phoneReserve = 16f), 0f)
        assertEquals(360f, side(891f, 360f, tablet = false, landscape = true), 0f)
    }

    @Test
    fun stepPhoneReserveKeepsOldGuard() {
        assertEquals(328f, side(375f, 548f, tablet = false, landscape = false, phoneReserve = 220f), 0f)
        assertEquals(411f, side(411f, 800f, tablet = false, landscape = false, phoneReserve = 220f), 0f)
    }

    @Test
    fun tabletNeverExceeds800AndNeverGoesNegative() {
        assertEquals(BoardSizing.TABLET_MAX_SIDE, side(4000f, 4000f, landscape = false), 0f)
        assertEquals(BoardSizing.TABLET_MAX_SIDE, side(4000f, 4000f, landscape = true), 0f)
        assertEquals(0f, side(100f, 100f, landscape = true), 0f)
    }

    @Test
    fun tabletWindowIsWide_andPhoneLandscapeIsNot() {
        assertTrue(BoardSizing.isTabletWindow(800, 1280))
        assertTrue(BoardSizing.isTabletWindow(1280, 800))
        assertFalse(BoardSizing.isTabletWindow(411, 891))
        assertFalse(BoardSizing.isTabletWindow(891, 411)) // telefon u pejzazu
        assertFalse(BoardSizing.isTabletWindow(599, 900))
    }

    @Test
    fun designSystemCapsComeFromBoardSizing() {
        assertEquals(BoardSizing.PHONE_MAX_SIDE, DS.maxBoardSide.value, 0f)
        assertEquals(800f, BoardSizing.TABLET_MAX_SIDE, 0f)
    }

    // ── Igra, telefon u portretu (izgled „Vece") ────────────────────────────────
    //
    // Red akcija (Vrati, Predaj, Vise) mora da stane na ekran bez skrolovanja. Prostor
    // ekrana = prozor − statusna traka (24) − donja traka (56) − sistemska navigacija
    // (24 gest, 48 tri dugmeta). iOS: isti testovi u `BoardSizingTests.swift`.

    private fun game(w: Float, h: Float, measured: Float = 0f, inset: Float = 0f, enlarged: Boolean = false) =
        BoardSizing.gamePortrait(
            w, h, isTablet = false, measuredBlocks = measured, enlargedText = enlarged, sideInset = inset
        )

    private fun space(window: Float, navigation: Float) = window - 24f - BoardSizing.TAB_BAR_HEIGHT - navigation

    @Test
    fun gameOnUsualPhoneKeepsTheFullWidthBoard() {
        val g = game(393f, space(852f, navigation = 24f))
        assertEquals(393f, g.side, 0f)
        assertEquals(BoardSizing.GameChrome.REGULAR, g.chrome)
        val buttons = game(393f, space(852f, navigation = 48f))
        assertEquals(393f, buttons.side, 0f)
    }

    @Test
    fun gameOnShortPhoneKeepsTheActionsOnScreen() {
        for (navigation in listOf(24f, 48f)) {
            val space = space(640f, navigation)
            val g = game(360f, space)
            assertEquals(BoardSizing.GameChrome.TIGHT, g.chrome)
            // Staje, i popusta samo koliko mora: nista visine ne ostaje neiskorisceno.
            assertEquals(space, g.side + g.chrome.contentHeight, 0.001f)
            assertTrue("tabla ${g.side}", g.side >= BoardSizing.GAME_MIN_BOARD_SIDE)
        }
    }

    @Test
    fun gameTightChromeAloneCanSaveTheFullWidth() {
        val space = 393f + BoardSizing.GameChrome.TIGHT.contentHeight
        val g = game(393f, space)
        assertEquals(393f, g.side, 0f)
        assertEquals(BoardSizing.GameChrome.TIGHT, g.chrome)
    }

    @Test
    fun gameTwoLineStatusShrinksTheBoardNotTheActions() {
        // Dvoredna poruka o kraju partije: izmereni sadrzaj je visi za jedan red (27).
        val measured = BoardSizing.GameChrome.BLOCKS + 27f
        for (navigation in listOf(24f, 48f)) for (inset in listOf(0f, 6f)) {
            val space = space(640f, navigation)
            val g = game(360f, space, measured = measured, inset = inset)
            assertEquals("navigacija $navigation, inset $inset", space, g.side + g.chrome.spacing + measured, 0.001f)
            assertTrue("tabla ${g.side}", g.side >= BoardSizing.GAME_MIN_BOARD_SIDE)
        }
    }

    @Test
    fun gameWithHugeTextScrollsInsteadOfATinyBoard() {
        assertEquals(360f, game(360f, 512f, measured = 420f, enlarged = true).side, 0f)
    }

    @Test
    fun gameAtDefaultTextSizeKeepsTheActionsBelowTheShare() {
        // Izmedju 200 i 55 % sirine: uvecan tekst skroluje, obican smanjuje tablu.
        val measured = 550f - BoardSizing.GameChrome.TIGHT.spacing - 205f
        assertEquals(205f, game(393f, 550f, measured = measured).side, 0.001f)
        assertEquals(393f, game(393f, 550f, measured = measured, enlarged = true).side, 0f)
    }

    @Test
    fun gameInALowWindowScrollsWithTheFullBoard() {
        // Podeljen ekran, 412 × 440: ceo prostor ekrana, i prozor sa trakama.
        assertEquals(412f, game(412f, 440f).side, 0f)
        assertEquals(412f, game(412f, space(440f, navigation = 24f)).side, 0f)
        // Granica: 200 jos staje, ispod toga ekran skroluje.
        val chrome = BoardSizing.GameChrome.TIGHT.contentHeight
        assertEquals(200f, game(412f, chrome + 200f).side, 0.001f)
        assertEquals(412f, game(412f, chrome + 199f).side, 0f)
    }

    @Test
    fun gameEvalBarNarrowsTheBoardOnUsualPhone() {
        assertEquals(381f, game(393f, space(852f, navigation = 24f), inset = 6f).side, 0f)
    }

    @Test
    fun gameOnTabletFollowsTheTable() {
        val g = BoardSizing.gamePortrait(800f, 1112f, isTablet = true, measuredBlocks = 0f, enlargedText = false, sideInset = 6f)
        assertEquals(760f, g.side, 0f)
        assertEquals(BoardSizing.GameChrome.REGULAR, g.chrome)
    }

    // ── Zadaci i koraci, telefon u portretu (izgled „Vece") ─────────────────────

    private fun <C : BoardSizing.BoardChrome> column(regular: C, tight: C, w: Float, h: Float) =
        BoardSizing.portrait(
            w, h, isTablet = false, regular = regular, tight = tight, measuredBlocks = 0f, enlargedText = false
        )

    private fun assertFits(space: Float, side: Float, chrome: BoardSizing.BoardChrome) {
        assertTrue("tabla $side", side >= BoardSizing.GAME_MIN_BOARD_SIDE)
        assertTrue("$side + ${chrome.spacing} + ${chrome.blocks} > $space", side + chrome.spacing + chrome.blocks <= space + 0.001f)
    }

    @Test
    fun puzzleOnShortPhoneKeepsTheSolutionButtonOnScreen() {
        for (navigation in listOf(24f, 48f)) {
            val space = space(640f, navigation)
            val p = column(BoardSizing.PuzzleChrome.PUZZLE, BoardSizing.PuzzleChrome.PUZZLE_TIGHT, 360f, space)
            assertFits(space, p.side, p.chrome)
        }
    }

    @Test
    fun puzzleOnUsualPhoneKeepsTheFullWidthBoard() {
        val p = column(BoardSizing.PuzzleChrome.PUZZLE, BoardSizing.PuzzleChrome.PUZZLE_TIGHT, 393f, space(852f, 24f))
        assertEquals(393f, p.side, 0f)
    }

    @Test
    fun practiceStepOnShortPhoneKeepsTheActionsOnScreen() {
        // Zaglavlje koraka (56) je deo ekrana iznad table, u `spacing`.
        for (navigation in listOf(24f, 48f)) {
            val space = space(640f, navigation)
            val p = column(BoardSizing.PuzzleChrome.STEP, BoardSizing.PuzzleChrome.STEP_TIGHT, 360f, space)
            assertFits(space, p.side, p.chrome)
        }
    }

    @Test
    fun gameStepOnShortPhoneKeepsTheFooterOnScreen() {
        for (navigation in listOf(24f, 48f)) {
            val space = space(640f, navigation)
            val g = column(BoardSizing.StepGameChrome.REGULAR, BoardSizing.StepGameChrome.TIGHT, 360f, space)
            assertFits(space, g.side, g.chrome)
        }
    }

    /** Partija preko interneta je celoekranska: bez trake tabova. */
    private fun fullScreen(window: Float, navigation: Float) = window - 24f - navigation

    @Test
    fun onlineGameOnShortPhoneKeepsTheActionsOnScreen() {
        for (navigation in listOf(24f, 48f)) {
            val space = fullScreen(640f, navigation)
            val g = column(BoardSizing.OnlineChrome.REGULAR, BoardSizing.OnlineChrome.TIGHT, 360f, space)
            assertFits(space, g.side, g.chrome)
        }
    }

    @Test
    fun onlineGameOnUsualPhoneKeepsTheFullWidthBoard() {
        val g = column(BoardSizing.OnlineChrome.REGULAR, BoardSizing.OnlineChrome.TIGHT, 393f, fullScreen(852f, 24f))
        assertEquals(393f, g.side, 0f)
    }

    // Visine SADRZAJA (bez razmaka rasporeda): red igraca, stanje, red poteza, akcije.
    private val onlineContent = 2 * 52f + 56f + 50f + 52f

    private fun onlineLayout(height: Float, measured: Float) = BoardSizing.portrait(
        360f, height, false, BoardSizing.OnlineChrome.REGULAR, BoardSizing.OnlineChrome.TIGHT,
        measured, enlargedText = false
    )

    /** Raspored -> mera -> raspored: posle prvog prolaza izbor se vise ne menja. */
    private fun settles(height: Float, measure: (BoardSizing.OnlineChrome) -> Float): Boolean {
        var chrome = onlineLayout(height, 0f).chrome
        val seen = List(6) { onlineLayout(height, measure(chrome)).also { chrome = it.chrome } }
        return seen.distinct().size == 1
    }

    @Test
    fun onlineLayoutIsStableWhenContentIsMeasuredWithoutSpacing() {
        for (height in 640..800) assertTrue("visina $height", settles(height.toFloat()) { onlineContent })
    }

    @Test
    fun onlineLayoutWouldFlipIfSpacingWereMeasured() {
        // Zasto se meri bez razmaka: sa njima izbor u ovom opsegu nikad ne stane.
        val flips = (640..800).count { h -> !settles(h.toFloat()) { onlineContent + it.spacing - it.bar } }
        assertTrue("opseg ne hvata gresku", flips > 0)
    }

    @Test
    fun onlineEndBlockFitsShortPhonesWithoutResizingTheBoard() {
        for ((width, height) in listOf(360f to fullScreen(640f, 24f), 360f to fullScreen(640f, 48f), 375f to 647f)) {
            val g = BoardSizing.portrait(
                width, height, false, BoardSizing.OnlineChrome.REGULAR, BoardSizing.OnlineChrome.TIGHT,
                onlineContent, enlargedText = false
            )
            val c = g.chrome
            val buttons = 2 * 48f + 8f
            val rows = 2 * 52f
            val ribbon = BoardSizing.onlineEndShowsRibbon(height, g.side, c, rows, buttons)
            val used = c.bar + c.opponentTop + c.opponentBottom + c.playerTop + c.playerBottom + rows + g.side +
                (if (ribbon) BoardSizing.OnlineChrome.RIBBON_HEIGHT else 0f) +
                BoardSizing.ONLINE_END_TOP + buttons + c.actionsBottom
            assertTrue("$width x $height: $used", used <= height)
        }
    }

    @Test
    fun onlineEndKeepsTheMoveRowWhereThereIsRoom() {
        val height = fullScreen(915f, 24f)
        val g = onlineLayout(height, onlineContent)
        assertTrue(BoardSizing.onlineEndShowsRibbon(height, g.side, g.chrome, 104f, 104f))
    }
}
