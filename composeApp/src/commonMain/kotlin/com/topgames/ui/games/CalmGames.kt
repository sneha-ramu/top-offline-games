package com.topgames.ui.games

/** Game id -> game, for calm toys and games for small children. */
internal val CalmGames: Map<String, Rebuilt> = mapOf(
    "bubble_wrap_zen" to Rebuilt(BubbleWrapGuide, BubbleWrapCover) { g, s, st -> BubbleWrapGame(g, s, st) },
    "bamboo_chimes_zen" to Rebuilt(WindChimesGuide, WindChimesCover) { g, s, st -> WindChimesGame(g, s, st) },
    "newton_cradle_3d" to Rebuilt(NewtonCradleGuide, NewtonCradleCover) { g, s, st -> NewtonCradleGame(g, s, st) },
    "kinetic_sand_studio" to Rebuilt(SandGardenGuide, SandGardenCover) { g, s, st -> SandGardenGame(g, s, st) },
    "fidget_switches_zen" to Rebuilt(FidgetBoardGuide, FidgetBoardCover) { g, s, st -> FidgetBoardGame(g, s, st) },
    "glow_mandala_zen" to Rebuilt(GlowMandalaGuide, GlowMandalaCover) { g, s, st -> GlowMandalaGame(g, s, st) },
    "kids_travel_coloring" to Rebuilt(CrayonGuide, CrayonCover) { g, s, st -> CrayonGame(g, s, st) },
    "kids_magnetic_jigsaw" to Rebuilt(JigsawGuide, JigsawCover) { g, s, st -> JigsawGame(g, s, st) },
    "kids_abc_123_trace" to Rebuilt(TraceGuide, TraceCover) { g, s, st -> TraceGame(g, s, st) },
    "kids_animal_piano" to Rebuilt(AnimalPianoGuide, AnimalPianoCover) { g, s, st -> AnimalPianoGame(g, s, st) },
    "kids_shape_sorter" to Rebuilt(SorterGuide, SorterCover) { g, s, st -> SorterGame(g, s, st) },
    "kids_memory_zoo" to Rebuilt(ZooGuide, ZooCover) { g, s, st -> ZooGame(g, s, st) },
    "kids_balloon_pop" to Rebuilt(BalloonGuide, BalloonCover) { g, s, st -> BalloonGame(g, s, st) },
    "kids_dino_dig" to Rebuilt(DinoGuide, DinoCover) { g, s, st -> DinoGame(g, s, st) },
    "kids_pizza_chef" to Rebuilt(PizzaGuide, PizzaCover) { g, s, st -> PizzaGame(g, s, st) },
    "kids_spot_difference" to Rebuilt(SpotterGuide, SpotterCover) { g, s, st -> SpotterGame(g, s, st) },
    "silicone_pop_it_3d" to Rebuilt(SquishGuide, SquishCover) { g, s, st -> SquishGame(g, s, st) },
    "wooden_dominoes_zen" to Rebuilt(CascadeGuide, CascadeCover) { g, s, st -> CascadeGame(g, s, st) },
    "kids_dollhouse_play" to Rebuilt(DollHouseGuide, DollHouseCover) { g, s, st -> DollHouseGame(g, s, st) },
    "pond_ripple_zen" to Rebuilt(KoiPondGuide, KoiPondCover) { g, s, st -> KoiPondGame(g, s, st) },
    "beat_maker_pads" to Rebuilt(BeatPadsGuide, BeatPadsCover) { g, s, st -> BeatPadsGame(g, s, st) },
)
