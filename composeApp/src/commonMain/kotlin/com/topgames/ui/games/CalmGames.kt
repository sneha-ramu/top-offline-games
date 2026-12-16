package com.topgames.ui.games

/** Game id -> game, for calm toys and games for small children. */
internal val CalmGames: Map<String, Rebuilt> = mapOf(
    "bubble_wrap_zen" to Rebuilt(BubbleWrapGuide, BubbleWrapCover) { g, s, st -> BubbleWrapGame(g, s, st) },
    "bamboo_chimes_zen" to Rebuilt(WindChimesGuide, WindChimesCover) { g, s, st -> WindChimesGame(g, s, st) },
    "newton_cradle_3d" to Rebuilt(NewtonCradleGuide, NewtonCradleCover) { g, s, st -> NewtonCradleGame(g, s, st) },
    "kinetic_sand_studio" to Rebuilt(SandGardenGuide, SandGardenCover) { g, s, st -> SandGardenGame(g, s, st) },
    "fidget_switches_zen" to Rebuilt(FidgetBoardGuide, FidgetBoardCover) { g, s, st -> FidgetBoardGame(g, s, st) },
    "glow_mandala_zen" to Rebuilt(GlowMandalaGuide, GlowMandalaCover) { g, s, st -> GlowMandalaGame(g, s, st) }
)
