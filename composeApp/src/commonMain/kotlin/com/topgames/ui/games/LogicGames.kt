package com.topgames.ui.games

/** Game id -> game, for logic and number puzzles. */
internal val LogicGames: Map<String, Rebuilt> = mapOf(
    "sudoku_classic" to Rebuilt(SudokuClassicGuide, SudokuClassicCover) { g, s, st -> SudokuClassicGame(g, s, st) },
    "mini_sudoku_6x6" to Rebuilt(SudokuMiniGuide, SudokuMiniCover) { g, s, st -> SudokuMiniGame(g, s, st) },
    "minesweeper" to Rebuilt(MinesweeperGuide, MinesweeperCover) { g, s, st -> MinesweeperGame(g, s, st) },
    "nonogram_picross" to Rebuilt(NonogramGuide, NonogramCover) { g, s, st -> NonogramGame(g, s, st) },
    "color_flow" to Rebuilt(ColourFlowGuide, ColourFlowCover) { g, s, st -> ColourFlowGame(g, s, st) },
    "crown_queens" to Rebuilt(CrownQueensGuide, CrownQueensCover) { g, s, st -> CrownQueensGame(g, s, st) },
)
