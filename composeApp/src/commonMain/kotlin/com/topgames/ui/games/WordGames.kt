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
    "kite_letter_guess" to Rebuilt(KiteGuessGuide, KiteGuessCover) { g, s, st -> KiteGuessGame(g, s, st) },
    "word_stack_fall" to Rebuilt(WordStackGuide, WordStackCover) { g, s, st -> WordStackGame(g, s, st) },
    "cipher_quotes" to Rebuilt(SecretCodeGuide, SecretCodeCover) { g, s, st -> SecretCodeGame(g, s, st) },
    "word_chain_link" to Rebuilt(WordChainGuide, WordChainCover) { g, s, st -> WordChainGame(g, s, st) },
    "rhyme_time_pairs" to Rebuilt(RhymeTimeGuide, RhymeTimeCover) { g, s, st -> RhymeTimeGame(g, s, st) },
    "letter_tiles_duel" to Rebuilt(LetterTilesGuide, LetterTilesCover) { g, s, st -> LetterTilesGame(g, s, st) },
    "word_bloom_garden" to Rebuilt(WordBloomGuide, { ink -> drawWordBloomCover(ink) }) { g, s, st -> WordBloomGame(g, s, st) },
)
