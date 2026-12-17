package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Archery. Metres: x right, y up, z down the range. The archer stands on the shooting line at z = 0, the face of the
 * target is at z = distance, its middle [Archery.MIDDLE] high. The aim is a point on the plane of the face, in metres:
 * x across the range, y up from the target's middle. It stays where it is put; a moving target slides past it.
 *
 * The arrow flies under real gravity. The bow sight takes out the fall for [Archery.ZERO] metres and most of the
 * extra fall beyond, but not all of it: from far away the arrow lands low unless you aim high. Wind pushes it
 * sideways, more the longer it flies. A short draw is slow and drops a lot. Nothing ever snaps to the middle.
 */

@Serializable
data class ArrowHit(val x: Float, val y: Float, val score: Int, val wind: Float)

@Serializable
data class ArcheryState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    /** Arrows shot in this round (levels) or this end (endless). */
    val hits: List<ArrowHit> = emptyList(), val total: Int = 0,
    /** Endless: which end this is and the points of the run so far. */
    val end: Int = 0, val run: Int = 0, val best: Int = 0, val over: Boolean = false, val tens: Int = 0
) {
    val shot get() = hits.size
}

object Archery {
    const val FACE = .61f
    const val MIDDLE = 1.30f
    const val SPEED = 62f
    const val ARROWS = 6
    const val PER_END = 3
    /** The sight is set so that a full draw at this distance lands where it points. */
    const val ZERO = 18f
    /** The part of the fall beyond [ZERO] that the sight leaves to the archer. */
    const val LEFT = .15f
    /** How strongly the wind moves an arrow, per m/s and second of flight. */
    const val PUSH = .12f

    /** The distance for a level or an endless end, in metres. */
    fun distance(s: ArcheryState): Float { val k = if (s.endless) s.end else s.level - 1; return (18f + 5f * k).coerceAtMost(70f) }
    /** The wind for the next arrow, m/s across: positive blows to the right. */
    fun wind(s: ArcheryState, arrow: Int = s.shot): Float {
        val k = if (s.endless) s.end + 1 else s.level; val most = (.55f * (k - 1)).coerceAtMost(6f); if (most <= 0f) return 0f
        val r = Random(s.seed * 17 + arrow * 7 + s.end * 131); val base = (Random(s.seed * 3 + s.end).nextFloat() * 2 - 1) * most; return (base + (r.nextFloat() * 2 - 1) * most * .35f).coerceIn(-6f, 6f)
    }
    /** How far the target slides to each side, m. */
    fun swing(s: ArcheryState): Float { val k = if (s.endless) s.end - 4 else s.level - 6; return (.18f * k).coerceIn(0f, 1.4f) }
    fun targetX(s: ArcheryState, t: Float) = swing(s) * sin(t * .8f)
    fun goal(level: Int) = 31 + 1 * min(level - 1, 14)
    /** Endless: an end of three must reach this, or the run is over. */
    fun cut(end: Int) = (12 + end).coerceAtMost(24)

    /** Seconds in the air. */
    fun flight(d: Float, power: Float) = d / (SPEED * (.55f + .45f * power))
    /** How far gravity pulls the arrow down on its way, m. */
    fun fall(d: Float, power: Float) = flight(d, power).let { .5f * GRAVITY * it * it }
    /** How high above the aim the sight sends the arrow, m: all of the fall at [ZERO], most of it beyond. */
    fun lift(d: Float) = fall(d, 1f) - LEFT * max(0f, fall(d, 1f) - fall(ZERO, 1f))
    /** How far below the aim the arrow lands, m. */
    fun drop(d: Float, power: Float) = fall(d, power) - lift(d)
    /** How far the wind carries the arrow sideways, m. */
    fun drift(wind: Float, flight: Float) = wind * flight * PUSH

    fun ring(x: Float, y: Float): Int { val r = hypot(x, y); if (r > FACE) return 0; return (10 - (r / (FACE / 10f)).toInt()).coerceIn(1, 10) }
    fun isX(x: Float, y: Float) = hypot(x, y) < FACE / 20f

    /**
     * Where the arrow lands on the face, measured from the target's middle at the moment it arrives. [aimX], [aimY] are
     * where the sight pointed when the string left the fingers; [t] is the clock then.
     */
    fun land(s: ArcheryState, aimX: Float, aimY: Float, power: Float, t: Float): ArrowHit {
        val d = distance(s); val w = wind(s); val tf = flight(d, power)
        val hx = aimX + drift(w, tf) - targetX(s, t + tf); val hy = aimY - drop(d, power)
        return ArrowHit(hx, hy, ring(hx, hy), w)
    }

    /** Where a perfect archer would put the sight at time [t] for a full draw: the Hint, and the test's careful player. */
    fun aimFor(s: ArcheryState, t: Float): Pair<Float, Float> {
        val d = distance(s); val tf = flight(d, 1f)
        return targetX(s, t + tf) - drift(wind(s), tf) to drop(d, 1f)
    }

    fun shoot(s: ArcheryState, h: ArrowHit): ArcheryState {
        val hits = s.hits + h; val total = s.total + h.score; val tens = s.tens + if (h.score == 10) 1 else 0
        if (!s.endless) return s.copy(hits = hits, total = total, tens = tens, over = hits.size >= ARROWS, best = max(s.best, total))
        val run = s.run + h.score; if (hits.size < PER_END) return s.copy(hits = hits, total = total, run = run, tens = tens)
        val endPoints = hits.sumOf { it.score }
        return if (endPoints >= cut(s.end)) s.copy(hits = emptyList(), total = 0, run = run, end = s.end + 1, best = max(s.best, run), tens = tens)
        else s.copy(hits = emptyList(), total = 0, run = 0, end = 0, best = max(s.best, run), tens = 0)
    }
    fun stars(s: ArcheryState) = (s.total - goal(s.level)).let { if (it >= 10) 3 else if (it >= 5) 2 else 1 }

    /** How far a drawn bow sways, in metres on the face, after holding it [held] seconds. */
    fun sway(s: ArcheryState, held: Float): Float { val d = distance(s); return (.010f + d * .0006f) * (1f + max(0f, held - 3.5f) * .7f) }
    fun swayAt(s: ArcheryState, held: Float, t: Float): Pair<Float, Float> { val k = sway(s, held); return k * (sin(t * 1.3f) + .5f * sin(t * 3.1f + 1f)) to k * (sin(t * 1.7f + 2f) * .8f + .4f * sin(t * 2.6f)) }
}
