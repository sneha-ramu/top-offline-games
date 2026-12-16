package com.topgames.ui.games

/** Game id -> game, for sports and games for two. */
internal val SportGames: Map<String, Rebuilt> = mapOf(
    "super_over_cricket" to Rebuilt(CricketGuide, { ink -> drawCricketCover(ink) }) { g, s, st -> CricketGame(g, s, st) },
    "pool_8_ball" to Rebuilt(PoolGuide, { ink -> drawPoolCover(ink) }) { g, s, st -> PoolGame(g, s, st) },
    "carrom_flick" to Rebuilt(CarromGuide, { _ -> drawCarromCover() }) { g, s, st -> CarromGame(g, s, st) },
    "air_hockey_2p" to Rebuilt(HockeyGuide, { _ -> drawHockeyCover() }) { g, s, st -> HockeyGame(g, s, st) },
    "pro_darts" to Rebuilt(DartsGuide, { ink -> drawDartsCover(ink) }) { g, s, st -> DartsGame(g, s, st) },
    "penalty_kick" to Rebuilt(PenaltyGuide, { ink -> drawPenaltyCover(ink) }) { g, s, st -> PenaltyGame(g, s, st) }
)
