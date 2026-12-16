package com.topgames.ui.games

/** Game id -> game, for casino tables, dice and chance. */
internal val CasinoGames: Map<String, Rebuilt> = mapOf(
    "royal_777_slots" to Rebuilt(LuckySlotsGuide, { ink -> luckySlotsCover(ink) }) { g, s, st -> LuckySlotsGame(g, s, st) },
    "vegas_5reel_slots" to Rebuilt(FiveReelGuide, { ink -> fiveReelCover(ink) }) { g, s, st -> FiveReelGame(g, s, st) },
    "mega_fortune_wheel" to Rebuilt(FortuneWheelGuide, { ink -> fortuneWheelCover(ink) }) { g, s, st -> FortuneWheelGame(g, s, st) },
    "plinko_prize_drop" to Rebuilt(PlinkoGuide, { ink -> plinkoCover(ink) }) { g, s, st -> PlinkoGame(g, s, st) },
    "lucky_crash_rocket" to Rebuilt(RocketCashGuide, { ink -> rocketCashCover(ink) }) { g, s, st -> RocketCashGame(g, s, st) },
    "golden_scratch_cards" to Rebuilt(ScratchGuide, { ink -> scratchCover(ink) }) { g, s, st -> ScratchGame(g, s, st) }
)
