package com.topgames.ui.games

/** Game id -> game, for card games. */
internal val CardGames: Map<String, Rebuilt> = mapOf(
    "klondike_solitaire" to Rebuilt(KlondikeGuide, { ink -> klondikeCover(ink) }) { g, s, st -> KlondikeGame(g, s, st) },
    "spider_solitaire" to Rebuilt(SpiderGuide, { ink -> spiderCover(ink) }) { g, s, st -> SpiderGame(g, s, st) },
    "freecell_solitaire" to Rebuilt(FreecellGuide, { ink -> freecellCover(ink) }) { g, s, st -> FreecellGame(g, s, st) },
    "tripeaks_solitaire" to Rebuilt(TripeaksGuide, { ink -> tripeaksCover(ink) }) { g, s, st -> TripeaksGame(g, s, st) },
    "club_21_blackjack" to Rebuilt(Club21Guide, { ink -> club21Cover(ink) }) { g, s, st -> Club21Game(g, s, st) },
    "color_match_4p_classic" to Rebuilt(ColourMatchGuide, { ink -> colourMatchCover(ink) }) { g, s, st -> ColourMatchGame(g, s, st) },
    "royal_video_poker" to Rebuilt(VideoPokerGuide, { ink -> videoPokerCover(ink) }) { g, s, st -> VideoPokerGame(g, s, st) },
    "hilo_card_streak" to Rebuilt(HiLoGuide, { ink -> hiLoCover(ink) }) { g, s, st -> HiLoGame(g, s, st) },
    "texas_holdem_club" to Rebuilt(HoldemGuide, { ink -> holdemCover(ink) }) { g, s, st -> HoldemGame(g, s, st) },
    "royal_baccarat" to Rebuilt(BaccaratGuide, { ink -> baccaratCover(ink) }) { g, s, st -> BaccaratGame(g, s, st) },
    "dragon_tiger_duel" to Rebuilt(DragonTigerGuide, { ink -> dragonTigerCover(ink) }) { g, s, st -> DragonTigerGame(g, s, st) },
    "teen_patti_classic" to Rebuilt(TeenPattiGuide, { ink -> teenPattiCover(ink) }) { g, s, st -> TeenPattiGame(g, s, st) },
    "gin_rummy_classic" to Rebuilt(GinRummyGuide, { ink -> ginRummyCover(ink) }) { g, s, st -> GinRummyGame(g, s, st) },
    "indian_rummy_13" to Rebuilt(Rummy13Guide, { ink -> rummy13Cover(ink) }) { g, s, st -> Rummy13Game(g, s, st) },
    "classic_spades_4p" to Rebuilt(SpadesGuide, { ink -> spadesCover(ink) }) { g, s, st -> SpadesGame(g, s, st) },
    "hearts_moonshot_4p" to Rebuilt(HeartsGuide, { ink -> heartsCover(ink) }) { g, s, st -> HeartsGame(g, s, st) },
    "crazy_eights_parlor" to Rebuilt(CrazyEightsGuide, { ink -> crazyEightsCover(ink) }) { g, s, st -> CrazyEightsGame(g, s, st) },
    "tile_rummy_walnut" to Rebuilt(TileRummyGuide, { ink -> tileRummyCover(ink) }) { g, s, st -> TileRummyGame(g, s, st) },
    "golden_pyramid_stack" to Rebuilt(PyramidGuide, { ink -> pyramidCover(ink) }) { g, s, st -> PyramidGame(g, s, st) },
    "yukon_solitaire" to Rebuilt(YukonGuide, { ink -> yukonCover(ink) }) { g, s, st -> YukonGame(g, s, st) },
    "golf_solitaire" to Rebuilt(GolfSolitaireGuide, { ink -> golfSolitaireCover(ink) }) { g, s, st -> GolfSolitaireGame(g, s, st) },
    "canfield_solitaire" to Rebuilt(CanfieldGuide, { ink -> canfieldCover(ink) }) { g, s, st -> CanfieldGame(g, s, st) },
    "forty_thieves" to Rebuilt(FortyThievesGuide, { ink -> fortyThievesCover(ink) }) { g, s, st -> FortyThievesGame(g, s, st) },
    "clock_solitaire" to Rebuilt(ClockPatienceGuide, { ink -> clockPatienceCover(ink) }) { g, s, st -> ClockPatienceGame(g, s, st) }
)
