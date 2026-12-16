package com.topgames.ui.games

/** Game id -> game, for logic and number puzzles. */
internal val LogicGames: Map<String, Rebuilt> = mapOf(
    "sudoku_classic" to Rebuilt(SudokuClassicGuide, SudokuClassicCover) { g, s, st -> SudokuClassicGame(g, s, st) },
    "mini_sudoku_6x6" to Rebuilt(SudokuMiniGuide, SudokuMiniCover) { g, s, st -> SudokuMiniGame(g, s, st) },
    "minesweeper" to Rebuilt(MinesweeperGuide, MinesweeperCover) { g, s, st -> MinesweeperGame(g, s, st) },
    "nonogram_picross" to Rebuilt(NonogramGuide, NonogramCover) { g, s, st -> NonogramGame(g, s, st) },
    "color_flow" to Rebuilt(ColourFlowGuide, ColourFlowCover) { g, s, st -> ColourFlowGame(g, s, st) },
    "crown_queens" to Rebuilt(CrownQueensGuide, CrownQueensCover) { g, s, st -> CrownQueensGame(g, s, st) },
    "calcudoku_math_grid" to Rebuilt(MathCagesGuide, MathCagesCover) { g, s, st -> MathCagesGame(g, s, st) },
    "kakuro_sums" to Rebuilt(SumCrossGuide, SumCrossCover) { g, s, st -> SumCrossGame(g, s, st) },
    "sun_moon_binary" to Rebuilt(SunMoonGuide, SunMoonCover) { g, s, st -> SunMoonGame(g, s, st) },
    "path_zip" to Rebuilt(NumberPathGuide, NumberPathCover) { g, s, st -> NumberPathGame(g, s, st) },
    "slitherlink_loop" to Rebuilt(LoopLineGuide, LoopLineCover) { g, s, st -> LoopLineGame(g, s, st) },
    "island_bridges_hashi" to Rebuilt(IslandBridgesGuide, IslandBridgesCover) { g, s, st -> IslandBridgesGame(g, s, st) },
    "unblock_escape" to Rebuilt(UnblockGuide, UnblockCover) { g, s, st -> UnblockGame(g, s, st) },
    "sokoban_crates" to Rebuilt(CrateGuide, CrateCover) { g, s, st -> CrateGame(g, s, st) },
    "lights_out" to Rebuilt(LanternGuide, LanternCover) { g, s, st -> LanternGame(g, s, st) },
    "pipe_rotate" to Rebuilt(PipeFlowGuide, PipeFlowCover) { g, s, st -> PipeFlowGame(g, s, st) },
    "slide_15" to Rebuilt(SlideTileGuide, SlideTileCover) { g, s, st -> SlideTileGame(g, s, st) },
    "tangram_fit" to Rebuilt(ShapeFitGuide, ShapeFitCover) { g, s, st -> ShapeFitGame(g, s, st) },
    "trap_path_hex_fox" to Rebuilt(FoxTrapGuide, FoxTrapCover) { g, s, st -> FoxTrapGame(g, s, st) },
    "laser_mirror_prism" to Rebuilt(BeamGuide, BeamCover) { g, s, st -> BeamGame(g, s, st) },
    "glacier_ice_slide" to Rebuilt(GlacierGuide, GlacierCover) { g, s, st -> GlacierGame(g, s, st) },
    "killer_sudoku" to Rebuilt(KillerGuide, KillerCover) { g, s, st -> KillerGame(g, s, st) },
    "futoshiki" to Rebuilt(FutoGuide, FutoCover) { g, s, st -> FutoGame(g, s, st) },
    "skyscrapers" to Rebuilt(SkylineGuide, SkylineCover) { g, s, st -> SkylineGame(g, s, st) },
)
