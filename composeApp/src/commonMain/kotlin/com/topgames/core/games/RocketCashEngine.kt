package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln

/**
 * Rocket Cash-Out: the rocket climbs and the multiplier rises with it; cash out before it flies away and you win the bet times the
 * multiplier at that moment. Where it flies away is settled at launch: with u even between 0 and 1 it goes at 0.97 / u (at least
 * 1.00, at most 1000), so whatever you aim for, P(reaching m) × m = 0.97: the house keeps 3 in 100. Multipliers are in hundredths.
 */
@Serializable
data class RocketCashState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rounds: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 25, val target: Int = 0,
    val flying: Boolean = false, val crash: Int = 0, val at: Int = 100, val cashed: Int = 0,
    val win: Int = 0, val staked: Int = 0, val history: List<Int> = emptyList(),
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object RocketCash {
    val Bets = listOf(5, 10, 25, 50, 100, 250, 500)
    /** Auto cash-out choices in hundredths; 0 is off. */
    val Targets = listOf(0, 150, 200, 300, 500, 1000)
    const val MOST = 100_000
    const val EDGE = 97
    /** The multiplier doubles every five seconds. */
    const val GROWTH = 0.13862944f

    fun new(level: Int, endless: Boolean, seed: Long) = RocketCashState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)

    /** The multiplier, in hundredths, [t] seconds after launch; and the time it takes to reach [m]. */
    fun at(t: Float) = floor(100 * exp(GROWTH * t)).toInt()
    fun timeTo(m: Int) = ln(m / 100f) / GROWTH
    fun label(m: Int) = "${m / 100}.${(m % 100).toString().padStart(2, '0')}×"

    fun raise(s: RocketCashState) = s.copy(bet = Bets.firstOrNull { it > s.bet && it <= maxOf(s.chips, Bets[0]) } ?: s.bet)
    fun lower(s: RocketCashState) = s.copy(bet = Bets.lastOrNull { it < s.bet } ?: s.bet)
    fun nextTarget(s: RocketCashState) = s.copy(target = Targets[(Targets.indexOf(s.target) + 1).mod(Targets.size)])
    private fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    /** Where a rocket flies away, from an even draw u in (0, 1]. */
    fun crashFor(u: Double) = (floor(EDGE / u)).toInt().coerceIn(100, MOST)

    /** Takes the bet and launches; the house lends first if the chips have run out. */
    fun launch(s0: RocketCashState): RocketCashState {
        if (s0.flying) return s0
        var s = s0; if (s.chips < Bets[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = fit(s.bet, s.chips); val u = 1.0 - ChanceBank.rng(s.seed, s.rounds).nextDouble()
        return s.copy(rounds = s.rounds + 1, bet = bet, flying = true, crash = crashFor(u), at = 100, cashed = 0, win = 0, staked = bet, chips = s.chips - bet)
    }

    /** The rocket has reached [m]: kept so a game left mid-flight carries on from there. An auto target on the way cashes out. */
    fun climb(s: RocketCashState, m: Int): RocketCashState {
        if (!s.flying) return s
        val reached = minOf(maxOf(m, s.at), s.crash)
        val t = s.copy(at = reached)
        return if (s.cashed == 0 && s.target > 0 && reached >= s.target) cashOut(t, s.target) else t
    }

    /** Cashes out at [m], if the rocket is still there. */
    fun cashOut(s: RocketCashState, m: Int): RocketCashState {
        if (!s.flying || s.cashed > 0 || m > s.crash || m < 100) return s
        val win = s.staked * m / 100; val chips = s.chips + win
        return s.copy(cashed = m, win = win, chips = chips, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win))
    }

    /** It flies away: the round ends and joins the history. */
    fun away(s: RocketCashState): RocketCashState {
        if (!s.flying) return s
        val t = if (s.cashed == 0 && s.target in 100..s.crash) cashOut(s, s.target) else s
        return t.copy(flying = false, at = s.crash, history = (s.history + s.crash).takeLast(20))
    }

    fun reached(s: RocketCashState) = !s.endless && !s.flying && s.chips >= goal(s.level)
    fun stars(s: RocketCashState) = ChanceBank.stars(s.loans)
}
