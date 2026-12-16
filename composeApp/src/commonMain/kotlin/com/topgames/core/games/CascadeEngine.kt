package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** A domino standing on the table: where, which way its broad face points ([a], radians), how big, and whether it came with the table. */
@Serializable
data class CascadePiece(val x: Float, val y: Float, val a: Float, val size: Float = 1f, val given: Boolean = false, val colour: Int = 0)

/** A bell to ring. A big gong only rings for a big domino. */
@Serializable
data class CascadeBell(val x: Float, val y: Float, val big: Boolean = false)

/** A toy block or plant pot on the table; dominoes go round it. */
@Serializable
data class CascadeBlock(val x: Float, val y: Float, val r: Float, val kind: Int = 0)

@Serializable
data class CascadeState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val free: Boolean = false,
    val pieces: List<CascadePiece> = emptyList(),
    val bells: List<CascadeBell> = emptyList(),
    val blocks: List<CascadeBlock> = emptyList(),
    /** Bells that have rung (they stay rung, so a table can be finished over several tries). */
    val rung: List<Boolean> = emptyList(),
    val placed: Int = 0,
    val runs: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = pieces.size <= Cascade.MAX && rung.size == bells.size && pace in 0..2 && pieces.all { it.x in 0f..Cascade.SIDE && it.y in 0f..Cascade.SIDE && it.size in .5f..3f }
}

/** One domino while the chain runs: how far it has tipped (0 standing, about pi/2 flat), how fast, and which way. */
class CascadeFall(var phi: Float = 0f, var spin: Float = 0f, var sign: Float = 1f, var falling: Boolean = false, var rest: Float = Cascade.FLAT, var on: Int = -1, var hitAt: Float = -1f, var lean: Float = 0f)

object Cascade {
    const val SIDE = 9f
    const val MAX = 180
    const val H = .9f; const val W = .52f; const val T = .24f
    /** How far apart a drawn line puts its dominoes. */
    const val STEP = .5f
    const val FLAT = 1.52f
    private const val GRAVITY = 15f

    fun dir(p: CascadePiece, sign: Float = 1f) = cos(p.a) * sign to sin(p.a) * sign

    private fun mix(a: Int, b: Int): Int { var h = a * -0x61c88647 + b * 0x27d4eb2d; h = h xor (h ushr 15); h *= 0x2c1b3c6d; h = h xor (h ushr 12); return h and 0x7fffffff }

    // ---------- tables ----------

    private class Plan(val bells: Int, val fill: Float, val blocks: Int, val big: Boolean)
    private fun plan(level: Int, endless: Boolean, pace: Int): Plan = if (endless) listOf(Plan(1, .5f, 0, false), Plan(1, 1f, 2, false), Plan(2, 1f, 3, true))[pace] else when (level) {
        1 -> Plan(1, .3f, 0, false); 2 -> Plan(1, .6f, 0, false); 3 -> Plan(1, 1f, 1, false); 4 -> Plan(2, 1f, 0, false); 5 -> Plan(1, 1f, 0, true)
        else -> Plan((1 + level % 3 - (if (level % 5 == 0) 1 else 0)).coerceIn(1, 3), 1f, (level / 3).coerceAtMost(4), level % 3 == 2)
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0, free: Boolean = false): CascadeState {
        if (free) return CascadeState(level, endless, pace, true, listOf(CascadePiece(1.5f, SIDE / 2, 0f, given = true)), done = done, seed = seed)
        repeat(80) { attempt -> make(level, endless, pace, mix(seed, attempt))?.let { return it.copy(seed = seed, done = done) } }
        return CascadeState(level, endless, pace, false, listOf(CascadePiece(1.5f, SIDE / 2, 0f, given = true)), listOf(CascadeBell(SIDE - 2f, SIDE / 2)), rung = listOf(false), seed = seed, done = done)
    }

    private fun make(level: Int, endless: Boolean, pace: Int, seed: Int): CascadeState? {
        val r = Random(seed); val p = plan(level, endless, pace)
        // The start: near an edge, facing into the table.
        val side = r.nextInt(4); val sx = listOf(1.1f, SIDE / 2, SIDE - 1.1f, SIDE / 2)[side] + (if (side % 2 == 1) r.nextFloat() * 3f - 1.5f else 0f)
        val sy = listOf(SIDE / 2, 1.3f, SIDE / 2, SIDE - 1.2f)[side] + (if (side % 2 == 0) r.nextFloat() * 3f - 1.5f else 0f)
        val sa = listOf(0f, PI.toFloat() / 2, PI.toFloat(), -PI.toFloat() / 2)[side]
        val start = CascadePiece(sx, sy, sa, given = true)
        val bells = ArrayList<CascadeBell>()
        var tries = 0
        while (bells.size < p.bells && tries < 200) { tries++
            val bx = 1.1f + r.nextFloat() * (SIDE - 2.2f); val by = 1.3f + r.nextFloat() * (SIDE - 2.4f)
            val d = hypot(bx - sx, by - sy); if (d < (if (level <= 2 && !endless) 3f else 4f) || d > (if (level <= 2 && !endless) 5f else 7.5f)) continue
            if (bells.any { hypot(it.x - bx, it.y - by) < 3f }) continue
            // The first bells sit in front of the start, so the way is plain.
            val ahead = (bx - sx) * cos(sa) + (by - sy) * sin(sa); if (ahead < d * .6f) continue
            bells += CascadeBell(bx, by, p.big && bells.isEmpty())
        }
        if (bells.size < p.bells) return null
        // Blocks sit across the way, so the line has to bend round them.
        val blocks = ArrayList<CascadeBlock>(); tries = 0
        while (blocks.size < p.blocks && tries < 300) { tries++
            val b = bells[blocks.size % bells.size]; val k = .35f + r.nextFloat() * .35f
            val bx = sx + (b.x - sx) * k + (r.nextFloat() - .5f) * 1.2f; val by = sy + (b.y - sy) * k + (r.nextFloat() - .5f) * 1.2f; val rr = .45f + r.nextFloat() * .25f
            if (hypot(bx - sx, by - sy) < 1.7f || bells.any { hypot(it.x - bx, it.y - by) < 1.6f } || blocks.any { hypot(it.x - bx, it.y - by) < it.r + rr + 1.2f }) continue
            if (bx < rr + .3f || by < rr + .3f || bx > SIDE - rr - .3f || by > SIDE - rr - .3f) continue
            blocks += CascadeBlock(bx, by, rr, r.nextInt(3))
        }
        // On the first tables, part of the line is already there.
        var pieces = listOf(start)
        if (p.fill < 1f) { val b = bells[0]; val total = hypot(b.x - sx, b.y - sy) - 1f; val have = total * (1f - p.fill); val ang = atan2(b.y - sy, b.x - sx)
            pieces = listOf(start.copy(a = ang)); var d = STEP
            while (d < have) { pieces = pieces + CascadePiece(sx + cos(ang) * d, sy + sin(ang) * d, ang, given = true, colour = pieces.size); d += STEP } }
        return CascadeState(level, endless, pace, false, pieces, bells, blocks, List(bells.size) { false })
    }

    // ---------- building ----------

    /** Whether a domino could stand here: on the table, clear of blocks, bells and other dominoes. */
    fun fits(s: CascadeState, x: Float, y: Float, size: Float = 1f, ignore: Int = -1): Boolean {
        val m = .3f * size
        if (x < m || y < m || x > SIDE - m || y > SIDE - m) return false
        if (s.blocks.any { hypot(it.x - x, it.y - y) < it.r + .25f * size }) return false
        if (s.bells.any { hypot(it.x - x, it.y - y) < .5f }) return false
        return s.pieces.withIndex().none { (i, p) -> i != ignore && hypot(p.x - x, p.y - y) < .3f * maxOf(p.size, size) }
    }

    fun place(s: CascadeState, x: Float, y: Float, a: Float, size: Float = 1f): CascadeState {
        if (s.pieces.size >= MAX || !fits(s, x, y, size)) return s
        return s.copy(pieces = s.pieces + CascadePiece(x, y, a, size, false, s.placed), placed = s.placed + 1)
    }

    /** A line of dominoes from [ax],[ay] to [bx],[by], one every [STEP], facing along the line. */
    fun line(s: CascadeState, ax: Float, ay: Float, bx: Float, by: Float): CascadeState {
        var st = s; val d = hypot(bx - ax, by - ay); val a = atan2(by - ay, bx - ax); var k = 0f
        while (k <= d + .001f) { st = place(st, ax + cos(a) * k, ay + sin(a) * k, a); k += STEP }
        return st
    }

    /** A fork: two dominoes, then two lines going off to either side. */
    fun split(s: CascadeState, x: Float, y: Float, a: Float): CascadeState {
        var st = place(s, x, y, a); st = place(st, x + cos(a) * STEP, y + sin(a) * STEP, a)
        val qx = x + cos(a) * STEP * 2; val qy = y + sin(a) * STEP * 2; val nx = -sin(a); val ny = cos(a)
        for (side in listOf(-1f, 1f)) {
            val b = a + side * .5f; var px = qx + nx * side * .2f; var py = qy + ny * side * .2f
            for (k in 0 until 4) { st = place(st, px, py, a + side * .5f * (k.coerceAtMost(1)).toFloat()); px += cos(b) * STEP; py += sin(b) * STEP }
        }
        return st
    }

    /** Stairs: each domino a bit bigger than the one before, ending with a giant that can ring a gong. */
    val StairSizes = listOf(1f, 1.3f, 1.7f, 2.2f)
    fun stairs(s: CascadeState, x: Float, y: Float, a: Float): CascadeState {
        var st = s; var d = 0f
        for ((k, size) in StairSizes.withIndex()) { st = place(st, x + cos(a) * d, y + sin(a) * d, a, size); d += STEP * size * .95f + (if (k == StairSizes.lastIndex) 0f else .05f) }
        return st
    }

    /** Takes away the player's own dominoes near a point. The table's own ones stay. */
    fun erase(s: CascadeState, x: Float, y: Float, r: Float = .45f): CascadeState {
        val keep = s.pieces.filter { it.given || hypot(it.x - x, it.y - y) > r * it.size }
        return if (keep.size == s.pieces.size) s else s.copy(pieces = keep)
    }

    // ---------- the chain ----------

    /** Starts a run: every domino stands. */
    fun stand(s: CascadeState) = List(s.pieces.size) { CascadeFall() }

    /** Tips one domino over, away from the finger (or the way it faces). */
    fun tip(fall: List<CascadeFall>, i: Int, sign: Float = 1f) { val f = fall.getOrNull(i) ?: return; if (f.falling || f.phi > 0f) return; f.falling = true; f.spin = 2.2f; f.sign = sign; f.hitAt = 0f }

    class Event(val hit: Int = -1, val bell: Int = -1, val size: Float = 1f)

    /** Moves the chain on by [dt] seconds. Returns what happened: dominoes knocked and bells rung. */
    fun step(s: CascadeState, fall: List<CascadeFall>, dt: Float, time: Float = 0f, rung: BooleanArray? = null): List<Event> {
        val out = ArrayList<Event>(); val n = minOf(s.pieces.size, fall.size)
        for (i in 0 until n) {
            val f = fall[i]; if (!f.falling) continue
            val p = s.pieces[i]
            // Leaning on the one it pushed: it follows that one down, and lies flat once it has gone over.
            if (f.on >= 0) { val o = fall[f.on]
                if (o.phi > 1.1f) f.rest = FLAT
                else if (!o.falling) { f.falling = false; continue }
                else f.rest = (f.lean + o.phi * .75f).coerceAtMost(FLAT) }
            f.spin += GRAVITY / p.size * sin(f.phi + .08f) * dt
            f.phi += f.spin * dt
            if (f.phi >= f.rest) { f.phi = f.rest; f.spin = if (f.rest >= FLAT) 0f else minOf(f.spin, 3f); if (f.rest >= FLAT || f.on < 0) f.falling = false }
            val (dx, dy) = dir(p, f.sign); val h = H * p.size; val reach = h * sin(f.phi); val tx = p.x + dx * reach; val ty = p.y + dy * reach
            // Bells: a domino whose top swings into one rings it.
            // Kind to small hands: a domino that falls right beside a bell rings it too, not only one that lands on it.
            if (rung != null) for ((b, bell) in s.bells.withIndex()) if (!rung[b] && f.phi > .35f && (!bell.big || p.size >= 2f) && cascadeNear(bell.x, bell.y, p.x, p.y, tx, ty) < (if (bell.big) .8f else .6f)) { rung[b] = true; out += Event(bell = b, size = p.size) }
            // The next dominoes: any standing one the top reaches gets knocked.
            for (j in 0 until n) {
                if (j == i) continue; val g = fall[j]; if (g.falling || g.phi > 0f) continue
                val q = s.pieces[j]; val rx = q.x - p.x; val ry = q.y - p.y
                if (rx * rx + ry * ry > (h + 1.2f) * (h + 1.2f)) continue
                val along = rx * dx + ry * dy; val across = abs(-rx * dy + ry * dx)
                val (qx, qy) = dir(q); val face = abs(qx * dx + qy * dy)
                val gap = along - T * p.size / 2 - T * q.size / 2 * face - W * q.size / 2 * (1f - face)
                if (along <= 0f || across > (W * p.size + W * q.size * face + T * q.size * (1f - face)) * .45f) continue
                if (reach < gap) continue
                if (q.size > p.size * 1.65f) { f.rest = minOf(f.rest, f.phi); continue } // too big to push: it just leans
                g.falling = true; g.sign = if (qx * dx + qy * dy >= 0f) 1f else -1f; g.spin = maxOf(f.spin * .75f, 1.6f); g.hitAt = time
                if (f.on < 0) { f.on = j; f.lean = maxOf(f.phi, .2f); f.rest = f.lean }
                out += Event(hit = j, size = q.size)
            }
        }
        return out
    }

    fun quiet(fall: List<CascadeFall>) = fall.none { it.falling }

    /** How near the point (px, py) comes to the line from (ax, ay) to (bx, by). */
    private fun cascadeNear(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val vx = bx - ax; val vy = by - ay; val l = vx * vx + vy * vy
        val k = if (l < 1e-6f) 0f else (((px - ax) * vx + (py - ay) * vy) / l).coerceIn(0f, 1f)
        return hypot(px - ax - vx * k, py - ay - vy * k)
    }

    /** Runs a whole chain from domino [from], for tests and bots. Returns the rung bells and how many fell. */
    fun simulate(s: CascadeState, from: Int = 0, seconds: Float = 30f): Pair<List<Boolean>, Int> {
        val fall = stand(s); tip(fall, from); val rung = BooleanArray(s.bells.size) { s.rung.getOrElse(it) { false } }; var t = 0f
        while (t < seconds) { step(s, fall, 1f / 120f, t, rung); t += 1f / 120f; if (quiet(fall)) break }
        return rung.toList() to fall.count { it.phi > 0f }
    }

    fun ring(s: CascadeState, b: Int): CascadeState = if (b !in s.rung.indices || s.rung[b]) s else s.copy(rung = s.rung.toMutableList().also { it[b] = true })
    fun won(s: CascadeState) = !s.free && !s.endless && s.bells.isNotEmpty() && s.rung.all { it }
    fun tableDone(s: CascadeState) = !s.free && s.bells.isNotEmpty() && s.rung.all { it }
    fun progress(s: CascadeState) = if (s.bells.isEmpty()) 0f else s.rung.count { it } / s.bells.size.toFloat()
    fun next(s: CascadeState, seed: Int) = new(s.level, s.endless, seed, s.pace, s.done + 1)
    fun stars(s: CascadeState) = when { s.hints == 0 && s.runs <= 2 -> 3; s.hints <= 1 -> 2; else -> 1 }

    /** The start of the chain: the first domino the table came with. */
    fun start(s: CascadeState) = s.pieces.indexOfFirst { it.given }.coerceAtLeast(0)

    /** The domino at the end of the line from the start, following each domino's push. */
    fun chainEnd(s: CascadeState): Int {
        val fall = stand(s); val from = start(s); if (s.pieces.isEmpty()) return -1
        tip(fall, from); var t = 0f; while (t < 30f) { step(s, fall, 1f / 60f, t); t += 1f / 60f; if (quiet(fall)) break }
        return fall.withIndex().filter { it.value.phi > 0f }.maxByOrNull { it.value.hitAt }?.index ?: from
    }

    /** The bell a hint points at, and from where to draw. */
    fun hintTarget(s: CascadeState): Pair<Int, Int>? { if (s.free) return null; val b = s.rung.indexOfFirst { !it }.takeIf { it >= 0 } ?: return null; return chainEnd(s) to b }
    fun hint(s: CascadeState): String? {
        if (s.free) return "Draw lines of dominoes anywhere, then tap one to knock them all down."
        val (_, b) = hintTarget(s) ?: return null
        return if (s.bells[b].big) "The big gong needs a giant domino. Use the stairs from the end of your line, pointing at the gong, then press Go."
        else "Draw dominoes from the end of the line to the bell, close together, then press Go."
    }
}
