package com.veljkoni.chessko

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.veljkoni.chessko.ui.BoardTheme
import com.veljkoni.chessko.ui.PieceStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Task 12 (spec § 11/§ 12 + odluka vlasnika): spisak tema i stilova, redosled (= mreža u
 * Podešavanjima i prečica prevlačenjem) i pad obrisane sačuvane vrednosti (tema → `classic`, stil → `glass`).
 */
class AppearanceCatalogTest {

    @Test
    fun themesAreTheSixKeptInOrder() {
        assertEquals(
            listOf("classic", "forest", "wood", "charcoal", "sage", "clay"),
            BoardTheme.entries.map { it.rawValue }
        )
    }

    @Test
    fun stylesAreTheFiveKeptInOrder() {
        assertEquals(
            listOf("classic", "gameroom", "glass", "reljef", "rez"),
            PieceStyle.entries.map { it.rawValue }
        )
    }

    @Test
    fun removedOrUnknownSavedThemeFallsBackToClassic() {
        for (raw in listOf("midnight_aurora", "sage_emerald", "warm_terracotta", "cyber_lavender", "", null)) {
            assertEquals("classic", BoardTheme.sanitizedRaw(raw))
        }
        // `wood` je i dalje TEMA (Drvo) — ne sme da padne.
        assertEquals("wood", BoardTheme.sanitizedRaw("wood"))
        for (t in BoardTheme.entries) assertEquals(t.rawValue, BoardTheme.sanitizedRaw(t.rawValue))
    }

    /** Ko stil nije birao (ili mu je izabrani obrisan) dobija Staklene; izabran „classic" ostaje. */
    @Test
    fun missingOrUnknownSavedStyleIsGlassAndAChoiceSurvives() {
        assertEquals(PieceStyle.GLASS, PieceStyle.defaultStyle)
        assertEquals("glass", PieceStyle.sanitizedRaw(null))
        for (raw in listOf("neon", "wood", "metal", "flat", "simpleThin", "")) {
            assertEquals("glass", PieceStyle.sanitizedRaw(raw))
        }
        assertEquals("classic", PieceStyle.sanitizedRaw("classic"))
        for (s in PieceStyle.entries) assertEquals(s.rawValue, PieceStyle.sanitizedRaw(s.rawValue))
    }

    /**
     * Podrazumevani stil se NE upisuje: upisana vrednost bi posle izgledala kao izbor,
     * pa je sledeca promena podrazumevanog ne bi stigla. Zato se obrisan stil brise iz
     * prefs umesto da se prepise. Cita izvor (isti obrazac kao `MainActivitySoundWiringTest`).
     */
    @Test
    fun staleSavedStyleIsRemovedNotRewritten() {
        val src = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
            .resolve("com/veljkoni/chessko/logic/SettingsManager.kt").readText()
        assertTrue(src.contains("remove(\"pieceStyle\")"))
        // Jedini upis stila je `updatePieceStyle`, koji zove samo korisnikova radnja.
        assertEquals(1, Regex("""putString\("pieceStyle"""").findAll(src).count())
    }

    /** Samo Klasicna prati temu aplikacije; ostalih pet je isto u svetloj i tamnoj. */
    @Test
    fun onlyClassicBoardFollowsTheAppTheme() {
        fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
        fun squares(t: BoardTheme, dark: Boolean) = hex(t.lightColor(dark)) to hex(t.darkColor(dark))

        assertEquals("#E4E9F3" to "#7E8FB8", squares(BoardTheme.CLASSIC, false))
        assertEquals("#B9C3DB" to "#5A6C9A", squares(BoardTheme.CLASSIC, true))

        val fixed = mapOf(
            BoardTheme.FOREST to ("#ECECD7" to "#739552"),
            BoardTheme.WOOD to ("#F0D9B5" to "#B58863"),
            BoardTheme.CHARCOAL to ("#E8E8E8" to "#646464"),
            BoardTheme.SAGE to ("#E7EAE5" to "#87927F"),
            BoardTheme.CLAY to ("#EEEAE8" to "#9A8A87")
        )
        for ((theme, expected) in fixed) {
            for (dark in listOf(false, true)) assertEquals(theme.rawValue, expected, squares(theme, dark))
        }
    }

    /** Svaki stil ima svih 12 SVG-ova u `assets/pieces/` po šemi koju čita `getAssetName`. */
    @Test
    fun everyStyleHasAllTwelvePieceAssets() {
        val dir = listOf("src/main/assets/pieces", "app/src/main/assets/pieces").map(::File).first { it.isDirectory }
        val types = listOf("king", "queen", "rook", "bishop", "knight", "pawn")
        val expected = PieceStyle.entries.flatMap { s ->
            listOf("white", "black").flatMap { c -> types.map { t -> s.assetSuffix?.let { "piece_${c}_${t}_$it.svg" } ?: "piece_${c}_${t}.svg" } }
        }.toSet()
        val actual = dir.listFiles()!!.map { it.name }.filter { it.endsWith(".svg") }.toSet()
        assertEquals(expected, actual)
    }
}
