package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Doggy Guard: a puppy sits under a beehive. Draw one line with a finger; when the finger lifts the line becomes solid,
 * falls with gravity and comes to rest on whatever it meets, and the bees pour out and fly at the puppy. Keep them off
 * for [HOLD] seconds. A shorter line earns more stars.
 * The field is [W] wide and [H] high, y grows downward. The puppy and the blocks never move; only the line falls.
 * Levels: hand-made shapes first, then generated ones, every one checked by drawing a known line that keeps the puppy safe.
 * A sting only means drawing again. Endless: one shape after another until a sting.
 */
@Serializable data class DoggyState(val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val saved: Int = 0, val tries: Int = 0) {
    val isUsable get() = level >= 1 && saved >= 0 && tries >= 0
}

/** A block: a rectangle centred at ([x], [y]) turned by [turn] radians. */
@Serializable data class DoggyBlock(val x: Float, val y: Float, val w: Float, val h: Float, val turn: Float = 0f) {
    val corners: List<Pair<Float, Float>> get() { val c = cos(turn); val s = sin(turn); return listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (a, b) -> val lx = a * w / 2; val ly = b * h / 2; (x + lx * c - ly * s) to (y + lx * s + ly * c) } }
    /** Nearest way out of this block for a point: (normal x, normal y, depth); depth < 0 means the point is outside by that much. */
    fun push(px: Float, py: Float): Triple<Float, Float, Float> {
        val c = cos(turn); val s = sin(turn); val dx = px - x; val dy = py - y; val lx = dx * c + dy * s; val ly = -dx * s + dy * c
        val hx = w / 2; val hy = h / 2; val qx = abs(lx) - hx; val qy = abs(ly) - hy
        val nlx: Float; val nly: Float; val depth: Float
        if (qx > 0f || qy > 0f) { val ox = max(qx, 0f); val oy = max(qy, 0f); val d = hypot(ox, oy); nlx = (if (lx < 0) -1f else 1f) * ox / d; nly = (if (ly < 0) -1f else 1f) * oy / d; depth = -d }
        else if (qx > qy) { nlx = if (lx < 0) -1f else 1f; nly = 0f; depth = -qx } else { nlx = 0f; nly = if (ly < 0) -1f else 1f; depth = -qy }
        return Triple(nlx * c - nly * s, nlx * s + nly * c, depth)
    }
}

@Serializable data class DoggyShape(val dogX: Float, val dogY: Float, val hives: List<Pair<Float, Float>>, val blocks: List<DoggyBlock>, val known: List<Pair<Float, Float>>, val bees: Int, val name: String = "")

enum class DoggyEvent { DRAWN, BEE, BUZZ, BOUNCE, LAND, STUNG, SAFE, TICK }
class DoggyBee(var x: Float, var y: Float, var vx: Float, var vy: Float) { var px = x; var py = y; var turn = 0f; var hit = 0f }
class DoggyHappening(val event: DoggyEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object Doggy {
    const val W = 10f; const val H = 15f; const val GROUND = 13.6f; const val DOG = .7f; const val BEE = .17f; const val LINE = .13f; const val HOLD = 10f; const val INK = 16f; const val HZ = 120; const val G = 18f

    fun dome(cx: Float, base: Float, r: Float, from: Float = 0f, to: Float = PI.toFloat(), n: Int = 18) = (0..n).map { val a = from + (to - from) * it / n; (cx + r * cos(a)) to (base - LINE - r * sin(a)) }
    private fun ground() = DoggyBlock(W / 2, GROUND + .7f, W + 2f, 1.4f)
    private fun bar(l: Float, t: Float, r: Float, b: Float, turn: Float = 0f) = DoggyBlock((l + r) / 2, (t + b) / 2, r - l, b - t, turn)
    private val dogOn = { top: Float -> top - DOG }

    /** Hand-made shapes, each with a line known to keep the puppy safe. */
    val made: List<DoggyShape> = listOf(
        DoggyShape(5f, dogOn(GROUND), listOf(7.8f to 3f), listOf(ground()), dome(5f, GROUND, 1.7f), 10, "Open meadow"),
        DoggyShape(6.2f, dogOn(GROUND), listOf(1.8f to 8.5f), listOf(ground(), bar(0f, 9.4f, 2.6f, 10f)), dome(6.2f, GROUND, 1.7f), 12, "Low hive"),
        DoggyShape(4.5f, dogOn(9f), listOf(8.4f to 2.6f), listOf(ground(), bar(1.6f, 9f, 7.4f, 9.6f)), dome(4.5f, 9f, 1.7f), 12, "Up on a shelf"),
        DoggyShape(5f, dogOn(GROUND), listOf(5f to 2.4f), listOf(ground(), bar(0f, 11f, 3.5f, GROUND + .1f), bar(6.5f, 11f, 10f, GROUND + .1f)), listOf(2.8f to 10.84f, 7.2f to 10.84f), 14, "Snug in a hollow"),
        DoggyShape(5f, dogOn(10.4f), listOf(1.6f to 3.4f, 8.4f to 3.4f), listOf(ground(), bar(3.2f, 10.4f, 6.8f, GROUND + .1f)), dome(5f, 10.4f, 1.55f), 14, "On a tree stump"),
        DoggyShape(5f, dogOn(7f), listOf(5f to 12.6f), listOf(ground(), bar(2.2f, 7f, 7.8f, 7.6f)), dome(5f, 7f, 1.7f), 12, "Bees from below"),
        DoggyShape(4.4f, dogOn(GROUND), listOf(8.6f to 2.4f), listOf(ground(), bar(6.6f, 9.2f, 9.6f, 9.8f, -.35f), bar(.4f, 6.4f, 3.4f, 7f, .3f)), dome(4.4f, GROUND, 1.7f), 14, "Slides and slopes"),
        DoggyShape(5f, dogOn(GROUND), listOf(1.5f to 2.6f), listOf(ground(), bar(0f, 11.2f, 3f, GROUND + .1f), bar(7f, 11.2f, 10f, GROUND + .1f)), listOf(2.4f to 11.04f, 7.6f to 11.04f), 16, "A wide hollow"),
        DoggyShape(5f, dogOn(GROUND), listOf(9f to 9f), listOf(ground(), bar(2.6f, 10.5f, 7.4f, 11.1f)), dome(5f, GROUND, 1.6f), 14, "Under the roof"),
        DoggyShape(5f, dogOn(GROUND), listOf(1.5f to 3f, 8.5f to 3f), listOf(ground()), dome(5f, GROUND, 1.7f), 18, "Two hives"),
        DoggyShape(7f, dogOn(8.2f), listOf(1.8f to 12f), listOf(ground(), bar(5.1f, 8.2f, 8.9f, 8.8f), bar(1f, 4f, 4f, 4.6f)), dome(7f, 8.2f, 1.6f), 14, "Narrow ledge"),
        DoggyShape(3f, dogOn(GROUND), listOf(8.2f to 6f, 6f to 2f), listOf(ground(), bar(6.4f, 7.4f, 10f, 8f), bar(5.6f, 11.8f, 6.2f, GROUND + .1f)), dome(3f, GROUND, 1.7f), 18, "Busy garden")
    )

    fun stars(length: Float, shape: DoggyShape): Int { val k = length(shape.known); return if (length <= k * 1.2f + .5f) 3 else if (length <= k * 1.8f + 1f) 2 else 1 }
    fun length(p: List<Pair<Float, Float>>) = p.zipWithNext().sumOf { (a, b) -> hypot(b.first - a.first, b.second - a.second).toDouble() }.toFloat()
    fun new(level: Int, endless: Boolean, seed: Int) = DoggyState(level, endless, if (endless) seed else level * 389 + 1)

    /** The shape for a level (or for the n-th puppy of an endless run). Generated shapes are checked by playing them out with their known line. */
    fun shape(s: DoggyState): DoggyShape { val n = if (s.endless) s.saved + 13 else s.level; if (!s.endless && n <= made.size) return made[n - 1]
        val base = (if (s.endless) s.seed * 131 else 0) + n * 7717
        for (v in 0 until 6) { val sh = generate(n, base + v * 31); if (sure(sh)) return sh }
        return DoggyShape(5f, dogOn(GROUND), listOf(5f to 2.6f), listOf(ground()), dome(5f, GROUND, 1.7f), 12, "Open meadow")
    }

    /** True when the known line keeps the puppy safe against bees of several different flights. */
    fun sure(sh: DoggyShape, flights: Int = 3) = (0 until flights).all { DoggyRun(sh, it * 977 + 13).also { r -> r.drawKnown(); while (!r.over) r.step(1f / HZ) }.safe }

    private fun generate(n: Int, seed: Int): DoggyShape {
        val r = Random(seed); val bees = min(26, 12 + n / 6); val blocks = arrayListOf(ground()); val name: String
        val dogX: Float; val dogY: Float; val known: List<Pair<Float, Float>>
        when (r.nextInt(4)) {
            0 -> { dogX = 2.6f + r.nextFloat() * 4.8f; dogY = dogOn(GROUND); known = dome(dogX, GROUND, 1.7f); name = "Meadow" }
            1 -> { val top = 7f + r.nextFloat() * 4f; val l = .8f + r.nextFloat() * 3.2f; val wdt = 4.6f + r.nextFloat() * 1.2f; blocks += bar(l, top, min(9.6f, l + wdt), top + .6f); dogX = l + min(wdt, 9.6f - l) / 2; dogY = dogOn(top); known = dome(dogX, top, 1.7f); name = "Shelf" }
            2 -> { val wd = 2.8f + r.nextFloat() * 1.4f; val c = 3f + r.nextFloat() * 4f; val top = 10.6f + r.nextFloat() * 1f; blocks += bar(-.5f, top, c - wd / 2, GROUND + .1f); blocks += bar(c + wd / 2, top, 10.5f, GROUND + .1f); dogX = c; dogY = dogOn(GROUND); known = listOf((c - wd / 2 - .7f) to (top - LINE - .03f), (c + wd / 2 + .7f) to (top - LINE - .03f)); name = "Hollow" }
            else -> { val top = 9.8f + r.nextFloat() * 1.6f; val c = 3f + r.nextFloat() * 4f; blocks += bar(c - 1.8f, top, c + 1.8f, GROUND + .1f); dogX = c; dogY = dogOn(top); known = dome(c, top, 1.55f); name = "Stump" }
        }
        val hives = ArrayList<Pair<Float, Float>>(); repeat(if (n > 30 && r.nextFloat() < .4f) 2 else 1) { var hx: Float; var hy: Float; do { hx = .9f + r.nextFloat() * 8.2f; hy = 1.6f + r.nextFloat() * 5f } while (abs(hx - dogX) < 2.5f && hy > dogY - 6f); hives += hx to hy }
        // A few extra blocks to bounce the bees about, kept clear of the puppy, the line and the hives.
        repeat(r.nextInt(3)) { val bx = .8f + r.nextFloat() * 8.4f; val by = 2.5f + r.nextFloat() * 6f; val b = DoggyBlock(bx, by, 1.2f + r.nextFloat() * 1.8f, .5f, (r.nextFloat() - .5f) * .9f)
            val clear = hypot(bx - dogX, by - dogY) > 3.2f && hives.all { hypot(bx - it.first, by - it.second) > 1.8f } && known.all { hypot(bx - it.first, by - it.second) > 1.8f }; if (clear) blocks += b }
        return DoggyShape(dogX, dogY, hives, blocks, known, bees, name)
    }
}

class DoggyRun(val shape: DoggyShape, val seed: Int) {
    val ink = ArrayList<Pair<Float, Float>>()
    /** The line, once solid: points relative to its centre, and how the centre and the angle move. */
    var local: List<Pair<Float, Float>> = emptyList(); private set
    var cx = 0f; private set
    var cy = 0f; private set
    var angle = 0f; private set
    var pcx = 0f; private set
    var pcy = 0f; private set
    var pangle = 0f; private set
    private var vx = 0f; private var vy = 0f; private var w = 0f; private var mass = 1f; private var inertia = 1f; private var still = 0f
    var resting = false; private set
    val bees = ArrayList<DoggyBee>(); val events = ArrayList<DoggyHappening>()
    var drawn = false; private set
    var clock = 0f; private set
    var over = false; private set
    var safe = false; private set
    var stungAt: Pair<Float, Float>? = null; private set
    var length = 0f; private set
    private val rng = Random(seed); private var due = 0; private var spawnClock = .6f
    val left get() = max(0f, Doggy.HOLD - clock)
    val inkLeft get() = max(0f, Doggy.INK - length)

    /** True when a point (with a margin) is inside a block, the puppy or a hive, where no line may go. */
    fun blocked(x: Float, y: Float, m: Float = Doggy.LINE): Boolean = x < m || x > Doggy.W - m || y < m || y > Doggy.H - m ||
        shape.blocks.any { it.push(x, y).third > -m } || hypot(x - shape.dogX, y - shape.dogY) < Doggy.DOG + m || shape.hives.any { hypot(x - it.first, y - it.second) < .6f + m }

    /** Adds a point to the line being drawn; a segment that would pass through anything solid is skipped until the finger is clear. */
    fun draw(x: Float, y: Float): Boolean {
        if (drawn || inkLeft <= 0f) return false
        if (ink.isEmpty()) { if (blocked(x, y)) return false; ink += x to y; return true }
        val (lx, ly) = ink.last(); val d = hypot(x - lx, y - ly); if (d < .12f) return false
        val steps = (d / .08f).toInt().coerceAtLeast(1); for (i in 1..steps) { val k = i / steps.toFloat(); if (blocked(lx + (x - lx) * k, ly + (y - ly) * k)) return false }
        val use = min(d, inkLeft); val k = use / d; ink += (lx + (x - lx) * k) to (ly + (y - ly) * k); length += use; return true
    }

    /** Finger up: the line becomes solid and starts to fall, and the bees come out. */
    fun finish(): Boolean {
        if (drawn) return false
        if (ink.size < 2) { if (ink.size == 1) { val (x, y) = ink[0]; ink += (x + .01f) to y } else return false }
        // Even out the points so the line's weight is spread along it.
        val pts = ArrayList<Pair<Float, Float>>(); pts += ink[0]; var carry = 0f
        for ((a, b) in ink.zipWithNext()) { val d = hypot(b.first - a.first, b.second - a.second); var t = .18f - carry; while (t <= d) { pts += (a.first + (b.first - a.first) * t / d) to (a.second + (b.second - a.second) * t / d); t += .18f }; carry = d - (t - .18f) }
        if (pts.last() != ink.last()) pts += ink.last()
        cx = pts.sumOf { it.first.toDouble() }.toFloat() / pts.size; cy = pts.sumOf { it.second.toDouble() }.toFloat() / pts.size
        local = pts.map { (it.first - cx) to (it.second - cy) }; mass = pts.size.toFloat(); inertia = local.sumOf { (it.first * it.first + it.second * it.second).toDouble() }.toFloat() + mass * .05f
        angle = 0f; pcx = cx; pcy = cy; pangle = 0f; drawn = true; due = shape.bees; events += DoggyHappening(DoggyEvent.DRAWN, cx, cy); return true
    }

    fun drawKnown() { for (p in shape.known) { if (ink.isEmpty()) ink += p else { val l = ink.last(); length += hypot(p.first - l.first, p.second - l.second); ink += p } }; finish() }

    /** Where a point of the line is now. */
    fun world(i: Int, a: Float = angle, x: Float = cx, y: Float = cy): Pair<Float, Float> { val (lx, ly) = local[i]; val c = cos(a); val s = sin(a); return (x + lx * c - ly * s) to (y + lx * s + ly * c) }

    fun step(dt: Float) {
        pcx = cx; pcy = cy; pangle = angle
        for (b in bees) { b.px = b.x; b.py = b.y }
        if (!drawn || over) return
        clock += dt
        if (!resting) for (k in 0 until 2) body(dt / 2)
        spawnClock -= dt
        if (due > 0 && spawnClock <= 0f) { val (hx, hy) = shape.hives[due % shape.hives.size]; val a = rng.nextFloat() * 6.283f; bees += DoggyBee(hx + cos(a) * .4f, hy + sin(a) * .3f, cos(a) * 2.5f, sin(a) * 2.5f); due--; spawnClock = .12f; events += DoggyHappening(DoggyEvent.BEE, hx, hy) }
        for (b in bees) bee(b, dt)
        if (stungAt != null) { over = true; events += DoggyHappening(DoggyEvent.STUNG, stungAt!!.first, stungAt!!.second); return }
        if (clock >= Doggy.HOLD) { over = true; safe = true; events += DoggyHappening(DoggyEvent.SAFE) }
    }

    /** One step of the falling line: gravity, then pushes from every block it touches, with friction, until it settles. */
    private fun body(dt: Float) {
        vy += Doggy.G * dt; vx *= .999f; w *= .995f
        repeat(6) { var deepest = 0f; var nxD = 0f; var nyD = 0f
            for (i in local.indices) { val (px, py) = world(i); val rx = px - cx; val ry = py - cy
                for ((nx, ny, depth) in contacts(px, py)) {
                    if (depth > deepest) { deepest = depth; nxD = nx; nyD = ny }
                    val pvx = vx - w * ry; val pvy = vy + w * rx; val vn = pvx * nx + pvy * ny
                    if (vn < 0f) { val rn = rx * ny - ry * nx; val j = -(1.15f) * vn / (1f / mass + rn * rn / inertia); vx += j * nx / mass; vy += j * ny / mass; w += rn * j / inertia
                        val tx = -ny; val ty = nx; val vt = (vx - w * ry) * tx + (vy + w * rx) * ty; val rt = rx * ty - ry * tx; var jt = -vt / (1f / mass + rt * rt / inertia); val lim = .7f * j; jt = jt.coerceIn(-lim, lim); vx += jt * tx / mass; vy += jt * ty / mass; w += rt * jt / inertia }
                } }
            if (deepest > .002f) { cx += nxD * deepest * .6f; cy += nyD * deepest * .6f }
        }
        cx += vx * dt; cy += vy * dt; angle += w * dt
        val moving = abs(vx) + abs(vy) + abs(w) * 2f
        if (moving < .25f && clock > .4f) { still += dt; if (still > .35f) { resting = true; vx = 0f; vy = 0f; w = 0f; events += DoggyHappening(DoggyEvent.LAND, cx, cy) } } else still = 0f
        if (cy > Doggy.H + 4f) resting = true
    }

    private fun contacts(px: Float, py: Float): List<Triple<Float, Float, Float>> {
        val out = ArrayList<Triple<Float, Float, Float>>(2); val r = Doggy.LINE
        for (b in shape.blocks) { val (nx, ny, d) = b.push(px, py); if (d > -r) out += Triple(nx, ny, d + r) }
        val dx = px - shape.dogX; val dy = py - shape.dogY; val d = hypot(dx, dy); if (d < Doggy.DOG + r && d > 1e-4f) out += Triple(dx / d, dy / d, Doggy.DOG + r - d)
        if (px < r) out += Triple(1f, 0f, r - px); if (px > Doggy.W - r) out += Triple(-1f, 0f, px - (Doggy.W - r))
        return out
    }

    /** A bee flies at the puppy with a wobble, bouncing off the walls, the blocks and the line. */
    private fun bee(b: DoggyBee, dt: Float) {
        b.hit = max(0f, b.hit - dt)
        val dx = shape.dogX - b.x; val dy = shape.dogY - b.y; val d = max(.01f, hypot(dx, dy))
        b.turn += (rng.nextFloat() - .5f) * dt * 9f; val pull = 7f
        b.vx += (dx / d * pull + cos(b.turn) * 4f) * dt; b.vy += (dy / d * pull + sin(b.turn) * 4f) * dt
        val sp = hypot(b.vx, b.vy); val top = 4.2f; val low = 2.6f; if (sp > top) { b.vx *= top / sp; b.vy *= top / sp } else if (sp < low && sp > 0f) { b.vx *= low / sp; b.vy *= low / sp }
        b.x += b.vx * dt; b.y += b.vy * dt
        val r = Doggy.BEE
        if (b.x < r) { b.x = r; b.vx = abs(b.vx) }; if (b.x > Doggy.W - r) { b.x = Doggy.W - r; b.vx = -abs(b.vx) }; if (b.y < r) { b.y = r; b.vy = abs(b.vy) }; if (b.y > Doggy.H - r) { b.y = Doggy.H - r; b.vy = -abs(b.vy) }
        for (k in shape.blocks) { val (nx, ny, dd) = k.push(b.x, b.y); if (dd > -r) bounce(b, nx, ny, dd + r) }
        if (local.isNotEmpty()) { var best = 9f; var bnx = 0f; var bny = 0f
            for (i in 0 until local.size - 1) { val (ax, ay) = world(i); val (bx, by) = world(i + 1); val ex = bx - ax; val ey = by - ay; val l = ex * ex + ey * ey; val t = if (l < 1e-6f) 0f else (((b.x - ax) * ex + (b.y - ay) * ey) / l).coerceIn(0f, 1f); val qx = b.x - (ax + ex * t); val qy = b.y - (ay + ey * t); val q = hypot(qx, qy); if (q < best) { best = q; bnx = qx; bny = qy } }
            if (best < r + Doggy.LINE) { val n = max(best, 1e-4f); bounce(b, bnx / n, bny / n, r + Doggy.LINE - best); if (b.hit <= 0f) { events += DoggyHappening(DoggyEvent.BOUNCE, b.x, b.y); b.hit = .3f } } }
        if (hypot(b.x - shape.dogX, b.y - shape.dogY) < Doggy.DOG + r * .6f && stungAt == null) stungAt = b.x to b.y
    }
    private fun bounce(b: DoggyBee, nx: Float, ny: Float, depth: Float) { b.x += nx * depth; b.y += ny * depth; val vn = b.vx * nx + b.vy * ny; if (vn < 0f) { b.vx -= 1.7f * vn * nx; b.vy -= 1.7f * vn * ny } }
}
