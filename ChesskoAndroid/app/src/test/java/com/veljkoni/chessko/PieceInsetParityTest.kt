package com.veljkoni.chessko

import com.veljkoni.chessko.ui.PIECE_INSET_FRACTION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Figura na polju mora biti iste veličine u odnosu na polje kao na iOS-u.
 *
 * Do izdanja 2.5 Android je oko figure ostavljao fiksnih `6.dp`, pa je na telefonu
 * (polje ~51 dp) figura zauzimala ~76 % polja, a na iOS-u 90 %. Razmak je sada udeo
 * polja; test čita iOS izvor i tvrdi da je udeo isti, i da ga Android tabla stvarno
 * koristi. Do kompozicije se iz JVM testa ne može doći, pa se čita izvor — isti
 * obrazac kao `BoardWidthCapTest`.
 */
class PieceInsetParityTest {

    private fun withoutComments(src: String): String =
        src.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .lines().joinToString("\n") { it.substringBefore("//") }

    private fun read(path: String): String {
        val file = File(path)
        assertTrue("izvor nije nađen na ${file.absolutePath}", file.isFile)
        return withoutComments(file.readText())
    }

    @Test
    fun androidPieceInsetMatchesIos() {
        val ios = read("../../Chessko/Views/SquareView.swift")
        val match = Regex(
            "PieceImageView\\(piece: piece\\)\\s*\\.padding\\(geo\\.size\\.width \\* ([0-9.]+)\\)"
        ).find(ios)
        assertNotNull("iOS SquareView više ne crta figuru sa .padding(geo.size.width * …)", match)
        val iosFraction = match!!.groupValues[1].toFloat()
        assertEquals(iosFraction, PIECE_INSET_FRACTION, 0.0001f)
    }

    @Test
    fun boardPieceUsesTheSharedInset() {
        val board = read("src/main/java/com/veljkoni/chessko/ui/BoardView.kt")
        assertTrue(
            "figura na tabli mora koristiti .padding(squareSize * PIECE_INSET_FRACTION)",
            board.contains(".padding(squareSize * PIECE_INSET_FRACTION)")
        )
    }
}
