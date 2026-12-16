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
    "teen_patti_classic" to Rebuilt(TeenPattiGuide, { ink -> teenPattiCover(ink) }) { g, s, st -> TeenPattiGame(g, s, st) }
)
