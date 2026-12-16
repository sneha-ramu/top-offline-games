package com.topgames.ui.games

/** Game id -> game, for longer action, building and story games. */
internal val ActionGames: Map<String, Rebuilt> = mapOf(
    "township_farm_city" to Rebuilt(FarmTownGuide, { ink -> drawFarmCover(ink) }) { g, s, st -> FarmTownGame(g, s, st) },
    "pocket_hotel_tycoon" to Rebuilt(PocketHotelGuide, { ink -> drawHotelCover(ink) }) { g, s, st -> PocketHotelGame(g, s, st) },
    "crosswalk_hop" to Rebuilt(CrosswalkHopGuide, { ink -> drawHopCover(ink) }) { g, s, st -> CrosswalkHopGame(g, s, st) },
    "crowd_gate_rush" to Rebuilt(CrowdGateGuide, { ink -> drawCrowdCover(ink) }) { g, s, st -> CrowdGateGame(g, s, st) },
    "metro_lane_surfer" to Rebuilt(MetroLaneGuide, { ink -> drawMetroCover(ink) }) { g, s, st -> MetroLaneGame(g, s, st) },
    "garden_lane_defense" to Rebuilt(GardenLaneGuide, { ink -> drawGardenCover(ink) }) { g, s, st -> GardenLaneGame(g, s, st) },
    "bastion_tower_defense" to Rebuilt(BastionGuide, { ink -> drawBastionCover(ink) }) { g, s, st -> BastionGame(g, s, st) },
    "shadow_blade_survival" to Rebuilt(BladeGuide, { ink -> drawBladeCover(ink) }) { g, s, st -> BladeGame(g, s, st) },
    "pocket_pet_buddy" to Rebuilt(PetGuide, { ink -> drawPetCover(ink) }) { g, s, st -> PetGame(g, s, st) },
    "five_a_side_football" to Rebuilt(FutsalGuide, { ink -> drawFutsalCover(ink) }) { g, s, st -> FutsalGame(g, s, st) },
    "kabaddi_raid" to Rebuilt(KabaddiGuide, { ink -> drawKabaddiCover(ink) }) { g, s, st -> KabaddiGame(g, s, st) },
    "kite_fighter" to Rebuilt(KiteGuide, { ink -> drawKiteCover(ink) }) { g, s, st -> KiteGame(g, s, st) },
)
