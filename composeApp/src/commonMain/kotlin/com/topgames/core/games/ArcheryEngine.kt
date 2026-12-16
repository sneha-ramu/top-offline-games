package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Archery. Metres: x right, y up, z towards the target. The archer stands at z = 0, the face of the target is at
 * z = distance, its middle [Archery.MIDDLE] high. The sight is set for the distance, so a full draw flies where you
 * aim, apart from the wind; a short draw drops low.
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
    fun flight(d: Float, power: Float) = d / (SPEED * (.55f + .45f * power))

    fun ring(x: Float, y: Float): Int { val r = hypot(x, y); if (r > FACE) return 0; return (10 - (r / (FACE / 10f)).toInt()).coerceIn(1, 10) }
    fun isX(x: Float, y: Float) = hypot(x, y) < FACE / 20f

    /** Where the arrow lands on the face, relative to the target's middle at the moment it arrives. [aimX], [aimY] are where the sight pointed, on the face, when the string left the fingers; [t] the clock then. */
    fun land(s: ArcheryState, aimX: Float, aimY: Float, power: Float, t: Float): ArrowHit {
        val d = distance(s); val w = wind(s); val tf = flight(d, power); val full = flight(d, 1f)
        val drop = .5f * GRAVITY * (tf * tf - full * full); val drift = w * tf * .12f
        val ax = aimX + targetX(s, t) /* the sight was on the face as it was */; val hx = ax + drift - targetX(s, t + tf); val hy = aimY - drop
        return ArrowHit(hx, hy, ring(hx, hy), w)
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
