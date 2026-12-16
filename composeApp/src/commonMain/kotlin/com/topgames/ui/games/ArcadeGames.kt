package com.topgames.ui.games

/** Game id -> game, for quick arcade games. */
internal val ArcadeGames: Map<String, Rebuilt> = mapOf(
    "hill_climb_buggy" to Rebuilt(HillBuggyGuide, HillBuggyCover) { g, s, st -> HillBuggyGame(g, s, st) },
    "neon_cube_jump" to Rebuilt(CubeJumpGuide, CubeJumpCover) { g, s, st -> CubeJumpGame(g, s, st) },
    "slingshot_fortress" to Rebuilt(SlingshotFortGuide, SlingshotFortCover) { g, s, st -> SlingshotFortGame(g, s, st) },
    "piano_tiles_rhythm" to Rebuilt(PianoRhythmGuide, PianoRhythmCover) { g, s, st -> PianoRhythmGame(g, s, st) },
    "brick_breaker" to Rebuilt(BrickBreakerGuide, BrickBreakerCover) { g, s, st -> BrickBreakerNewGame(g, s, st) },
    "classic_snake" to Rebuilt(ClassicSnakeGuide, ClassicSnakeCover) { g, s, st -> ClassicSnakeNewGame(g, s, st) }
)
