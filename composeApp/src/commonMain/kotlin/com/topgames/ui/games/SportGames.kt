package com.topgames.ui.games

/** Game id -> game, for sports and games for two. */
internal val SportGames: Map<String, Rebuilt> = mapOf(
    "super_over_cricket" to Rebuilt(CricketGuide, { ink -> drawCricketCover(ink) }) { g, s, st -> CricketGame(g, s, st) },
    "pool_8_ball" to Rebuilt(PoolGuide, { ink -> drawPoolCover(ink) }) { g, s, st -> PoolGame(g, s, st) },
    "carrom_flick" to Rebuilt(CarromGuide, { _ -> drawCarromCover() }) { g, s, st -> CarromGame(g, s, st) },
    "air_hockey_2p" to Rebuilt(HockeyGuide, { _ -> drawHockeyCover() }) { g, s, st -> HockeyGame(g, s, st) },
    "pro_darts" to Rebuilt(DartsGuide, { ink -> drawDartsCover(ink) }) { g, s, st -> DartsGame(g, s, st) },
    "penalty_kick" to Rebuilt(PenaltyGuide, { ink -> drawPenaltyCover(ink) }) { g, s, st -> PenaltyGame(g, s, st) },
    "pub_snooker_147" to Rebuilt(SnookerGuide, { _ -> drawSnookerCover() }) { g, s, st -> SnookerGame(g, s, st) },
    "basketball_swipe" to Rebuilt(HoopGuide, { _ -> drawHoopCover() }) { g, s, st -> HoopGame(g, s, st) },
    "mini_golf_9" to Rebuilt(MiniGolfGuide, { _ -> drawMiniGolfCover() }) { g, s, st -> MiniGolfGame(g, s, st) },
    "alley_strike_bowling" to Rebuilt(BowlingGuide, { _ -> drawBowlingCover() }) { g, s, st -> BowlingGame(g, s, st) },
    "archery_wind_master" to Rebuilt(ArcheryGuide, { _ -> drawArcheryCover() }) { g, s, st -> ArcheryGame(g, s, st) },
    "american_football_fg" to Rebuilt(FieldGoalGuide, { _ -> drawFieldGoalCover() }) { g, s, st -> FieldGoalGame(g, s, st) },
    "baseball_homerun_derby" to Rebuilt(DerbyGuide, { _ -> drawDerbyCover() }) { g, s, st -> DerbyGame(g, s, st) },
    "tank_battle_2p" to Rebuilt(TankGuide, { _ -> drawTankCover() }) { g, s, st -> TankGame(g, s, st) },
    "tank_ricochet_2p" to Rebuilt(TankGuide, { _ -> drawTankCover() }) { g, s, st -> TankGame(g, s, st) },
    "sumo_ring_2p" to Rebuilt(SumoGuide, { _ -> drawSumoCover() }) { g, s, st -> SumoGame(g, s, st) },
    "sumo_ring_clash_2p" to Rebuilt(SumoGuide, { _ -> drawSumoCover() }) { g, s, st -> SumoGame(g, s, st) },
    "party_tug_of_war" to Rebuilt(TugGuide, { _ -> drawTugCover() }) { g, s, st -> TugGame(g, s, st) },
    "table_tennis_rally" to Rebuilt(PongGuide, { _ -> drawPongCover() }) { g, s, st -> PongGame(g, s, st) },
    "badminton_smash" to Rebuilt(BadmintonGuide, { _ -> drawBadmintonCover() }) { g, s, st -> BadmintonGame(g, s, st) }
)
