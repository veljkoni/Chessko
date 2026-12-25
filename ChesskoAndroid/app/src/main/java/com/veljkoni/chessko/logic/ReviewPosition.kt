package com.veljkoni.chessko.logic

// Pregled partije ide po ISTORIJI stanja (`GameViewModel.goToMove`, 0..total), a lista
// poteza crta NOTACIJE. Broj im je isti dok partija traje u jednom procesu. Posle
// ponovnog otvaranja aplikacije unosi istorije nemaju notacije, pa ih posle „Vrati potez"
// ima manje, ili nijedna: one tada pripadaju KRAJU istorije.

object ReviewPosition {
    /**
     * Pozicija u istoriji kao broj odigranih poteza sa spiska (sta je izabrano u listi).
     * 0 = pre prvog zapisanog poteza.
     */
    fun toNotation(position: Int, total: Int, notations: Int): Int =
        (position - (total - notations)).coerceIn(0, notations)

    /** Obrnuto: potez izabran u listi (1 = prvi zapisan) kao pozicija u istoriji. */
    fun toHistory(selected: Int, total: Int, notations: Int): Int = selected + (total - notations)

    /**
     * Red liste koji treba da se vidi (od 0): izabran potez, prvi red kad je izabrana
     * pozicija pre njih (0), poslednji u zivoj partiji (`null`).
     */
    fun listRow(selected: Int?, notations: Int): Int {
        val ply = (selected ?: notations) - 1
        return ply.coerceIn(0, maxOf(0, notations - 1)) / 2
    }
}
