package com.veljkoni.chessko

import com.veljkoni.chessko.models.withoutTrailingMark
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseMessageTest {
    @Test
    fun losesTheTrailingMarkBesideAStatusIcon() {
        assertEquals("De8# — vezani top nije smeo na f8.", withoutTrailingMark("De8# — vezani top nije smeo na f8. ✓"))
        assertEquals("Sjajno! Mat pronađen!", withoutTrailingMark("Sjajno! Mat pronađen! 🏆"))
        assertEquals("Bravo! Mat!", withoutTrailingMark("Bravo! Mat! 🎉"))
        assertEquals("将杀！", withoutTrailingMark("将杀！🏆"))
        assertEquals("Gotovo", withoutTrailingMark("Gotovo ✔️"))
        assertEquals("Mat u 1: Dd8#", withoutTrailingMark("Mat u 1: Dd8#"))
        assertEquals("✓ na početku ostaje", withoutTrailingMark("✓ na početku ostaje"))
        assertEquals("✓", withoutTrailingMark("✓"))
    }
}
