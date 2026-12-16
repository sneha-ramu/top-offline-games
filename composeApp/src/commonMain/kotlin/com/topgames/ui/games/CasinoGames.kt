package com.topgames.ui.games

/** Game id -> game, for casino tables, dice and chance. */
internal val CasinoGames: Map<String, Rebuilt> = mapOf(
    "royal_777_slots" to Rebuilt(LuckySlotsGuide, { ink -> luckySlotsCover(ink) }) { g, s, st -> LuckySlotsGame(g, s, st) },
    "vegas_5reel_slots" to Rebuilt(FiveReelGuide, { ink -> fiveReelCover(ink) }) { g, s, st -> FiveReelGame(g, s, st) },
    "mega_fortune_wheel" to Rebuilt(FortuneWheelGuide, { ink -> fortuneWheelCover(ink) }) { g, s, st -> FortuneWheelGame(g, s, st) },
    "plinko_prize_drop" to Rebuilt(PlinkoGuide, { ink -> plinkoCover(ink) }) { g, s, st -> PlinkoGame(g, s, st) },
    "lucky_crash_rocket" to Rebuilt(RocketCashGuide, { ink -> rocketCashCover(ink) }) { g, s, st -> RocketCashGame(g, s, st) },
    "golden_scratch_cards" to Rebuilt(ScratchGuide, { ink -> scratchCover(ink) }) { g, s, st -> ScratchGame(g, s, st) },
    // Dice, balls and numbers (DiceHallKit.kt).
    "classic_craps_dice" to Rebuilt(CrapsGuide, { ink -> crapsCover(ink) }) { g, s, st -> CrapsGame(g, s, st) },
    "keno_80_draw" to Rebuilt(KenoGuide, { ink -> kenoCover(ink) }) { g, s, st -> KenoGame(g, s, st) },
    "sic_bo_dice" to Rebuilt(SicBoGuide, { ink -> sicBoCover(ink) }) { g, s, st -> SicBoGame(g, s, st) },
    "casino_mines_grid" to Rebuilt(GemMinesGuide, { ink -> gemMinesCover(ink) }) { g, s, st -> GemMinesGame(g, s, st) },
    "limbo_target_mult" to Rebuilt(LimboGuide, { ink -> limboCover(ink) }) { g, s, st -> LimboGame(g, s, st) },
    "bingo_75_hall" to Rebuilt(BingoHallGuide, { ink -> bingoHallCover(ink) }) { g, s, st -> BingoHallGame(g, s, st) },
    // Card tables against the house and the computer players (CroupierKit.kt).
    "andar_bahar" to Rebuilt(AndarBaharGuide, { ink -> andarBaharCover(ink) }) { g, s, st -> AndarBaharGame(g, s, st) },
    "three_card_poker" to Rebuilt(ThreeCardGuide, { ink -> threeCardCover(ink) }) { g, s, st -> ThreeCardGame(g, s, st) },
    "caribbean_stud" to Rebuilt(CaribStudGuide, { ink -> caribStudCover(ink) }) { g, s, st -> CaribStudGame(g, s, st) },
    "omaha_poker" to Rebuilt(OmahaGuide, { ink -> omahaCover(ink) }) { g, s, st -> OmahaGame(g, s, st) },
    "pai_gow_poker" to Rebuilt(PaiGowGuide, { ink -> paiGowCover(ink) }) { g, s, st -> PaiGowGame(g, s, st) },
    "book_of_sands_slots" to Rebuilt(SandsGuide, { ink -> sandsCover(ink) }) { g, s, st -> SandsGame(g, s, st) }
)
