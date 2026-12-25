package com.veljkoni.chessko

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mera visine sadrzaja na ekranu partije preko interneta mora stajati POSLE razmaka.
 * Ispred `padding`-a bi obuhvatila i razmake izabranog rasporeda, pa bi izbor
 * (obican/zbijen) mogao da se menja pri svakom prolazu. Cita izvor, ne ponasanje.
 */
class OnlineGameMeasureTest {
    @Test
    fun sizeIsMeasuredAfterPadding() {
        val source = File("src/main/java/com/veljkoni/chessko/ui/OnlineGameView.kt").readLines()
        val measures = source.indices.filter { source[it].contains(".onSizeChanged") }
        assertTrue("nema merenja", measures.isNotEmpty())
        for (i in measures) {
            val next = source.drop(i + 1).first { it.isNotBlank() }.trim()
            assertTrue("red ${i + 1}: posle onSizeChanged sledi $next", !next.startsWith(".padding"))
        }
    }
}
