package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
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

/**
 * Drift Racer: a little car seen from above on a twisting loop of track made from a seed. Engine power is automatic;
 * the player steers with the left and right halves of the screen. Hold a turn at speed and the back steps out into a
 * drift: the car slides, smokes and lays tyre marks, and the drift score builds until the slide ends cleanly. Lengths
 * are in metres, angles in radians, y grows down.
 * A level is a race of a few laps against three computer cars; finishing at all clears it, the place sets the
 * stars. Endless is a time attack: every quarter lap and every good drift buys time, a new track every three laps,
 * until the clock runs out.
 */
@Serializable data class DriftCar(val x: Float, val y: Float, val heading: Float, val vx: Float = 0f, val vy: Float = 0f, val prog: Float = 0f, val idx: Int = 0, val lane: Float = 0f, val skill: Float = 1f, val tint: Int = 0)
@Serializable data class DriftState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val track: Int = 1, val laps: Int = 3,
    val me: DriftCar = DriftCar(0f, 0f, 0f), val others: List<DriftCar> = emptyList(),
    val count: Float = 2.4f, val time: Float = 0f, val clock: Float = 0f, val score: Int = 0, val pending: Float = 0f, val drifting: Boolean = false, val driftFor: Float = 0f, val steerFor: Float = 0f,
    val best: Int = 0, val checkpoint: Int = 0, val lapsDone: Int = 0, val walls: Int = 0, val switching: Float = 0f
) { val isUsable get() = level >= 1 && laps >= 1 && me.x.isFinite() && me.y.isFinite() && (endless && clock > 0f || !endless) }

enum class DriftEvent { GO, COUNT, DRIFT_START, DRIFT_END, DRIFT_LOST, WALL, BUMP, LAP, CHECKPOINT, PASS, FINISH, OVER, TRACK }
class DriftHappening(val event: DriftEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

/** A closed loop of track: centre points every [STEP] metres, with the direction at each. */
class DriftTrack(val xs: FloatArray, val ys: FloatArray) {
    val n = xs.size
    val dir = FloatArray(n) { i -> val j = (i + 1) % n; val k = (i - 1 + n) % n; atan2(ys[j] - ys[k], xs[j] - xs[k]) }
    /** How sharply the track turns at each point, as radians per metre over the next few metres (signed: + turns clockwise on screen). */
    val bend = FloatArray(n) { i -> var a = dir[(i + 4) % n] - dir[i]; while (a > PI) a -= 2 * PI.toFloat(); while (a < -PI) a += 2 * PI.toFloat(); a / (4 * Drift.STEP) }
    val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
    fun wrap(i: Int) = ((i % n) + n) % n
    /** The nearest centre point to (x, y), looking near [hint] first. */
    fun nearest(x: Float, y: Float, hint: Int, window: Int = 30): Int {
        var best = hint; var bd = Float.MAX_VALUE
        for (o in -window..window) { val i = wrap(hint + o); val d = (xs[i] - x) * (xs[i] - x) + (ys[i] - y) * (ys[i] - y); if (d < bd) { bd = d; best = i } }
        return best
    }
    /** Signed distance of (x, y) from the centre line at point [i]: + to the right of travel. */
    fun side(i: Int, x: Float, y: Float) = -(x - xs[i]) * sin(dir[i]) + (y - ys[i]) * cos(dir[i])
}

object Drift {
    const val STEP = 2f; const val HALF = 5.6f; const val WALL = 3.6f; const val TOP = 27f; const val CAR_R = 1.25f
    val NAMES = listOf("Blaze", "Comet", "Pepper")
    private val made = HashMap<Int, DriftTrack>()
    fun track(seed: Int): DriftTrack = made.getOrPut(seed) { build(seed) }
    fun hard(level: Int, endless: Boolean) = if (endless) 0f else (level - 1).toFloat()
    fun laps(level: Int) = if (level <= 3) 2 else 3
    fun stars(place: Int) = if (place == 1) 3 else if (place == 2) 2 else 1

    /** A twisting loop: points round a ring pushed in and out at random, smoothed into a curve, rejected if it pinches or turns too tight. */
    private fun build(seed: Int): DriftTrack {
        for (attempt in 0 until 200) {
            val r = Random(seed * 7919 + attempt * 31 + 5); val k = 9 + r.nextInt(5); val big = 60f + r.nextFloat() * 25f
            val cx = FloatArray(k); val cy = FloatArray(k)
            for (i in 0 until k) { val a = 2 * PI.toFloat() * i / k + (r.nextFloat() - .5f) * (2 * PI.toFloat() / k) * .6f; val rad = big * (.55f + r.nextFloat() * .55f); cx[i] = cos(a) * rad * 1.15f; cy[i] = sin(a) * rad }
            // Catmull-Rom through the points, then even spacing.
            val dx = ArrayList<Float>(); val dy = ArrayList<Float>()
            for (i in 0 until k) { val p0 = (i - 1 + k) % k; val p1 = i; val p2 = (i + 1) % k; val p3 = (i + 2) % k
                for (sIdx in 0 until 40) { val t = sIdx / 40f; val t2 = t * t; val t3 = t2 * t
                    fun cr(a: Float, b: Float, c: Float, d: Float) = .5f * (2 * b + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3)
                    dx += cr(cx[p0], cx[p1], cx[p2], cx[p3]); dy += cr(cy[p0], cy[p1], cy[p2], cy[p3]) } }
            val ox = ArrayList<Float>(); val oy = ArrayList<Float>(); var carry = 0f; ox += dx[0]; oy += dy[0]
            for (i in 1..dx.size) { val ax = dx[i - 1]; val ay = dy[i - 1]; val bx = dx[i % dx.size]; val by = dy[i % dx.size]; var seg = hypot(bx - ax, by - ay); var at = 0f
                while (carry + seg >= STEP) { val need = STEP - carry; at += need; seg -= need; carry = 0f; val f = at / hypot(bx - ax, by - ay); ox += ax + (bx - ax) * f; oy += ay + (by - ay) * f }
                carry += seg }
            if (hypot(ox.last() - ox[0], oy.last() - oy[0]) < STEP * .5f) { ox.removeAt(ox.size - 1); oy.removeAt(oy.size - 1) }
            val t = DriftTrack(ox.toFloatArray(), oy.toFloatArray())
            if (t.n < 120) continue
            if (t.bend.any { abs(it) > 1f / 13f }) continue
            var pinched = false
            loop@ for (i in 0 until t.n step 2) for (j in i + 1 until t.n step 2) { val gap = min(j - i, t.n - (j - i)); if (gap < 22) continue
                if (hypot(t.xs[i] - t.xs[j], t.ys[i] - t.ys[j]) < 2 * (HALF + WALL) + 4f) { pinched = true; break@loop } }
            if (!pinched) return t
        }
        // Never reached in practice: a plain oval.
        val m = 180; return DriftTrack(FloatArray(m) { cos(2 * PI.toFloat() * it / m) * 70f }, FloatArray(m) { sin(2 * PI.toFloat() * it / m) * 45f })
    }

    /** A car on the starting grid: [row] places back from the line, on the [lane] side. */
    fun grid(t: DriftTrack, row: Int, lane: Float, skill: Float, tint: Int): DriftCar {
        val i = t.wrap(-3 - row * 4); val h = t.dir[i]; val x = t.xs[i] - sin(h) * lane; val y = t.ys[i] + cos(h) * lane
        return DriftCar(x, y, h, 0f, 0f, (i - t.n).toFloat(), i, lane, skill, tint)
    }

    fun new(level: Int, endless: Boolean, seed: Int): DriftState {
        val trackSeed = if (endless) seed else level * 977 + 11; val t = track(trackSeed); val d = hard(level, endless)
        val me = grid(t, if (endless) 0 else 1, 2.2f, 1f, 0)
        val others = if (endless) emptyList() else listOf(
            grid(t, 0, -2.2f, .8f + min(.2f, d * .022f), 1), grid(t, 0, 2.2f, .76f + min(.2f, d * .02f), 2), grid(t, 1, -2.2f, .72f + min(.2f, d * .018f), 3))
        return DriftState(level, endless, seed, trackSeed, if (endless) 3 else laps(level), me, others, clock = if (endless) 40f else 0f)
    }
}

class DriftRun(start: DriftState) {
    var state = start; private set
    var before = start; private set
    var track = Drift.track(start.track); private set
    /** -1 left, 0 straight, 1 right. */
    var steer = 0
    val events = ArrayList<DriftHappening>()
    var done = false; private set
    var over = false; private set
    /** Where the player finished, once done. */
    var place = 0; private set
    val n get() = track.n
    val myPlace get() = 1 + state.others.count { it.prog > state.me.prog }
    /** How far the car's nose points away from where it is going, for smoke and tyre marks. */
    val slip get() = state.me.let { c -> val sp = hypot(c.vx, c.vy); if (sp < 3f) 0f else { var a = atan2(c.vy, c.vx) - c.heading; while (a > PI) a -= 2 * PI.toFloat(); while (a < -PI) a += 2 * PI.toFloat(); a } }

    fun step(dt: Float) {
        if (done || over) return
        before = state; var s = state.copy(time = state.time + dt)
        if (s.switching > 0f) { val sw = s.switching - dt; state = s.copy(switching = max(0f, sw)); return }
        if (s.count > 0f) { val c = s.count - dt; if ((c / .8f).toInt() != (s.count / .8f).toInt() && c > 0f) events += DriftHappening(DriftEvent.COUNT, count = (c / .8f).toInt() + 1); if (c <= 0f) events += DriftHappening(DriftEvent.GO); state = s.copy(count = max(0f, c)); return }
        if (s.endless) { val c = s.clock - dt; if (c <= 0f) { val banked = s.score + s.pending.toInt(); over = true; state = s.copy(clock = 0f, score = banked, pending = 0f); events += DriftHappening(DriftEvent.OVER, count = banked); return }; s = s.copy(clock = c) }
        s = drive(s, dt)
        s = s.copy(others = s.others.map { ai(it, s, dt) })
        s = bumps(s)
        s = laps(s)
        state = s
    }

    private fun drive(s0: DriftState, dt: Float): DriftState {
        var s = s0; val c = s.me
        val fx = cos(c.heading); val fy = sin(c.heading); val vf = c.vx * fx + c.vy * fy; val vr = -c.vx * fy + c.vy * fx
        val idx = track.nearest(c.x, c.y, c.idx); val off = abs(track.side(idx, c.x, c.y))
        val grass = off > Drift.HALF
        val steerFor = if (steer != 0) s.steerFor + dt else 0f
        // Holding a turn at speed breaks the back loose; letting go, it grips again once the slide has settled.
        var drifting = s.drifting
        val slipNow = if (hypot(c.vx, c.vy) < 3f) 0f else abs(atan2(vr, max(.1f, vf)))
        if (!drifting && steer != 0 && steerFor > .18f && vf > 15f && !grass) { drifting = true; events += DriftHappening(DriftEvent.DRIFT_START, c.x, c.y) }
        if (drifting && (steer == 0 && slipNow < .14f || vf < 7f)) { drifting = false
            val got = s.pending.toInt(); if (got > 0) { s = s.copy(score = s.score + got, best = max(s.best, got), clock = if (s.endless) s.clock + min(4f, got / 900f) * max(.25f, 1f - s.time / 300f) else s.clock); events += DriftHappening(DriftEvent.DRIFT_END, c.x, c.y, got) }; s = s.copy(pending = 0f) }
        val top = if (grass) 11f else Drift.TOP
        // Speed along the way the car is moving: the engine pulls it up to top speed, a slide scrubs some off.
        var sp = hypot(c.vx, c.vy)
        sp += (if (sp < top) 15f * (1f - sp / top) else -(sp - top) * 2.5f) * dt
        if (drifting) sp -= sp * .1f * dt else if (steer != 0) sp -= sp * .04f * dt
        // Gripping, the tyres can only turn the car so hard at speed and it runs wide; drifting, the nose swings round freely.
        // Even at a crawl the wheel still turns the car a little, so it can always point itself back up the road.
        val grippy = min(2.3f, 17f / max(1f, vf))
        val onWall = abs(track.side(idx, c.x, c.y)) > Drift.HALF + Drift.WALL - Drift.CAR_R - .15f
        var yaw = steer * (if (drifting) 2.1f else grippy) * max(.35f, min(1f, sp / 9f)) * (if (grass) .8f else 1f) * (if (onWall) .4f else 1f)
        // Against the tyre wall the car is turned gently back along the road, so it can never sit stuck facing the wall.
        if (onWall) {
            var back = track.dir[idx] - c.heading; while (back > PI) back -= 2 * PI.toFloat(); while (back < -PI) back += 2 * PI.toFloat()
            yaw += back.coerceIn(-1f, 1f) * 4f }
        val heading = c.heading + yaw * dt
        // The way the car moves swings round toward the way it points: fast with grip, slowly in a drift, which is the slide.
        val grip = if (drifting) 3.2f else if (grass) 5f else 10f
        var mv = if (sp < .5f) heading else atan2(c.vy, c.vx)
        var gap = heading - mv; while (gap > PI) gap -= 2 * PI.toFloat(); while (gap < -PI) gap += 2 * PI.toFloat()
        // A car rolling backwards after a knock just slows and is pulled forward again rather than turning round.
        if (abs(gap) > 2.2f) { sp *= exp(-4f * dt); if (sp < 1.5f) { mv = heading; gap = 0f } }
        else mv += gap * (1f - exp(-grip * dt))
        var vx = cos(mv) * sp; var vy = sin(mv) * sp
        var x = c.x + vx * dt; var y = c.y + vy * dt
        // The tyre wall.
        val i2 = track.nearest(x, y, idx); val sd = track.side(i2, x, y); var walls = s.walls
        if (abs(sd) > Drift.HALF + Drift.WALL - Drift.CAR_R) {
            val nx = -sin(track.dir[i2]) * (if (sd > 0) 1f else -1f); val ny = cos(track.dir[i2]) * (if (sd > 0) 1f else -1f); val push = abs(sd) - (Drift.HALF + Drift.WALL - Drift.CAR_R)
            x -= nx * push; y -= ny * push; val vn = vx * nx + vy * ny; if (vn > 0f) { vx -= vn * nx * 1.4f; vy -= vn * ny * 1.4f; if (vn > 3f) { vx *= .7f; vy *= .7f } }
            if (vn > 4f) { walls++; events += DriftHappening(DriftEvent.WALL, x, y, vn.toInt()); if (drifting && s.pending > 0f) { events += DriftHappening(DriftEvent.DRIFT_LOST, x, y, s.pending.toInt()); s = s.copy(pending = 0f) }; drifting = false }
        }
        var pending = s.pending; var driftFor = if (drifting) s.driftFor + dt else 0f
        if (drifting) { val sp = hypot(vx, vy); pending += (slipNow.coerceAtMost(1f) * sp * 9f) * (1f + min(3f, driftFor * .6f)) * dt }
        var d = (i2 - c.idx).toFloat(); if (d > n / 2) d -= n; if (d < -n / 2) d += n
        return s.copy(me = c.copy(x = x, y = y, heading = heading, vx = vx, vy = vy, idx = i2, prog = c.prog + d), drifting = drifting, pending = pending, driftFor = driftFor, steerFor = steerFor, walls = walls)
    }

    /** A computer car: follows its line round the track, slowing for bends, never drifting wide. */
    private fun ai(c: DriftCar, s: DriftState, dt: Float): DriftCar {
        val sp = hypot(c.vx, c.vy); val look = track.wrap(c.idx + 4 + (sp * .25f).toInt())
        var worst = 0f; for (o in 0..14) worst = max(worst, abs(track.bend[track.wrap(c.idx + o)]))
        // Gentle catch-up so the race stays close: a little quicker when behind the player, a little slower when far ahead.
        val gap = (s.me.prog - c.prog) / n; val band = 1f + (gap * .35f).coerceIn(-.08f, .06f)
        val want = min(Drift.TOP * c.skill, sqrt(14f * c.skill / max(worst, .004f))) * band
        val lane = c.lane * (1f - min(1f, worst * 25f) * .5f)
        val tx = track.xs[look] - sin(track.dir[look]) * lane; val ty = track.ys[look] + cos(track.dir[look]) * lane
        var turn = atan2(ty - c.y, tx - c.x) - c.heading; while (turn > PI) turn -= 2 * PI.toFloat(); while (turn < -PI) turn += 2 * PI.toFloat()
        val heading = c.heading + turn.coerceIn(-3f * dt, 3f * dt)
        val nsp = sp + (want - sp).coerceIn(-14f * dt, 9f * dt)
        val vx = cos(heading) * nsp; val vy = sin(heading) * nsp; val x = c.x + vx * dt; val y = c.y + vy * dt
        val i2 = track.nearest(x, y, c.idx); var d = (i2 - c.idx).toFloat(); if (d > n / 2) d -= n; if (d < -n / 2) d += n
        return c.copy(x = x, y = y, heading = heading, vx = vx, vy = vy, idx = i2, prog = c.prog + d)
    }

    private fun bumps(s: DriftState): DriftState {
        val all = (listOf(s.me) + s.others).toMutableList(); var hit = false
        for (i in all.indices) for (j in i + 1 until all.size) { val a = all[i]; val b = all[j]; val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d >= Drift.CAR_R * 2 || d < 1e-4f) continue
            val nx = dx / d; val ny = dy / d; val push = (Drift.CAR_R * 2 - d) / 2; val vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
            var ax = a.vx; var ay = a.vy; var bx = b.vx; var by = b.vy; if (vn < 0f) { ax += vn * nx * .8f; ay += vn * ny * .8f; bx -= vn * nx * .8f; by -= vn * ny * .8f }
            all[i] = a.copy(x = a.x - nx * push, y = a.y - ny * push, vx = ax, vy = ay); all[j] = b.copy(x = b.x + nx * push, y = b.y + ny * push, vx = bx, vy = by)
            if (i == 0 && vn < -3f) hit = true }
        if (hit) events += DriftHappening(DriftEvent.BUMP, all[0].x, all[0].y)
        return s.copy(me = all[0], others = all.drop(1))
    }

    private fun laps(s0: DriftState): DriftState {
        var s = s0; val p = s.me.prog
        val placeBefore = 1 + before.others.count { it.prog > before.me.prog }; val placeNow = myPlace
        if (!s.endless && placeNow < placeBefore) events += DriftHappening(DriftEvent.PASS, count = placeNow)
        val quarter = (p / (n / 4f)).toInt()
        if (quarter > s.checkpoint && p > 0f) {
            s = s.copy(checkpoint = quarter)
            if (s.endless) { s = s.copy(clock = s.clock + 5.5f * max(.3f, 1f - s.time / 300f), score = s.score + 250); events += DriftHappening(DriftEvent.CHECKPOINT, count = quarter) }
            if (quarter % 4 == 0) { val lap = quarter / 4; s = s.copy(lapsDone = lap)
                if (!s.endless && lap >= s.laps) { val banked = s.score + s.pending.toInt(); place = 1 + s.others.count { it.prog > p }; done = true; s = s.copy(score = banked, pending = 0f); events += DriftHappening(DriftEvent.FINISH, count = place); return s }
                events += DriftHappening(DriftEvent.LAP, count = lap)
                if (s.endless && lap % s.laps == 0) { val next = s.track * 31 + 7; track = Drift.track(next); val me = Drift.grid(track, 0, 0f, 1f, 0)
                    s = s.copy(track = next, me = me, checkpoint = 0, switching = 1.4f, drifting = false, score = s.score + s.pending.toInt(), pending = 0f); events += DriftHappening(DriftEvent.TRACK, count = lap / s.laps + 1) } }
        }
        return s
    }

    fun toState() = state
}
