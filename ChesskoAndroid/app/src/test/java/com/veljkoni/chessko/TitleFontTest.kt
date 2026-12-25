package com.veljkoni.chessko

import com.veljkoni.chessko.ui.theme.TitleFace
import com.veljkoni.chessko.ui.theme.titleFace
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pismo naslova po jeziku APLIKACIJE (spec „Veče", „Slova"). Isti slucajevi kao iOS `LocalFormatTests`. */
class TitleFontTest {

    @Test
    fun latinLanguagesUseFraunces() {
        for (lang in listOf("sr", "en", "fr", "de", "it")) {
            assertEquals(lang, TitleFace.FRAUNCES, titleFace(lang))
        }
    }

    @Test
    fun russianUsesLiterata() {
        assertEquals(TitleFace.LITERATA, titleFace("ru"))
    }

    /** Fraunces nema ni kineske znake ni devanagari; `Loc.getLanguage()` za kineski vraca „zh". */
    @Test
    fun chineseHindiAndUnknownUseSystemSerif() {
        for (lang in listOf("zh-Hans", "zh", "hi", "ja", "")) {
            assertEquals(lang, TitleFace.SYSTEM_SERIF, titleFace(lang))
        }
    }
}
