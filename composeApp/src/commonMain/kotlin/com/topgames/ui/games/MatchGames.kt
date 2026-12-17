package com.topgames.ui.games

/** Game id -> game, for matching, merging and sorting. */
internal val MatchGames: Map<String, Rebuilt> = mapOf(
    "three_tiles_zen_match" to Rebuilt(ThreeTilesGuide, ThreeTilesCover) { g, s, st -> ThreeTilesGame(g, s, st) },
    "royal_kingdom_castle" to Rebuilt(CastleGemsGuide, CastleGemsCover) { g, s, st -> CastleGemsGame(g, s, st) },
    "liquid_sort" to Rebuilt(LiquidSortGuide, LiquidSortCover) { g, s, st -> LiquidSortGame(g, s, st) },
    "tile_2048" to Rebuilt(Tile2048Guide, Tile2048Cover) { g, s, st -> Tile2048Game(g, s, st) },
    "link_2248" to Rebuilt(NumberLinkGuide, NumberLinkCover) { g, s, st -> NumberLinkGame(g, s, st) },
    "gravity_fruit_mix" to Rebuilt(FruitDropGuide, FruitDropCover) { g, s, st -> FruitDropGame(g, s, st) },
    "garden_swap_match" to Rebuilt(GardenBloomGuide, GardenBloomCover) { g, s, st -> GardenBloomGame(g, s, st) },
    "room_makeover_match" to Rebuilt(RoomMakeoverGuide, RoomMakeoverCover) { g, s, st -> RoomMakeoverGame(g, s, st) }
)
