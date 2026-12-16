package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Fortune Wheel: a wheel of 24 equal wedges. Each pays the bet times its number (a zero takes the bet); two bonus wedges open three
 * chests, one of which you pick for ×1, ×2 or ×10. Once a day a free spin pays a prize without a stake. Every wedge is equally
 * likely; the result is settled in the state the moment the wheel is let go, and the wheel is then animated to land on it.
 */
@Serializable
data class FortuneWheelState(
    val level: Int, val endless: Boolean = false, val seed: Long, val spins: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 25, val wedge: Int = 0, val spot: Float = .5f,
    val win: Int = 0, val staked: Int = 0, val base: Int = 0, val free: Boolean = false,
    val chests: List<Int> = emptyList(), val picked: Int = -1, val freeDay: Long = -1,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object FortuneWheel {
    const val BONUS = -1
    /** The 24 wedges, clockwise from the top, in tenths of the bet; [BONUS] opens the chests. */
    val Wedges = listOf(BONUS, 0, 5, 0, 10, 0, 20, 0, 5, 0, 50, 0, BONUS, 0, 5, 0, 10, 0, 30, 0, 5, 0, 5, 0)
    val Chests = listOf(1, 2, 10)
    val Bets = listOf(10, 25, 50, 100, 250, 500)
    /** The free daily spin pays as if 100 chips were bet; a zero still gives 20. */
    const val FREE_BASE = 100; const val FREE_LEAST = 20

    fun new(level: Int, endless: Boolean, seed: Long) = FortuneWheelState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)

    /** What the wheel pays back for each chip bet: the mean of the wedges, the chests counted at their mean. */
    val returnToPlayer: Double get() = Wedges.sumOf { if (it == BONUS) Chests.average() else it / 10.0 } / Wedges.size

    fun label(w: Int) = when (w) { BONUS -> "Bonus"; 0 -> "0"; 5 -> "½"; 15 -> "1½"; else -> "${w / 10}" }
    fun waiting(s: FortuneWheelState) = s.chests.isNotEmpty() && s.picked < 0
    fun freeReady(s: FortuneWheelState, today: Long) = s.freeDay != today && !waiting(s)

    fun raise(s: FortuneWheelState) = s.copy(bet = Bets.firstOrNull { it > s.bet && it <= maxOf(s.chips, Bets[0]) } ?: s.bet)
    fun lower(s: FortuneWheelState) = s.copy(bet = Bets.lastOrNull { it < s.bet } ?: s.bet)
    private fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    private fun land(s: FortuneWheelState, base: Int, stake: Int, free: Boolean): FortuneWheelState {
        val rng = ChanceBank.rng(s.seed, s.spins); val w = rng.nextInt(Wedges.size); val spot = .18f + rng.nextFloat() * .64f
        val kind = Wedges[w]
        if (kind == BONUS) return s.copy(spins = s.spins + 1, wedge = w, spot = spot, win = 0, staked = stake, base = base, free = free, chips = s.chips - stake, chests = Chests.shuffled(rng), picked = -1)
        val win = if (free) maxOf(FREE_LEAST, base * kind / 10) else base * kind / 10
        val chips = s.chips - stake + win
        return s.copy(spins = s.spins + 1, wedge = w, spot = spot, win = win, staked = stake, base = base, free = free, chips = chips, chests = emptyList(), picked = -1, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win))
    }

    /** A paid spin; the house lends first if the chips have run out. */
    fun spin(s0: FortuneWheelState): FortuneWheelState {
        if (waiting(s0)) return s0
        var s = s0; if (s.chips < Bets[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = fit(s.bet, s.chips); return land(s.copy(bet = bet), bet, bet, false)
    }

    /** Today's free spin. */
    fun freeSpin(s: FortuneWheelState, today: Long): FortuneWheelState = if (!freeReady(s, today)) s else land(s.copy(freeDay = today), FREE_BASE, 0, true)

    /** Opens chest [k] after a bonus wedge. */
    fun pick(s: FortuneWheelState, k: Int): FortuneWheelState {
        if (!waiting(s) || k !in s.chests.indices) return s
        val win = s.base * s.chests[k]; val chips = s.chips + win
        return s.copy(picked = k, win = win, chips = chips, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win))
    }

    fun reached(s: FortuneWheelState) = !s.endless && !waiting(s) && s.chips >= goal(s.level)
    fun stars(s: FortuneWheelState) = ChanceBank.stars(s.loans)
}
