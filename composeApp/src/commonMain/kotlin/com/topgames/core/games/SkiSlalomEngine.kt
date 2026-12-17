package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Slalom down a slope. x runs across the slope, z down it. The skier carves by steering the skis: the further the drag, the
 * harder the turn. Going straight down is fastest; every turn bleeds a little speed, a sharp one more. Pass each gate between
 * its two poles; a missed gate adds two seconds. Trees knock the skier over (up again at once, but slow), moguls bump, and
 * ramps throw the skier into the air: land with the skis pointing down the hill or lose speed. A level is a course to finish
 * under its time; the endless run is a clock that each gate tops up.
 */

@Serializable
data class SkiState(
    val level: Int, val endless: Boolean = false, val seed: Int = 1, val runs: Int = 0,
    val best: Float = 0f, val bestGates: Int = 0, val lastTime: Float = 0f
)

enum class SkiThingKind { TREE, MOGUL, RAMP, FLAG }
enum class SkiEvent { START, GATE, MISS, CRASH, BUMP, JUMP, LAND_CLEAN, LAND_ROUGH, FENCE, FINISH, OUT_OF_TIME, CARVE }

class SkiGate(val z: Float, val x: Float, val w: Float, val red: Boolean) { var state = 0 }
class SkiThing(val kind: SkiThingKind, val x: Float, val z: Float, val r: Float, val tall: Float = 1f)

object Ski {
    const val DT = 1f / 120f
    const val PULL = 3.3f
    const val DRAG = .0046f
    const val TURN = 1.15f
    const val EDGE = 17f
    const val MISS = 2f
    const val ENDLESS_START = 18f
    /** How long a level's course is, its number of gates and the time to beat. */
    fun gates(level: Int) = 12 + min(18, level)
    fun width(level: Int) = max(2.7f, 4.1f - (level - 1) * .07f)
    fun stars(time: Float, target: Float) = when { time <= target * .9f -> 3; time <= target * .97f -> 2; else -> 1 }
    fun next(s: SkiState, time: Float, gates: Int) = s.copy(runs = s.runs + 1, seed = s.seed * 31 + 7, lastTime = time, best = if (!s.endless && (s.best == 0f || time < s.best)) time else s.best, bestGates = max(s.bestGates, gates))

    /** Lays out a course from a seed: gates swinging from side to side, trees along the edges and between the lines, moguls and ramps. */
    fun course(level: Int, endless: Boolean, seed: Int, from: Float = 0f, count: Int = gates(level)): Pair<List<SkiGate>, List<SkiThing>> {
        val rng = Random(seed); val gates = ArrayList<SkiGate>(); val things = ArrayList<SkiThing>()
        val hard = if (endless) min(1f, from / 2500f) else min(1f, (level - 1) / 20f)
        var z = from + 34f; var line = 0f; var side = if (rng.nextBoolean()) 1f else -1f
        val w = if (endless) max(2.7f, 4.1f - from / 900f) else width(level)
        for (i in 0 until count) {
            line = (line + (rng.nextFloat() - .5f) * 4f).coerceIn(-6f, 6f)
            val swing = 2.4f + rng.nextFloat() * (1.4f + 1.6f * hard)
            gates += SkiGate(z, (line + side * swing).coerceIn(-EDGE + 4f, EDGE - 4f), w, side > 0f)
            // Now and then a ramp or a field of moguls between two gates.
            val gap = 15f + rng.nextFloat() * 6f - hard * 2f
            val roll = rng.nextFloat()
            if (i > 1 && roll < .14f + .08f * hard) things += SkiThing(SkiThingKind.RAMP, line + (rng.nextFloat() - .5f) * 3f, z + gap * .5f, 2.3f)
            else if (i > 1 && roll < .32f + .1f * hard) for (k in 0 until 4 + rng.nextInt(5)) things += SkiThing(SkiThingKind.MOGUL, line + (rng.nextFloat() - .5f) * 9f, z + gap * (.25f + rng.nextFloat() * .5f), .9f + rng.nextFloat() * .4f)
            // Trees: lines down both edges, and a few in the open further down the levels, never in a gate's mouth.
            for (k in 0 until 3) { val e = if (k % 2 == 0) -1f else 1f; things += SkiThing(SkiThingKind.TREE, e * (EDGE + 1.5f + rng.nextFloat() * 6f), z + rng.nextFloat() * gap, .7f, .8f + rng.nextFloat() * .6f) }
            if (rng.nextFloat() < .25f + .55f * hard) {
                val tx = (line - side * (3f + rng.nextFloat() * 6f)).coerceIn(-EDGE + 1f, EDGE - 1f); val tz = z + gap * (.3f + rng.nextFloat() * .4f)
                if (gates.none { abs(it.z - tz) < 4f && abs(it.x - tx) < it.w + 1.5f }) things += SkiThing(SkiThingKind.TREE, tx, tz, .6f, .7f + rng.nextFloat() * .5f)
            }
            z += gap; side = -side
        }
        if (!endless) things += SkiThing(SkiThingKind.FLAG, 0f, z + 12f, 0f)
        return gates to things
    }
}

class SkiRun(val level: Int, val endless: Boolean, seed: Int) {
    val gates = ArrayList<SkiGate>(); val things = ArrayList<SkiThing>()
    var x = 0f; var z = 0f; var heading = 0f; var speed = 0f; var y = 0f; var vy = 0f; var turnRate = 0f
    /** The wanted turn, -1 hard left .. 1 hard right, set by the drag. */
    var steer = 0f
    var time = 0f; var penalty = 0f; var started = false; var finished = false; var out = false
    var crashT = 0f; var wobble = 0f; var streak = 0; var bestStreak = 0; var passed = 0; var missed = 0; var jumps = 0; var cleanLandings = 0
    var clock = Ski.ENDLESS_START
    var finishZ = 0f; var target = 0f
    private var nextGate = 0; private var seedNext = seed; private var laidTo = 0f
    var airTime = 0f; var takeoff = 0f

    init {
        val (g, t) = Ski.course(level, endless, seed, 0f, if (endless) 30 else Ski.gates(level)); gates += g; things += t
        laidTo = gates.last().z + 18f
        finishZ = if (endless) Float.MAX_VALUE else (things.lastOrNull { it.kind == SkiThingKind.FLAG }?.z ?: (laidTo + 10f))
        // The time to beat: the course at a fair pace with a little to spare, tightening as levels rise.
        target = if (endless) 0f else finishZ / (8.4f - 2.2f * min(1f, (level - 1) / 20f)) + 2f
    }

    val total get() = time + penalty
    val air get() = y > 0f
    val down get() = crashT > 0f

    fun start() { started = true }

    fun step(dt: Float, on: (SkiEvent, Float) -> Unit = { _, _ -> }) {
        if (!started || finished) return
        time += dt
        if (endless) { clock -= dt; if (clock <= 0f) { clock = 0f; finished = true; out = true; on(SkiEvent.OUT_OF_TIME, 0f); return } }
        if (crashT > 0f) {
            crashT -= dt; speed *= exp(-2.5f * dt); x += sin(heading) * speed * dt; z += cos(heading) * speed * dt
            if (crashT <= 0f) { heading = 0f; speed = max(speed, 3f) }
            return
        }
        // Steering: the skis turn toward where the drag points, quicker when slow.
        val wantH = steer.coerceIn(-1f, 1f) * 1.25f
        if (!air) {
            val rate = Ski.TURN * (1.3f - min(.6f, speed / 40f))
            val dh = ((wantH - heading) * 4f).coerceIn(-rate, rate); turnRate = dh; heading += dh * dt
        } else turnRate = 0f
        // Speed: the slope pulls along the skis, the air holds back, a carve costs a little and skidding sideways a lot.
        val along = Ski.PULL * cos(heading) - Ski.DRAG * speed * speed - (if (abs(heading) > 1.1f) 2.5f * (abs(heading) - 1.1f) * 6f else 0f)
        speed = max(0f, speed + along * dt); if (!air) speed *= exp(-.32f * abs(turnRate) * dt)
        if (!air && abs(turnRate) > .6f && speed > 8f) on(SkiEvent.CARVE, abs(turnRate))
        wobble = max(0f, wobble - dt * 1.6f)
        x += sin(heading) * speed * dt; z += cos(heading) * speed * dt
        if (air) { vy -= 9.8f * dt; y += vy * dt; airTime += dt; if (y <= 0f) land(on) }
        // The fences at the edges of the run push the skier back in.
        if (abs(x) > Ski.EDGE + .5f) { x = sign(x) * (Ski.EDGE + .5f); heading = -heading * .4f; speed *= .55f; on(SkiEvent.FENCE, 0f) }
        // Gates.
        while (nextGate < gates.size && z >= gates[nextGate].z) {
            val g = gates[nextGate]; nextGate++
            if (abs(x - g.x) <= g.w / 2) { g.state = 1; passed++; streak++; bestStreak = max(bestStreak, streak); if (endless) clock += max(1.5f, 2.6f - z / 3000f); on(SkiEvent.GATE, streak.toFloat()) }
            else { g.state = 2; missed++; streak = 0; if (!endless) penalty += Ski.MISS; on(SkiEvent.MISS, 0f) }
        }
        // Trees, moguls and ramps near the skis.
        for (t in things) {
            if (abs(t.z - z) > 2.5f) continue
            val d = sqrt((t.x - x) * (t.x - x) + (t.z - z) * (t.z - z))
            when (t.kind) {
                SkiThingKind.TREE -> if (d < t.r + .35f && y < 1.6f * t.tall) { crashT = 1.1f; speed *= .3f; streak = 0; y = 0f; vy = 0f; on(SkiEvent.CRASH, 0f); return }
                SkiThingKind.MOGUL -> if (d < t.r && !air && speed > 6f) { vy = min(3.2f, speed * .16f); y = .01f; takeoff = z; airTime = 0f; speed *= .965f; wobble = min(1f, wobble + .35f); on(SkiEvent.BUMP, speed) }
                SkiThingKind.RAMP -> if (abs(t.x - x) < t.r && t.z - z in 0f..(speed * dt + .05f) && !air) { vy = 4.6f + speed * .17f; y = .4f; takeoff = z; airTime = 0f; jumps++; on(SkiEvent.JUMP, vy) }
                SkiThingKind.FLAG -> {}
            }
        }
        if (!endless && z >= finishZ) { finished = true; on(SkiEvent.FINISH, total) }
        if (endless && z > laidTo - 260f) { seedNext = seedNext * 31 + 5; val (g, t) = Ski.course(level, true, seedNext, laidTo - 34f, 16); gates += g; things += t; laidTo = gates.last().z + 18f; trim() }
    }

    private fun land(on: (SkiEvent, Float) -> Unit) {
        y = 0f; vy = 0f
        if (airTime < .35f) return
        if (abs(heading) < .38f) { cleanLandings++; if (endless) clock += .8f; on(SkiEvent.LAND_CLEAN, airTime) }
        else { speed *= .6f; wobble = 1f; on(SkiEvent.LAND_ROUGH, airTime) }
    }

    /** Drops what is far behind, so an endless run never grows without end. */
    private fun trim() {
        val keepFrom = z - 60f
        val g = gates.count { it.z < keepFrom }; if (g > 0 && g <= nextGate) { repeat(g) { gates.removeAt(0) }; nextGate -= g }
        things.removeAll { it.z < keepFrom }
    }

    val nextGateIndex get() = nextGate
}
