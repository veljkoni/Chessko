package com.veljkoni.chessko.logic

/**
 * Izgled koordinata na tabli: velicina prati polje, a boja kontrast — na svakom polju tamno
 * ili belo, sta se bolje vidi. Do 2.8 su bile 9 u boji suprotnog polja (oko 3 : 1) i nisu se
 * citale ni na tabletu. iOS: `Models/BoardCoordinateStyle.swift`, isti brojevi.
 */
object BoardCoordinateStyle {
    fun fontSize(squareSide: Float): Float = (squareSide * 0.23f).coerceIn(11f, 18f)

    /** Relativna osvetljenost po WCAG-u; ispod nje belo ima veci kontrast od tamnog mastila. */
    fun prefersWhite(luminance: Float): Boolean = luminance < 0.191f

    const val DARK_INK = 0xFF0B1022
}
