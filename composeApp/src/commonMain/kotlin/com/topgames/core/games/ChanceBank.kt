package com.topgames.core.games

import kotlin.random.Random

/**
 * What the machine games (slots, wheel, peg drop, rocket and scratch cards) share: play chips only, a start of 500,
 * the house lends 500 more whenever you run out, bets from 5 to 500, and a chip goal for each level that never ends.
 */
object ChanceBank {
    const val START = 500
    const val LOAN = 500
    val Bets = listOf(5, 10, 25, 50, 100, 250, 500)

    /** Chips to reach. Starts gently and never ends. */
    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25

    /** Three stars without a loan, two with one or two, one after that. */
    fun stars(loans: Int) = when { loans == 0 -> 3; loans <= 2 -> 2; else -> 1 }

    /** The next bet up or down the list, never more than [chips] allow (but always at least the smallest). */
    fun raise(bet: Int, chips: Int) = Bets.firstOrNull { it > bet && it <= maxOf(chips, Bets[0]) } ?: bet
    fun lower(bet: Int) = Bets.lastOrNull { it < bet } ?: bet
    /** The bet made to fit what is left. */
    fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    /** True when the chips do not cover [need] and the house should lend. */
    fun short(chips: Int, need: Int) = chips < need

    /** A fresh random generator for draw number [n] of a game started with [seed]. */
    fun rng(seed: Long, n: Int) = Random(seed * 1_000_003L + n * 7_919L + 17L)
}
