package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Curling. The sheet in metres: x across (the middle line at 0), z along from the near hog line where stones are let go.
 * The far hog line is at [Curling.HOG], the tee (middle of the house) at [Curling.TEE], the back line at [Curling.BACK].
 * A stone slides, slows by friction and curls more and more as it slows, the way its turn says. Sweeping in front of it
 * makes it slide further and curl less. Stones knock each other on; a stone over the side or the back line is out of play,
 * and a thrown stone that stops short of the far hog line without touching another is taken off.
 * An end: each side throws [CurlingState.perTeam] stones, the side with the hammer last. Then the side with the stone nearest
 * the tee scores one for each of its stones nearer than the other side's best. Only stones touching the house count.
 */

@Serializable
data class CurlStone(val team: Int, val x: Float, val z: Float)

@Serializable
data class CurlingState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1,
    val end: Int = 1, val ends: Int = 2, val score: List<Int> = listOf(0, 0), val stones: List<CurlStone> = emptyList(),
    val thrown: Int = 0, val perTeam: Int = 4, val hammer: Int = 0, val lastEnd: List<Int> = listOf(0, 0), val matches: List<Int> = listOf(0, 0),
    val broom: Float = 0f, val curl: Int = 1
) {
    /** Who throws next: the side without the hammer first, then turn about. */
    val thrower get() = if (thrown % 2 == 0) 1 - hammer else hammer
    val endDone get() = thrown >= perTeam * 2
    val winner: Int get() = if (!endless && end > ends && score[0] != score[1]) (if (score[0] > score[1]) 0 else 1) else -1
    val left get() = listOf(perTeam - (thrown + if (hammer == 0) 0 else 1) / 2, perTeam - (thrown + if (hammer == 1) 0 else 1) / 2)
}

object Curling {
    const val HALF = 2.375f
    const val R = .145f
    const val HOG = 21.95f
    const val TEE = 28.35f
    const val BACK = 30.18f
    const val HOUSE = 1.83f
    const val A = .085f
    const val SWEPT = .84f
    const val CURL = .010f
    /** Simulated seconds per real second: a real stone takes about 25 s. */
    const val PACE = 3.2f

    fun endsFor(level: Int) = if (level <= 5) 2 else if (level <= 14) 3 else 4
    fun skill(level: Int) = 1f - exp(-(level - 1) / 8f)

    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false) =
        CurlingState(level, endless, two, seed, ends = if (two) 4 else endsFor(level), hammer = 0)

    /** Speed at the hog line for a weight 0..1.05: up to .7 it sets how far the stone slides (15 to 35 m), beyond that it is a hit. */
    fun speed(weight: Float): Float {
        val w = weight.coerceIn(0f, 1.05f)
        return if (w <= .7f) sqrt(2f * A * (15f + w / .7f * 20f)) else sqrt(2f * A * 35f) + (w - .7f) / .35f * 1.2f
    }
    /** The weight that slides a stone [d] metres, unswept. */
    fun weightFor(d: Float) = ((d - 15f) / 20f * .7f).coerceIn(0f, .7f)
    fun weightName(w: Float) = when { w < weightFor(HOG + .3f) -> "Too light"; w < weightFor(TEE - HOUSE - .4f) -> "Guard"; w < weightFor(BACK + .6f) -> "Draw"; w < .78f -> "Tap"; else -> "Hit" }

    fun distance(st: CurlStone) = hypot(st.x, st.z - TEE)
    fun inHouse(st: CurlStone) = distance(st) <= HOUSE + R

    /** Who scores the end as the stones lie, and how many: (-1, 0) when nobody is in the house. */
    fun count(stones: List<CurlStone>): Pair<Int, Int> {
        val inside = stones.filter { inHouse(it) }.sortedBy { distance(it) }
        if (inside.isEmpty()) return -1 to 0
        val team = inside[0].team; val best = inside.firstOrNull { it.team != team }?.let { distance(it) } ?: Float.MAX_VALUE
        return team to inside.count { it.team == team && distance(it) < best }
    }

    /** After a throw has settled. Ends and matches roll on here. */
    fun settle(s: CurlingState, stones: List<CurlStone>): CurlingState {
        var n = s.copy(stones = stones, thrown = s.thrown + 1)
        if (!n.endDone) return n
        val (team, pts) = count(stones)
        val score = n.score.mapIndexed { i, v -> v + if (i == team) pts else 0 }
        val hammer = if (pts == 0) n.hammer else 1 - team
        val last = listOf(if (team == 0) pts else 0, if (team == 1) pts else 0)
        n = n.copy(score = score, end = n.end + 1, stones = emptyList(), thrown = 0, hammer = hammer, lastEnd = last)
        // A drawn match plays one more end.
        if (!n.endless && n.end > n.ends && score[0] == score[1]) n = n.copy(ends = n.ends + 1)
        return n
    }

    /** A new match for two, keeping the count of matches won. */
    fun nextMatch(s: CurlingState, seed: Int): CurlingState {
        val w = s.winner
        return new(s.level, seed, s.endless, s.two).copy(matches = s.matches.mapIndexed { i, v -> v + if (i == w) 1 else 0 }, hammer = if (w >= 0) w else 0)
    }
    fun stars(s: CurlingState) = if (s.score[1] == 0) 3 else if (s.score[0] - s.score[1] >= 2) 2 else 1
}

/** Stones on the move. Coordinates as in [Curling]. */
class CurlSim(start: List<CurlStone>) {
    class Body(val team: Int, var x: Float, var z: Float, var vx: Float = 0f, var vz: Float = 0f, var curl: Float = 0f, val thrown: Boolean = false) {
        var touched = false; var out = false; var px = x; var pz = z
        val moving get() = !out && (vx != 0f || vz != 0f)
    }
    val bodies = start.map { Body(it.team, it.x, it.z) }.toMutableList()
    var hits = 0; var hardest = 0f; var lastHitAt = -1f
    var time = 0f
    val outs = ArrayList<Body>()
    var stuck = false
    val moving get() = bodies.any { it.moving }
    val stone get() = bodies.lastOrNull { it.thrown }

    fun throwStone(team: Int, weight: Float, broom: Float, curl: Int) {
        val v = Curling.speed(weight); val a = atan2(broom, Curling.TEE)
        bodies += Body(team, 0f, 0f, sin(a) * v, cos(a) * v, curl.toFloat(), thrown = true)
    }

    /** Moves everything on by [dt] simulated seconds; [sweep] 0..1 is how hard the thrown stone is being swept. */
    fun step(dt: Float, sweep: Float = 0f) {
        time += dt
        for (b in bodies) {
            b.px = b.x; b.pz = b.z
            if (!b.moving) continue
            val sp = hypot(b.vx, b.vz); val ux = b.vx / sp; val uz = b.vz / sp
            val sw = if (b.thrown && !b.touched) sweep.coerceIn(0f, 1f) else 0f
            val dec = Curling.A * (1f - (1f - Curling.SWEPT) * sw)
            val lat = b.curl * Curling.CURL / (sp + .35f) * (1f - .5f * sw)
            val nvx = b.vx + (-ux * dec + uz * lat) * dt; val nvz = b.vz + (-uz * dec - ux * lat) * dt
            // Friction only slows: once it would turn the stone round, it has stopped.
            if (nvx * b.vx + nvz * b.vz <= 0f || hypot(nvx, nvz) < .004f) { b.vx = 0f; b.vz = 0f } else { b.vx = nvx; b.vz = nvz }
            b.x += b.vx * dt; b.z += b.vz * dt
            if (abs(b.x) > Curling.HALF - Curling.R * .2f || b.z > Curling.BACK + Curling.R) { b.out = true; b.vx = 0f; b.vz = 0f; outs += b }
        }
        // Stone on stone: equal weights, a little give.
        val live = bodies.filter { !it.out }
        for (i in live.indices) for (j in i + 1 until live.size) {
            val a = live[i]; val b = live[j]; val dx = b.x - a.x; val dz = b.z - a.z; val d = hypot(dx, dz)
            if (d >= 2 * Curling.R || d < 1e-5f) continue
            val nx = dx / d; val nz = dz / d; val push = (2 * Curling.R - d) / 2f
            a.x -= nx * push; a.z -= nz * push; b.x += nx * push; b.z += nz * push
            val rel = (a.vx - b.vx) * nx + (a.vz - b.vz) * nz
            if (rel <= 0f) continue
            val j0 = rel * (1f + .92f) / 2f
            a.vx -= j0 * nx; a.vz -= j0 * nz; b.vx += j0 * nx; b.vz += j0 * nz
            a.curl *= .3f; b.curl = a.curl * .5f; a.touched = true; b.touched = true
            hits++; hardest = max(hardest, rel); lastHitAt = time
        }
        if (time > 90f) { stuck = true; for (b in bodies) { b.vx = 0f; b.vz = 0f } }
    }

    /** Runs until everything has stopped. */
    fun run(dt: Float = 1f / 60f, sweep: Float = 0f) { while (moving) step(dt, sweep) }

    /** Stones still in play once everything has stopped. */
    fun result(): List<CurlStone> = bodies.filter { b -> !b.out && !(b.thrown && !b.touched && b.z < Curling.HOG) }.map { CurlStone(it.team, it.x, it.z) }
}

/** What the computer chooses: the broom, the weight and the turn, and how hard it will sweep. */
class CurlThrow(val broom: Float, val weight: Float, val curl: Int, val sweep: Float = 0f)

class CurlBot(val team: Int, val skill: Float, seed: Int) {
    private val rng = Random(seed)
    private fun gauss(): Float { var t = 0f; repeat(3) { t += rng.nextFloat() - .5f }; return t * 1.15f }

    /** How good the stones are for this side: points it would score, with the nearest stones weighed in. */
    fun value(stones: List<CurlStone>): Float {
        val (who, pts) = Curling.count(stones)
        var v = if (who == team) pts * 3f else if (who >= 0) -pts * 3f else 0f
        val mine = stones.filter { it.team == team }.minOfOrNull { Curling.distance(it) } ?: 9f
        val theirs = stones.filter { it.team != team }.minOfOrNull { Curling.distance(it) } ?: 9f
        v += (theirs - mine).coerceIn(-3f, 3f) * .4f
        // A stone in front of the house guards; worth a little early in the end.
        v += stones.count { it.team == team && it.z in (Curling.HOG + .5f)..(Curling.TEE - Curling.HOUSE - .3f) && abs(it.x) < 1f } * .3f
        return v
    }

    /** Tries many throws on a copy of the sheet and keeps the best; then spoils it a little, less when stronger. */
    fun plan(s: CurlingState): CurlThrow {
        var best: CurlThrow? = null; var bestV = -1e9f
        val weights = listOf(.40f, .44f, .46f, .48f, .50f, .52f, .55f, .62f, .74f, .85f, .98f)
        for (curl in listOf(-1, 1)) for (bi in -12..12) for (w in weights) {
            val broom = bi * .12f
            val sim = CurlSim(s.stones); sim.throwStone(team, w, broom, curl); sim.run(1f / 30f)
            val v = value(sim.result())
            if (v > bestV) { bestV = v; best = CurlThrow(broom, w, curl) }
        }
        val b = best ?: CurlThrow(0f, Curling.weightFor(Curling.TEE), 1)
        val k = (1f - skill).coerceIn(0f, 1f)
        return CurlThrow(b.broom + gauss() * (.06f + .45f * k), (b.weight + gauss() * (.010f + .07f * k)).coerceIn(.2f, 1.05f), b.curl)
    }
}
