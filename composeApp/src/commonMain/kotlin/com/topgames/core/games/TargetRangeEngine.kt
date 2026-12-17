package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * One thing to shoot at. [x], [y] are its middle in world units (the gallery is [TargetRange.W] wide and [TargetRange.H]
 * tall). Targets in a moving lane slide along it and come round again behind the side posts. [hit] is the time it was hit.
 */
@Serializable
data class RangeTarget(val id: Int, val kind: Int, val lane: Int, val x: Float, val y: Float, val phase: Float = 0f, val hit: Float = -1f)

@Serializable
data class RangeState(
    val level: Int,
    val targets: List<RangeTarget>,
    /** Corks left to shoot. */
    val corks: Int,
    val corksAtStart: Int = corks,
    /** Wind from -5 (blowing left) to 5 (blowing right). */
    val wind: Float = 0f,
    /** How fast each lane slides, world units a second (0 still). Index = lane. */
    val laneSpeed: List<Float> = listOf(0f, 0f, 0f),
    val score: Int = 0,
    val hits: Int = 0,
    val misses: Int = 0,
    val bulls: Int = 0,
    val hints: Int = 3,
    val hintsUsed: Int = 0,
    val streak: Int = 0,
    val wave: Int = 1,
    /** Seconds of play: where the moving targets are. */
    val time: Float = 0f,
    val seed: Int = 1,
    val nextId: Int = 100,
    val endless: Boolean = false
) { val isUsable get() = corks >= 0 && targets.isNotEmpty() && laneSpeed.size == 3 }

/** What one shot did. [impact] is where the cork struck, in world units; [lane] how far away. */
data class RangeShot(val state: RangeState, val target: RangeTarget?, val impact: Pair<Float, Float>, val lane: Int, val points: Int, val ring: Int, val flight: Float, val waveDone: Boolean)

object TargetRange {
    const val W = 10f
    const val H = 12f
    const val BOARD = 0; const val BOTTLE = 1; const val CAN = 2; const val BALLOON = 3; const val PLATE = 4; const val STAR = 5
    val KindNames = listOf("target board", "bottle", "tin can", "balloon", "clay plate", "star")

    /** Lanes from near to far: distance in metres, shelf height, size. */
    val LaneMetres = listOf(15, 30, 50)
    val LaneShelf = listOf(9.75f, 7.05f, 4.75f)
    val LaneScale = listOf(1f, .76f, .56f)
    /** Where the sliding lanes come round again: hidden behind the side posts. */
    const val LEFT = .35f; const val RIGHT = 9.65f

    fun far(lane: Int) = LaneMetres[lane] / 50f
    /** How long the cork takes to reach a lane, in seconds. */
    fun flight(lane: Int) = .10f + .32f * far(lane)
    /** How far the wind and the drop move the cork by the time it reaches a lane: x, y in world units. */
    fun drift(s: RangeState, lane: Int): Pair<Float, Float> = s.wind * .085f * far(lane) to .30f * far(lane)

    /** Half the width and half the height of a target's shape at scale 1. */
    fun half(kind: Int): Pair<Float, Float> = when (kind) { BOARD -> .62f to .62f; BOTTLE -> .21f to .56f; CAN -> .28f to .35f; BALLOON -> .40f to .48f; PLATE -> .38f to .38f; else -> .46f to .46f }
    fun round(kind: Int) = kind == BOARD || kind == BALLOON || kind == PLATE || kind == STAR

    /** Where a target is at time [t]. */
    fun place(s: RangeState, g: RangeTarget, t: Float): Pair<Float, Float> {
        val v = s.laneSpeed[g.lane]
        val x = if (g.kind == BALLOON) g.x + .16f * sin(t * .9f + g.phase) + s.wind * .03f else if (v == 0f) g.x else LEFT + (g.x - LEFT + v * t).mod(RIGHT - LEFT)
        val y = if (g.kind == BALLOON) g.y + .14f * sin(t * 1.3f + g.phase * 2f) else g.y
        return x to y
    }
    /** Behind the side posts, a sliding target cannot be hit. */
    fun inView(x: Float, lane: Int) = x > 1.0f - lane * .05f && x < 9.0f + lane * .05f

    /** Is ([px], [py]) inside this target at time [t]? Returns the ring for a board (3 bull, 2, 1), 1 for others, 0 for a miss. */
    fun struck(s: RangeState, g: RangeTarget, px: Float, py: Float, t: Float): Int {
        val (x, y) = place(s, g, t); if (!inView(x, g.lane)) return 0
        val k = LaneScale[g.lane]; val (hw, hh) = half(g.kind); val dx = (px - x) / (hw * k); val dy = (py - y) / (hh * k)
        if (round(g.kind)) { val d = sqrt(dx * dx + dy * dy); if (d > 1.06f) return 0; return if (g.kind == BOARD) (if (d < .33f) 3 else if (d < .68f) 2 else 1) else 1 }
        return if (abs(dx) <= 1.06f && abs(dy) <= 1.04f) 1 else 0
    }

    fun points(s: RangeState, g: RangeTarget, ring: Int): Int {
        val base = when (g.kind) { BOARD -> listOf(0, 3, 6, 10)[ring]; BOTTLE -> 5; CAN -> 4; BALLOON -> 5; PLATE -> 6; else -> 6 }
        val far = listOf(1f, 1.5f, 2f)[g.lane]; val moving = if (s.laneSpeed[g.lane] != 0f) 1.5f else 1f
        return (base * far * moving * (1f + .1f * (s.streak.coerceAtMost(10)))).roundToInt()
    }

    /** Fires at ([ax], [ay]) at time [t]. Everything the shot does is settled here, before it is shown. */
    fun fire(s: RangeState, ax: Float, ay: Float, t: Float): RangeShot? {
        if (s.corks <= 0 || done(s) || lost(s)) return null
        var hitT: RangeTarget? = null; var ring = 0; var lane = -1; var at = ax to ay
        for (l in 0..2) {
            val (dx, dy) = drift(s, l); val px = ax + dx; val py = ay + dy; val when_ = t + flight(l)
            val g = s.targets.filter { it.lane == l && it.hit < 0f }.firstOrNull { struck(s, it, px, py, when_) > 0 }
            if (g != null) { hitT = g; ring = struck(s, g, px, py, when_); lane = l; at = px to py; break }
        }
        if (hitT == null) { lane = if (ay < 5.9f) 2 else if (ay < 8.4f) 1 else 0; val (dx, dy) = drift(s, lane); at = ax + dx to ay + dy }
        val pts = hitT?.let { points(s, it, ring) } ?: 0
        val gift = if (s.endless && hitT != null) (if (ring == 3) 2 else 1) else 0
        var next = s.copy(
            targets = s.targets.map { if (it.id == hitT?.id) it.copy(hit = t + flight(lane)) else it },
            corks = s.corks - 1 + gift, score = s.score + pts, hits = s.hits + (if (hitT != null) 1 else 0), misses = s.misses + (if (hitT == null) 1 else 0),
            bulls = s.bulls + (if (ring == 3) 1 else 0), streak = if (hitT != null) s.streak + 1 else 0, time = t
        )
        var waveDone = false
        if (next.endless && next.targets.all { it.hit >= 0f }) { waveDone = true; next = nextWave(next) }
        return RangeShot(next, hitT, at, lane, pts, ring, flight(lane), waveDone)
    }

    /** The point to aim at so the cork meets this target's middle, fired at time [t]. Used by Hint and by the tests' player. */
    fun aimFor(s: RangeState, g: RangeTarget, t: Float): Pair<Float, Float> {
        val (x, y) = place(s, g, t + flight(g.lane)); val (dx, dy) = drift(s, g.lane); return x - dx to y - dy
    }

    fun done(s: RangeState) = !s.endless && s.targets.all { it.hit >= 0f }
    fun lost(s: RangeState) = s.corks <= 0 && s.targets.any { it.hit < 0f }
    fun stars(s: RangeState): Int = ((if (s.misses <= 1) 3 else if (s.misses <= 3) 2 else 1) - (if (s.hintsUsed >= 2) 1 else 0)).coerceIn(1, 3)
    fun left(s: RangeState) = s.targets.count { it.hit < 0f }

    /** Where targets stand on each lane. */
    private val Slots = listOf(listOf(2.2f, 5f, 7.8f), listOf(1.9f, 4.03f, 6.17f, 8.3f), listOf(1.6f, 3.3f, 5f, 6.7f, 8.4f))

    /** A level, or the first wave of endless. Difficulty climbs gently from very easy. */
    fun new(level: Int, seed: Int, endless: Boolean): RangeState {
        val s = build(if (endless) 1 else level, Random(seed * 41 + level), 100)
        return if (endless) s.copy(level = level, corks = 12, corksAtStart = 12, hints = 3, endless = true, seed = seed) else s.copy(seed = seed)
    }

    private fun nextWave(s: RangeState): RangeState {
        val w = build(s.wave + 1, Random(s.seed * 13 + s.wave), s.nextId)
        return s.copy(targets = w.targets, wind = w.wind, laneSpeed = w.laneSpeed, wave = s.wave + 1, corks = s.corks + 2, nextId = w.nextId)
    }

    private fun build(step: Int, rng: Random, firstId: Int): RangeState {
        val lanes = if (step <= 1) listOf(0) else if (step == 2) listOf(0, 1) else listOf(0, 1, 2)
        val count = (3 + (step + 1) / 2).coerceAtMost(9)
        val windSize = if (step <= 2) 0f else (((step - 2) * .7f).coerceAtMost(5f) * (.75f + .25f * rng.nextFloat()) * 2).roundToInt() / 2f
        val wind = if (rng.nextBoolean()) windSize else -windSize
        // From level 3 a lane slides; later two of them, a little faster, never so fast that it feels unfair.
        val speeds = MutableList(3) { 0f }
        if (step >= 3) { val moving = if (step >= 9) 2 else 1; lanes.shuffled(rng).take(moving).forEach { l -> speeds[l] = (.55f + step * .04f).coerceAtMost(1.25f) * (if (rng.nextBoolean()) 1f else -1f) * (if (l == 2) .8f else 1f) } }
        val kinds = buildList { add(BOARD); add(CAN); if (step >= 2) { add(BOTTLE); add(BALLOON) }; if (step >= 4) add(PLATE); if (step >= 3) add(STAR) }
        val spots = ArrayList<Pair<Int, Float>>(); for (l in lanes) for (x in Slots[l]) spots += l to x
        val out = ArrayList<RangeTarget>(); var id = firstId
        val picked = spots.shuffled(rng).take(count - (if (step >= 2) 1 + step / 6 else 0).coerceAtMost(2))
        for ((l, x) in picked) {
            var k = kinds.filter { it != BALLOON }.random(rng); if (speeds[l] != 0f && k == BOTTLE) k = STAR
            val (_, hh) = half(k); out += RangeTarget(id++, k, l, x, LaneShelf[l] - hh * LaneScale[l] - (if (k == BOARD || k == STAR) .34f * LaneScale[l] else .02f), rng.nextFloat() * 6.28f)
        }
        // Balloons float in the open space above the far shelf.
        val balloons = count - out.size
        val skyX = listOf(2.1f, 5f, 7.9f, 3.6f, 6.4f).shuffled(rng)
        for (b in 0 until balloons) out += RangeTarget(id++, BALLOON, if (b % 2 == 0) 1 else 2, skyX[b], 2.35f + rng.nextFloat() * .9f, rng.nextFloat() * 6.28f)
        val extra = (7 - step / 3).coerceIn(3, 7)
        return RangeState(step, out, out.size + extra, wind = wind, laneSpeed = speeds, nextId = id, wave = step)
    }
}
