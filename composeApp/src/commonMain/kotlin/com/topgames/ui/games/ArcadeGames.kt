package com.topgames.ui.games

/** Game id -> game, for quick arcade games. */
internal val ArcadeGames: Map<String, Rebuilt> = mapOf(
    "hill_climb_buggy" to Rebuilt(HillBuggyGuide, HillBuggyCover) { g, s, st -> HillBuggyGame(g, s, st) },
    "neon_cube_jump" to Rebuilt(CubeJumpGuide, CubeJumpCover) { g, s, st -> CubeJumpGame(g, s, st) },
    "slingshot_fortress" to Rebuilt(SlingshotFortGuide, SlingshotFortCover) { g, s, st -> SlingshotFortGame(g, s, st) },
    "piano_tiles_rhythm" to Rebuilt(PianoRhythmGuide, PianoRhythmCover) { g, s, st -> PianoRhythmGame(g, s, st) },
    "brick_breaker" to Rebuilt(BrickBreakerGuide, BrickBreakerCover) { g, s, st -> BrickBreakerNewGame(g, s, st) },
    "classic_snake" to Rebuilt(ClassicSnakeGuide, ClassicSnakeCover) { g, s, st -> ClassicSnakeNewGame(g, s, st) },
    "flappy_glide" to Rebuilt(GlideBirdGuide, GlideBirdCover) { g, s, st -> GlideBirdGame(g, s, st) },
    "star_blaster_wing" to Rebuilt(StarWingGuide, StarWingCover) { g, s, st -> StarWingGame(g, s, st) },
    "fruit_slice" to Rebuilt(FruitSliceGuide, FruitSliceCover) { g, s, st -> FruitSliceGame(g, s, st) },
    "sky_tower_stack" to Rebuilt(SkyTowerGuide, SkyTowerCover) { g, s, st -> SkyTowerGame(g, s, st) },
    "ballz_volley_bounce" to Rebuilt(BallVolleyGuide, BallVolleyCover) { g, s, st -> BallVolleyGame(g, s, st) },
    "one_net_fish_reef" to Rebuilt(FishReefGuide, FishReefCover) { g, s, st -> FishReefGame(g, s, st) },
    "save_the_doggy_bees" to Rebuilt(DoggyGuardGuide, DoggyGuardCover) { g, s, st -> DoggyGuardGame(g, s, st) }
)
