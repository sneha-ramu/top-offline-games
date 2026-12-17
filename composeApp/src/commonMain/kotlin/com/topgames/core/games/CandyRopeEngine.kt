package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Candy Rope: a sweet hangs on ropes from pins. Swipe across a rope to cut it; the sweet swings and falls. Get it into
 * the little creature's mouth, picking up the three stars on the way. Bubbles lift the sweet (tap to pop them), air
 * cushions blow it (tap them), spikes break it. Field [CandyRope.W] by [CandyRope.H], y grows downward.
 * Every level is built by playing out a plan (which rope to cut when, when to pop or puff): the creature is placed where
 * the sweet falls and the stars along its way, and the plan is played again to check it, so every level can be won with
 * all three stars.
 */
@Serializable data class CandyRopeState(val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val fed: Int = 0, val tries: Int = 0) {
    val isUsable get() = level >= 1 && fed >= 0 && tries >= 0
}

@Serializable data class RopePin(val x: Float, val y: Float, val len: Float)
@Serializable data class RopeCushion(val x: Float, val y: Float, val dir: Float)
@Serializable data class RopeSpikes(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
/** A step of the plan: [kind] 0 cuts rope [index] next to the sweet, 1 pops the bubble, 2 puffs cushion [index]. */
@Serializable data class RopeAction(val t: Float, val kind: Int, val index: Int)

@Serializable data class RopeLevel(
    val candyX: Float, val candyY: Float, val pins: List<RopePin>, val mouthX: Float, val mouthY: Float, val stars: List<Pair<Float, Float>>,
    val bubbles: List<Pair<Float, Float>> = emptyList(), val cushions: List<RopeCushion> = emptyList(), val spikes: List<RopeSpikes> = emptyList(),
    val plan: List<RopeAction> = emptyList(), val name: String = ""
)

enum class RopeEvent { CUT, STAR, BUBBLE, POP, PUFF, NEAR, EAT, BREAK, LOST }
class RopeHappening(val event: RopeEvent, val x: Float = 0f, val y: Float = 0f, val index: Int = 0)

object CandyRope {
    const val W = 10f; const val H = 15f; const val CANDY = .42f; const val SEG = .32f; const val HZ = 120; const val G = 15f
    const val EAT = .85f; const val STAR = .72f; const val BUBBLE = .85f; const val PUFF_REACH = 4.6f

    fun new(level: Int, endless: Boolean, seed: Int) = CandyRopeState(level, endless, if (endless) seed else level * 811 + 5)

    private val names = listOf("Sweet start", "Swing low", "Two ropes", "Let it swing", "Three pins", "Up and away", "Pick them up", "Mind the spikes", "Puff", "Tricky swing")

    fun level(s: CandyRopeState): RopeLevel {
        val n = if (s.endless) s.fed + 12 else s.level
        val base = (if (s.endless) s.seed * 173 else 0) + n * 4219
        for (v in 0 until 40) { val lv = generate(n, base + v * 53) ?: continue; if (sure(lv)) return lv }
        return generate(1, 4219) ?: error("no level")
    }

    /** True when the level's own plan feeds the creature and picks up all three stars. */
    fun sure(lv: RopeLevel): Boolean { val r = CandyRun(lv); r.follow = true; var k = 0; while (!r.over && k++ < HZ * 14) r.step(1f / HZ); return r.fed && r.starsGot == 3 }

    /** Builds a level by playing a plan; null when the sweet does not end up somewhere good. */
    fun generate(n: Int, seed: Int): RopeLevel? {
        val r = Random(seed)
        val ropes = when { n <= 2 -> 1; n <= 5 -> 1 + r.nextInt(2); else -> 1 + r.nextInt(3) }.let { if (n == 3 || n == 4) 2 else it }
        val cx = 2.6f + r.nextFloat() * 4.8f; val cy = 3.6f + r.nextFloat() * 1.6f
        val pins = ArrayList<RopePin>()
        for (i in 0 until ropes) {
            val a = if (n == 1) PI.toFloat() / 2 else (25f + r.nextFloat() * 130f) * PI.toFloat() / 180f; val len = 1.4f + r.nextFloat() * 2.0f
            val ax = (cx + cos(a) * len).coerceIn(.5f, W - .5f); val ay = (cy - sin(a) * len).coerceAtLeast(.6f)
            if (pins.any { hypot(it.x - ax, it.y - ay) < 1.2f }) return null
            pins += RopePin(ax, ay, hypot(ax - cx, ay - cy) * (1f + r.nextFloat() * .06f))
        }
        // Let the sweet come to rest on its ropes.
        val rest = CandyRun(RopeLevel(cx, cy, pins, -9f, -9f, emptyList())); rest.calm = true; repeat(HZ * 4) { rest.step(1f / HZ) }
        val sx = rest.cx; val sy = rest.cy; if (sy > 8.5f) return null
        val wantBubble = n >= 6 && r.nextFloat() < .38f; val wantCushion = n >= 9 && !wantBubble && r.nextFloat() < .45f
        val order = pins.indices.shuffled(r); val plan = ArrayList<RopeAction>(); var t = .6f
        for (i in order) { plan += RopeAction(t, 0, i); t += .25f + r.nextFloat() * .9f }
        val lastCut = plan.last().t
        // Play it, adding the bubble or cushion where the sweet happens to be.
        val try1 = CandyRun(RopeLevel(sx, sy, pins, -9f, -9f, emptyList(), plan = plan)); try1.follow = true
        val path = ArrayList<Triple<Float, Float, Float>>(); var bubble: Pair<Float, Float>? = null; var cushion: RopeCushion? = null
        val bubbleAt = lastCut + .25f + r.nextFloat() * .4f; val popAfter = .6f + r.nextFloat() * .7f; val puffAt = lastCut + .15f + r.nextFloat() * .35f
        var k = 0; var end: Pair<Float, Float>? = null
        while (k++ < HZ * 9) {
            if (wantBubble && bubble == null && try1.clock >= bubbleAt) { if (try1.cy < 3f || try1.cy > 11f || hypot(try1.cx - sx, try1.cy - sy) < 1.8f) return null; bubble = try1.cx to try1.cy; try1.addBubble(try1.cx, try1.cy); try1.addPlan(RopeAction(try1.clock + popAfter, 1, 0)) }
            if (wantCushion && cushion == null && try1.clock >= puffAt) { val dir = if (try1.cx < W / 2) (if (r.nextBoolean()) 0f else -.45f) else (if (r.nextBoolean()) PI.toFloat() else PI.toFloat() + .45f)
                val c = RopeCushion(try1.cx - cos(dir) * 2.3f, try1.cy - sin(dir) * 2.3f, dir); if (c.x < .5f || c.x > W - .5f || c.y < .5f || c.y > 12f) return null; cushion = c; try1.addCushion(c); try1.addPlan(RopeAction(try1.clock + .02f, 2, 0)) }
            try1.step(1f / HZ); path += Triple(try1.cx, try1.cy, try1.clock)
            if (try1.over) return null
            if (try1.clock > lastCut && try1.cy > 11.9f && try1.vy > 0f) { end = try1.cx to try1.cy; break }
        }
        val (mx, my) = end ?: return null; if (mx < 1.1f || mx > W - 1.1f) return null
        // Stars along the way, after the first cut and clear of the creature.
        val after = path.filter { it.third > plan.first().t + .1f && hypot(it.first - mx, it.second - my) > 1.6f && hypot(it.first - sx, it.second - sy) > 1.4f }; if (after.size < 12) return null
        val stars = ArrayList<Pair<Float, Float>>(); for (f in listOf(.18f, .5f, .82f)) { val p = after[(f * (after.size - 1)).roundToInt()]; if (stars.any { hypot(it.first - p.first, it.second - p.second) < 1.0f }) continue; stars += p.first to p.second }
        if (stars.size < 3) { for (p in after.asReversed()) { if (stars.size >= 3) break; if (stars.none { hypot(it.first - p.first, it.second - p.second) < 1.0f }) stars += p.first to p.second } }
        if (stars.size < 3) return null
        // Spikes away from the sweet's way.
        val spikes = ArrayList<RopeSpikes>()
        if (n >= 4) repeat(if (n >= 12) 2 else 1) { for (tryS in 0 until 12) { val len = 1.2f + r.nextFloat() * 1.4f; val x = .8f + r.nextFloat() * (W - 1.6f - len); val y = 4f + r.nextFloat() * 8f; val tilt = (r.nextFloat() - .5f) * .6f
            val s = RopeSpikes(x, y, x + len * cos(tilt), y + len * sin(tilt)); val far = path.all { segPoint(s, it.first, it.second) > 1.35f } && pins.all { segPoint(s, it.x, it.y) > 1f } && segPoint(s, mx, my) > 1.8f && hypot(mx - (s.x1 + s.x2) / 2, my + .8f - (s.y1 + s.y2) / 2) > 2f
            if (far) { spikes += s; break } } }
        val plan2 = try1.planned()
        return RopeLevel(sx, sy, pins, mx, my, stars.take(3), listOfNotNull(bubble), listOfNotNull(cushion), spikes, plan2, names[(n - 1) % names.size])
    }

    fun segPoint(s: RopeSpikes, px: Float, py: Float): Float { val ex = s.x2 - s.x1; val ey = s.y2 - s.y1; val l = ex * ex + ey * ey; val t = if (l < 1e-6f) 0f else (((px - s.x1) * ex + (py - s.y1) * ey) / l).coerceIn(0f, 1f); return hypot(px - (s.x1 + ex * t), py - (s.y1 + ey * t)) }

    /** True when segment a-b crosses segment c-d. */
    fun crosses(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
        fun side(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
        val d1 = side(cx, cy, dx, dy, ax, ay); val d2 = side(cx, cy, dx, dy, bx, by); val d3 = side(ax, ay, bx, by, cx, cy); val d4 = side(ax, ay, bx, by, dx, dy)
        return (d1 > 0) != (d2 > 0) && (d3 > 0) != (d4 > 0)
    }
}

/** One rope: points from the pin to the sweet. Constraint [cut] (counted from the pin) is gone once it is cut. */
class CandyRopeLine(val pin: RopePin, n: Int, cx: Float, cy: Float) {
    val xs = FloatArray(n + 1) { pin.x + (cx - pin.x) * it / n }; val ys = FloatArray(n + 1) { pin.y + (cy - pin.y) * it / n }
    val pxs = xs.copyOf(); val pys = ys.copyOf(); val seg = pin.len / n
    var cut = -1
    /** Points 0..n; point n is where the sweet is while the last link holds. */
    val n get() = xs.size - 1
}

class CandyRun(val level: RopeLevel) {
    var cx = level.candyX; var cy = level.candyY; var pcx = cx; var pcy = cy
    val vy get() = (cy - pcy) * CandyRope.HZ
    val ropes = level.pins.map { CandyRopeLine(it, max(3, (it.len / CandyRope.SEG).roundToInt()), cx, cy) }
    val bubbles = ArrayList(level.bubbles); val cushions = ArrayList(level.cushions)
    var inBubble = -1; private set
    val usedBubbles = HashSet<Int>(); private val doneSteps = HashSet<Int>()
    val gotStars = BooleanArray(level.stars.size); val starsGot get() = gotStars.count { it }
    var clock = 0f; private set
    var over = false; private set
    var fed = false; private set
    var broken = false; private set
    var lost = false; private set
    val events = ArrayList<RopeHappening>()
    /** Plays the level's plan by itself (for checking and making levels). */
    var follow = false
    /** Extra damping, to let a new level come to rest. */
    var calm = false
    private val plan = ArrayList(level.plan); private val done = ArrayList<RopeAction>()
    private var nearSaid = false; val puffs = FloatArray(16)
    var started = false

    fun addBubble(x: Float, y: Float) { bubbles += x to y }
    fun addCushion(c: RopeCushion) { cushions += c }
    fun addPlan(a: RopeAction) { plan += a }
    fun planned(): List<RopeAction> = (done + plan).sortedBy { it.t }
    val attached get() = ropes.count { it.cut < 0 }
    /** The next step of the plan the player has not taken yet, for the hint. */
    fun nextPlan(): RopeAction? = level.plan.withIndex().firstOrNull { it.index !in doneSteps }?.value
    private fun mark(kind: Int, index: Int) { level.plan.withIndex().firstOrNull { it.index !in doneSteps && it.value.kind == kind && (kind == 1 || it.value.index == index) }?.let { doneSteps += it.index } }

    fun cut(rope: Int, seg: Int): Boolean { val l = ropes.getOrNull(rope) ?: return false; if (l.cut >= 0 || over) return false; l.cut = seg.coerceIn(0, l.n - 1); started = true; mark(0, rope); events += RopeHappening(RopeEvent.CUT, l.xs[l.cut], l.ys[l.cut], rope); return true }

    /** Cuts every rope the swipe from a to b crosses. */
    fun swipe(ax: Float, ay: Float, bx: Float, by: Float): Int {
        var n = 0
        for ((i, l) in ropes.withIndex()) { if (l.cut >= 0) continue
            for (j in 0 until l.n) { val x2 = if (j + 1 == l.n) cx else l.xs[j + 1]; val y2 = if (j + 1 == l.n) cy else l.ys[j + 1]
                if (CandyRope.crosses(ax, ay, bx, by, l.xs[j], l.ys[j], x2, y2)) { if (cut(i, j)) n++; break } } }
        return n
    }

    fun pop(): Boolean { if (inBubble < 0 || over) return false; mark(1, 0); events += RopeHappening(RopeEvent.POP, cx, cy, inBubble); inBubble = -1; started = true; return true }

    fun puff(i: Int): Boolean { val c = cushions.getOrNull(i) ?: return false; if (over) return false; started = true; puffs[i] = .35f
        events += RopeHappening(RopeEvent.PUFF, c.x, c.y, i)
        val dx = cx - c.x; val dy = cy - c.y; val d = hypot(dx, dy); if (d > CandyRope.PUFF_REACH || d < .01f) return true
        var off = atan2(dy, dx) - c.dir; while (off > PI) off -= (2 * PI).toFloat(); while (off < -PI) off += (2 * PI).toFloat()
        if (abs(off) < .75f) { val push = 9f * (1f - .45f * d / CandyRope.PUFF_REACH) / CandyRope.HZ; pcx -= cos(c.dir) * push; pcy -= sin(c.dir) * push }
        return true }

    fun step(dt: Float) {
        for (i in puffs.indices) puffs[i] = max(0f, puffs[i] - dt)
        if (over) return
        clock += dt
        if (follow) { while (plan.isNotEmpty() && plan.minOf { it.t } <= clock) { val a = plan.minBy { it.t }; plan.remove(a); done += a
            when (a.kind) { 0 -> { val l = ropes[a.index]; cut(a.index, l.n - 1) }; 1 -> pop(); else -> puff(a.index) } } }
        // The sweet.
        val damp = if (calm) .94f else if (inBubble >= 0) .985f else .999f
        var vx = (cx - pcx) * damp; var vyy = (cy - pcy) * damp
        if (inBubble >= 0) { vyy -= 4.2f * dt * dt; vx *= .99f } else vyy += CandyRope.G * dt * dt
        pcx = cx; pcy = cy; cx += vx; cy += vyy
        for (l in ropes) { for (i in 1..l.n) { val ox = l.xs[i]; val oy = l.ys[i]; val d = if (calm) .9f else .992f; l.xs[i] += (l.xs[i] - l.pxs[i]) * d; l.ys[i] += (l.ys[i] - l.pys[i]) * d + CandyRope.G * dt * dt; l.pxs[i] = ox; l.pys[i] = oy } }
        // Keep every rope its length; the sweet is heavier than a bit of rope.
        repeat(16) {
            for (l in ropes) {
                l.xs[0] = l.pin.x; l.ys[0] = l.pin.y
                for (i in 0 until l.n) { if (l.cut == i) continue
                    val last = i + 1 == l.n; val bx = if (last) cx else l.xs[i + 1]; val by = if (last) cy else l.ys[i + 1]
                    val dx = bx - l.xs[i]; val dy = by - l.ys[i]; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f); if (d <= l.seg) continue
                    val diff = (d - l.seg) / d; val wa = if (i == 0) 0f else 1f; val wb = if (last) (if (l.cut >= 0) 0f else .22f) else 1f; val sum = wa + wb; if (sum <= 0f) continue
                    l.xs[i] += dx * diff * wa / sum; l.ys[i] += dy * diff * wa / sum
                    if (last) { cx -= dx * diff * wb / sum; cy -= dy * diff * wb / sum } else { l.xs[i + 1] -= dx * diff * wb / sum; l.ys[i + 1] -= dy * diff * wb / sum } }
            }
        }
        // Point n is the sweet itself while the last link holds.
        for (l in ropes) if (l.cut != l.n - 1) { l.xs[l.n] = cx; l.ys[l.n] = cy; l.pxs[l.n] = cx; l.pys[l.n] = cy }
        if (calm) return
        // Bubbles, stars, spikes, the mouth, the edges.
        if (inBubble < 0) for ((i, b) in bubbles.withIndex()) if (i !in usedBubbles && hypot(cx - b.first, cy - b.second) < CandyRope.BUBBLE) { inBubble = i; usedBubbles += i; pcx = cx - (cx - pcx) * .15f; pcy = cy - (cy - pcy) * .15f; events += RopeHappening(RopeEvent.BUBBLE, cx, cy, i); break }
        for ((i, s) in level.stars.withIndex()) if (!gotStars[i] && hypot(cx - s.first, cy - s.second) < CandyRope.STAR) { gotStars[i] = true; events += RopeHappening(RopeEvent.STAR, s.first, s.second, starsGot) }
        for (s in level.spikes) if (CandyRope.segPoint(s, cx, cy) < CandyRope.CANDY + .1f) { broken = true; over = true; events += RopeHappening(RopeEvent.BREAK, cx, cy); return }
        val toMouth = hypot(cx - level.mouthX, cy - level.mouthY)
        if (!nearSaid && toMouth < 3f) { nearSaid = true; events += RopeHappening(RopeEvent.NEAR, cx, cy) }
        if (inBubble < 0 && attached == 0 && toMouth < CandyRope.EAT) { fed = true; over = true; events += RopeHappening(RopeEvent.EAT, level.mouthX, level.mouthY); return }
        if (inBubble < 0 && toMouth < CandyRope.EAT * .8f) { fed = true; over = true; events += RopeHappening(RopeEvent.EAT, level.mouthX, level.mouthY); return }
        if (cy > CandyRope.H + 1.2f || cx < -1.5f || cx > CandyRope.W + 1.5f || cy < -2f) { lost = true; over = true; events += RopeHappening(RopeEvent.LOST, cx, cy) }
    }
}
