package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Limbo: set a [target] multiplier (in hundredths, 200 = 2.00x) and roll. The rolled [result] (hundredths too) wins when it reaches the target;
 * a win pays the stake times the target. [history] keeps the last results, [wins] whether each one won.
 */
@Serializable
data class LimboState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rounds: Int = 0, val chips: Int = Limbo.START, val bet: Int = 5, val target: Int = 200,
    val result: Int = 0, val shown: Boolean = false, val won: Int = 0, val staked: Int = 0, val history: List<Int> = emptyList(), val wins: List<Boolean> = emptyList(),
    val loans: Int = 0, val lent: Boolean = false, val best: Int = Limbo.START, val bestHit: Int = 0
)

object Limbo {
    const val START = 500; const val LOAN = 500
    /** The roll is 0.99 / U for U even on (0, 1], so every target t wins with chance 0.99 / t: one chip in a hundred to the house. */
    const val SCALE = 1_000_000; const val TOP = 99 * SCALE
    val Chips = listOf(1, 5, 25, 100, 500)
    val Targets = listOf(101, 110, 125, 150, 175, 200, 250, 300, 400, 500, 750, 1000, 1500, 2000, 2500, 5000, 10000, 25000, 100000, 1000000)

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = LimboState(level, endless, seed)

    /** The exact chance that a roll reaches [target]. */
    fun chance(target: Int) = (TOP / target).toDouble() / SCALE
    /** The win shown: stake times target, to the nearest chip. */
    fun payout(bet: Int, target: Int) = ((bet.toLong() * target + 50) / 100).coerceAtMost(Int.MAX_VALUE / 2L).toInt()
    /** What a win really pays: whole chips, and a part chip paid by a fair draw, so the edge stays one in a hundred at any stake. */
    fun settle(bet: Int, target: Int, seed: Long, n: Int): Int { val h = bet.toLong() * target; val left = (h % 100).toInt(); return (h / 100 + if (left > 0 && CardRandom(seed * 7_368_787L + n * 31L + 7).next(100) < left) 1 else 0).coerceAtMost(Int.MAX_VALUE / 2L).toInt() }
    /** "2.00", "12.5", "1,000". */
    fun label(h: Int): String = when { h < 1000 -> "${h / 100}.${(h % 100).toString().padStart(2, '0')}"; h < 10000 -> "${h / 100}.${(h % 100) / 10}"; else -> (h / 100).toString().reversed().chunked(3).joinToString(",").reversed() }
    fun chanceLabel(target: Int): String { val p = chance(target) * 100; return if (p >= 10) "${(p * 10).toInt() / 10.0}%" else if (p >= .1) "${(p * 100).toInt() / 100.0}%" else "${(p * 10000).toInt() / 10000.0}%" }

    private fun open(s: LimboState) = if (s.shown) s.copy(shown = false) else s
    fun bet(s: LimboState, v: Int) = if (v in Chips) s.copy(bet = v) else s
    fun setTarget(s: LimboState, t: Int) = if (t in Targets) s.copy(target = t) else s
    fun step(s: LimboState, dir: Int): LimboState { val i = Targets.indexOfFirst { it >= s.target }.coerceAtLeast(0); return s.copy(target = Targets[(i + dir).coerceIn(0, Targets.lastIndex)]) }

    fun rollFor(seed: Long, n: Int): Int { val r = CardRandom(seed * 1_000_003L + n * 7919L + 5); return maxOf(100, TOP / (r.next(SCALE) + 1)) }
    fun roll(s0: LimboState): LimboState {
        var s = open(s0.copy(lent = false)); if (s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        val stake = minOf(s.bet, s.chips); val r = rollFor(s.seed, s.rounds); val win = r >= s.target; val back = if (win) settle(stake, s.target, s.seed, s.rounds) else 0
        val chips = s.chips - stake + back
        return s.copy(rounds = s.rounds + 1, result = r, shown = true, won = back, staked = stake, chips = chips, history = (listOf(r) + s.history).take(20), wins = (listOf(win) + s.wins).take(20),
            best = maxOf(s.best, chips), bestHit = if (win) maxOf(s.bestHit, s.target) else s.bestHit)
    }
    fun reached(s: LimboState) = !s.endless && s.shown && s.chips >= goal(s.level)
    fun stars(s: LimboState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
