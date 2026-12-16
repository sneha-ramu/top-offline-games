package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.random.Random

/*
 * Hot potato with a fizzing bomb. Two to four seats round a picnic blanket. Whoever holds the bomb taps to throw it to a
 * neighbour; a throw takes [Potato.FLIGHT] seconds. The fuse is hidden: it goes off after [Potato.SHORT]..[Potato.LONG]
 * seconds. If it is in the air when it goes off, it goes off as it lands. Everyone it did not go off on scores a point.
 * After [Potato.ROUNDS] rounds the most points wins; a tie for the lead plays one more round.
 */

@Serializable
data class PotatoState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val seats: Int = 4, val points: List<Int> = listOf(0, 0, 0, 0), val round: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1) {
    /** The seat with the most points once the rounds are played and the lead is clear, or -1. */
    val winner: Int get() {
        if (round < Potato.ROUNDS) return -1
        val top = points.take(seats).maxOrNull() ?: 0; val leaders = (0 until seats).filter { points[it] == top }
        return if (leaders.size == 1) leaders[0] else -1
    }
}

data class PotatoRound(val fuse: Float, val starter: Int)

object Potato {
    const val ROUNDS = 5
    const val FLIGHT = .45f
    const val SHORT = 6f
    const val LONG = 16f
    /** A thrower cannot catch and throw back faster than this. */
    const val CATCH = .18f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)

    fun round(s: PotatoState): PotatoRound { val rng = Random(s.seed * 6151 + s.round * 389); return PotatoRound(SHORT + rng.nextFloat() * (LONG - SHORT), rng.nextInt(s.seats)) }

    /** Seats in order round the blanket: 0 bottom, then on round clockwise. With [n] seats, where each one sits. */
    fun places(n: Int): List<Int> = when (n) { 2 -> listOf(0, 2); 3 -> listOf(0, 1, 3); else -> listOf(0, 1, 2, 3) }

    /** The seat a throw from [from] goes to: [left] is the thrower's own left, round the blanket. */
    fun target(n: Int, from: Int, left: Boolean): Int = if (n == 2) 1 - from else if (left) (from + 1) % n else (from + n - 1) % n

    /** The bomb went off on [on]: everyone else scores. */
    fun boom(s: PotatoState, on: Int) = s.copy(points = s.points.mapIndexed { i, p -> if (i < s.seats && i != on) p + 1 else p }, round = s.round + 1)

    fun next(s: PotatoState) = s.copy(points = List(4) { 0 }, round = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner > 0) 1 else 0, seed = s.seed + 1)
    fun stars(s: PotatoState): Int { val me = s.points[0]; val second = (1 until s.seats).maxOf { s.points[it] }; return if (me - second >= 2) 3 else 2 }

    /** How long a computer holds the bomb before throwing it on: slow and risky at first, quick later. */
    fun botHold(level: Int, header: Int, rng: Random): Float { val k = (skill(level) + (header - 1) * .12f).coerceIn(0f, 1f); val lo = 1.1f - .8f * k; val hi = 2.6f - 1.7f * k; return lo + rng.nextFloat() * (hi - lo) }
}
