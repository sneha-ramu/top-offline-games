package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** One letter or number: its strokes, in the order a child is taught to write them, on a 100 × 100 box. */
class TraceGlyph(val char: Char, val strokes: List<FloatArray>) {
    /** Each stroke as points about [TraceBook.STEP] apart, so following it is just walking along a list. */
    val samples: List<FloatArray> = strokes.map { TraceBook.resample(it) }
    val lengths: List<Float> = samples.map { (it.size / 2 - 1) * TraceBook.STEP }
}

@Serializable
data class TraceState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val glyph: Int = 0,
    val stroke: Int = 0,
    /** How far along the current stroke the finger has drawn, in samples. */
    val along: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val recent: List<Int> = emptyList(),
    val seed: Int = 1
) {
    val isUsable get() = glyph in TraceBook.Glyphs.indices && stroke in 0..TraceBook.Glyphs[glyph].strokes.size && along >= 0 && pace in 0..2
}

object TraceBook {
    const val STEP = 1.5f

    private class Pen { val pts = ArrayList<Float>()
        fun to(x: Float, y: Float) { if (pts.size >= 2 && pts[pts.size - 2] == x && pts[pts.size - 1] == y) return; pts += x; pts += y }
        fun line(vararg xy: Float) { var i = 0; while (i < xy.size) { to(xy[i], xy[i + 1]); i += 2 } }
        /** An arc of the ellipse round ([cx], [cy]); angles in degrees, 0 to the right and 90 down. */
        fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, sweep: Float) {
            val n = (kotlin.math.abs(sweep) / 6f).toInt().coerceAtLeast(4)
            for (k in 0..n) { val a = (from + sweep * k / n) * PI.toFloat() / 180f; to(cx + rx * cos(a), cy + ry * sin(a)) }
        }
        fun done() = pts.toFloatArray()
    }
    private fun s(build: Pen.() -> Unit) = Pen().apply(build).done()
    private fun g(c: Char, vararg strokes: FloatArray) = TraceGlyph(c, strokes.toList())

    val Glyphs: List<TraceGlyph> = listOf(
        g('A', s { line(50f, 10f, 18f, 90f) }, s { line(50f, 10f, 82f, 90f) }, s { line(31f, 62f, 69f, 62f) }),
        g('B', s { line(26f, 10f, 26f, 90f) }, s { line(26f, 10f, 52f, 10f); arc(52f, 29f, 20f, 19f, -90f, 180f); line(26f, 48f, 55f, 48f); arc(55f, 69f, 22f, 21f, -90f, 180f); line(26f, 90f) }),
        g('C', s { arc(54f, 50f, 32f, 40f, -40f, -280f) }),
        g('D', s { line(26f, 10f, 26f, 90f) }, s { line(26f, 10f, 42f, 10f); arc(42f, 50f, 36f, 40f, -90f, 180f); line(26f, 90f) }),
        g('E', s { line(28f, 10f, 28f, 90f) }, s { line(28f, 10f, 72f, 10f) }, s { line(28f, 50f, 64f, 50f) }, s { line(28f, 90f, 72f, 90f) }),
        g('F', s { line(30f, 10f, 30f, 90f) }, s { line(30f, 10f, 74f, 10f) }, s { line(30f, 50f, 66f, 50f) }),
        g('G', s { arc(54f, 50f, 32f, 40f, -45f, -300f); line(86f, 54f, 60f, 54f) }),
        g('H', s { line(25f, 10f, 25f, 90f) }, s { line(75f, 10f, 75f, 90f) }, s { line(25f, 50f, 75f, 50f) }),
        g('I', s { line(50f, 10f, 50f, 90f) }, s { line(32f, 10f, 68f, 10f) }, s { line(32f, 90f, 68f, 90f) }),
        g('J', s { line(64f, 10f, 64f, 66f); arc(44f, 66f, 20f, 24f, 0f, 180f) }, s { line(42f, 10f, 80f, 10f) }),
        g('K', s { line(28f, 10f, 28f, 90f) }, s { line(74f, 10f, 28f, 56f) }, s { line(44f, 41f, 76f, 90f) }),
        g('L', s { line(30f, 10f, 30f, 90f, 74f, 90f) }),
        g('M', s { line(18f, 90f, 18f, 10f) }, s { line(18f, 10f, 50f, 64f, 82f, 10f, 82f, 90f) }),
        g('N', s { line(24f, 90f, 24f, 10f) }, s { line(24f, 10f, 76f, 90f, 76f, 10f) }),
        g('O', s { arc(50f, 50f, 33f, 40f, -90f, -360f) }),
        g('P', s { line(28f, 10f, 28f, 90f) }, s { line(28f, 10f, 50f, 10f); arc(50f, 32f, 23f, 22f, -90f, 180f); line(28f, 54f) }),
        g('Q', s { arc(50f, 50f, 33f, 40f, -90f, -360f) }, s { line(56f, 66f, 82f, 94f) }),
        g('R', s { line(28f, 10f, 28f, 90f) }, s { line(28f, 10f, 50f, 10f); arc(50f, 32f, 23f, 22f, -90f, 180f); line(28f, 54f) }, s { line(48f, 54f, 76f, 90f) }),
        g('S', s { arc(50f, 30f, 25f, 20f, -25f, -245f); arc(50f, 70f, 27f, 20f, -90f, 250f) }),
        g('T', s { line(20f, 10f, 80f, 10f) }, s { line(50f, 10f, 50f, 90f) }),
        g('U', s { line(25f, 10f, 25f, 62f); arc(50f, 62f, 25f, 28f, 180f, -180f); line(75f, 10f) }),
        g('V', s { line(20f, 10f, 50f, 90f, 80f, 10f) }),
        g('W', s { line(12f, 10f, 30f, 90f, 50f, 32f, 70f, 90f, 88f, 10f) }),
        g('X', s { line(24f, 10f, 76f, 90f) }, s { line(76f, 10f, 24f, 90f) }),
        g('Y', s { line(22f, 10f, 50f, 50f) }, s { line(78f, 10f, 50f, 50f, 50f, 90f) }),
        g('Z', s { line(24f, 10f, 76f, 10f, 24f, 90f, 76f, 90f) }),
        g('1', s { line(34f, 26f, 54f, 10f, 54f, 90f) }),
        g('2', s { arc(50f, 32f, 25f, 22f, 195f, 195f); line(24f, 90f, 78f, 90f) }),
        g('3', s { arc(48f, 30f, 24f, 20f, 200f, 250f); arc(48f, 70f, 27f, 20f, -90f, 250f) }),
        g('4', s { line(58f, 10f, 20f, 64f, 82f, 64f) }, s { line(62f, 32f, 62f, 90f) }),
        g('5', s { line(33f, 10f, 31f, 49f); arc(50f, 66f, 27f, 24f, -140f, 262f) }, s { line(33f, 10f, 74f, 10f) }),
        g('6', s { arc(58f, 58f, 30f, 46f, -78f, -102f); line(28f, 68f); arc(51f, 68f, 23f, 22f, 180f, -360f) }),
        g('7', s { line(22f, 10f, 78f, 10f, 40f, 90f) }),
        g('8', s { arc(50f, 30f, 20f, 20f, -90f, -180f); arc(50f, 70f, 25f, 20f, -90f, 360f); arc(50f, 30f, 20f, 20f, 90f, -180f) }),
        g('9', s { arc(50f, 32f, 23f, 22f, 0f, -360f); line(72f, 90f) }),
        g('0', s { arc(50f, 50f, 28f, 40f, -90f, -360f) })
    )

    fun resample(p: FloatArray): FloatArray {
        val out = ArrayList<Float>(); out += p[0]; out += p[1]; var left = 0f; var i = 0
        while (i + 3 < p.size) {
            val ax = p[i]; val ay = p[i + 1]; val bx = p[i + 2]; val by = p[i + 3]; val d = hypot(bx - ax, by - ay)
            var t = STEP - left
            while (t <= d) { out += ax + (bx - ax) * t / d; out += ay + (by - ay) * t / d; t += STEP }
            left = d - (t - STEP); i += 2
        }
        if (hypot(out[out.size - 2] - p[p.size - 2], out[out.size - 1] - p[p.size - 1]) > STEP * .3f) { out += p[p.size - 2]; out += p[p.size - 1] }
        return out.toFloatArray()
    }

    /** How near the path a finger must stay, in box units: wide for little hands, narrower when they grow. */
    fun reach(pace: Int) = when (pace) { 0 -> 17f; 1 -> 13f; else -> 10f }
    /** How far ahead along the path one finger move may jump. */
    const val AHEAD = 16f

    fun glyphFor(level: Int) = practiceIndex(level, Glyphs.size, 71)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0, recent: List<Int> = emptyList()): TraceState {
        val g = if (endless) pick(Random(seed), recent) else glyphFor(level)
        return TraceState(level, endless, pace, g, 0, 0, done, 0, (recent + g).takeLast(8), seed)
    }
    private fun pick(r: Random, recent: List<Int>): Int { val free = Glyphs.indices.filter { it !in recent }; return free[r.nextInt(free.size)] }

    fun finished(s: TraceState) = s.stroke >= Glyphs[s.glyph].strokes.size
    fun strokes(s: TraceState) = Glyphs[s.glyph].strokes.size

    /** The point the pen should be at now: where the current stroke has got to. */
    fun pen(s: TraceState): Pair<Float, Float>? {
        if (finished(s)) return null; val sm = Glyphs[s.glyph].samples[s.stroke]; val k = s.along.coerceAtMost(sm.size / 2 - 1)
        return sm[k * 2] to sm[k * 2 + 1]
    }

    /** Whether a finger put down at ([x], [y]) is close enough to the pen point to carry on. */
    fun canStart(s: TraceState, x: Float, y: Float): Boolean { val (px, py) = pen(s) ?: return false; return hypot(x - px, y - py) <= reach(s.pace) * 1.5f }

    /**
     * Moves the pen on as far as the finger at ([x], [y]) leads it, never backwards and never jumping across the letter.
     * Returns the new state and whether the stroke was finished by this move.
     */
    fun follow(s: TraceState, x: Float, y: Float): Pair<TraceState, Boolean> {
        if (finished(s)) return s to false
        val sm = Glyphs[s.glyph].samples[s.stroke]; val n = sm.size / 2; val r = reach(s.pace)
        val ahead = (AHEAD / STEP).toInt(); var best = -1
        for (k in s.along..(s.along + ahead).coerceAtMost(n - 1)) if (hypot(sm[k * 2] - x, sm[k * 2 + 1] - y) <= r) best = k
        if (best <= s.along) return s to false
        // Close enough to the end: the stroke is done.
        if (best >= n - 1 - (r * .5f / STEP).toInt()) return s.copy(stroke = s.stroke + 1, along = 0) to true
        return s.copy(along = best) to false
    }

    fun progress(s: TraceState): Float {
        val g = Glyphs[s.glyph]; if (finished(s)) return 1f; val total = g.lengths.sum()
        return (g.lengths.take(s.stroke).sum() + s.along * STEP) / total
    }

    fun hint(s: TraceState): String? {
        if (finished(s)) return null; val n = strokes(s)
        val which = if (n == 1) "Put your finger on the green dot" else "Put your finger on the green dot with ${s.stroke + 1} on it"
        return "$which and follow the arrow along the dots."
    }

    /** Endless: the next letter or number, not one of the last few. */
    fun next(s: TraceState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1, s.recent)

    /** Draws a whole stroke at once, as a test bot or a finished demo would. */
    fun traceStroke(s: TraceState): TraceState {
        var t = s; val sm = Glyphs[s.glyph].samples[s.stroke]; var k = s.along
        while (t.stroke == s.stroke) { k = (k + 4).coerceAtMost(sm.size / 2 - 1); t = follow(t, sm[k * 2], sm[k * 2 + 1]).first; if (k == sm.size / 2 - 1 && t.stroke == s.stroke) error("stuck on ${Glyphs[s.glyph].char} stroke ${s.stroke}") }
        return t
    }
}
