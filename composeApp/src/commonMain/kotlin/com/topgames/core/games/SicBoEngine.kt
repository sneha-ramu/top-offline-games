package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Sic Bo: three dice shaken under a glass dome. [bets] holds chips on every spot of the layout (see [SicBo] for the numbering).
 * Once shaken, [shown] is true and [last] keeps the bets of that round, [won] what came back.
 */
@Serializable
data class SicBoState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rounds: Int = 0, val chips: Int = SicBo.START, val chip: Int = 5,
    val bets: List<Int> = List(SicBo.SPOTS) { 0 }, val last: List<Int> = List(SicBo.SPOTS) { 0 }, val dice: List<Int> = listOf(2, 4, 5),
    val shown: Boolean = false, val won: Int = 0, val staked: Int = 0, val history: List<Int> = emptyList(), val loans: Int = 0, val lent: Boolean = false, val best: Int = SicBo.START
)

object SicBo {
    const val START = 500; const val LOAN = 500
    const val SMALL = 0; const val BIG = 1; const val ODD = 2; const val EVEN = 3; const val ANY_TRIPLE = 4
    /** Double of face f (1..6) is spot DOUBLE + f - 1; triple of face f is TRIPLE + f - 1; total t (4..17) is TOTAL + t - 4. */
    const val DOUBLE = 5; const val TRIPLE = 11; const val TOTAL = 17; const val PAIR = 31; const val SINGLE = 46; const val SPOTS = 52
    val Chips = listOf(1, 5, 25, 100, 500)
    /** The fifteen two-dice pairs, in layout order. */
    val Pairs: List<Pair<Int, Int>> = buildList { for (a in 1..6) for (b in a + 1..6) add(a to b) }
    /** What each total pays to one. */
    val TotalPays = mapOf(4 to 60, 5 to 30, 6 to 17, 7 to 12, 8 to 8, 9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 8, 14 to 12, 15 to 17, 16 to 30, 17 to 60)

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = SicBoState(level, endless, seed)

    /** The stated payout of [spot] "to one"; single numbers pay 1, 2 or 3 to one by how many dice show them. */
    fun pays(spot: Int): String = when (spot) {
        SMALL, BIG, ODD, EVEN -> "1 to 1"; ANY_TRIPLE -> "30 to 1"; in DOUBLE until TRIPLE -> "10 to 1"; in TRIPLE until TOTAL -> "180 to 1"
        in TOTAL until PAIR -> "${TotalPays[spot - TOTAL + 4]} to 1"; in PAIR until SINGLE -> "5 to 1"; else -> "1 to 1 each"
    }
    /** How many times the stake a bet on [spot] wins with [dice]; 0 when it loses. */
    fun win(spot: Int, dice: List<Int>): Int {
        val t = dice.sum(); val triple = dice[0] == dice[1] && dice[1] == dice[2]
        return when (spot) {
            SMALL -> if (!triple && t in 4..10) 1 else 0
            BIG -> if (!triple && t in 11..17) 1 else 0
            ODD -> if (!triple && t % 2 == 1) 1 else 0
            EVEN -> if (!triple && t % 2 == 0) 1 else 0
            ANY_TRIPLE -> if (triple) 30 else 0
            in DOUBLE until TRIPLE -> if (dice.count { it == spot - DOUBLE + 1 } >= 2) 10 else 0
            in TRIPLE until TOTAL -> if (triple && dice[0] == spot - TRIPLE + 1) 180 else 0
            in TOTAL until PAIR -> if (t == spot - TOTAL + 4) TotalPays.getValue(t) else 0
            in PAIR until SINGLE -> { val (a, b) = Pairs[spot - PAIR]; if (a in dice && b in dice) 5 else 0 }
            in SINGLE until SPOTS -> dice.count { it == spot - SINGLE + 1 }
            else -> 0
        }
    }
    /** Chips a bet of [amount] on [spot] brings back, stake included. */
    fun back(spot: Int, amount: Int, dice: List<Int>) = win(spot, dice).let { if (it == 0) 0 else amount * (it + 1) }
    /** The average return of [spot], 0..1, over all 216 throws. */
    fun returns(spot: Int): Double { var sum = 0.0; for (a in 1..6) for (b in 1..6) for (c in 1..6) sum += back(spot, 1, listOf(a, b, c)); return sum / 216 }

    fun chip(s: SicBoState, v: Int) = if (v in Chips) s.copy(chip = v) else s
    private fun open(s: SicBoState) = if (s.shown) s.copy(shown = false, won = 0, staked = 0) else s
    fun onTable(s: SicBoState) = s.bets.sum()
    fun place(s0: SicBoState, spot: Int): SicBoState {
        var s = open(s0.copy(lent = false)); if (spot !in 0 until SPOTS) return s
        if (s.chips < Chips[0] && onTable(s) == 0) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        val room = s.chips - onTable(s); val add = minOf(s.chip, room); if (add <= 0) return s
        return s.copy(bets = s.bets.mapIndexed { i, b -> if (i == spot) b + add else b })
    }
    fun clear(s: SicBoState) = open(s.copy(lent = false)).copy(bets = List(SPOTS) { 0 })
    fun canRebet(s: SicBoState) = s.last.sum() > 0 && onTable(open(s)) == 0
    fun rebet(s0: SicBoState): SicBoState {
        if (!canRebet(s0)) return s0
        var s = open(s0.copy(lent = false)); if (s.chips < s.last.sum() && s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        return if (s.chips >= s.last.sum()) s.copy(bets = s.last) else s
    }
    fun canShake(s: SicBoState) = !s.shown && onTable(s) in 1..s.chips

    fun diceFor(seed: Long, n: Int): List<Int> { val r = CardRandom(seed * 1_000_003L + n * 7919L); return List(3) { 1 + r.next(6) } }
    fun shake(s: SicBoState): SicBoState {
        if (!canShake(s)) return s
        val dice = diceFor(s.seed, s.rounds); val staked = onTable(s); val back = s.bets.indices.sumOf { back(it, s.bets[it], dice) }; val chips = s.chips - staked + back
        return s.copy(rounds = s.rounds + 1, dice = dice, shown = true, won = back, staked = staked, chips = chips, last = s.bets, bets = List(SPOTS) { 0 },
            history = (listOf(dice[0] * 100 + dice[1] * 10 + dice[2]) + s.history).take(16), best = maxOf(s.best, chips), lent = false)
    }
    /** Spots that win with [dice], for lighting the layout. */
    fun winners(dice: List<Int>) = (0 until SPOTS).filter { win(it, dice) > 0 }

    fun reached(s: SicBoState) = !s.endless && s.shown && s.chips >= goal(s.level)
    fun stars(s: SicBoState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
