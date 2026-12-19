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
 * Fill the Glass: a tap above lets out water when the player lifts the finger after drawing one line. The line stays
 * where it was drawn, and the water runs along it, round the blocks and into the glass. The level is won when the water
 * in the glass reaches the mark. A shorter line earns more stars. Field [GlassFill.W] by [GlassFill.H], y grows downward.
 * Every level, made by hand or generated, comes with a line known to fill the glass, checked by running the water.
 */
@Serializable data class GlassFillState(val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val filled: Int = 0, val tries: Int = 0) {
    val isUsable get() = level >= 1 && filled >= 0 && tries >= 0
}

/** A solid block: a rectangle centred at ([x], [y]) turned by [turn] radians. */
@Serializable data class GlassBlock(val x: Float, val y: Float, val w: Float, val h: Float, val turn: Float = 0f) {
    val corners: List<Pair<Float, Float>> get() { val c = cos(turn); val s = sin(turn); return listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (a, b) -> val lx = a * w / 2; val ly = b * h / 2; (x + lx * c - ly * s) to (y + lx * s + ly * c) } }
    fun inside(px: Float, py: Float, m: Float): Boolean { val c = cos(turn); val s = sin(turn); val dx = px - x; val dy = py - y; val lx = dx * c + dy * s; val ly = -dx * s + dy * c; return abs(lx) < w / 2 + m && abs(ly) < h / 2 + m }
}

/** The glass: bottom middle at ([x], [bottom]); [base] wide at the foot, [mouth] wide at the top, [tall] high. [need] drops fill it to the mark. */
@Serializable data class GlassCup(val x: Float, val bottom: Float, val base: Float, val mouth: Float, val tall: Float, val need: Int) {
    fun halfAt(y: Float) = (base + (mouth - base) * ((bottom - y) / tall).coerceIn(0f, 1f)) / 2
    fun holds(px: Float, py: Float) = py <= bottom && py >= bottom - tall && abs(px - x) < halfAt(py)
    /** Height of the mark above the bottom, from the room [need] drops take. */
    fun markHeight(r: Float): Float { val each = (2 * r) * (2 * r) * .80f; var h = 0f; var area = 0f; val step = .01f; while (area < need * each && h < tall) { area += (base + (mouth - base) * h / tall) * step; h += step }; return min(h, tall * .96f) }
}

@Serializable data class GlassLevel(val tapX: Float, val tapY: Float, val cup: GlassCup, val blocks: List<GlassBlock>, val known: List<Pair<Float, Float>>, val drops: Int, val name: String = "")

enum class GlassEvent { POUR, HIT, IN, FULL, DONE, SHORT }
class GlassHappening(val event: GlassEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object GlassFill {
    const val W = 10f; const val H = 15f; const val FLOOR = 13.8f; const val R = .15f; const val LINE = .12f; const val HZ = 120; const val G = 22f; const val WALL = .14f

    private fun cup(x: Float, bottom: Float = FLOOR, need: Int = 50, wide: Float = 1f) = GlassCup(x, bottom, 1.35f * wide, 1.75f * wide, 2.3f, need)
    private fun bar(l: Float, t: Float, r: Float, b: Float, turn: Float = 0f) = GlassBlock((l + r) / 2, (t + b) / 2, r - l, b - t, turn)

    /** Hand-made glasses, each with a line known to fill it. */
    private val raw: List<GlassLevel> = listOf(
        GlassLevel(2.4f, 1.6f, cup(6.6f), emptyList(), listOf(1.5f to 6.2f, 4.2f to 7.4f, 6.4f to 8.6f), 70, "First pour"),
        GlassLevel(7.6f, 1.6f, cup(2.8f), emptyList(), listOf(8.6f to 5.6f, 5.6f to 7.6f, 3.2f to 9.2f), 70, "The other way"),
        GlassLevel(6.6f, 1.6f, cup(1.8f, need = 45), listOf(bar(5.6f, 9.4f, 8.2f, 10.0f)), listOf(7.6f to 5.6f, 5.0f to 7.3f), 70, "Mind the shelf"),
        GlassLevel(2.2f, 1.6f, cup(7.4f, 10.4f), listOf(bar(5.8f, 10.4f, 9.4f, 11.0f)), listOf(1.4f to 5.0f, 4.4f to 6.4f, 7.2f to 7.4f), 72, "Up on the shelf"),
        GlassLevel(7.8f, 1.6f, cup(2.6f), listOf(bar(4.6f, 8.4f, 7.2f, 9.0f, .25f)), listOf(8.8f to 4.6f, 6.4f to 5.6f), 72, "A slide in the way"),
        GlassLevel(4.6f, 1.6f, cup(8.0f, need = 55, wide = 1.1f), listOf(bar(3.4f, 7.4f, 6.6f, 8.0f, -.3f)), listOf(3.6f to 4.2f, 6.2f to 5.4f, 7.7f to 6.8f, 7.8f to 9.4f), 80, "Past the slide"),
        GlassLevel(1.8f, 1.6f, cup(8.2f, 11.6f), listOf(bar(6.8f, 11.6f, 9.8f, 12.2f), bar(3.4f, 9.6f, 5.4f, 10.2f)), listOf(1.0f to 4.6f, 5.0f to 6.6f, 8.0f to 8.0f), 72, "Over the step"),
        GlassLevel(8.2f, 1.6f, cup(4.6f, need = 46), listOf(bar(2.0f, 6.2f, 4.4f, 6.8f, -.2f), bar(6.4f, 8.6f, 9.6f, 9.2f, .2f)), listOf(9.2f to 4.0f, 7.0f to 5.0f, 5.6f to 6.4f, 4.6f to 9.4f), 88, "Busy kitchen")
    )

    /** The hand-made glasses, each line aimed (once, when first asked for) so its water lands in the glass. */
    val made: List<GlassLevel> = object : AbstractList<GlassLevel>() { private val cache = arrayOfNulls<GlassLevel>(raw.size)
        override val size get() = raw.size
        override fun get(index: Int): GlassLevel = cache[index] ?: aim(raw[index]).also { cache[index] = it } }

    /** Stretches or shrinks a known line about its start until the water leaving its end falls into the glass mouth. */
    fun aim(lv: GlassLevel): GlassLevel {
        var known = lv.known; val cup = lv.cup; val top = cup.bottom - cup.tall; val x0 = known.first().first
        repeat(9) {
            val r = GlassRun(lv.copy(known = known), 3); r.drawKnown()
            var sum = 0f; var n = 0; val seen = BooleanArray(lv.drops); var t = 0
            while (n < 24 && t++ < HZ * 8) { r.step(1f / HZ)
                for (i in 0 until r.count) if (!seen[i] && r.alive[i] && r.ys[i] >= top - .1f && r.py[i] < top - .1f) { seen[i] = true; sum += r.xs[i]; n++ } }
            if (n < 6) return lv.copy(known = known)
            val miss = cup.x - sum / n; if (abs(miss) < .2f) return lv.copy(known = known)
            // First lengthen or shorten the last stretch, which is where the water leaves the line.
            val a = known[known.size - 2]; val b = known.last(); val dx = b.first - a.first; val dy = b.second - a.second
            var kMax = 3f; if (dy > .01f) kMax = min(kMax, (top - .6f - a.second) / dy)
            val k = if (abs(dx) > .3f) (dx + miss * .9f) / dx else -1f
            known = if (k > .25f && kMax > .25f) known.dropLast(1) + ((a.first + dx * min(k, kMax)).coerceIn(.3f, W - .3f) to (a.second + dy * min(k, kMax)).coerceIn(.3f, H - .3f))
                else if (known.size > 2) known.dropLast(1)
                else { val span = b.first - x0; if (abs(span) < .3f) return lv.copy(known = known); val s = ((span + miss * .9f) / span).coerceIn(.4f, 1.6f); known.map { (x, y) -> (x0 + (x - x0) * s).coerceIn(.3f, W - .3f) to y } }
        }
        return lv.copy(known = known)
    }

    fun new(level: Int, endless: Boolean, seed: Int) = GlassFillState(level, endless, if (endless) seed else level * 457 + 3)

    fun level(s: GlassFillState): GlassLevel { val n = if (s.endless) s.filled + made.size + 1 else s.level; if (!s.endless && n <= made.size) return made[n - 1]
        val base = (if (s.endless) s.seed * 131 else 0) + n * 6007
        for (v in 0 until 8) { val lv = aim(generate(n, base + v * 37)); if (sure(lv)) return lv }
        return made[(n - 1) % made.size]
    }

    fun ink(lv: GlassLevel) = max(7f, length(lv.known) * 1.8f + 1.5f)
    fun length(p: List<Pair<Float, Float>>) = p.zipWithNext().sumOf { (a, b) -> hypot(b.first - a.first, b.second - a.second).toDouble() }.toFloat()
    fun stars(used: Float, lv: GlassLevel): Int { val k = length(lv.known); return if (used <= k * 1.3f + .6f) 3 else if (used <= k * 1.6f + 1f) 2 else 1 }

    /** True when the known line fills the glass with water of several different spills. */
    fun sure(lv: GlassLevel, tries: Int = 2) = (0 until tries).all { GlassRun(lv, it * 991 + 7).also { r -> r.drawKnown(); var n = 0; while (!r.over && n++ < HZ * 20) r.step(1f / HZ) }.let { r -> r.won && r.inGlass >= lv.cup.need + 3 } }

    private fun generate(n: Int, seed: Int): GlassLevel {
        val r = Random(seed); val left = r.nextBoolean(); val tapX = if (left) 1.6f + r.nextFloat() * 1.6f else 6.8f + r.nextFloat() * 1.6f
        val shelf = n > 10 && r.nextFloat() < .35f; val cupX = if (left) 6.2f + r.nextFloat() * 2.2f else 1.8f + r.nextFloat() * 2.2f
        val bottom = if (shelf) 10.4f + r.nextFloat() * 1.6f else FLOOR; val blocks = ArrayList<GlassBlock>()
        if (shelf) blocks += bar(cupX - 1.6f, bottom, cupX + 1.6f, bottom + .6f)
        val need = (46 + min(14, n / 4) + r.nextInt(6)).coerceAtMost(62); val cup = cup(cupX, bottom, need, if (r.nextFloat() < .3f) .9f else 1f)
        // A ramp from under the tap to just over the glass mouth.
        val dir = if (left) 1f else -1f; val y0 = 4.2f + r.nextFloat() * 1.4f; val endY = bottom - cup.tall - 1.1f - r.nextFloat() * .8f
        val start = (tapX - dir * 1.0f) to y0; val end = (cupX - dir * .25f) to min(endY, y0 + 4.5f)
        val mid = (start.first + (end.first - start.first) * .5f) to (start.second + (end.second - start.second) * .5f + .2f)
        val known = listOf(start, mid, end)
        // Blocks to steer round, kept clear of the known line, the tap's stream and the glass.
        repeat(if (n > 14) 1 + r.nextInt(2) else r.nextInt(2)) {
            val bw = 1.4f + r.nextFloat() * 1.8f; val bx = 1f + r.nextFloat() * 8f; val by = 3f + r.nextFloat() * 8f; val b = GlassBlock(bx, by, bw, .5f, (r.nextFloat() - .5f) * .8f)
            val clear = segDist(known, bx, by) > bw / 2 + 1.0f && abs(bx - tapX) > bw / 2 + .9f && hypot(bx - cupX, by - (bottom - 1.2f)) > 2.6f && abs(bx - cupX) > bw / 2 + 1.1f
            if (clear) blocks += b }
        return GlassLevel(tapX, 1.6f, cup, blocks, known, need + 30 + r.nextInt(8), listOf("Kitchen", "Counter", "Morning tea", "Fresh glass", "Lemon water")[r.nextInt(5)])
    }

    fun segDist(p: List<Pair<Float, Float>>, x: Float, y: Float): Float { var best = 99f; for ((a, b) in p.zipWithNext()) best = min(best, segPoint(a.first, a.second, b.first, b.second, x, y)); return best }
    fun segPoint(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Float { val ex = bx - ax; val ey = by - ay; val l = ex * ex + ey * ey; val t = if (l < 1e-6f) 0f else (((px - ax) * ex + (py - ay) * ey) / l).coerceIn(0f, 1f); return hypot(px - (ax + ex * t), py - (ay + ey * t)) }
}

/** One go at a glass: the line being drawn, then the water running. */
class GlassRun(val level: GlassLevel, seed: Int) {
    val ink = ArrayList<Pair<Float, Float>>()
    var drawn = false; private set
    var length = 0f; private set
    val inkMax = GlassFill.ink(level)
    val inkLeft get() = max(0f, inkMax - length)
    var count = 0; private set
    var xs = FloatArray(level.drops); var ys = FloatArray(level.drops); var px = FloatArray(level.drops); var py = FloatArray(level.drops)
    private val vx = FloatArray(level.drops); private val vy = FloatArray(level.drops)
    val alive = BooleanArray(level.drops)
    var clock = 0f; private set
    var over = false; private set
    var won = false; private set
    var inGlass = 0; private set
    private var still = 0f; private var hitClock = 0f; private val rng = Random(seed)
    val events = ArrayList<GlassHappening>()
    /** Walls of the glass and the player's line, as segments with a thickness. */
    private val walls = ArrayList<FloatArray>()
    private var fullSaid = false
    private var fullFor = 0f

    init {
        val c = level.cup; val bl = c.x - c.base / 2; val br = c.x + c.base / 2; val tl = c.x - c.mouth / 2; val tr = c.x + c.mouth / 2; val top = c.bottom - c.tall; val wt = GlassFill.WALL
        walls += floatArrayOf(bl - wt / 2, c.bottom, tl - wt / 2, top, wt); walls += floatArrayOf(br + wt / 2, c.bottom, tr + wt / 2, top, wt); walls += floatArrayOf(bl - wt / 2, c.bottom + wt / 2, br + wt / 2, c.bottom + wt / 2, wt)
    }

    fun blocked(x: Float, y: Float, m: Float = GlassFill.LINE): Boolean = x < m || x > GlassFill.W - m || y < m || y > GlassFill.H - m || level.blocks.any { it.inside(x, y, m) }

    /** Adds a point to the line being drawn; a stretch through a block is skipped until the finger is clear. */
    fun draw(x: Float, y: Float): Boolean {
        if (drawn || inkLeft <= 0f) return false
        if (ink.isEmpty()) { if (blocked(x, y)) return false; ink += x to y; return true }
        val (lx, ly) = ink.last(); val d = hypot(x - lx, y - ly); if (d < .14f) return false
        val steps = (d / .08f).toInt().coerceAtLeast(1); for (i in 1..steps) { val k = i / steps.toFloat(); if (blocked(lx + (x - lx) * k, ly + (y - ly) * k)) return false }
        val use = min(d, inkLeft); val k = use / d; ink += (lx + (x - lx) * k) to (ly + (y - ly) * k); length += use; return true
    }

    /** Finger up: the line sets and the tap opens. */
    fun finish(): Boolean {
        if (drawn) return false
        if (ink.size == 1) ink += (ink[0].first + .02f) to ink[0].second
        for ((a, b) in ink.zipWithNext()) walls += floatArrayOf(a.first, a.second, b.first, b.second, GlassFill.LINE)
        drawn = true; events += GlassHappening(GlassEvent.POUR, level.tapX, level.tapY); return true
    }

    fun drawKnown() { for (p in level.known) { if (ink.isEmpty()) ink += p else { val l = ink.last(); length += hypot(p.first - l.first, p.second - l.second); ink += p } }; finish() }

    private val rate = 34f
    fun step(dt: Float) {
        for (i in 0 until count) { px[i] = xs[i]; py[i] = ys[i] }
        if (!drawn || over) return
        clock += dt; hitClock -= dt
        // The tap lets drops out at a steady rate with a little wobble.
        val due = min(level.drops, ((clock - .25f) * rate).toInt().coerceAtLeast(0))
        while (count < due) { val i = count; xs[i] = level.tapX + (rng.nextFloat() - .5f) * .22f; ys[i] = level.tapY + .5f; vx[i] = (rng.nextFloat() - .5f) * .3f; vy[i] = 2.5f; px[i] = xs[i]; py[i] = ys[i]; alive[i] = true; count++ }
        repeat(2) { sub(dt / 2) }
        // Count what is in the glass.
        var n = 0; var moving = 0f; var live = 0
        for (i in 0 until count) if (alive[i]) { live++; moving += abs(vx[i]) + abs(vy[i]); if (level.cup.holds(xs[i], ys[i])) n++ }
        if (n > inGlass && n % 6 == 0) events += GlassHappening(GlassEvent.IN, level.cup.x, level.cup.bottom - .5f, n)
        inGlass = n
        if (!fullSaid && inGlass >= level.cup.need) { fullSaid = true; events += GlassHappening(GlassEvent.FULL, level.cup.x, level.cup.bottom - level.cup.tall) }
        val allOut = count >= level.drops
        if (allOut) { if (live == 0 || moving / max(1, live) < .35f) still += dt else still = 0f }
        // A spill can keep rolling long after the glass is full. Wait for the tap
        // to stop and the water to stay above the mark, even if other drops move.
        fullFor = if (allOut && inGlass >= level.cup.need) fullFor + dt else 0f
        if (allOut && (fullFor >= .75f || still > .5f || clock > level.drops / rate + 9f)) {
            over = true
            won = inGlass >= level.cup.need
            events += GlassHappening(if (won) GlassEvent.DONE else GlassEvent.SHORT, level.cup.x, level.cup.bottom, inGlass)
        }
    }

    private val cell = GlassFill.R * 2.2f; private val gw = (GlassFill.W / cell).toInt() + 2; private val gh = (GlassFill.H / cell).toInt() + 4
    private val head = IntArray(gw * gh); private val next = IntArray(level.drops)

    private fun sub(dt: Float) {
        val g = GlassFill.G; val r = GlassFill.R
        for (i in 0 until count) if (alive[i]) { vy[i] += g * dt; vx[i] *= .999f; xs[i] += vx[i] * dt; ys[i] += vy[i] * dt }
        // Drops push each other apart and share their speed a little, which makes them flow like water.
        head.fill(-1)
        for (i in 0 until count) if (alive[i]) { val cx = (xs[i] / cell).toInt().coerceIn(0, gw - 1); val cy = ((ys[i] + 2f) / cell).toInt().coerceIn(0, gh - 1); val c = cy * gw + cx; next[i] = head[c]; head[c] = i }
        val d0 = r * 2f
        for (i in 0 until count) { if (!alive[i]) continue; val cx = (xs[i] / cell).toInt().coerceIn(0, gw - 1); val cy = ((ys[i] + 2f) / cell).toInt().coerceIn(0, gh - 1)
            for (oy in -1..1) for (ox in -1..1) { val nx = cx + ox; val ny = cy + oy; if (nx !in 0 until gw || ny !in 0 until gh) continue; var j = head[ny * gw + nx]
                while (j >= 0) { if (j > i) { val dx = xs[j] - xs[i]; val dy = ys[j] - ys[i]; val dd = dx * dx + dy * dy
                    if (dd < d0 * d0 && dd > 1e-8f) { val d = sqrt(dd); val push = (d0 - d) * .5f; val ux = dx / d; val uy = dy / d
                        xs[i] -= ux * push; ys[i] -= uy * push; xs[j] += ux * push; ys[j] += uy * push
                        val rv = (vx[j] - vx[i]) * ux + (vy[j] - vy[i]) * uy; if (rv < 0f) { val k = rv * .5f; vx[i] += ux * k; vy[i] += uy * k; vx[j] -= ux * k; vy[j] -= uy * k }
                        // A little stickiness: neighbours move alike.
                        val mx = (vx[i] + vx[j]) * .5f; val my = (vy[i] + vy[j]) * .5f; vx[i] += (mx - vx[i]) * .02f; vy[i] += (my - vy[i]) * .02f; vx[j] += (mx - vx[j]) * .02f; vy[j] += (my - vy[j]) * .02f } }
                    j = next[j] } } }
        // Walls, the line and the blocks.
        for (i in 0 until count) { if (!alive[i]) continue
            for (w in walls) collideSeg(i, w[0], w[1], w[2], w[3], w[4] / 2 + r)
            for (b in level.blocks) collideBlock(i, b, r)
            if (ys[i] > GlassFill.FLOOR - r && ys[i] < GlassFill.FLOOR + .6f) { ys[i] = GlassFill.FLOOR - r; if (vy[i] > 0f) vy[i] = -vy[i] * .05f; vx[i] *= .96f }
            if (xs[i] < r) { xs[i] = r; vx[i] = abs(vx[i]) * .2f }; if (xs[i] > GlassFill.W - r) { xs[i] = GlassFill.W - r; vx[i] = -abs(vx[i]) * .2f }
            if (ys[i] > GlassFill.H + 1f) alive[i] = false }
    }

    private fun collideSeg(i: Int, ax: Float, ay: Float, bx: Float, by: Float, rad: Float) {
        val ex = bx - ax; val ey = by - ay; val l = ex * ex + ey * ey; val t = if (l < 1e-8f) 0f else (((xs[i] - ax) * ex + (ys[i] - ay) * ey) / l).coerceIn(0f, 1f)
        val qx = xs[i] - (ax + ex * t); val qy = ys[i] - (ay + ey * t); val dd = qx * qx + qy * qy; if (dd >= rad * rad) return
        val d = sqrt(dd); val nx: Float; val ny: Float
        if (d < 1e-5f) { val len = sqrt(l).coerceAtLeast(1e-5f); nx = ey / len; ny = -ex / len } else { nx = qx / d; ny = qy / d }
        xs[i] += nx * (rad - d); ys[i] += ny * (rad - d)
        val vn = vx[i] * nx + vy[i] * ny; if (vn < 0f) { vx[i] -= vn * nx * 1.05f; vy[i] -= vn * ny * 1.05f; if (vn < -3f && hitClock <= 0f) { hitClock = .12f; events += GlassHappening(GlassEvent.HIT, xs[i], ys[i]) } }
        vx[i] *= .998f; vy[i] *= .998f
    }

    private fun collideBlock(i: Int, b: GlassBlock, r: Float) {
        val c = cos(b.turn); val s = sin(b.turn); val dx = xs[i] - b.x; val dy = ys[i] - b.y; val lx = dx * c + dy * s; val ly = -dx * s + dy * c
        val hx = b.w / 2 + r; val hy = b.h / 2 + r; if (abs(lx) >= hx || abs(ly) >= hy) return
        val ox = hx - abs(lx); val oy = hy - abs(ly); val nlx: Float; val nly: Float; val depth: Float
        if (ox < oy) { nlx = if (lx < 0) -1f else 1f; nly = 0f; depth = ox } else { nlx = 0f; nly = if (ly < 0) -1f else 1f; depth = oy }
        val nx = nlx * c - nly * s; val ny = nlx * s + nly * c; xs[i] += nx * depth; ys[i] += ny * depth
        val vn = vx[i] * nx + vy[i] * ny; if (vn < 0f) { vx[i] -= vn * nx * 1.05f; vy[i] -= vn * ny * 1.05f }
    }
}
