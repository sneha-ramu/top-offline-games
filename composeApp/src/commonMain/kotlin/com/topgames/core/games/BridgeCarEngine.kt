package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Bridge Builder: a little car waits on one side of a gap, the flag stands on the other. Draw one line; when the finger
 * lifts, the line becomes a solid beam that falls with gravity and settles on whatever it meets. Then the car drives
 * off by itself. Reach the flag to win; fall, flip over or get stuck and draw again. A shorter beam earns more stars.
 * Field [BridgeCar.W] by [BridgeCar.H], y grows downward. Every level has a beam known to carry the car, checked by
 * driving it in the tests and in the level maker.
 */
@Serializable data class BridgeCarState(val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val crossed: Int = 0, val tries: Int = 0) {
    val isUsable get() = level >= 1 && crossed >= 0 && tries >= 0
}

/** A piece of land: its top edge from left to right, solid all the way down. */
@Serializable data class BridgeLand(val top: List<Pair<Float, Float>>) {
    val poly: List<Pair<Float, Float>> get() = top + listOf(top.last().first to BridgeCar.H + 4f, top.first().first to BridgeCar.H + 4f)
}

@Serializable data class BridgeLevel(val lands: List<BridgeLand>, val carX: Float, val flagX: Float, val known: List<Pair<Float, Float>>, val name: String = "") {
    fun groundAt(x: Float): Float = lands.firstOrNull { x >= it.top.first().first && x <= it.top.last().first }?.let { l -> val seg = l.top.zipWithNext().first { x >= it.first.first && x <= it.second.first }; val k = (x - seg.first.first) / (seg.second.first - seg.first.first).coerceAtLeast(1e-4f); seg.first.second + (seg.second.second - seg.first.second) * k } ?: (BridgeCar.H + 4f)
}

enum class BridgeEvent { DRAWN, LAND, GO, BUMP, WIN, FALL, FLIP, STUCK }
class BridgeHappening(val event: BridgeEvent, val x: Float = 0f, val y: Float = 0f)

object BridgeCar {
    const val W = 12f; const val H = 13f; const val LINE = .11f; const val WHEEL = .36f; const val HZ = 120; const val G = 16f; const val SPEED = 2.6f

    fun ink(lv: BridgeLevel) = max(5f, BridgeCar.length(lv.known) * 1.7f + 1.2f)
    fun length(p: List<Pair<Float, Float>>) = p.zipWithNext().sumOf { (a, b) -> hypot(b.first - a.first, b.second - a.second).toDouble() }.toFloat()
    fun stars(used: Float, lv: BridgeLevel): Int { val k = length(lv.known); return if (used <= k * 1.25f + .5f) 3 else if (used <= k * 1.6f + 1f) 2 else 1 }
    fun new(level: Int, endless: Boolean, seed: Int) = BridgeCarState(level, endless, if (endless) seed else level * 613 + 9)

    private fun flat(x0: Float, x1: Float, y: Float) = BridgeLand(listOf(x0 to y, x1 to y))
    private fun span(gl: Float, yl: Float, gr: Float, yr: Float) = listOf((gl - .5f) to (yl - LINE - .04f), (gr + .5f) to (yr - LINE - .04f))

    /** Hand-made gaps, each with a beam known to carry the car. */
    val made: List<BridgeLevel> = listOf(
        BridgeLevel(listOf(flat(-1f, 4.8f, 8.6f), flat(6.6f, 13f, 8.6f)), 1.6f, 10.2f, span(4.8f, 8.6f, 6.6f, 8.6f), "A little gap"),
        BridgeLevel(listOf(flat(-1f, 4.4f, 8.6f), flat(7.0f, 13f, 8.6f)), 1.6f, 10.2f, span(4.4f, 8.6f, 7.0f, 8.6f), "Wider"),
        BridgeLevel(listOf(flat(-1f, 4.6f, 8.8f), flat(7.0f, 13f, 8.0f)), 1.6f, 10.2f, span(4.6f, 8.8f, 7.0f, 8.0f), "Up a step"),
        BridgeLevel(listOf(flat(-1f, 4.4f, 7.6f), flat(7.0f, 13f, 8.8f)), 1.6f, 10.2f, span(4.4f, 7.6f, 7.0f, 8.8f), "Down a step"),
        BridgeLevel(listOf(flat(-1f, 4.0f, 8.6f), flat(4.0f + 1.0f + 2.6f, 13f, 8.6f), BridgeLand(listOf(5.4f to 9.2f, 6.2f to 9.2f))), 1.4f, 10.2f, span(4.0f, 8.6f, 7.6f, 8.6f), "Over the rock"),
        BridgeLevel(listOf(flat(-1f, 3.6f, 8.4f), flat(5.2f, 6.8f, 8.4f), flat(8.4f, 13f, 8.4f)), 1.4f, 10.2f, span(3.6f, 8.4f, 8.4f, 8.4f), "Two gaps"),
        BridgeLevel(listOf(BridgeLand(listOf(-1f to 7.0f, 3.2f to 7.0f, 4.2f to 7.4f)), flat(7.4f, 13f, 9.0f)), 1.4f, 10.2f, span(4.2f, 7.4f, 7.4f, 9.0f), "Down the hill"),
        BridgeLevel(listOf(flat(-1f, 4.2f, 9.0f), BridgeLand(listOf(7.4f to 8.2f, 8.4f to 7.8f, 13f to 7.8f))), 1.4f, 10.2f, span(4.2f, 9.0f, 7.4f, 8.2f), "Climb out")
    )

    fun level(s: BridgeCarState): BridgeLevel { val n = if (s.endless) s.crossed + made.size + 1 else s.level; if (!s.endless && n <= made.size) return made[n - 1]
        val base = (if (s.endless) s.seed * 97 else 0) + n * 5153
        for (v in 0 until 10) { val lv = generate(n, base + v * 29); if (sure(lv)) return lv }
        return made[(n - 1) % made.size]
    }

    fun sure(lv: BridgeLevel): Boolean { val r = BridgeRun(lv); r.drawKnown(); var k = 0; while (!r.over && k++ < HZ * 30) r.step(1f / HZ); return r.won }

    private fun generate(n: Int, seed: Int): BridgeLevel {
        val r = Random(seed); val gap = (1.8f + min(2.6f, n * .06f) + r.nextFloat() * 1.0f).coerceAtMost(4.6f); val gl = 3.6f + r.nextFloat() * (6.4f - gap - 1f).coerceAtLeast(.2f); val gr = gl + gap
        val yl = 7.6f + r.nextFloat() * 1.4f; val dy = (r.nextFloat() - .45f) * min(2.0f, .6f + n * .04f); val yr = (yl - dy).coerceIn(7.0f, 9.4f)
        val lands = arrayListOf(flat(-1f, gl, yl), flat(gr, 13f, yr))
        if (gap > 3.2f && r.nextFloat() < .4f) { val mid = (gl + gr) / 2; lands += BridgeLand(listOf((mid - .5f) to (min(yl, yr) + .8f + r.nextFloat() * .8f), (mid + .5f) to (min(yl, yr) + .8f + r.nextFloat() * .8f))) }
        return BridgeLevel(lands, 1.4f, 10.2f, span(gl, yl, gr, yr), listOf("Canyon", "Riverside", "Meadow gap", "Old quarry", "Valley", "Gorge")[r.nextInt(6)])
    }

    /** The nearest way out of a piece of land for a circle: (normal x, normal y, depth) or null when clear. */
    fun push(poly: List<Pair<Float, Float>>, px: Float, py: Float, r: Float): Triple<Float, Float, Float>? {
        var best = Float.MAX_VALUE; var bx = 0f; var by = 0f; var inside = false; var j = poly.size - 1
        for (i in poly.indices) { val (ax, ay) = poly[j]; val (cx, cy) = poly[i]
            if ((cy > py) != (ay > py) && px < (ax - cx) * (py - cy) / (ay - cy) + cx) inside = !inside
            val ex = cx - ax; val ey = cy - ay; val l = ex * ex + ey * ey; val t = if (l < 1e-8f) 0f else (((px - ax) * ex + (py - ay) * ey) / l).coerceIn(0f, 1f); val qx = ax + ex * t; val qy = ay + ey * t; val d = hypot(px - qx, py - qy)
            if (d < best) { best = d; bx = qx; by = qy }; j = i }
        if (!inside && best >= r) return null
        val d = best.coerceAtLeast(1e-5f); return if (inside) Triple((bx - px) / d, (by - py) / d, best + r) else Triple((px - bx) / d, (py - by) / d, r - best)
    }
}

class BridgeRun(val level: BridgeLevel) {
    val ink = ArrayList<Pair<Float, Float>>()
    var length = 0f; private set
    val inkMax = BridgeCar.ink(level)
    val inkLeft get() = max(0f, inkMax - length)
    var drawn = false; private set
    // The beam: points around its centre, its place and turn, and those of the step before (for smooth pictures).
    var local: List<Pair<Float, Float>> = emptyList(); private set
    var bx = 0f; private set
    var by = 0f; private set
    var angle = 0f; private set
    var pbx = 0f; private set
    var pby = 0f; private set
    var pangle = 0f; private set
    private var vx = 0f; private var vy = 0f; private var w = 0f; private var mass = 1f; private var inertia = 1f; private var still = 0f
    var resting = false; private set
    // The car: rear wheel, front wheel, rear top, front top.
    val cx = FloatArray(4); val cy = FloatArray(4); val ox = FloatArray(4); val oy = FloatArray(4); val lx = FloatArray(4); val ly = FloatArray(4)
    private val rest = FloatArray(16)
    var driving = false; private set
    var roll = 0f; private set
    var clock = 0f; private set
    var over = false; private set
    var won = false; private set
    var fail: BridgeEvent? = null; private set
    val events = ArrayList<BridgeHappening>()
    private var since = 0f; private var bestX = 0f; private var stuck = 0f; private var upside = 0f; private var bumpClock = 0f; private var grounded = 0

    init {
        val gx = level.carX; val g = level.groundAt(gx)
        val pts = listOf(-.62f to -BridgeCar.WHEEL, .62f to -BridgeCar.WHEEL, -.55f to -BridgeCar.WHEEL - .62f, .55f to -BridgeCar.WHEEL - .62f)
        for (i in 0 until 4) { cx[i] = gx + pts[i].first; cy[i] = g + pts[i].second - .01f; ox[i] = cx[i]; oy[i] = cy[i]; lx[i] = cx[i]; ly[i] = cy[i] }
        var k = 0; for (i in 0 until 4) for (j in i + 1 until 4) { rest[k++] = hypot(cx[i] - cx[j], cy[i] - cy[j]) }
    }

    fun blocked(x: Float, y: Float, m: Float = BridgeCar.LINE): Boolean = x < m || x > BridgeCar.W - m || y < m || y > BridgeCar.H - m || level.lands.any { BridgeCar.push(it.poly, x, y, m) != null } || (0 until 4).any { hypot(x - cx[it], y - cy[it]) < .55f + m }

    /** A point drawn into the ground is lifted onto its surface, so a bridge can start right at the edge. */
    private fun lifted(x0: Float, y0: Float): Pair<Float, Float> { var x = x0.coerceIn(BridgeCar.LINE + .01f, BridgeCar.W - BridgeCar.LINE - .01f); var y = y0.coerceIn(BridgeCar.LINE + .01f, BridgeCar.H - BridgeCar.LINE - .01f)
        // A point drawn in the ground goes straight up onto its surface (never out of a cliff face into the gap).
        fun inLand(yy: Float) = level.lands.any { BridgeCar.push(it.poly, x, yy, BridgeCar.LINE + .02f) != null }
        var up = y; var k = 0; while (inLand(up) && k++ < 50) up -= .04f; if (!inLand(up)) return x to up
        repeat(3) { for (land in level.lands) { val (nx, ny, d) = BridgeCar.push(land.poly, x, y, BridgeCar.LINE + .02f) ?: continue; x += nx * d; y += ny * d } }; return x to y }

    fun draw(x0: Float, y0: Float): Boolean {
        if (drawn || inkLeft <= 0f) return false
        val (x, y) = lifted(x0, y0)
        if (ink.isEmpty()) { if (blocked(x, y)) return false; ink += x to y; return true }
        val (px, py) = ink.last(); val d = hypot(x - px, y - py); if (d < .14f) return false
        val steps = (d / .08f).toInt().coerceAtLeast(1); for (i in 1..steps) { val k = i / steps.toFloat(); if (blocked(px + (x - px) * k, py + (y - py) * k)) return false }
        val use = min(d, inkLeft); val k = use / d; ink += (px + (x - px) * k) to (py + (y - py) * k); length += use; return true
    }

    fun finish(): Boolean {
        if (drawn) return false
        if (ink.size < 2) { if (ink.size == 1) ink += (ink[0].first + .02f) to ink[0].second else return false }
        val pts = ArrayList<Pair<Float, Float>>(); pts += ink[0]; var carry = 0f
        for ((a, b) in ink.zipWithNext()) { val d = hypot(b.first - a.first, b.second - a.second); var t = .16f - carry; while (t <= d) { pts += (a.first + (b.first - a.first) * t / d) to (a.second + (b.second - a.second) * t / d); t += .16f }; carry = d - (t - .16f) }
        if (pts.last() != ink.last()) pts += ink.last()
        bx = pts.sumOf { it.first.toDouble() }.toFloat() / pts.size; by = pts.sumOf { it.second.toDouble() }.toFloat() / pts.size
        local = pts.map { (it.first - bx) to (it.second - by) }; mass = pts.size.toFloat(); inertia = local.sumOf { (it.first * it.first + it.second * it.second).toDouble() }.toFloat() + mass * .05f
        pbx = bx; pby = by; drawn = true; events += BridgeHappening(BridgeEvent.DRAWN, bx, by); return true
    }

    fun drawKnown() { for (p in level.known) { if (ink.isEmpty()) ink += p else { val l = ink.last(); length += hypot(p.first - l.first, p.second - l.second); ink += p } }; finish() }

    fun world(i: Int, a: Float = angle, x: Float = bx, y: Float = by): Pair<Float, Float> { val (px, py) = local[i]; val c = cos(a); val s = sin(a); return (x + px * c - py * s) to (y + px * s + py * c) }

    fun step(dt: Float) {
        pbx = bx; pby = by; pangle = angle; for (i in 0 until 4) { lx[i] = cx[i]; ly[i] = cy[i] }
        if (!drawn || over) return
        clock += dt; bumpClock -= dt
        if (!resting) for (k in 0 until 2) beam(dt / 2)
        if (!driving && (resting || clock > 3f)) { driving = true; since = 0f; bestX = cx[0]; events += BridgeHappening(BridgeEvent.GO, cx[0], cy[0]) }
        repeat(2) { car(dt / 2) }
        if (!driving) return
        since += dt
        val mx = (cx[0] + cx[1]) / 2; val my = (cy[0] + cy[1]) / 2
        if (mx >= level.flagX) { over = true; won = true; events += BridgeHappening(BridgeEvent.WIN, mx, my); return }
        if (my > BridgeCar.H + 1f) { end(BridgeEvent.FALL, mx, my); return }
        val upx = (cx[2] + cx[3]) / 2 - mx; val upy = (cy[2] + cy[3]) / 2 - my
        if (upy > -.05f) upside += dt else upside = 0f; if (upside > .8f) { end(BridgeEvent.FLIP, mx, my); return }
        if (mx > bestX + .08f) { bestX = mx; stuck = 0f } else stuck += dt
        if (stuck > 3.2f) end(BridgeEvent.STUCK, mx, my)
    }

    private fun end(e: BridgeEvent, x: Float, y: Float) { over = true; fail = e; events += BridgeHappening(e, x, y) }

    /** The falling beam: gravity, then pushes from every piece of land it touches, with friction, until it settles. */
    private fun beam(dt: Float) {
        vy += BridgeCar.G * dt; vx *= .999f; w *= .995f
        repeat(6) { var deepest = 0f; var nxD = 0f; var nyD = 0f
            for (i in local.indices) { val (px, py) = world(i); val rx = px - bx; val ry = py - by
                for (land in level.lands) { val (nx, ny, depth) = BridgeCar.push(land.poly, px, py, BridgeCar.LINE) ?: continue
                    if (depth > deepest) { deepest = depth; nxD = nx; nyD = ny }
                    val pvx = vx - w * ry; val pvy = vy + w * rx; val vn = pvx * nx + pvy * ny
                    if (vn < 0f) { val rn = rx * ny - ry * nx; val j = -(1.1f) * vn / (1f / mass + rn * rn / inertia); vx += j * nx / mass; vy += j * ny / mass; w += rn * j / inertia
                        val tx = -ny; val ty = nx; val vt = (vx - w * ry) * tx + (vy + w * rx) * ty; val rt = rx * ty - ry * tx; var jt = -vt / (1f / mass + rt * rt / inertia); val lim = .8f * j; jt = jt.coerceIn(-lim, lim); vx += jt * tx / mass; vy += jt * ty / mass; w += rt * jt / inertia } } }
            if (deepest > .002f) { bx += nxD * deepest * .6f; by += nyD * deepest * .6f } }
        bx += vx * dt; by += vy * dt; angle += w * dt
        val moving = abs(vx) + abs(vy) + abs(w) * 2f
        if (moving < .25f && clock > .35f) { still += dt; if (still > .3f) { resting = true; vx = 0f; vy = 0f; w = 0f; events += BridgeHappening(BridgeEvent.LAND, bx, by) } } else still = 0f
        if (by > BridgeCar.H + 4f) resting = true
    }

    /** The car: four points held at their distances; wheels grip and drive along what they stand on. */
    private fun car(dt: Float) {
        for (i in 0 until 4) { val vx0 = (cx[i] - ox[i]) * .998f; val vy0 = (cy[i] - oy[i]) * .998f; ox[i] = cx[i]; oy[i] = cy[i]; cx[i] += vx0; cy[i] += vy0 + BridgeCar.G * dt * dt }
        grounded = 0
        repeat(6) {
            var k = 0; for (i in 0 until 4) for (j in i + 1 until 4) { val dx = cx[j] - cx[i]; val dy = cy[j] - cy[i]; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f); val diff = (d - rest[k++]) / d * .5f; cx[i] += dx * diff; cy[i] += dy * diff; cx[j] -= dx * diff; cy[j] -= dy * diff }
            for (i in 0 until 4) { val r = if (i < 2) BridgeCar.WHEEL else .22f
                contact(i, r) }
        }
        if (driving) { val dir = 1f
            for (i in 0 until 2) { val n = lastNormal[i] ?: continue; var tx = -n.second; var ty = n.first; if (tx * dir < 0) { tx = -tx; ty = -ty }
                val vx0 = cx[i] - ox[i]; val vy0 = cy[i] - oy[i]; val vt = vx0 * tx + vy0 * ty; val want = BridgeCar.SPEED * dt; val dv = (want - vt) * .35f
                ox[i] -= tx * dv; oy[i] -= ty * dv } }
        roll += ((cx[0] - lx[0]) + (cx[1] - lx[1])) / 2 / BridgeCar.WHEEL
    }

    private val lastNormal = arrayOfNulls<Pair<Float, Float>>(4)
    private fun contact(i: Int, r: Float) {
        lastNormal[i] = null
        for (land in level.lands) { val (nx, ny, d) = BridgeCar.push(land.poly, cx[i], cy[i], r) ?: continue; hit(i, nx, ny, d) }
        if (resting && local.isNotEmpty() && by < BridgeCar.H + 3f) { val n = local.size
            var best = 99f; var bnx = 0f; var bny = 0f
            for (k in 0 until n - 1) { val (ax, ay) = world(k); val (qx, qy) = world(k + 1); val ex = qx - ax; val ey = qy - ay; val l = ex * ex + ey * ey; val t = if (l < 1e-6f) 0f else (((cx[i] - ax) * ex + (cy[i] - ay) * ey) / l).coerceIn(0f, 1f); val dx = cx[i] - (ax + ex * t); val dy = cy[i] - (ay + ey * t); val d = hypot(dx, dy); if (d < best) { best = d; bnx = dx; bny = dy } }
            if (best < r + BridgeCar.LINE) { val d = best.coerceAtLeast(1e-4f); hit(i, bnx / d, bny / d, r + BridgeCar.LINE - best) } }
    }
    private fun hit(i: Int, nx: Float, ny: Float, depth: Float) {
        cx[i] += nx * depth; cy[i] += ny * depth; lastNormal[i] = nx to ny
        // Kill the speed into the surface and a little of the sideways slip.
        val vx0 = cx[i] - ox[i]; val vy0 = cy[i] - oy[i]; val vn = vx0 * nx + vy0 * ny
        if (vn < 0f) { ox[i] += vn * nx; oy[i] += vn * ny; if (vn < -.04f && bumpClock <= 0f && i < 2 && driving) { bumpClock = .3f; events += BridgeHappening(BridgeEvent.BUMP, cx[i], cy[i]) } }
        if (i >= 2) { val tx = -ny; val ty = nx; val vt = vx0 * tx + vy0 * ty; ox[i] += tx * vt * .3f; oy[i] += ty * vt * .3f }
        else if (!driving) { val tx = -ny; val ty = nx; val vt = vx0 * tx + vy0 * ty; ox[i] += tx * vt; oy[i] += ty * vt }
    }
}
