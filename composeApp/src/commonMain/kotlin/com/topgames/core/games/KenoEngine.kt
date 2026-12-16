package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Keno: pick 1 to 10 of the numbers 1 to 80, then 20 balls are drawn. The pay table for that many picks says what the hits pay.
 * [drawn] are the 20 balls of the last draw in the order they came; [hits] of them were picked. [shown] is false once the picks change after a draw.
 */
@Serializable
data class KenoState(
    val level: Int, val endless: Boolean = false, val seed: Long, val draws: Int = 0, val chips: Int = Keno.START, val bet: Int = 5,
    val picks: List<Int> = emptyList(), val drawn: List<Int> = emptyList(), val shown: Boolean = false, val hits: Int = 0, val won: Int = 0, val staked: Int = 0,
    val quicks: Int = 0, val history: List<Int> = emptyList(), val loans: Int = 0, val lent: Boolean = false, val best: Int = Keno.START, val bestWin: Int = 0
)

object Keno {
    const val START = 500; const val LOAN = 500; const val BALLS = 80; const val DRAWN = 20; const val MOST = 10
    val Chips = listOf(1, 5, 25, 100, 500)

    /** For each number of picks, what each number of hits pays, in tenths of the bet (38 is 3.8 times). Hits not listed pay nothing. */
    val Pays: Map<Int, Map<Int, Int>> = mapOf(
        1 to mapOf(1 to 38),
        2 to mapOf(2 to 95, 1 to 10),
        3 to mapOf(3 to 440, 2 to 25),
        4 to mapOf(4 to 1200, 3 to 60, 2 to 15),
        5 to mapOf(5 to 5000, 4 to 150, 3 to 20, 2 to 10),
        6 to mapOf(6 to 15000, 5 to 750, 4 to 60, 3 to 15, 2 to 5),
        7 to mapOf(7 to 50000, 6 to 2500, 5 to 250, 4 to 50, 3 to 10),
        8 to mapOf(8 to 150000, 7 to 10000, 6 to 750, 5 to 120, 4 to 25, 3 to 5),
        9 to mapOf(9 to 250000, 8 to 30000, 7 to 2500, 6 to 450, 5 to 80, 4 to 15),
        10 to mapOf(10 to 1000000, 9 to 50000, 8 to 8000, 7 to 800, 6 to 150, 5 to 40, 4 to 10, 0 to 30)
    )

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = KenoState(level, endless, seed)

    private fun choose(n: Int, k: Int): Double { if (k < 0 || k > n) return 0.0; var r = 1.0; for (i in 0 until k) r = r * (n - i) / (i + 1); return r }
    /** The chance of [hits] hits with [spots] picks. */
    fun chance(spots: Int, hits: Int) = choose(spots, hits) * choose(BALLS - spots, DRAWN - hits) / choose(BALLS, DRAWN)
    /** What the pay table for [spots] gives back on average for each chip bet, 0..1. */
    fun returns(spots: Int) = (Pays[spots] ?: emptyMap()).entries.sumOf { (h, t) -> chance(spots, h) * t / 10.0 }
    /** Chips paid for [hits] with [spots] picks and [bet] chips, rounded down. */
    fun pay(spots: Int, hits: Int, bet: Int) = bet * (Pays[spots]?.get(hits) ?: 0) / 10
    /** What a draw really pays: a part chip left over is paid by a fair draw, so small stakes get the stated return too. */
    fun settle(spots: Int, hits: Int, bet: Int, seed: Long, n: Int): Int { val tenths = bet * (Pays[spots]?.get(hits) ?: 0); val left = tenths % 10; return tenths / 10 + if (left > 0 && CardRandom(seed * 7_368_787L + n * 31L + 3).next(10) < left) 1 else 0 }
    fun times(spots: Int, hits: Int): String { val t = Pays[spots]?.get(hits) ?: 0; return if (t % 10 == 0) "${t / 10}" else "${t / 10}.${t % 10}" }

    private fun open(s: KenoState) = if (s.shown) s.copy(shown = false, drawn = emptyList(), hits = 0, won = 0, staked = 0) else s
    fun toggle(s0: KenoState, n: Int): KenoState {
        val s = open(s0.copy(lent = false)); if (n !in 1..BALLS) return s
        return if (n in s.picks) s.copy(picks = s.picks - n) else if (s.picks.size < MOST) s.copy(picks = s.picks + n) else s
    }
    fun clear(s: KenoState) = open(s.copy(lent = false)).copy(picks = emptyList())
    /** Picks [count] numbers at random, in place of the ones picked. */
    fun quick(s0: KenoState, count: Int): KenoState {
        val s = open(s0.copy(lent = false)); val n = count.coerceIn(1, MOST); val r = CardRandom(s.seed * 31 + 977_123L * (s.quicks + 1))
        val all = (1..BALLS).toMutableList(); val out = ArrayList<Int>(); repeat(n) { out += all.removeAt(r.next(all.size)) }
        return s.copy(picks = out.sorted(), quicks = s.quicks + 1)
    }
    fun bet(s: KenoState, chip: Int) = if (chip in Chips) s.copy(bet = chip) else s
    fun canDraw(s: KenoState) = s.picks.isNotEmpty()

    /** The 20 balls of draw number [n], in the order they come out. */
    fun balls(seed: Long, n: Int): List<Int> { val r = CardRandom(seed * 1_000_003L + n * 7919L); val all = (1..BALLS).toMutableList(); return List(DRAWN) { all.removeAt(r.next(all.size)) } }

    fun draw(s0: KenoState): KenoState {
        if (!canDraw(s0)) return s0
        var s = s0.copy(lent = false); if (s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        val stake = minOf(s.bet, s.chips); val balls = balls(s.seed, s.draws); val hits = s.picks.count { it in balls }; val back = settle(s.picks.size, hits, stake, s.seed, s.draws)
        val chips = s.chips - stake + back
        return s.copy(draws = s.draws + 1, chips = chips, drawn = balls, shown = true, hits = hits, won = back, staked = stake, history = (listOf(hits) + s.history).take(12),
            best = maxOf(s.best, chips), bestWin = maxOf(s.bestWin, back))
    }

    fun reached(s: KenoState) = !s.endless && s.shown && s.chips >= goal(s.level)
    fun stars(s: KenoState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
