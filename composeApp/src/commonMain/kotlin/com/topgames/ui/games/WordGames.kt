package com.topgames.ui.games

/** Game id -> game, for words and quizzes. */
internal val WordGames: Map<String, Rebuilt> = mapOf(
    "five_letter_guess" to Rebuilt(FiveGuessGuide, FiveGuessCover) { g, s, st -> FiveGuessGame(g, s, st) },
    "word_links_4x4" to Rebuilt(WordLinksGuide, WordLinksCover) { g, s, st -> WordLinksGame(g, s, st) },
    "mini_crossword" to Rebuilt(MiniCrosswordGuide, MiniCrosswordCover) { g, s, st -> MiniCrosswordGame(g, s, st) },
    "word_search" to Rebuilt(WordSearchGuide, WordSearchCover) { g, s, st -> WordSearchGame(g, s, st) },
    "letter_wheel" to Rebuilt(LetterWheelGuide, LetterWheelCover) { g, s, st -> LetterWheelGame(g, s, st) },
    "spelling_hive" to Rebuilt(SpellingHiveGuide, SpellingHiveCover) { g, s, st -> SpellingHiveGame(g, s, st) },
    "cryptogram_quotes" to Rebuilt(CryptoGuide, CryptoCover) { g, s, st -> CryptoGame(g, s, st) },
    "word_rescue" to Rebuilt(RescueGuide, RescueCover) { g, s, st -> RescueGame(g, s, st) },
    "impostor_party" to Rebuilt(ImpostorGuide, ImpostorCover) { g, s, st -> ImpostorGame(g, s, st) },
    "word_swipe_grid" to Rebuilt(SwipeGridGuide, SwipeGridCover) { g, s, st -> SwipeGridGame(g, s, st) },
    "anagram_tile_sprint" to Rebuilt(AnagramTilesGuide, AnagramTilesCover) { g, s, st -> AnagramTilesGame(g, s, st) },
    "word_ladder_bridge" to Rebuilt(WordLadderGuide, WordLadderCover) { g, s, st -> WordLadderGame(g, s, st) },
)
