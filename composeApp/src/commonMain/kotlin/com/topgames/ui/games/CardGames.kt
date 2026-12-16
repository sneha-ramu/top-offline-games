package com.topgames.ui.games

/** Game id -> game, for card games. */
internal val CardGames: Map<String, Rebuilt> = mapOf(
    "klondike_solitaire" to Rebuilt(KlondikeGuide, { ink -> klondikeCover(ink) }) { g, s, st -> KlondikeGame(g, s, st) },
    "spider_solitaire" to Rebuilt(SpiderGuide, { ink -> spiderCover(ink) }) { g, s, st -> SpiderGame(g, s, st) },
    "freecell_solitaire" to Rebuilt(FreecellGuide, { ink -> freecellCover(ink) }) { g, s, st -> FreecellGame(g, s, st) },
    "tripeaks_solitaire" to Rebuilt(TripeaksGuide, { ink -> tripeaksCover(ink) }) { g, s, st -> TripeaksGame(g, s, st) },
    "club_21_blackjack" to Rebuilt(Club21Guide, { ink -> club21Cover(ink) }) { g, s, st -> Club21Game(g, s, st) },
    "color_match_4p_classic" to Rebuilt(ColourMatchGuide, { ink -> colourMatchCover(ink) }) { g, s, st -> ColourMatchGame(g, s, st) }
)
