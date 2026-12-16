package com.topgames.core.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Small physics for the quick arcade games: balls and corner shapes (boxes, planks, roofs) that stack, roll and tumble,
 * hilly ground, and sprung wheels. Units are metres and seconds; y grows DOWN as on the screen, so angles turn clockwise
 * and can be drawn as they are.
 *
 *   val w = PhysicsWorld(gravity = 10f)
 *   w.ground = { x -> 0f }                                   // or a hill: height of the ground (its y) at x
 *   val box = w.add(Body.box(1f, .4f, x = 2f, y = -.2f))     // the place is the middle of the shape
 *   val ball = w.add(Body.ball(.3f, x = -5f, y = -2f)); ball.vx = 12f
 *   w.step(1f / 120f)                                        // always the same small step, see GameClock in ArcadeKit.kt
 *   box.hit                                                  // the hardest knock in that step, for sounds and breaking
 *
 * Draw with drawX, drawY and drawAngle for smooth movement between two steps: x = body.drawX(clock.blend).
 * Things that lie still fall asleep and cost nothing; a knock wakes them and all they touch. Set `asleep = true` on a
 * fresh stack to have it stand like a rock until something hits it.
 * A car: w.join(Spring(chassis, wheel, anchorX, anchorY, ...)); set spring.drive (turning speed) and spring.power (torque).
 */
class Body private constructor(
    /** Radius of a ball, 0 for a shape with corners. */
    val r: Float,
    /** Corners round the middle, clockwise on the screen. Empty for a ball. */
    val cx: FloatArray, val cy: FloatArray,
    var x: Float, var y: Float, var angle: Float,
    density: Float, val friction: Float, val bounce: Float
) {
    var vx = 0f; var vy = 0f; var spin = 0f
    var mass = 0f; var inertia = 0f; internal var im = 0f; internal var ii = 0f
    /** The hardest knock in the last step, in newton seconds, and how fast the two met. */
    var hit = 0f; var hitSpeed = 0f; var hitBy: Body? = null
    var touching = false
    var asleep = false; internal var still = 0f
    var gone = false
    /** Free for the game: what this is, how much it can take. */
    var tag = 0; var health = 0f; var group = 0
    internal var id = 0; internal var order = 0
    internal val wx = FloatArray(cx.size); internal val wy = FloatArray(cx.size); internal val nx = FloatArray(cx.size); internal val ny = FloatArray(cx.size)
    internal var minX = 0f; internal var maxX = 0f; internal var minY = 0f; internal var maxY = 0f
    private var px = x; private var py = y; private var pa = angle
    val reach: Float = if (r > 0f) r else cx.indices.maxOf { hypot(cx[it], cy[it]) }

    init { weigh(density) }

    fun weigh(density: Float) {
        if (density <= 0f) { mass = 0f; inertia = 0f; im = 0f; ii = 0f; return }
        if (r > 0f) { mass = density * PI.toFloat() * r * r; inertia = mass * r * r * .5f } else {
            var area = 0f; var second = 0f
            for (i in cx.indices) { val j = (i + 1) % cx.size; val c = cx[i] * cy[j] - cx[j] * cy[i]; area += c / 2; second += c * (cx[i] * cx[i] + cx[i] * cx[j] + cx[j] * cx[j] + cy[i] * cy[i] + cy[i] * cy[j] + cy[j] * cy[j]) / 12 }
            mass = density * area; inertia = density * second
        }
        im = 1f / mass; ii = 1f / inertia
    }

    val speed get() = hypot(vx, vy)
    fun drawX(k: Float) = px + (x - px) * k
    fun drawY(k: Float) = py + (y - py) * k
    fun drawAngle(k: Float) = pa + (angle - pa) * k
    /** Puts the body somewhere without gliding there in the picture. */
    fun put(nx: Float, ny: Float, a: Float = angle) { x = nx; y = ny; angle = a; px = x; py = y; pa = a; wake() }
    fun wake() { asleep = false; still = 0f }
    fun push(ix: Float, iy: Float) { wake(); vx += ix * im; vy += iy * im }
    /** Where a point of the body is now. */
    fun worldX(lx: Float, ly: Float) = x + lx * cos(angle) - ly * sin(angle)
    fun worldY(lx: Float, ly: Float) = y + lx * sin(angle) + ly * cos(angle)

    internal fun keep() { px = x; py = y; pa = angle }
    internal fun place() {
        if (r > 0f) { minX = x - r; maxX = x + r; minY = y - r; maxY = y + r; return }
        val c = cos(angle); val s = sin(angle); minX = 1e9f; maxX = -1e9f; minY = 1e9f; maxY = -1e9f
        for (i in cx.indices) { val a = x + cx[i] * c - cy[i] * s; val b = y + cx[i] * s + cy[i] * c; wx[i] = a; wy[i] = b; minX = min(minX, a); maxX = max(maxX, a); minY = min(minY, b); maxY = max(maxY, b) }
        for (i in cx.indices) { val j = (i + 1) % cx.size; val ex = wx[j] - wx[i]; val ey = wy[j] - wy[i]; val l = hypot(ex, ey); nx[i] = ey / l; ny[i] = -ex / l }
    }

    companion object {
        fun ball(r: Float, x: Float = 0f, y: Float = 0f, density: Float = 1f, friction: Float = .6f, bounce: Float = .2f) = Body(r, FloatArray(0), FloatArray(0), x, y, 0f, density, friction, bounce)
        fun box(w: Float, h: Float, x: Float = 0f, y: Float = 0f, angle: Float = 0f, density: Float = 1f, friction: Float = .6f, bounce: Float = .05f) =
            Body(0f, floatArrayOf(-w / 2, w / 2, w / 2, -w / 2), floatArrayOf(-h / 2, -h / 2, h / 2, h / 2), x, y, angle, density, friction, bounce)
        /** Any bulging shape, corners clockwise on the screen, given round its own middle of weight. */
        fun shape(cx: FloatArray, cy: FloatArray, x: Float = 0f, y: Float = 0f, angle: Float = 0f, density: Float = 1f, friction: Float = .6f, bounce: Float = .05f) = Body(0f, cx, cy, x, y, angle, density, friction, bounce)
    }
}

/** A wheel on a spring under a car. [ax], [ay] is where it hangs on the chassis; it slides up and down only. */
class Spring(val car: Body, val wheel: Body, val ax: Float, val ay: Float, var stiff: Float, var damp: Float, val travel: Float) {
    /** Wanted turning speed and the strongest turning force; 0 power rolls freely. */
    var drive = 0f; var power = 0f
    internal var pSide = 0f; internal var pSpring = 0f; internal var pStop = 0f; internal var pMotor = 0f
    internal var rax = 0f; internal var ray = 0f; internal var dx = 0f; internal var dy = 0f
    internal var ux = 0f; internal var uy = 0f; internal var sx = 0f; internal var sy = 0f
    internal var mSide = 0f; internal var mSpring = 0f; internal var gamma = 0f; internal var bias = 0f; internal var mStop = 0f; internal var stopAt = 0
    internal var sA = 0f; internal var sAu = 0f
    /** How far the spring is pushed in now, for the picture. */
    var pressed = 0f; internal set
}

class PhysicsWorld(var gravity: Float = 10f) {
    val bodies = ArrayList<Body>()
    val springs = ArrayList<Spring>()
    /** Height (y) of the ground at x, or null for none. */
    var ground: ((Float) -> Float)? = null
    var groundFriction = .8f
    /** How finely the ground is looked at under a ball. */
    var groundStep = .25f
    var iterations = 10
    private val floor = Body.box(1f, 1f, density = 0f)
    private var ids = 1

    private class Touch(val a: Body, val b: Body, val key: Long, var nx: Float, var ny: Float, var x: Float, var y: Float, var deep: Float) {
        var pn = 0f; var pt = 0f; var mn = 0f; var mt = 0f; var bias = 0f; var fr = 0f; var meet = 0f
        var rax = 0f; var ray = 0f; var rbx = 0f; var rby = 0f
    }
    private var touches = ArrayList<Touch>()
    private var old = HashMap<Long, Touch>()

    fun add(b: Body): Body { b.id = ids++; bodies += b; return b }
    fun join(s: Spring): Spring { springs += s; return s }
    fun remove(b: Body) { b.gone = true; for (t in touches) { if (t.a === b) t.b.wake(); if (t.b === b) t.a.wake() }; bodies.remove(b); old.entries.removeAll { it.value.a === b || it.value.b === b }; touches.removeAll { it.a === b || it.b === b } }
    val quiet get() = bodies.all { it.im == 0f || it.asleep }
    /** Does this pair touch right now? */
    fun touching(a: Body, b: Body) = touches.any { (it.a === a && it.b === b) || (it.a === b && it.b === a) }

    fun step(dt: Float) {
        for (b in bodies) { b.keep(); b.hit = 0f; b.hitSpeed = 0f; b.hitBy = null; b.touching = false; if (b.im > 0f && !b.asleep) b.vy += gravity * dt; b.place() }
        find()
        for (s in springs) ready(s, dt)
        // First see how fast things meet, and only then add what they leaned on each other before. Otherwise a beam
        // that just carries a heavy stack would look as if it had been hit.
        for (t in touches) ready(t, dt)
        for (t in touches) give(t, t.pn * t.nx - t.pt * t.ny, t.pn * t.ny + t.pt * t.nx)
        repeat(iterations) { for (s in springs) solve(s, dt); for (t in touches) solve(t) }
        for (t in touches) {
            t.a.touching = true; t.b.touching = true
            if (t.pn > t.a.hit) { t.a.hit = t.pn; t.a.hitSpeed = t.meet; t.a.hitBy = t.b }; if (t.pn > t.b.hit) { t.b.hit = t.pn; t.b.hitSpeed = t.meet; t.b.hitBy = t.a }
        }
        for (b in bodies) if (b.im > 0f && !b.asleep) { b.x += b.vx * dt; b.y += b.vy * dt; b.angle += b.spin * dt }
        rest(dt)
    }

    // ---------- Finding what touches ----------

    private fun find() {
        old.clear(); for (t in touches) old[t.key] = t
        touches = ArrayList(touches.size + 8)
        val g = ground
        for (i in bodies.indices) {
            val a = bodies[i]
            if (g != null && a.im > 0f && !a.asleep) hills(a, g) else if (g != null && a.asleep) keepOld(a, floor)
            for (j in i + 1 until bodies.size) {
                val b = bodies[j]
                if (a.im == 0f && b.im == 0f || a.maxX < b.minX || b.maxX < a.minX || a.maxY < b.minY || b.maxY < a.minY) continue
                if (a.group != 0 && a.group == b.group) continue
                if ((a.asleep || a.im == 0f) && (b.asleep || b.im == 0f)) { keepOld(a, b); continue }
                if (a.r > 0f && b.r > 0f) balls(a, b) else if (a.r > 0f) ballShape(b, a) else if (b.r > 0f) ballShape(a, b) else shapes(a, b)
            }
        }
    }

    private fun keepOld(a: Body, b: Body) { for (k in 0..if (b === floor) 7 else 1) { old[key(a, b, k)]?.let { touches += it }; old[key(b, a, k)]?.let { touches += it } } }
    private fun key(a: Body, b: Body, k: Int) = (a.id.toLong() shl 28) or (b.id.toLong() shl 8) or k.toLong()

    private fun touch(a: Body, b: Body, k: Int, nx: Float, ny: Float, x: Float, y: Float, deep: Float) {
        val id = key(a, b, k); val was = old[id]; val t = Touch(a, b, id, nx, ny, x, y, deep)
        if (was != null && was.nx * nx + was.ny * ny > .8f) { t.pn = was.pn; t.pt = was.pt }
        // A knock wakes a sleeper at once, so no push is lost.
        if (a.asleep && b.vx * b.vx + b.vy * b.vy > .05f) a.wake(); if (b.asleep && a.vx * a.vx + a.vy * a.vy > .05f) b.wake()
        touches += t
    }

    private fun hills(b: Body, g: (Float) -> Float) {
        if (b.r > 0f) {
            // The nearest point of the ground line under the ball. Two on a dip.
            val from = kotlin.math.floor((b.x - b.r) / groundStep).toInt(); val to = kotlin.math.ceil((b.x + b.r) / groundStep).toInt()
            var best = 1e9f; var bx = 0f; var by = 0f; var second = 1e9f; var sx = 0f; var sy = 0f
            var x0 = from * groundStep; var y0 = g(x0); var lowest = y0
            for (i in from until to) {
                val x1 = (i + 1) * groundStep; val y1 = g(x1); lowest = min(lowest, y1); val ex = x1 - x0; val ey = y1 - y0
                val k = (((b.x - x0) * ex + (b.y - y0) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f); val qx = x0 + ex * k; val qy = y0 + ey * k; val d = hypot(b.x - qx, b.y - qy)
                if (d < best) { if (abs(qx - bx) > b.r * .5f) { second = best; sx = bx; sy = by }; best = d; bx = qx; by = qy } else if (d < second && abs(qx - bx) > b.r * .5f) { second = d; sx = qx; sy = qy }
                x0 = x1; y0 = y1
            }
            val under = b.y > g(b.x)
            fun lay(k: Int, d: Float, qx: Float, qy: Float) {
                if (under) { val e = groundStep; val sl = (g(b.x + e) - g(b.x - e)) / (2 * e); val l = sqrt(1 + sl * sl); touch(floor, b, k, sl / l, -1f / l, b.x, g(b.x), b.r + d); return }
                if (d < b.r) { val n = max(d, 1e-5f); touch(floor, b, k, (b.x - qx) / n, (b.y - qy) / n, qx, qy, b.r - d) }
            }
            lay(0, best, bx, by); if (!under && second < b.r) lay(1, second, sx, sy)
        } else for (i in b.wx.indices) {
            val h = g(b.wx[i]); if (b.wy[i] <= h) continue
            val e = groundStep; val sl = (g(b.wx[i] + e) - g(b.wx[i] - e)) / (2 * e); val l = sqrt(1 + sl * sl)
            touch(floor, b, i, sl / l, -1f / l, b.wx[i], b.wy[i], (b.wy[i] - h) / l)
        }
    }

    private fun balls(a: Body, b: Body) {
        val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d >= a.r + b.r) return
        val nx = if (d > 1e-5f) dx / d else 0f; val ny = if (d > 1e-5f) dy / d else -1f
        touch(a, b, 0, nx, ny, a.x + nx * a.r, a.y + ny * a.r, a.r + b.r - d)
    }

    /** [s] has corners, [b] is round. */
    private fun ballShape(s: Body, b: Body) {
        var best = -1e9f; var e = 0
        for (i in s.wx.indices) { val d = (b.x - s.wx[i]) * s.nx[i] + (b.y - s.wy[i]) * s.ny[i]; if (d > b.r) return; if (d > best) { best = d; e = i } }
        val j = (e + 1) % s.wx.size
        if (best < 1e-5f) { touch(s, b, 0, s.nx[e], s.ny[e], b.x - s.nx[e] * b.r, b.y - s.ny[e] * b.r, b.r - best); return }
        val ex = s.wx[j] - s.wx[e]; val ey = s.wy[j] - s.wy[e]; val k = (((b.x - s.wx[e]) * ex + (b.y - s.wy[e]) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f)
        val qx = s.wx[e] + ex * k; val qy = s.wy[e] + ey * k; val d = hypot(b.x - qx, b.y - qy); if (d >= b.r) return
        val n = max(d, 1e-5f); touch(s, b, 0, (b.x - qx) / n, (b.y - qy) / n, qx, qy, b.r - d)
    }

    private var edge = 0
    private fun apart(p: Body, q: Body): Float {
        var best = -1e9f
        for (i in p.wx.indices) { var low = 1e9f; for (j in q.wx.indices) low = min(low, (q.wx[j] - p.wx[i]) * p.nx[i] + (q.wy[j] - p.wy[i]) * p.ny[i]); if (low > best) { best = low; edge = i; if (low > 0f) return low } }
        return best
    }

    private fun shapes(a: Body, b: Body) {
        val sa = apart(a, b); val ea = edge; if (sa > 0f) return
        val sb = apart(b, a); val eb = edge; if (sb > 0f) return
        val flip = sb > sa + .001f; val p = if (flip) b else a; val q = if (flip) a else b; val e = if (flip) eb else ea
        val nx = p.nx[e]; val ny = p.ny[e]
        var f = 0; var low = 1e9f; for (i in q.nx.indices) { val d = q.nx[i] * nx + q.ny[i] * ny; if (d < low) { low = d; f = i } }
        val e2 = (e + 1) % p.wx.size; val f2 = (f + 1) % q.wx.size
        var x1 = q.wx[f]; var y1 = q.wy[f]; var x2 = q.wx[f2]; var y2 = q.wy[f2]
        val lx = p.wx[e2] - p.wx[e]; val ly = p.wy[e2] - p.wy[e]; val len = hypot(lx, ly); val tx = lx / len; val ty = ly / len
        // Cut the other edge to the width of this one.
        fun along(x: Float, y: Float) = (x - p.wx[e]) * tx + (y - p.wy[e]) * ty
        var d1 = along(x1, y1); var d2 = along(x2, y2)
        fun cut(limit: Float, above: Boolean): Boolean {
            val o1 = if (above) d1 > limit else d1 < limit; val o2 = if (above) d2 > limit else d2 < limit
            if (o1 && o2) return false
            if (o1 != o2) { val k = (limit - d1) / (d2 - d1); val mx = x1 + (x2 - x1) * k; val my = y1 + (y2 - y1) * k; if (o1) { x1 = mx; y1 = my; d1 = limit } else { x2 = mx; y2 = my; d2 = limit } }
            return true
        }
        if (!cut(0f, false) || !cut(len, true)) return
        val sx = if (flip) -nx else nx; val sy = if (flip) -ny else ny
        val h1 = (x1 - p.wx[e]) * nx + (y1 - p.wy[e]) * ny; val h2 = (x2 - p.wx[e]) * nx + (y2 - p.wy[e]) * ny
        // Keep each point's number the same from step to step, so the stack remembers how hard it leans on it.
        if (h1 <= 0f) touch(a, b, 0, sx, sy, x1 - nx * h1 / 2, y1 - ny * h1 / 2, -h1)
        if (h2 <= 0f) touch(a, b, 1, sx, sy, x2 - nx * h2 / 2, y2 - ny * h2 / 2, -h2)
    }

    // ---------- Pushing apart ----------

    private fun ready(t: Touch, dt: Float) {
        val a = t.a; val b = t.b
        t.rax = t.x - a.x; t.ray = t.y - a.y; t.rbx = t.x - b.x; t.rby = t.y - b.y
        if (a === floor) { t.rax = 0f; t.ray = 0f }
        val ran = t.rax * t.ny - t.ray * t.nx; val rbn = t.rbx * t.ny - t.rby * t.nx
        t.mn = 1f / (a.im + b.im + a.ii * ran * ran + b.ii * rbn * rbn)
        val tx = -t.ny; val ty = t.nx; val rat = t.rax * ty - t.ray * tx; val rbt = t.rbx * ty - t.rby * tx
        t.mt = 1f / (a.im + b.im + a.ii * rat * rat + b.ii * rbt * rbt)
        t.fr = if (a === floor) sqrt(groundFriction * b.friction) else sqrt(a.friction * b.friction)
        val vn = (b.vx - b.spin * t.rby - a.vx + a.spin * t.ray) * t.nx + (b.vy + b.spin * t.rbx - a.vy - a.spin * t.rax) * t.ny
        t.meet = max(0f, -vn)
        t.bias = min(3f, .16f / dt * max(0f, t.deep - .006f))
        val e = if (a === floor) b.bounce else max(a.bounce, b.bounce)
        if (vn < -1f) t.bias = max(t.bias, -vn * e)
    }

    private fun give(t: Touch, ix: Float, iy: Float) {
        val a = t.a; val b = t.b
        if (!a.asleep) { a.vx -= ix * a.im; a.vy -= iy * a.im; a.spin -= a.ii * (t.rax * iy - t.ray * ix) }
        if (!b.asleep) { b.vx += ix * b.im; b.vy += iy * b.im; b.spin += b.ii * (t.rbx * iy - t.rby * ix) }
    }

    private fun solve(t: Touch) {
        val a = t.a; val b = t.b; if ((a.asleep || a.im == 0f) && (b.asleep || b.im == 0f)) return
        var dx = b.vx - b.spin * t.rby - a.vx + a.spin * t.ray; var dy = b.vy + b.spin * t.rbx - a.vy - a.spin * t.rax
        val pt = (t.pt + t.mt * -(-dx * t.ny + dy * t.nx)).coerceIn(-t.fr * t.pn, t.fr * t.pn); val dt = pt - t.pt; t.pt = pt; give(t, -dt * t.ny, dt * t.nx)
        dx = b.vx - b.spin * t.rby - a.vx + a.spin * t.ray; dy = b.vy + b.spin * t.rbx - a.vy - a.spin * t.rax
        val pn = max(0f, t.pn + t.mn * (-(dx * t.nx + dy * t.ny) + t.bias)); val dn = pn - t.pn; t.pn = pn; give(t, dn * t.nx, dn * t.ny)
    }

    // ---------- Sprung wheels ----------

    private fun ready(s: Spring, h: Float) {
        val a = s.car; val b = s.wheel; val c = cos(a.angle); val sn = sin(a.angle)
        s.rax = s.ax * c - s.ay * sn; s.ray = s.ax * sn + s.ay * c
        s.dx = b.x - a.x - s.rax; s.dy = b.y - a.y - s.ray
        s.ux = -sn; s.uy = c; s.sx = c; s.sy = sn                       // u: down along the spring, s: sideways
        s.sA = (s.dx + s.rax) * s.sy - (s.dy + s.ray) * s.sx; s.sAu = (s.dx + s.rax) * s.uy - (s.dy + s.ray) * s.ux
        s.mSide = 1f / (a.im + b.im + a.ii * s.sA * s.sA)
        val invU = a.im + b.im + a.ii * s.sAu * s.sAu; val out = s.dx * s.ux + s.dy * s.uy; s.pressed = -out
        s.gamma = 1f / (h * (s.damp + h * s.stiff)); s.bias = out * h * s.stiff * s.gamma; s.mSpring = 1f / (invU + s.gamma)
        s.stopAt = if (out < -s.travel) -1 else if (out > s.travel) 1 else 0; s.mStop = 1f / invU; if (s.stopAt == 0) s.pStop = 0f
        push(s, s.pSide * s.sx + (s.pSpring + s.pStop) * s.ux, s.pSide * s.sy + (s.pSpring + s.pStop) * s.uy, s.pSide * s.sA + (s.pSpring + s.pStop) * s.sAu)
        s.pMotor = 0f
    }

    private fun push(s: Spring, ix: Float, iy: Float, turn: Float) { s.car.vx -= ix * s.car.im; s.car.vy -= iy * s.car.im; s.car.spin -= turn * s.car.ii; s.wheel.vx += ix * s.wheel.im; s.wheel.vy += iy * s.wheel.im }

    private fun solve(s: Spring, h: Float) {
        val a = s.car; val b = s.wheel
        fun along(x: Float, y: Float, arm: Float) = (b.vx - a.vx) * x + (b.vy - a.vy) * y - a.spin * arm
        run { val p = -s.mSpring * (along(s.ux, s.uy, s.sAu) + s.bias + s.gamma * s.pSpring); s.pSpring += p; push(s, p * s.ux, p * s.uy, p * s.sAu) }
        if (s.power > 0f) {
            val p = (s.pMotor - (b.spin - a.spin - s.drive) / (a.ii + b.ii)).coerceIn(-s.power * h, s.power * h); val d = p - s.pMotor; s.pMotor = p
            b.spin += d * b.ii; a.spin -= d * a.ii
        }
        if (s.stopAt != 0) {
            val over = s.dx * s.ux + s.dy * s.uy - s.stopAt * s.travel; val p0 = s.pStop
            val want = p0 - s.mStop * (along(s.ux, s.uy, s.sAu) + .15f / h * over); s.pStop = if (s.stopAt < 0) max(0f, want) else min(0f, want); val d = s.pStop - p0
            push(s, d * s.ux, d * s.uy, d * s.sAu)
        }
        run { val c = s.dx * s.sx + s.dy * s.sy; val p = -s.mSide * (along(s.sx, s.sy, s.sA) + .2f / h * c); s.pSide += p; push(s, p * s.sx, p * s.sy, p * s.sA) }
    }

    // ---------- Falling asleep ----------

    private fun rest(dt: Float) {
        val n = bodies.size; if (n == 0 || springs.isNotEmpty()) return
        for (i in 0 until n) bodies[i].order = i
        val boss = IntArray(n) { it }
        fun top(i: Int): Int { var k = i; while (boss[k] != k) { boss[k] = boss[boss[k]]; k = boss[k] }; return k }
        for (t in touches) if (t.a.im > 0f && t.b.im > 0f) boss[top(t.a.order)] = top(t.b.order)
        val calm = FloatArray(n) { 1e9f }; val lively = BooleanArray(n)
        for (b in bodies) if (b.im > 0f) {
            val v = b.vx * b.vx + b.vy * b.vy; val w = b.spin * b.spin
            if (!b.asleep) b.still = if (v < .004f && w < .006f) b.still + dt else 0f
            val k = top(b.order); if (!b.asleep) { calm[k] = min(calm[k], b.still); if (v > .02f || w > .05f) lively[k] = true }
        }
        for (b in bodies) if (b.im > 0f) {
            val k = top(b.order)
            if (b.asleep) { if (lively[k]) b.wake() } else if (calm[k] > .5f) { b.asleep = true; b.vx = 0f; b.vy = 0f; b.spin = 0f }
        }
    }
}
