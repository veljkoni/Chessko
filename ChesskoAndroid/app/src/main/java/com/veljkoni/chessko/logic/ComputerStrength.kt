package com.veljkoni.chessko.logic

/**
 * Jacina Chesska: jedan klizac umesto pet nivoa i posebnog Stockfish menija. Stockfish od oko
 * 1320 i 1600 se ne nudi: te jacine vec daju slabiji nivoi. iOS: `ComputerStrength` u
 * `GameViewModel.swift`, isti spisak.
 *
 * @param level samo uz `STOCKFISH`
 * @param rating `null` = najjace, bez broja
 */
data class ComputerStrength(val difficulty: GameDifficulty, val level: StockfishLevel?, val rating: Int?) {
    val text: String get() = rating?.let { loc("oko %@").replace("%@", it.toString()) } ?: loc("Najjače")

    companion object {
        val all = listOf(
            ComputerStrength(GameDifficulty.BEGINNER, null, 500),
            ComputerStrength(GameDifficulty.EASY, null, 900),
            ComputerStrength(GameDifficulty.MEDIUM, null, 1300),
            ComputerStrength(GameDifficulty.HARD, null, 1700),
            ComputerStrength(GameDifficulty.STOCKFISH, StockfishLevel.INTERMEDIATE, 1900),
            ComputerStrength(GameDifficulty.STOCKFISH, StockfishLevel.ADVANCED, 2200),
            ComputerStrength(GameDifficulty.STOCKFISH, StockfishLevel.EXPERT, 2600),
            ComputerStrength(GameDifficulty.STOCKFISH, StockfishLevel.MAXIMUM, null)
        )

        /** Sacuvan nivo koji se vise ne nudi pada na prvi Stockfish. */
        fun index(difficulty: GameDifficulty, level: StockfishLevel): Int =
            all.indexOfFirst { it.difficulty == difficulty && (it.level == null || it.level == level) }
                .takeIf { it >= 0 } ?: all.indexOfFirst { it.difficulty == difficulty }
    }
}
