package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * A shoot-out. You kick first, then you stand in goal, five times each, and on until one is ahead.
 * For two people on one phone ([two]): [mine] are the kicks of the player who goes first, [first] (0 Player 1, 1 Player 2), and
 * [won] and [lost] count the shoot-outs Player 1 and Player 2 have won.
 */
@Serializable
data class PenaltyState(val level: Int, val seed: Int, val endless: Boolean = false, /** 1 goal, 0 none. */ val mine: List<Int> = emptyList(), val theirs: List<Int> = emptyList(), val won: Int = 0, val lost: Int = 0,
    val two: Boolean = false, val first: Int = 0) {
    /** True while it is your kick, false while you keep the goal. */
    val kicking get() = mine.size == theirs.size
    val goals get() = mine.sum()
    val against get() = theirs.sum()
    val round get() = theirs.size
    /** For two: who kicks now, 0 Player 1 or 1 Player 2. */
    val shooter get() = if (kicking) first else 1 - first
    /** For two: the kicks of Player [who]. */
    fun kicksOf(who: Int) = if (who == first) mine else theirs
}

enum class KickEnd { GOAL, SAVED, POST, WIDE }

/** One kick: from the spot to ([x], [y]) on the goal line in [time] seconds, bent sideways by [bend] metres half way. Metres: x right, y up, z towards the goal. */
data class Kick(val x: Float, val y: Float, val time: Float, val bend: Float) {
    private val vy = (y - Penalty.BALL + GRAVITY / 2 * time * time) / time
    fun at(t: Float): V3 { val k = t / time; return V3(x * k + bend * 4 * k * (1 - k), (Penalty.BALL + vy * t - GRAVITY / 2 * t * t).let { if (it < Penalty.BALL) Penalty.BALL else it }, Penalty.SPOT * k) }
    /** Where it seems to go early on: a bent ball looks as if it goes further out. */
    val seems get() = x + bend * 1.6f
}
/** A dive: the hands reach ([x], [y]), starting [start] seconds after the kick and taking [long] seconds. */
data class Dive(val x: Float, val y: Float, val start: Float, val long: Float)
class KickResult(val kick: Kick, val dive: Dive, val end: KickEnd)

object Penalty {
    const val SPOT = 11f
    const val BALL = .11f
    const val HALF = 3.66f
    const val TALL = 2.44f
    const val POST = .06f
    const val EACH = 5
    fun skill(level: Int) = 1f - exp(-(level - 1) / 12f)
    fun new(level: Int, seed: Int, endless: Boolean, from: PenaltyState? = null) = PenaltyState(level, seed, endless, won = from?.won ?: 0, lost = from?.lost ?: 0)
    /** A new shoot-out for two; the last one's winners are kept and the other player kicks first. */
    fun duel(seed: Int, from: PenaltyState? = null): PenaltyState { val w = from?.let { winner(it) } ?: -1; val p1 = from?.let { if (w == 0) it.first else if (w == 1) 1 - it.first else -1 } ?: -1
        return PenaltyState(1, seed, two = true, first = from?.let { 1 - it.first } ?: 0, won = (from?.won ?: 0) + if (p1 == 0) 1 else 0, lost = (from?.lost ?: 0) + if (p1 == 1) 1 else 0) }
    /** For two: the player who won, 0 Player 1 or 1 Player 2, or -1. */
    fun duelWinner(s: PenaltyState) = when (winner(s)) { 0 -> s.first; 1 -> 1 - s.first; else -> -1 }
    fun strength(s: PenaltyState) = if (s.two) .35f else skill(s.level + if (s.endless) s.won else 0)

    fun add(s: PenaltyState, goal: Boolean) = if (s.kicking) s.copy(mine = s.mine + if (goal) 1 else 0) else s.copy(theirs = s.theirs + if (goal) 1 else 0)
    /** 0 you, 1 the computer, -1 still open. Over as soon as the other cannot catch up. */
    fun winner(s: PenaltyState): Int {
        val a = s.goals; val b = s.against; val restA = max(0, EACH - s.mine.size); val restB = max(0, EACH - s.theirs.size)
        if (s.mine.size <= EACH && s.theirs.size <= EACH) { if (a > b + restB) return 0; if (b > a + restA) return 1; if (restA + restB > 0) return -1 }
        return if (s.mine.size != s.theirs.size || a == b) -1 else if (a > b) 0 else 1
    }
    fun stars(s: PenaltyState) = if (s.goals - s.against >= 3) 3 else if (s.goals - s.against == 2) 2 else 1

    /** Your swipe as a kick. [hard] 0..1 from a slow to a fast swipe. A very hard kick is less exact. */
    fun kick(x: Float, y: Float, hard: Float, bend: Float, rng: Random): Kick {
        val off = .05f + .20f * max(0f, hard - .6f) / .4f; fun shaky() = (rng.nextFloat() + rng.nextFloat() - 1f) * off
        return Kick(x + shaky(), (y + shaky() * .7f).coerceAtLeast(BALL), .86f - .40f * hard.coerceIn(0f, 1f), bend.coerceIn(-1.5f, 1.5f))
    }

    /** What the ball does at the goal line when nobody is there. */
    fun frame(k: Kick): KickEnd { val side = abs(k.x) - HALF; val up = k.y - TALL; val near = BALL + POST
        return if (side > near || up > near) KickEnd.WIDE else if (side > -BALL * .6f || up > -BALL * .6f) KickEnd.POST else KickEnd.GOAL }

    /** The computer's keeper: he reads the kick a moment late and not always right. */
    fun shoot(s: PenaltyState, k: Kick, rng: Random = Random(s.seed * 17 + s.mine.size * 101)): KickResult {
        val p = strength(s); val guess = rng.nextFloat() > .46f + .25f * p; val fooled = k.bend * 1.6f * (1f - .65f * p); val wob = (rng.nextFloat() + rng.nextFloat() - 1f) * (1.1f - .75f * p)
        val goX = if (guess) (if (rng.nextBoolean()) 1f else -1f) * (1.4f + 1.7f * rng.nextFloat()) else k.x + fooled + wob; val goY = if (guess) .4f + 1.4f * rng.nextFloat() else k.y + wob * .5f
        val start = .30f - .06f * p; val fast = 3.9f + .7f * p; val x = goX.coerceIn(-3.35f, 3.35f); val y = goY.coerceIn(.25f, 2.3f); val long = (hypot(x, (y - 1f) * .8f) / fast).coerceIn(.18f, .75f)
        val d = Dive(x, y, start, long); return KickResult(k, d, judge(k, d, .40f + .10f * p))
    }

    /** Where the keeper's hands are. */
    fun hands(d: Dive, t: Float): V3 { val k = ((t - d.start) / d.long).coerceIn(0f, 1f).let { it * (2 - it) }; return V3(d.x * k, 1f + (d.y - 1f) * k, SPOT - .25f) }
    private fun judge(k: Kick, d: Dive, reach: Float): KickEnd {
        val f = frame(k); if (f == KickEnd.WIDE || f == KickEnd.POST) return f
        val h = hands(d, k.time - .02f); val body = min(hypot(h.x - k.x, h.y - k.y), hypot(h.x * .55f - k.x, h.y * .9f - k.y) + .04f)
        return if (body < reach) KickEnd.SAVED else KickEnd.GOAL
    }

    /** The computer's kick number [PenaltyState.theirs].size. Better ones go harder, nearer to the post and bend more. */
    fun theirKick(s: PenaltyState): Kick {
        val rng = Random(s.seed * 29 + s.theirs.size * 211 + s.won * 7); val p = strength(s); val side = if (rng.nextBoolean()) 1f else -1f
        if (rng.nextFloat() < .05f) return Kick(side * (3.9f + rng.nextFloat()), 1f + rng.nextFloat() * 2f, .75f, 0f)
        val x = side * (rng.nextFloat() * .9f + 1.0f + 1.25f * p * rng.nextFloat() + .3f * p); val y = .25f + rng.nextFloat() * (1.2f + .75f * p); val bend = if (rng.nextFloat() < .15f + .55f * p) (rng.nextFloat() - .5f) * 2.2f * p else 0f
        return Kick(x.coerceIn(-3.35f, 3.35f), y.coerceAtMost(2.2f), 1.02f - .32f * p - .05f * rng.nextFloat(), bend)
    }

    /** From this moment after the kick the ring shows where the ball will arrive. */
    fun shows(s: PenaltyState, k: Kick) = k.time * (.12f + .05f * strength(s))

    /** You dive to ([x], [y]) at [t] seconds after the kick (below 0: before it). */
    fun save(s: PenaltyState, k: Kick, x: Float, y: Float, t: Float): KickResult {
        val p = strength(s); val gx = x.coerceIn(-3.5f, 3.5f); val gy = y.coerceIn(.2f, 2.35f); val d = Dive(gx, gy, t, (hypot(gx, (gy - 1f) * .8f) / 7.2f).coerceIn(.14f, .50f)); return KickResult(k, d, judge(k, d, .62f - .10f * p))
    }
    /** You did not move. */
    fun still(k: Kick): KickResult { val d = Dive(0f, 1f, 9f, .3f); return KickResult(k, d, judge(k, d, .5f)) }
}
