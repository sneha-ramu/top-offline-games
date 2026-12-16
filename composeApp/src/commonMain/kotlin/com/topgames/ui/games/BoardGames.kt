package com.topgames.ui.games

/** Game id -> game, for board games. */
internal val BoardGames: Map<String, Rebuilt> = mapOf(
    "chess_bot" to Rebuilt(ChessGuide, ChessCover) { g, s, st -> ChessGame(g, s, st) },
    "checkers_bot" to Rebuilt(CheckersGuide, CheckersCover) { g, s, st -> CheckersGame(g, s, st) },
    "reversi_bot" to Rebuilt(ReversiGuide, ReversiCover) { g, s, st -> ReversiGame(g, s, st) },
    "ludo_race" to Rebuilt(LudoGuide, LudoCover) { g, s, st -> LudoGame(g, s, st) },
    "snakes_ladders" to Rebuilt(SnakesGuide, SnakesCover) { g, s, st -> SnakesGame(g, s, st) },
    "backgammon_classic" to Rebuilt(BackgammonGuide, BackgammonCover) { g, s, st -> BackgammonGame(g, s, st) }
)
