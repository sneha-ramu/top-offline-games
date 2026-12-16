package com.topgames.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Everything on the roulette table, so a game carries on exactly where it stopped. */
@Serializable
data class RouletteState(
    val level: Int,
    val chips: Int = Roulette.START,
    /** Place on the table -> chips lying on it. */
    val bets: Map<String, Int> = emptyMap(),
    /** The chips in the order they were put down, for Undo. */
    val order: List<Pair<String, Int>> = emptyList(),
    val lastOrder: List<Pair<String, Int>> = emptyList(),
    /** Newest first. */
    val history: List<Int> = emptyList(),
    val spins: Int = 0,
    val topUps: Int = 0,
    val best: Int = Roulette.START,
    val endless: Boolean = false
) {
    val staked get() = bets.values.sum()
}

/** European roulette: one zero, 37 pockets, the standard bets and what they pay. */
object Roulette {
    const val START = 500
    const val TOP_UP = 250
    val Chips = listOf(5, 25, 100, 500)

    /** The numbers clockwise round the wheel. */
    val Wheel = listOf(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26)
    val Reds = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)

    val Spots: List<String> = (0..36).map { "n$it" } + listOf("dozen1", "dozen2", "dozen3", "column1", "column2", "column3", "low", "even", "red", "black", "odd", "high")

    fun covers(spot: String, n: Int): Boolean = when (spot) {
        "red" -> n in Reds
        "black" -> n != 0 && n !in Reds
        "even" -> n != 0 && n % 2 == 0
        "odd" -> n % 2 == 1
        "low" -> n in 1..18
        "high" -> n in 19..36
        else -> when {
            spot.startsWith("dozen") -> n != 0 && (n - 1) / 12 + 1 == spot.last().digitToInt()
            spot.startsWith("column") -> n != 0 && (n - 1) % 3 + 1 == spot.last().digitToInt()
            else -> spot == "n$n"
        }
    }

    /** Chips won on top of the bet for every chip staked. */
    fun pays(spot: String): Int = when {
        spot.startsWith("n") -> 35
        spot.startsWith("dozen") || spot.startsWith("column") -> 2
        else -> 1
    }

    fun goal(level: Int): Int = (800 + 150 * (level - 1)).coerceAtMost(5000)

    fun new(level: Int, endless: Boolean) = RouletteState(level, endless = endless)

    fun bet(s: RouletteState, spot: String, chip: Int): RouletteState {
        val put = minOf(chip, s.chips)
        if (put <= 0 || spot !in Spots) return s
        return s.copy(chips = s.chips - put, bets = s.bets + (spot to (s.bets[spot] ?: 0) + put), order = s.order + (spot to put))
    }

    fun undo(s: RouletteState): RouletteState {
        val (spot, put) = s.order.lastOrNull() ?: return s
        val left = s.bets.getValue(spot) - put
        return s.copy(chips = s.chips + put, bets = if (left > 0) s.bets + (spot to left) else s.bets - spot, order = s.order.dropLast(1))
    }

    /** Puts last round's chips down again, as far as the money goes. */
    fun again(s: RouletteState): RouletteState = s.lastOrder.fold(s) { a, (spot, chip) -> bet(a, spot, chip) }

    /** What [n] brings back, stakes of winning bets included. */
    fun payout(s: RouletteState, n: Int): Int = s.bets.entries.sumOf { (spot, put) -> if (covers(spot, n)) put * (pays(spot) + 1) else 0 }

    fun settle(s: RouletteState, n: Int): RouletteState {
        val chips = s.chips + payout(s, n)
        val broke = chips < Chips.first()
        return s.copy(
            chips = if (broke) chips + TOP_UP else chips, bets = emptyMap(), order = emptyList(), lastOrder = s.order,
            history = (listOf(n) + s.history).take(60), spins = s.spins + 1, topUps = s.topUps + if (broke) 1 else 0, best = maxOf(s.best, chips)
        )
    }

    fun won(s: RouletteState) = !s.endless && s.chips >= goal(s.level)
    fun stars(s: RouletteState) = (3 - s.topUps).coerceIn(1, 3)
    fun spin(rng: Random = Random.Default): Int = rng.nextInt(37)
}

/**
 * How the ball runs. [u] goes 0..1 from the croupier's throw to the ball lying still in its pocket.
 * The ball slows on the rim, drops, hops over a few pockets and settles.
 */
object RouletteBall {
    const val SECONDS = 5.4f
    /** The ball leaves the rim here. */
    const val DROP = .70f

    /** Degrees the ball is still ahead of its pocket. Smoothly reaches zero, so it never jumps. */
    fun ahead(u: Float): Float { val left = 1f - u.coerceIn(0f, 1f); return 360f * 9f * left * left * (.55f + .45f * left) }

    /** 1 on the rim, 0 in the pocket. Small hops on the way. */
    fun height(u: Float): Float {
        if (u <= DROP) return 1f
        val k = ((u - DROP) / (1f - DROP)).coerceIn(0f, 1f)
        val fall = .34f
        if (k < fall) { val f = k / fall; return 1f - f * f }
        var from = fall; var tall = .30f; var long = .30f
        repeat(4) { if (k < from + long) { val f = (k - from) / long; return tall * 4f * f * (1f - f) }; from += long; long *= .52f; tall *= .40f }
        return 0f
    }

    /** Moments (0..1) the ball hits something, loudest first. */
    val Knocks: List<Float> = buildList { var k = .34f; var long = .30f; repeat(5) { add(DROP + (1f - DROP) * k); k += long; long *= .52f } }
}
