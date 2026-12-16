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
    "save_the_doggy_bees" to Rebuilt(DoggyGuardGuide, DoggyGuardCover) { g, s, st -> DoggyGuardGame(g, s, st) },
    "color_cannon_blast" to Rebuilt(ColourCannonGuide, ColourCannonCover) { g, s, st -> ColourCannonGame(g, s, st) },
    "knife_toss" to Rebuilt(KnifeTossGuide, KnifeTossCover) { g, s, st -> KnifeTossGame(g, s, st) },
    "helix_drop" to Rebuilt(HelixDropGuide, HelixDropCover) { g, s, st -> HelixDropGame(g, s, st) },
    "stack_smash" to Rebuilt(BallSmashGuide, BallSmashCover) { g, s, st -> BallSmashGame(g, s, st) },
    "hole_gobble" to Rebuilt(HoleGobbleGuide, HoleGobbleCover) { g, s, st -> HoleGobbleGame(g, s, st) },
    "jetpack_dash" to Rebuilt(JetpackDashGuide, JetpackDashCover) { g, s, st -> JetpackDashGame(g, s, st) },
    "maze_muncher" to Rebuilt(MazeMuncherGuide, MazeMuncherCover) { g, s, st -> MazeMuncherGame(g, s, st) },
    "rock_blaster" to Rebuilt(RockBlasterGuide, RockBlasterCover) { g, s, st -> RockBlasterGame(g, s, st) },
    "star_defenders" to Rebuilt(StarDefendersGuide, StarDefendersCover) { g, s, st -> StarDefendersGame(g, s, st) },
    "pinball_neon" to Rebuilt(NeonPinballGuide, NeonPinballCover) { g, s, st -> NeonPinballGame(g, s, st) },
    "highway_nitro" to Rebuilt(HighwayNitroGuide, HighwayNitroCover) { g, s, st -> HighwayNitroGame(g, s, st) },
    "drift_racer" to Rebuilt(DriftRacerGuide, DriftRacerCover) { g, s, st -> DriftRacerGame(g, s, st) }
)
