package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Gem Mines: a 5 by 5 field hides [mines] blasts. While [live], each gem found grows the multiplier; cash out any time.
 * [bombs] are laid when the round starts (from the seed), [open] are the cells dug, [blast] the cell that went off (or -1).
 * [pattern] is the set of cells autoplay digs before it cashes out.
 */
@Serializable
data class GemMinesState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rounds: Int = 0, val chips: Int = GemMines.START, val bet: Int = 5, val mines: Int = 3,
    val live: Boolean = false, val stake: Int = 0, val bombs: List<Int> = emptyList(), val open: List<Int> = emptyList(), val blast: Int = -1,
    val paid: Int = 0, val pattern: List<Int> = emptyList(), val history: List<Int> = emptyList(), val loans: Int = 0, val lent: Boolean = false,
    val best: Int = GemMines.START, val bestRun: Int = 0
)

object GemMines {
    const val START = 500; const val LOAN = 500; const val CELLS = 25
    /** What the house keeps: one chip in a hundred, on every multiplier. */
    const val EDGE = 0.01
    val Chips = listOf(1, 5, 25, 100, 500)
    val MineChoices = listOf(1, 2, 3, 5, 8, 12, 18, 24)

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = GemMinesState(level, endless, seed)

    /** The fair multiplier after [gems] safe digs with [mines] hidden, less the edge: 0.99 * C(25, k) / C(25 - m, k). */
    fun times(mines: Int, gems: Int): Double { if (gems == 0) return 1.0; var f = 1.0; for (i in 0 until gems) f *= (CELLS - i).toDouble() / (CELLS - mines - i); return f * (1 - EDGE) }
    /** The chance the next dig is a gem. */
    fun safe(mines: Int, gems: Int) = (CELLS - mines - gems).toDouble() / (CELLS - gems)
    /** The win shown on the button: the stake times the multiplier, to the nearest chip. */
    fun payout(stake: Int, mines: Int, gems: Int) = (stake * times(mines, gems) + .5).toLong().coerceAtMost(Int.MAX_VALUE / 2L).toInt()
    /** What a cash out really pays: whole chips, and a part chip paid by a fair draw, so the edge stays one in a hundred at any stake. */
    fun settle(s: GemMinesState): Int { val x = s.stake * times(s.mines, s.open.size); val whole = x.toLong(); val left = x - whole; return (whole + if (CardRandom(s.seed * 7_368_787L + s.rounds * 31L + 5).next(1_000_000) < left * 1_000_000) 1 else 0).coerceAtMost(Int.MAX_VALUE / 2L).toInt() }
    /** Multiplier as shown: "1.24", "12.4", "1,240". */
    fun label(x: Double): String = when { x < 10 -> ((x * 100).toLong() / 100.0).let { v -> val t = v.toString(); if (t.substringAfter('.').length < 2) t + "0".repeat(2 - t.substringAfter('.').length) else t }
        x < 100 -> ((x * 10).toLong() / 10.0).toString(); else -> x.toLong().toString().reversed().chunked(3).joinToString(",").reversed() }

    fun gems(s: GemMinesState) = s.open.size
    fun bet(s: GemMinesState, v: Int) = if (s.live || v !in Chips) s else s.copy(bet = v)
    fun setMines(s: GemMinesState, m: Int) = if (s.live || m !in 1..24) s else s.copy(mines = m, blast = -1, open = emptyList(), bombs = emptyList(), paid = 0)
    fun togglePattern(s: GemMinesState, i: Int): GemMinesState {
        if (s.live || i !in 0 until CELLS) return s
        val p = if (i in s.pattern) s.pattern - i else if (s.pattern.size < CELLS - s.mines) s.pattern + i else s.pattern
        return s.copy(pattern = p)
    }
    fun clearPattern(s: GemMinesState) = if (s.live) s else s.copy(pattern = emptyList())

    fun bombsFor(seed: Long, round: Int, mines: Int): List<Int> { val r = CardRandom(seed * 1_000_003L + round * 7919L + 17); val cells = (0 until CELLS).toMutableList(); for (i in CELLS - 1 downTo 1) { val j = r.next(i + 1); val t = cells[i]; cells[i] = cells[j]; cells[j] = t }; return cells.take(mines).sorted() }
    fun canStart(s: GemMinesState) = !s.live
    /** Puts the stake down and hides the mines. The house lends chips when you cannot pay the smallest stake. */
    fun start(s0: GemMinesState): GemMinesState {
        if (s0.live) return s0
        var s = s0.copy(lent = false); if (s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        val stake = minOf(s.bet, s.chips)
        return s.copy(live = true, stake = stake, chips = s.chips - stake, bombs = bombsFor(s.seed, s.rounds, s.mines), open = emptyList(), blast = -1, paid = 0, rounds = s.rounds + 1)
    }
    fun canDig(s: GemMinesState, i: Int) = s.live && i in 0 until CELLS && i !in s.open
    /** Digs [i]: a gem grows the multiplier (and finding every gem cashes out at once), a mine ends the round. */
    fun dig(s: GemMinesState, i: Int): GemMinesState {
        if (!canDig(s, i)) return s
        if (i in s.bombs) return s.copy(live = false, blast = i, paid = 0, history = (listOf(0) + s.history).take(14))
        val n = s.copy(open = s.open + i)
        return if (n.open.size == CELLS - n.mines) cashOut(n) else n
    }
    fun canCash(s: GemMinesState) = s.live && s.open.isNotEmpty()
    fun cashOut(s: GemMinesState): GemMinesState {
        if (!canCash(s)) return s
        val pay = settle(s); val chips = s.chips + pay
        return s.copy(live = false, paid = pay, chips = chips, best = maxOf(s.best, chips), bestRun = maxOf(s.bestRun, s.open.size), history = (listOf((times(s.mines, s.open.size) * 100).toInt()) + s.history).take(14))
    }
    /** One whole autoplay round: start, dig the pattern in order until a mine, cash out if all were gems. */
    fun auto(s: GemMinesState): GemMinesState {
        if (s.live || s.pattern.isEmpty()) return s
        var n = start(s); for (i in s.pattern) { n = dig(n, i); if (!n.live) return n }
        return cashOut(n)
    }
    fun reached(s: GemMinesState) = !s.endless && !s.live && s.chips >= goal(s.level)
    fun stars(s: GemMinesState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
