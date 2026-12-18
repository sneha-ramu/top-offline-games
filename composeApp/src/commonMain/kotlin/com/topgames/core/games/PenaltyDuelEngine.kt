package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/*
 * Penalty Duel: a shoot-out where both sides take turns as striker and keeper. For every kick the keeper first chooses a dive
 * in secret (one of six: left, middle or right, low or high), then the striker places the aim anywhere on the goal and stops
 * a swinging power meter. Five kicks each, then sudden death. Goal metres: x across (-3.66..3.66), y up (0..2.44).
 *
 * Against the computer, [level] is how well the computer kicks and reads you; Endless plays shoot-out after shoot-out.
 * For two people on one phone ([two]) Player 1 and Player 2 swap who kicks first every shoot-out.
 */
@Serializable
data class DuelKick(val x: Float, val y: Float, val power: Float, val dive: Int, val end: Int, val bx: Float, val by: Float)

@Serializable
data class PenaltyDuelState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false,
    /** Kicks by the side who kicks first and by the other, in order. */
    val firstKicks: List<DuelKick> = emptyList(), val secondKicks: List<DuelKick> = emptyList(),
    /** Who kicks first: 0 you or Player 1, 1 the computer or Player 2. */
    val first: Int = 0,
    /** Shoot-outs won and lost (or won by Player 1 and by Player 2). */
    val won: Int = 0, val lost: Int = 0,
    /** Where you have aimed before, by column 0..2: the computer's keeper learns from it. */
    val habits: List<Int> = listOf(0, 0, 0)
) {
    /** The side kicking now: 0 or 1 (you or the computer, Player 1 or Player 2). */
    val striker get() = if (firstKicks.size == secondKicks.size) first else 1 - first
    val keeper get() = 1 - striker
    val round get() = secondKicks.size
    fun kicksOf(side: Int) = if (side == first) firstKicks else secondKicks
    fun goalsOf(side: Int) = kicksOf(side).count { it.end == PenaltyDuel.GOAL }
}

object PenaltyDuel {
    const val HALF = 3.66f
    const val TALL = 2.44f
    const val EACH = 5
    const val GOAL = 0; const val SAVED = 1; const val POST = 2; const val WIDE = 3; const val OVER = 4

    /** The six dives: middle of the reach for each. 0..2 low left, middle, right; 3..5 high. */
    val Dives = listOf(-2.45f to .55f, 0f to .55f, 2.45f to .55f, -2.3f to 1.75f, 0f to 1.85f, 2.3f to 1.75f)
    val DiveNames = listOf("low left", "low middle", "low right", "high left", "high middle", "high right")
    fun column(x: Float) = if (x < -1.2f) 0 else if (x > 1.2f) 2 else 1

    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, from: PenaltyDuelState? = null, first: Int = 0) =
        PenaltyDuelState(level, seed, endless, two, first = first, won = from?.won ?: 0, lost = from?.lost ?: 0, habits = from?.habits ?: listOf(0, 0, 0))

    /** The power meter swings from 0 to 1 and back; the best kicks are stopped between [SWEET_LOW] and [SWEET_HIGH]. */
    const val SWEET_LOW = .58f; const val SWEET_HIGH = .80f
    fun meter(time: Float, speed: Float = 1.15f): Float { val t = (time * speed) % 2f; return if (t < 1f) t else 2f - t }

    /**
     * Where the ball really goes and what happens. A soft kick is exact but slow, so the keeper reaches further;
     * a kick over the sweet band flies higher and wider. [rng] decides only the small wobble.
     */
    fun kick(x: Float, y: Float, power: Float, dive: Int, reachBonus: Float, rng: Random): DuelKick {
        val sweet = power in SWEET_LOW..SWEET_HIGH; val over = max(0f, power - SWEET_HIGH) / (1f - SWEET_HIGH); val soft = max(0f, SWEET_LOW - power) / SWEET_LOW
        val wobble = if (sweet) .10f else .12f + .55f * over + .1f * soft
        fun shaky() = (rng.nextFloat() + rng.nextFloat() - 1f) * wobble
        val bx = x + shaky(); val by = (y + shaky() * .7f + .75f * over * over).coerceAtLeast(.11f)
        val side = abs(bx) - HALF; val up = by - TALL
        val end = when {
            side > .14f -> WIDE
            up > .14f -> OVER
            side > -.12f || up > -.12f -> POST
            else -> { val (dx, dy) = Dives[dive]; val reach = .95f + reachBonus + .55f * soft - .12f * (if (sweet) 1f else 0f)
                // The middle dives guard the middle; a keeper who stays covers less of the corners.
                if (hypot((bx - dx) * (if (dive % 3 == 1) 1.15f else .92f), (by - dy) * 1.05f) < reach) SAVED else GOAL }
        }
        return DuelKick(x, y, power, dive, end, bx, by)
    }

    fun add(s: PenaltyDuelState, k: DuelKick): PenaltyDuelState {
        val col = column(k.x); val habits = if (!s.two && s.striker == 0) s.habits.mapIndexed { i, v -> if (i == col) (v + 1).coerceAtMost(9) else v } else s.habits
        return if (s.firstKicks.size == s.secondKicks.size) s.copy(firstKicks = s.firstKicks + k, habits = habits) else s.copy(secondKicks = s.secondKicks + k, habits = habits)
    }

    /** The side that has won (0 or 1), or -1 while it is still open. Over as soon as the other cannot catch up. */
    fun winner(s: PenaltyDuelState): Int {
        val a = s.goalsOf(s.first); val b = s.goalsOf(1 - s.first); val na = s.firstKicks.size; val nb = s.secondKicks.size
        val restA = max(0, EACH - na); val restB = max(0, EACH - nb)
        val w = if (na <= EACH && nb <= EACH) { when { a > b + restB -> 0; b > a + restA -> 1; restA + restB > 0 -> -1; a == b -> -1; else -> if (a > b) 0 else 1 } }
            else if (na != nb || a == b) -1 else if (a > b) 0 else 1
        return when (w) { 0 -> s.first; 1 -> 1 - s.first; else -> -1 }
    }
    fun suddenDeath(s: PenaltyDuelState) = s.firstKicks.size > EACH || s.secondKicks.size >= EACH

    fun stars(s: PenaltyDuelState, me: Int = 0) = (s.goalsOf(me) - s.goalsOf(1 - me)).let { if (it >= 3) 3 else if (it >= 2) 2 else 1 }

    // ==================== THE COMPUTER ====================

    private fun rng(s: PenaltyDuelState, salt: Int) = Random(s.seed * 31 + (s.firstKicks.size + s.secondKicks.size) * 977 + s.won * 13 + s.lost * 7 + salt)

    /** The computer's keeper. It guesses, leaning low, and a good one leans towards the side you like to aim at. */
    fun computerDive(s: PenaltyDuelState): Int {
        val r = rng(s, 1); val k = skill(s.level + if (s.endless) s.won else 0)
        val col = if (r.nextFloat() < .2f + .45f * k && s.habits.sum() >= 2) s.habits.indices.maxBy { s.habits[it] + r.nextFloat() * .9f } else r.nextInt(3)
        val high = r.nextFloat() < (if (col == 1) .25f else .4f)
        return col + if (high) 3 else 0
    }

    /** The computer's kick: aim, then power. Better ones aim nearer the corners and hit the sweet band more often. */
    fun computerKick(s: PenaltyDuelState): Triple<Float, Float, Float> {
        val r = rng(s, 2); val k = skill(s.level + if (s.endless) s.won else 0); val side = if (r.nextBoolean()) 1f else -1f
        val middle = r.nextFloat() < .14f - .08f * k
        val x = if (middle) (r.nextFloat() - .5f) * 1.4f else side * (1.5f + r.nextFloat() * (1.2f + .75f * k))
        val y = .3f + r.nextFloat() * (1.1f + .75f * k)
        val good = r.nextFloat() < .45f + .5f * k
        val power = if (good) SWEET_LOW + r.nextFloat() * (SWEET_HIGH - SWEET_LOW) else if (r.nextBoolean()) .25f + .3f * r.nextFloat() else .82f + .16f * r.nextFloat()
        return Triple(x.coerceIn(-3.4f, 3.4f), y.coerceIn(.2f, 2.25f), power)
    }

    /** How much further the keeper reaches: the computer's keeper grows with level; people keep as they are. */
    fun reach(s: PenaltyDuelState) = if (s.two || s.keeper == 0) .04f else .10f * skill(s.level + if (s.endless) s.won else 0)

}
