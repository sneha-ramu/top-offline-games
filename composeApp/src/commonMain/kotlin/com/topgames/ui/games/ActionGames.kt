package com.topgames.ui.games

/** Game id -> game, for longer action, building and story games. */
internal val ActionGames: Map<String, Rebuilt> = mapOf(
    "township_farm_city" to Rebuilt(FarmTownGuide, { ink -> drawFarmCover(ink) }) { g, s, st -> FarmTownGame(g, s, st) },
    "pocket_hotel_tycoon" to Rebuilt(PocketHotelGuide, { ink -> drawHotelCover(ink) }) { g, s, st -> PocketHotelGame(g, s, st) },
    "crosswalk_hop" to Rebuilt(CrosswalkHopGuide, { ink -> drawHopCover(ink) }) { g, s, st -> CrosswalkHopGame(g, s, st) },
    "crowd_gate_rush" to Rebuilt(CrowdGateGuide, { ink -> drawCrowdCover(ink) }) { g, s, st -> CrowdGateGame(g, s, st) },
    "metro_lane_surfer" to Rebuilt(MetroLaneGuide, { ink -> drawMetroCover(ink) }) { g, s, st -> MetroLaneGame(g, s, st) },
    "garden_lane_defense" to Rebuilt(GardenLaneGuide, { ink -> drawGardenCover(ink) }) { g, s, st -> GardenLaneGame(g, s, st) },
)
