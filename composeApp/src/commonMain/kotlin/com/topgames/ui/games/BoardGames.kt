package com.topgames.ui.games

/** Game id -> game, for board games. */
internal val BoardGames: Map<String, Rebuilt> = mapOf(
    "chess_bot" to Rebuilt(ChessGuide, ChessCover) { g, s, st -> ChessGame(g, s, st) },
    "checkers_bot" to Rebuilt(CheckersGuide, CheckersCover) { g, s, st -> CheckersGame(g, s, st) },
    "reversi_bot" to Rebuilt(ReversiGuide, ReversiCover) { g, s, st -> ReversiGame(g, s, st) },
    "ludo_race" to Rebuilt(LudoGuide, LudoCover) { g, s, st -> LudoGame(g, s, st) },
    "snakes_ladders" to Rebuilt(SnakesGuide, SnakesCover) { g, s, st -> SnakesGame(g, s, st) },
    "backgammon_classic" to Rebuilt(BackgammonGuide, BackgammonCover) { g, s, st -> BackgammonGame(g, s, st) },
    "four_in_row_bot" to Rebuilt(FourRowGuide, FourRowCover) { g, s, st -> FourRowGame(g, s, st) },
    "ultimate_ttt" to Rebuilt(UltimateGuide, UltimateCover) { g, s, st -> UltimateGame(g, s, st) },
    "gomoku_five_stones" to Rebuilt(FiveStonesGuide, FiveStonesCover) { g, s, st -> FiveStonesGame(g, s, st) },
    "mancala_kalah" to Rebuilt(MancalaGuide, MancalaCover) { g, s, st -> MancalaGame(g, s, st) },
    "dominoes_draw" to Rebuilt(DominoesGuide, DominoesCover) { g, s, st -> DominoesGame(g, s, st) },
    "naval_grid" to Rebuilt(FleetBattleGuide, FleetBattleCover) { g, s, st -> FleetBattleGame(g, s, st) },
    "dots_and_boxes" to Rebuilt(DotsBoxesGuide, DotsBoxesCover) { g, s, st -> DotsBoxesGame(g, s, st) },
    "hex_bridge_strategy" to Rebuilt(HexBridgesGuide, HexBridgesCover) { g, s, st -> HexBridgesGame(g, s, st) },
    "shogi_board" to Rebuilt(ShogiGuide, ShogiCover) { g, s, st -> ShogiGame(g, s, st) },
    "xiangqi_board" to Rebuilt(XiangqiGuide, XiangqiCover) { g, s, st -> XiangqiGame(g, s, st) },
    "pachisi_cross" to Rebuilt(PachisiGuide, PachisiCover) { g, s, st -> PachisiGame(g, s, st) },
    "fox_hounds" to Rebuilt(FoxHoundsGuide, FoxHoundsCover) { g, s, st -> FoxHoundsGame(g, s, st) },
    "secret_ranks" to Rebuilt(SecretRanksGuide, SecretRanksCover) { g, s, st -> SecretRanksGame(g, s, st) },
    "mahjong_pairs" to Rebuilt(MahjongGuide, MahjongCover) { g, s, st -> MahjongGame(g, s, st) },
    "yatzy_dice" to Rebuilt(YatzyGuide, YatzyCover) { g, s, st -> YatzyGame(g, s, st) },
    "go_9x9" to Rebuilt(GoGuide, GoCover) { g, s, st -> GoGame(g, s, st) },
    "nine_mens_morris" to Rebuilt(MillGuide, MillCover) { g, s, st -> MillGame(g, s, st) },
    "chinese_checkers" to Rebuilt(StarJumpsGuide, StarJumpsCover) { g, s, st -> StarJumpsGame(g, s, st) },
    "quoridor_walls" to Rebuilt(WallMazeGuide, WallMazeCover) { g, s, st -> WallMazeGame(g, s, st) },
    "farkle_10k_dice" to Rebuilt(FarkleGuide, FarkleCover) { g, s, st -> FarkleGame(g, s, st) }
)
