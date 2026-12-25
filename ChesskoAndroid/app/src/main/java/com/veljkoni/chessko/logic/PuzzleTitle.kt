package com.veljkoni.chessko.logic

/**
 * Tema koja ide u naslov zadatka: prvo mat u N poteza, pa prva poznata po redu iz
 * zadatka. `null` → ekran pise „Pronadji najbolji potez". iOS: `LocalFormat.swift`.
 */
fun puzzleTitleTheme(themes: List<String>, known: Set<String>): String? =
    (1..5).map { "mateIn$it" }.firstOrNull { it in known && it in themes }
        ?: themes.firstOrNull { it in known }

/**
 * Posle resenog: „Sledeći dan" postoji samo na dnevnom zadatku iz proslosti. U vezbanju
 * bi korisnika tiho izbacio u tudji datum. iOS: `LocalFormat.swift`.
 */
fun showsNextDayButton(isDaily: Boolean, canGoNext: Boolean): Boolean = isDaily && canGoNext
