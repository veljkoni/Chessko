package com.veljkoni.chessko

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Rotacija je vracala na tab Igra i brisala zadatak, korak i sat u toku: Android je pravio ekran
 * iznova, a stanje je zivelo samo u kompoziciji. Cita izvor, isti obrazac kao `MainActivitySoundWiringTest`.
 */
class RotationKeepsScreenTest {

    @Test
    fun rotationDoesNotRecreateTheActivity() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val handled = Regex("android:configChanges=\"([^\"]*)\"").find(manifest)?.groupValues?.get(1).orEmpty().split("|")
        for (change in listOf("orientation", "screenSize", "smallestScreenSize", "screenLayout", "uiMode")) {
            assertTrue("`$change` mora biti u configChanges", change in handled)
        }
    }

    @Test
    fun selectedTabSurvivesRecreationAndLanguageChange() {
        val source = File("src/main/java/com/veljkoni/chessko/MainActivity.kt").readText()
        val tab = source.indexOf("var activeTab by rememberSaveable")
        assertTrue("izabrani tab mora biti `rememberSaveable`", tab >= 0)
        assertTrue("izabrani tab mora stajati iznad `key(languageKey)`", tab < source.indexOf("key(languageKey) {"))
    }
}
