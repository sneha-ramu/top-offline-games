package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sand Garden. The garden is 1 wide and [SandGarden.H] tall. Every rake or brush stroke is kept as a list of points
 * packed into ints (x and y on a 4096 grid), so the whole garden can be saved, put in the gallery and drawn again.
 */
@Serializable
data class SandStroke(val tool: Int, val pts: List<Int>)

@Serializable
data class SandThing(val x: Float, val y: Float, val r: Float, val kind: Int = 0)

@Serializable
data class SandPicture(val strokes: List<SandStroke> = emptyList(), val stones: List<SandThing> = emptyList(), val moss: List<SandThing> = emptyList())

@Serializable
data class SandState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val garden: SandPicture = SandPicture(),
    /** The dotted pattern to rake: its kind and the points along it (packed like stroke points). */
    val pattern: Int = 0,
    val guide: List<Int> = emptyList(),
    /** One flag per guide point: '1' once a rake has passed over it. */
    val covered: String = "",
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = guide.isNotEmpty() && covered.length == guide.size && garden.strokes.size <= SandGarden.MAX_STROKES
}

object SandGarden {
    const val H = 1.25f
    const val MAX_STROKES = 420
    const val RAKE = 0; const val WIDE = 1; const val BRUSH = 2
    val PatternNames = listOf("a straight line", "two lines", "a gentle wave", "a stone ring", "two waves", "a spiral", "two stone rings", "corner ripples", "an S curve", "three waves")

    fun pack(x: Float, y: Float): Int = ((x.coerceIn(0f, 1f) * 4095).toInt() shl 12) or ((y / H).coerceIn(0f, 1f) * 4095).toInt()
    fun ux(p: Int) = (p ushr 12) / 4095f
    fun uy(p: Int) = (p and 4095) / 4095f * H

    /** Half the width of the band a tool leaves: three tines, five tines, or the soft brush. */
    fun reach(tool: Int) = when (tool) { RAKE -> .045f; WIDE -> .075f; else -> .07f }
    fun tines(tool: Int) = when (tool) { RAKE -> 3; WIDE -> 5; else -> 0 }

    fun patternFor(level: Int) = ((level - 1) % PatternNames.size).let { if (level > PatternNames.size && it < 2) it + 2 else it }
    fun patternForPace(pace: Int, rng: Random) = when (pace) { 0 -> listOf(0, 1, 2, 3)[rng.nextInt(4)]; 1 -> listOf(2, 3, 4, 6, 8)[rng.nextInt(5)]; else -> listOf(5, 6, 7, 9)[rng.nextInt(4)] }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1): SandState {
        val s = SandState(level, endless, pace, seed = seed)
        return lay(s, if (endless) patternForPace(pace, Random(seed)) else patternFor(level))
    }

    /** Lays out pattern [kind]: the guide points and, for rings, the stone they go round. */
    fun lay(s: SandState, kind: Int): SandState {
        val rng = Random(s.seed + s.done * 31); val pts = ArrayList<Pair<Float, Float>>(); var stones = s.garden.stones
        fun line(y: Float, x0: Float = .1f, x1: Float = .9f) { var x = x0; while (x <= x1 + 1e-4f) { pts += x to y; x += .035f } }
        fun wave(y: Float, amp: Float, waves: Float) { var x = .08f; while (x <= .92f) { pts += x to (y + amp * sin((x - .08f) / .84f * waves * 2 * PI.toFloat())); x += .03f } }
        fun ring(cx: Float, cy: Float, r: Float) { val n = (2 * PI * r / .035).toInt().coerceAtLeast(12); for (k in 0 until n) { val a = k * 2 * PI.toFloat() / n; pts += (cx + cos(a) * r) to (cy + sin(a) * r) } }
        fun needStone(cx: Float, cy: Float): Pair<Float, Float> { val near = stones.minByOrNull { hypot(it.x - cx, it.y - cy) }; return if (near != null && hypot(near.x - cx, near.y - cy) < .25f) near.x to near.y else { stones = stones + SandThing(cx, cy, .075f, rng.nextInt(3)); cx to cy } }
        when (kind) {
            0 -> line(H * .5f)
            1 -> { line(H * .38f); line(H * .62f) }
            2 -> wave(H * .5f, .07f, 1.5f)
            3 -> { val (cx, cy) = needStone(.5f, H * .5f); ring(cx, cy, .2f) }
            4 -> { wave(H * .38f, .06f, 2f); wave(H * .64f, .06f, 2f) }
            5 -> { var a = 0f; while (a < 4.6f * PI.toFloat()) { val r = .05f + a * .022f; pts += (.5f + cos(a) * r) to (H * .5f + sin(a) * r); a += .035f / r.coerceAtLeast(.06f) } }
            6 -> { val (cx, cy) = needStone(.5f, H * .5f); ring(cx, cy, .17f); ring(cx, cy, .3f) }
            7 -> for (r in listOf(.32f, .52f, .72f)) { val n = (PI / 2 * r / .035).toInt(); for (k in 0..n) { val a = k * (PI.toFloat() / 2) / n; val x = .05f + cos(a) * r; val y = H - .05f - sin(a) * r; if (x in .07f..(1f - .07f) && y in .07f..(H - .07f)) pts += x to y } }
            8 -> { var t = 0f; while (t <= 1f) { pts += (.2f + .6f * t + .15f * sin(t * 2 * PI.toFloat())) to (H * (.12f + .76f * t)); t += .024f } }
            else -> { wave(H * .28f, .05f, 2.5f); wave(H * .5f, .05f, 2.5f); wave(H * .72f, .05f, 2.5f) }
        }
        val guide = pts.map { (x, y) -> pack(x.coerceIn(.02f, .98f), y.coerceIn(.02f, H - .02f)) }
        return s.copy(pattern = kind, guide = guide, covered = "0".repeat(guide.size), garden = s.garden.copy(stones = stones))
    }

    fun progress(s: SandState) = if (s.guide.isEmpty()) 0f else s.covered.count { it == '1' } / s.guide.size.toFloat()
    fun patternDone(s: SandState) = progress(s) >= .92f

    /** Adds a finished stroke and marks every guide point a rake passed over. A brush covers nothing. */
    fun stroke(s: SandState, tool: Int, pts: List<Int>): SandState {
        if (pts.size < 2) return s
        val strokes = (s.garden.strokes + SandStroke(tool, pts)).let { if (it.size > MAX_STROKES) it.drop(it.size - MAX_STROKES) else it }
        var cov = s.covered
        if (tool != BRUSH) { val r = reach(tool) + .02f; val sb = StringBuilder(cov)
            for ((k, g) in s.guide.withIndex()) if (sb[k] == '0' && near(ux(g), uy(g), pts, r)) sb.setCharAt(k, '1')
            cov = sb.toString() }
        return s.copy(garden = s.garden.copy(strokes = strokes), covered = cov)
    }

    /** True when (x, y) lies within [r] of the polyline. */
    fun near(x: Float, y: Float, pts: List<Int>, r: Float): Boolean {
        for (i in 0 until pts.size - 1) {
            val ax = ux(pts[i]); val ay = uy(pts[i]); val bx = ux(pts[i + 1]); val by = uy(pts[i + 1])
            val dx = bx - ax; val dy = by - ay; val l = dx * dx + dy * dy
            val t = if (l < 1e-9f) 0f else (((x - ax) * dx + (y - ay) * dy) / l).coerceIn(0f, 1f)
            val px = ax + dx * t - x; val py = ay + dy * t - y; if (px * px + py * py < r * r) return true
        }
        return false
    }

    /** The pattern is done: count it, then (in Endless) smooth the sand and lay the next one. */
    fun advance(s: SandState): SandState {
        val n = s.copy(done = s.done + 1)
        if (won(n)) return n
        return lay(n.copy(garden = SandPicture(stones = emptyList(), moss = n.garden.moss)), patternForPace(n.pace, Random(n.seed + n.done * 7)))
    }
    fun won(s: SandState) = !s.endless && s.done >= 1
    fun stars(s: SandState) = (3 - s.hints).coerceIn(1, 3)

    /** Takes back the last stroke and works out again which guide points are raked. */
    fun undo(s: SandState): SandState = if (s.garden.strokes.isEmpty()) s else recount(s.copy(garden = s.garden.copy(strokes = s.garden.strokes.dropLast(1))))

    /** Lays a kept garden in the sand, counting what it already rakes of the pattern. */
    fun open(s: SandState, p: SandPicture): SandState = recount(s.copy(garden = p))

    /** Works out from scratch which guide points the strokes cover. */
    fun recount(s: SandState): SandState {
        val sb = StringBuilder("0".repeat(s.guide.size))
        for (st in s.garden.strokes) if (st.tool != BRUSH) { val r = reach(st.tool) + .02f; for ((k, g) in s.guide.withIndex()) if (sb[k] == '0' && near(ux(g), uy(g), st.pts, r)) sb.setCharAt(k, '1') }
        return s.copy(covered = sb.toString())
    }

    /** Smooths the whole garden flat again, keeping stones and moss, and starts the same pattern afresh. */
    fun smooth(s: SandState) = s.copy(garden = s.garden.copy(strokes = emptyList()), covered = "0".repeat(s.guide.size))

    /** Where to rake next: the first stretch of the guide not yet raked, and which way it runs. */
    fun hint(s: SandState): Triple<Int, Int, String>? {
        val k = s.covered.indexOf('0'); if (k < 0) return null
        var end = k; while (end + 1 < s.guide.size && s.covered[end + 1] == '0' && dist(s.guide[end], s.guide[end + 1]) < .08f) end++
        val words = if (s.pattern == 3 || s.pattern == 6) "Rake round the stone along the dotted ring, starting at the glowing dot." else if (s.pattern == 5) "Start at the glowing dot in the middle and rake outwards along the spiral." else "Rake along the dotted line from the glowing dot, in one smooth stroke."
        return Triple(k, end, words)
    }

    fun dist(a: Int, b: Int) = hypot(ux(a) - ux(b), uy(a) - uy(b))

    /** Keeps only points far enough apart, so long strokes stay small to save. */
    fun thin(pts: List<Int>, gap: Float = .006f): List<Int> {
        if (pts.size < 3) return pts; val out = ArrayList<Int>(); out += pts[0]
        for (i in 1 until pts.size - 1) if (dist(out.last(), pts[i]) >= gap) out += pts[i]
        // A finger often flicks back a little as it lifts: leave that out, or the grooves curl into a hook.
        val l = pts.last(); if (out.size >= 2) { val a = out[out.size - 2]; val b = out.last(); val dx1 = ux(b) - ux(a); val dy1 = uy(b) - uy(a); val dx2 = ux(l) - ux(b); val dy2 = uy(l) - uy(b); if (dx1 * dx2 + dy1 * dy2 < 0f) return out }
        if (dist(out.last(), l) > 1e-4f) out += l; return out
    }

    /** Puts a stone down, or moves the one under the finger. Stones never sit on top of each other. */
    fun placeStone(s: SandState, x: Float, y: Float, kind: Int): SandState {
        val r = .055f + .025f * (kind % 3); if (s.garden.stones.any { hypot(it.x - x, it.y - y) < it.r + r }) return s
        return s.copy(garden = s.garden.copy(stones = (s.garden.stones + SandThing(x.coerceIn(r, 1 - r), y.coerceIn(r, H - r), r, kind)).takeLast(9)))
    }
    fun placeMoss(s: SandState, x: Float, y: Float, kind: Int) = s.copy(garden = s.garden.copy(moss = (s.garden.moss + SandThing(x.coerceIn(.04f, .96f), y.coerceIn(.04f, H - .04f), .06f + .02f * (kind % 3), kind)).takeLast(12)))
    fun thingAt(list: List<SandThing>, x: Float, y: Float): Int = list.indexOfLast { hypot(it.x - x, it.y - y) < it.r * 1.25f + .02f }
}

/** A small deterministic wobble, -1..1, for scattering grains and shaping stones. */
fun sandNoise(i: Int, salt: Int = 0): Float { var h = i * 374761393 + salt * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 32767.5f - 1f }

/** Length of a packed polyline in garden units. */
fun sandLength(pts: List<Int>): Float { var l = 0f; for (i in 0 until pts.size - 1) l += SandGarden.dist(pts[i], pts[i + 1]); return l }

/** Not used by the screen; the test uses it to rake a pattern exactly along its guide. */
fun sandAlong(s: SandState, from: Int, to: Int): List<Int> = s.guide.subList(from, to + 1)

