package com.veljkoni.chessko

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `DSIcon` obara aplikaciju na ime van spiska `dsIcons` — tako je igra preko interneta
 * padala pri otvaranju, a kompajler to ne vidi. Cita izvor, ne ponasanje.
 */
class IconSetTest {
    private val ui = File("src/main/java/com/veljkoni/chessko")
    private val listed = Regex("\"(\\w+)\" to R\\.drawable\\.ic_ui_(\\w+)")
        .findAll(File(ui, "ui/GameComponents.kt").readText())
        .map { it.groupValues[1] to it.groupValues[2] }.toList()

    @Test
    fun everyDrawnIconIsListedUnderItsOwnName() {
        val drawn = File("src/main/res/drawable").list()!!
            .filter { it.startsWith("ic_ui_") }.map { it.removePrefix("ic_ui_").removeSuffix(".xml") }
        assertTrue(drawn.size > 20)
        assertEquals(drawn.sorted(), listed.map { it.first }.sorted())
        for ((name, drawable) in listed) assertEquals(name, drawable)
    }

    @Test
    fun everyIconNameInTheSourceIsListed() {
        val names = listed.map { it.first }.toSet()
        val used = Regex("(?:\\b(?:DSIcon|DSAction|BarButton|DSBarButton|DateArrow)\\(\\s*|\\bicon = )\"(\\w+)\"")
        val missing = ui.walk().filter { it.extension == "kt" }.flatMap { file ->
            used.findAll(file.readText()).map { it.groupValues[1] }
                .filter { it !in names }.map { "${file.name}: $it" }
        }.toList()
        assertEquals(emptyList<String>(), missing)
    }
}
