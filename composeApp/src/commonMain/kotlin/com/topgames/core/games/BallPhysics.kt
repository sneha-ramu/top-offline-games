package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * Balls that move as real ones do. No Compose here, so rules and tests can use it too.
 *
 * In the air (cricket, football, darts): keep a place and a speed as [V3], then call [fly] with small steps.
 *     var ball = Flying(V3(0f, 1f, 0f), V3(2f, 8f, 20f)); ball = ball.fly(1 / 120f, drag = .006f, bend = V3(3f, 0f, 0f))
 *     if (ball.at.y < r) ball = ball.bounce(r, keep = .6f, grip = .8f)
 *
 * On a table (pool, carrom, air hockey): make [Disc]s, put them in a [DiscTable] with walls and pockets, and call [DiscTable.step].
 *     Every touch is found at its exact moment inside the step, so nothing goes through anything, however fast it is,
 *     and an aim line from [DiscTable.look] is exactly where the disc will go.
 *     Pool balls slide, then roll ([DiscTable.rolls]): hit low or high and the ball comes back or follows by itself.
 */

/** A place or a speed in space, in metres: x to the right, y up, z away. */
data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    operator fun unaryMinus() = V3(-x, -y, -z)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(x * x + y * y + z * z)
    /** Along the ground only. */
    val flat get() = sqrt(x * x + z * z)
    fun unit(): V3 { val l = length; return if (l < 1e-6f) V3(0f, 0f, 0f) else V3(x / l, y / l, z / l) }
    fun to(o: V3, k: Float) = V3(x + (o.x - x) * k, y + (o.y - y) * k, z + (o.z - z) * k)
    companion object { val Zero = V3(0f, 0f, 0f) }
}

const val GRAVITY = 9.81f

data class Flying(val at: V3, val speed: V3) {
    /** One small step through the air. [drag] slows it with the square of its speed; [bend] is the sideways push of swing or spin, in m/s². */
    fun fly(dt: Float, drag: Float = 0f, bend: V3 = V3.Zero, gravity: Float = GRAVITY): Flying {
        val k = drag * speed.length
        val a = V3(bend.x - speed.x * k, bend.y - gravity - speed.y * k, bend.z - speed.z * k)
        val v = speed + a * dt
        return Flying(at + (speed + v) * (dt / 2), v)
    }
    /** Off the ground. [keep] is the part of the fall given back, [grip] the part of the run kept. */
    fun bounce(r: Float, keep: Float, grip: Float) = Flying(at.copy(y = r), V3(speed.x * grip, abs(speed.y) * keep, speed.z * grip))
}

// ==================== ON A TABLE ====================

/** Something round lying on a table. [ux], [uy] is the speed its underside is turning at (equal to its own speed when it rolls), [side] its spin like a top. */
class Disc(var x: Float, var y: Float, val r: Float, val m: Float = 1f) {
    var vx = 0f; var vy = 0f; var ux = 0f; var uy = 0f; var side = 0f
    var live = true
    /** Where it was before the last step, for smooth drawing. */
    var px = x; var py = y
    /** How it lies, as a quaternion: lets a number or a stripe turn as the ball rolls. */
    var qw = 1f; var qx = 0f; var qy = 0f; var qz = 0f
    val speed get() = sqrt(vx * vx + vy * vy)
    val still get() = !live || (vx == 0f && vy == 0f && ux == 0f && uy == 0f)
    fun stop() { vx = 0f; vy = 0f; ux = 0f; uy = 0f; side = 0f }
    fun put(nx: Float, ny: Float) { x = nx; y = ny; px = nx; py = ny; stop() }
    fun copy() = Disc(x, y, r, m).also { it.vx = vx; it.vy = vy; it.ux = ux; it.uy = uy; it.side = side; it.live = live; it.qw = qw; it.qx = qx; it.qy = qy; it.qz = qz }
    internal fun turn(dt: Float) {
        // Rolling towards (ux, uy) on a table seen from above turns the ball round the axis (-uy, ux) lying flat.
        val wx = -uy / r * dt / 2; val wy = ux / r * dt / 2; val wz = side / r * dt / 2
        val w = qw - (wx * qx + wy * qy + wz * qz); val x1 = qx + wx * qw + wy * qz - wz * qy; val y1 = qy + wy * qw + wz * qx - wx * qz; val z1 = qz + wz * qw + wx * qy - wy * qx
        val l = sqrt(w * w + x1 * x1 + y1 * y1 + z1 * z1); qw = w / l; qx = x1 / l; qy = y1 / l; qz = z1 / l
    }
}

/** A straight cushion from a to b. Its ends count as corners a ball can bounce off. */
class Wall(val ax: Float, val ay: Float, val bx: Float, val by: Float)
/** A hole. A disc drops when its middle is closer than [r]. */
class Pocket(val x: Float, val y: Float, val r: Float)

enum class Touch { DISC, WALL, POCKET }

/** What an aim line meets: the place of the moving disc at that moment, and the disc or the wall it meets there. */
class Meeting(val x: Float, val y: Float, val disc: Disc?, val nx: Float, val ny: Float, val far: Float)

class DiscTable(
    val discs: List<Disc>, val walls: List<Wall>, val pockets: List<Pocket> = emptyList(),
    /** True for balls that slide, then roll (pool). False for flat pieces that only slide (carrom, a puck). */
    val rolls: Boolean = false,
    /** How fast sliding slows, in units/s². */
    val slide: Float = 2f,
    /** How fast rolling slows, only with [rolls]. */
    val roll: Float = .1f,
    /** Slowing that grows with speed, per second: air under a puck. */
    val air: Float = 0f,
    val bounce: Float = .95f, val cushion: Float = .75f, val rub: Float = .06f
) {
    val still get() = discs.all { it.still }

    /** Moves everything by [dt] seconds (at most 1/60). [on] hears every touch and how hard it was. */
    fun step(dt: Float, on: (Touch, Disc, Disc?, Float) -> Unit = { _, _, _, _ -> }) {
        for (d in discs) { d.px = d.x; d.py = d.y; if (d.live) slow(d, dt) }
        var left = dt; var rounds = 0
        while (left > 1e-7f && rounds++ < 40) {
            var first = left; var a: Disc? = null; var b: Disc? = null; var wall: Wall? = null; var corner = 0
            for (i in discs.indices) {
                val p = discs[i]; if (!p.live) continue
                for (j in i + 1 until discs.size) {
                    val q = discs[j]; if (!q.live) continue
                    if (p.vx == 0f && p.vy == 0f && q.vx == 0f && q.vy == 0f) continue
                    val t = meet(p.x - q.x, p.y - q.y, p.vx - q.vx, p.vy - q.vy, p.r + q.r, first)
                    if (t < first) { first = t; a = p; b = q; wall = null }
                }
                if (p.vx != 0f || p.vy != 0f) for (w in walls) {
                    val t = meetLine(p, w, first); if (t < first) { first = t; a = p; b = null; wall = w; corner = 0 }
                    val s = meet(p.x - w.ax, p.y - w.ay, p.vx, p.vy, p.r, first); if (s < first) { first = s; a = p; b = null; wall = w; corner = 1 }
                    val e = meet(p.x - w.bx, p.y - w.by, p.vx, p.vy, p.r, first); if (e < first) { first = e; a = p; b = null; wall = w; corner = 2 }
                }
            }
            for (d in discs) if (d.live) { d.x += d.vx * first; d.y += d.vy * first }
            left -= first
            val p = a
            if (p != null) {
                val q = b; val w = wall
                if (q != null) on(Touch.DISC, p, q, knock(p, q))
                else if (w != null) {
                    var nx: Float; var ny: Float
                    if (corner == 0) { nx = -(w.by - w.ay); ny = w.bx - w.ax; val l = sqrt(nx * nx + ny * ny); nx /= l; ny /= l; if (nx * p.vx + ny * p.vy > 0f) { nx = -nx; ny = -ny } }
                    else { nx = p.x - (if (corner == 1) w.ax else w.bx); ny = p.y - (if (corner == 1) w.ay else w.by); val l = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f); nx /= l; ny /= l }
                    on(Touch.WALL, p, null, offWall(p, nx, ny))
                }
            }
            for (d in discs) if (d.live) for (h in pockets) { val dx = d.x - h.x; val dy = d.y - h.y; if (dx * dx + dy * dy < h.r * h.r) { val v = d.speed; d.live = false; on(Touch.POCKET, d, null, v); break } }
        }
        part()
        if (rolls) for (d in discs) if (d.live && !d.still) d.turn(dt)
    }

    private fun slow(d: Disc, dt: Float) {
        if (rolls) {
            val sx = d.vx - d.ux; val sy = d.vy - d.uy; val s = sqrt(sx * sx + sy * sy)
            // Cloth pulls on the underside until the ball rolls: it slows the ball by a, and turns it faster by 5/2 a.
            val most = s / 3.5f; val pull = min(slide * dt, most)
            if (s > 1e-5f) { val ax = sx / s * pull; val ay = sy / s * pull; d.vx -= ax; d.vy -= ay; d.ux += ax * 2.5f; d.uy += ay * 2.5f }
            if (s < slide * dt * 3.5f) {
                d.ux = d.vx; d.uy = d.vy; val v = d.speed; val less = roll * dt
                if (v <= less) { d.vx = 0f; d.vy = 0f; d.ux = 0f; d.uy = 0f } else { val k = (v - less) / v; d.vx *= k; d.vy *= k; d.ux = d.vx; d.uy = d.vy }
            }
            val turn = slide * .9f * dt; d.side = if (abs(d.side) <= turn) 0f else d.side - turn * (if (d.side > 0) 1f else -1f)
        } else {
            val v = d.speed; if (v == 0f) return
            val less = (slide + air * v) * dt; if (v <= less) d.stop() else { val k = (v - less) / v; d.vx *= k; d.vy *= k }
        }
    }

    private fun knock(p: Disc, q: Disc): Float {
        var nx = q.x - p.x; var ny = q.y - p.y; val l = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f); nx /= l; ny /= l
        val toward = (p.vx - q.vx) * nx + (p.vy - q.vy) * ny; if (toward <= 0f) return 0f
        val push = (1 + bounce) * toward / (1 / p.m + 1 / q.m)
        p.vx -= push / p.m * nx; p.vy -= push / p.m * ny; q.vx += push / q.m * nx; q.vy += push / q.m * ny
        return toward
    }

    private fun offWall(p: Disc, nx: Float, ny: Float): Float {
        val into = -(p.vx * nx + p.vy * ny); if (into <= 0f) return 0f
        p.vx += (1 + cushion) * into * nx; p.vy += (1 + cushion) * into * ny
        val tx = -ny; val ty = nx; val along = p.vx * tx + p.vy * ty
        // Side spin bites on the cushion and turns into speed along it.
        val bite = (p.side * .38f).coerceIn(-into * .55f, into * .55f); val rubbed = along * rub
        p.vx += (bite - rubbed) * tx; p.vy += (bite - rubbed) * ty; p.side *= .55f
        if (rolls) { val un = p.ux * nx + p.uy * ny; p.ux -= un * nx * 1.15f; p.uy -= un * ny * 1.15f }
        return into
    }

    /** Pieces that still overlap a hair, for example in a tight rack, are eased apart. */
    private fun part() {
        for (i in discs.indices) { val p = discs[i]; if (p.live) for (j in i + 1 until discs.size) { val q = discs[j]; if (!q.live) continue
            val dx = q.x - p.x; val dy = q.y - p.y; val need = p.r + q.r; val d2 = dx * dx + dy * dy
            if (d2 < need * need && d2 > 1e-9f) { val d = sqrt(d2); val over = (need - d) * .5f; val nx = dx / d; val ny = dy / d; p.x -= nx * over; p.y -= ny * over; q.x += nx * over; q.y += ny * over }
        } }
        for (p in discs) if (p.live) for (w in walls) {
            val lx = w.bx - w.ax; val ly = w.by - w.ay; val k = (((p.x - w.ax) * lx + (p.y - w.ay) * ly) / (lx * lx + ly * ly)).coerceIn(0f, 1f)
            val dx = p.x - (w.ax + lx * k); val dy = p.y - (w.ay + ly * k); val d = sqrt(dx * dx + dy * dy)
            if (d < p.r && d > 1e-6f) { p.x += dx / d * (p.r - d); p.y += dy / d * (p.r - d) }
        }
    }

    /** When two round things now at distance (dx, dy), closing at (vx, vy), touch. [most] if not before then. */
    private fun meet(dx: Float, dy: Float, vx: Float, vy: Float, r: Float, most: Float): Float {
        val b = dx * vx + dy * vy; if (b >= 0f) return most
        val a = vx * vx + vy * vy; val c = dx * dx + dy * dy - r * r
        if (c <= 0f) return if (-b > 1e-5f) 0f else most
        val disc = b * b - a * c; if (disc < 0f) return most
        val t = (-b - sqrt(disc)) / a; return if (t in 0f..most) t else most
    }

    private fun meetLine(p: Disc, w: Wall, most: Float): Float {
        val lx = w.bx - w.ax; val ly = w.by - w.ay; val l = sqrt(lx * lx + ly * ly); var nx = -ly / l; var ny = lx / l
        var far = (p.x - w.ax) * nx + (p.y - w.ay) * ny; if (far < 0f) { nx = -nx; ny = -ny; far = -far }
        val v = p.vx * nx + p.vy * ny; if (v >= -1e-6f) return most
        val t = max(0f, (far - p.r) / -v); if (t >= most) return most
        val at = ((p.x + p.vx * t - w.ax) * lx + (p.y + p.vy * t - w.ay) * ly) / (l * l)
        return if (at in 0f..1f) t else most
    }

    /** Looks along a straight line from [from] and says what it would meet first, without moving anything. */
    fun look(from: Disc, dx: Float, dy: Float, x: Float = from.x, y: Float = from.y, skip: Disc? = null): Meeting? {
        val ghost = Disc(x, y, from.r); val l = sqrt(dx * dx + dy * dy); if (l < 1e-6f) return null
        ghost.vx = dx / l; ghost.vy = dy / l; var first = 1e6f; var hit: Disc? = null; var nx = 0f; var ny = 0f; var found = false
        for (q in discs) if (q !== from && q !== skip && q.live) { val t = meet(x - q.x, y - q.y, ghost.vx, ghost.vy, from.r + q.r, first); if (t < first) { first = t; hit = q; found = true } }
        for (w in walls) {
            val t = meetLine(ghost, w, first)
            if (t < first) { first = t; hit = null; found = true; nx = -(w.by - w.ay); ny = w.bx - w.ax; val k = sqrt(nx * nx + ny * ny); nx /= k; ny /= k; if (nx * ghost.vx + ny * ghost.vy > 0) { nx = -nx; ny = -ny } }
            for ((cx, cy) in listOf(w.ax to w.ay, w.bx to w.by)) { val s = meet(x - cx, y - cy, ghost.vx, ghost.vy, from.r, first); if (s < first) { first = s; hit = null; found = true; nx = (x + ghost.vx * s - cx) / from.r; ny = (y + ghost.vy * s - cy) / from.r } }
        }
        if (!found) return null
        val ex = x + ghost.vx * first; val ey = y + ghost.vy * first
        hit?.let { nx = (ex - it.x) / (from.r + it.r); ny = (ey - it.y) / (from.r + it.r) }
        return Meeting(ex, ey, hit, nx, ny, first)
    }
}
