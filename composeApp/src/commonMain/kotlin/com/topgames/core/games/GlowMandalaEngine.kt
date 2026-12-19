package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** One stroke of light: which brush and colour, and its points packed into ints (x and y from -1..1 on a 4096 grid). */
@Serializable
data class GlowStroke(val brush: Int, val colour: Int, val pts: List<Int>)

@Serializable
data class GlowPicture(val segments: Int = 8, val mirror: Boolean = true, val strokes: List<GlowStroke> = emptyList())

@Serializable
data class GlowState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val picture: GlowPicture = GlowPicture(),
    val brush: Int = 0,
    val colour: Int = 0,
    val fade: Boolean = false,
    /** The shape to trace, in one slice of the circle (polar, see [GlowMandala.fold]); packed like stroke points. */
    val pattern: Int = 0,
    val guide: List<Int> = emptyList(),
    val covered: String = "",
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = picture.segments in GlowMandala.Segments && guide.isNotEmpty() && covered.length == guide.size && brush in 0..3 && colour in 0 until GlowMandala.COLOURS && picture.strokes.size <= GlowMandala.MAX_STROKES
}

object GlowMandala {
    val Segments = listOf(6, 8, 10, 12, 16)
    const val COLOURS = 8
    const val MAX_STROKES = 400
    val PatternNames = listOf("a ring", "two rings", "petals", "a crown", "rays", "leaves", "a wavy ring", "spiral arms", "a star", "double petals")
    const val REACH = .055f

    fun pack(x: Float, y: Float): Int = (((x.coerceIn(-1f, 1f) + 1f) / 2f * 4095).toInt() shl 12) or (((y.coerceIn(-1f, 1f) + 1f) / 2f) * 4095).toInt()
    fun ux(p: Int) = (p ushr 12) / 4095f * 2f - 1f
    fun uy(p: Int) = (p and 4095) / 4095f * 2f - 1f

    fun segmentsFor(level: Int) = Segments[((level - 1) / 2) % Segments.size]
    fun patternFor(level: Int) = practiceIndex(level, PatternNames.size, 127)
    fun patternForPace(pace: Int, rng: Random) = when (pace) { 0 -> listOf(0, 1, 2, 4)[rng.nextInt(4)]; 1 -> listOf(2, 3, 5, 6, 8)[rng.nextInt(5)]; else -> listOf(3, 6, 7, 9)[rng.nextInt(4)] }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, segments: Int = -1): GlowState {
        val seg = if (segments in Segments) segments else if (endless) 8 else segmentsFor(level)
        val s = GlowState(level, endless, pace, GlowPicture(seg, mirror = true), colour = (level + seed) % (COLOURS - 1), seed = seed)
        return lay(s, if (endless) patternForPace(pace, Random(seed)) else patternFor(level))
    }

    /** The width of one slice: half a segment when mirrored, a whole segment otherwise. */
    fun slice(p: GlowPicture) = (2 * PI / p.segments / (if (p.mirror) 2 else 1)).toFloat()

    /** Folds any point of the circle into the first slice, the way the mirrors see it. Returns (radius, angle). */
    fun fold(p: GlowPicture, x: Float, y: Float): Pair<Float, Float> {
        val r = hypot(x, y); val seg = (2 * PI / p.segments).toFloat()
        var a = atan2(y, x).let { if (it < 0) it + 2 * PI.toFloat() else it } % seg
        if (p.mirror && a > seg / 2) a = seg - a
        return r to a
    }

    /** Every place a point appears once the slices and mirrors repeat it. */
    fun images(p: GlowPicture, x: Float, y: Float): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>(p.segments * 2); val r = hypot(x, y); val a0 = atan2(y, x); val seg = 2 * PI.toFloat() / p.segments
        for (k in 0 until p.segments) { val a = a0 + k * seg; out += (cos(a) * r) to (sin(a) * r); if (p.mirror) { val m = -a0 + k * seg; out += (cos(m) * r) to (sin(m) * r) } }
        return out
    }

    /** Lays out pattern [kind] inside the first slice. Points are stored as x, y of that slice. */
    fun lay(s: GlowState, kind: Int): GlowState {
        val w = slice(s.picture); val pts = ArrayList<Pair<Float, Float>>()
        fun polar(r: Float, f: Float) { val a = f.coerceIn(0f, 1f) * w; pts += (cos(a) * r) to (sin(a) * r) }
        fun curve(steps: Int, f: (Float) -> Pair<Float, Float>) { var last: Pair<Float, Float>? = null
            for (i in 0..steps * 6) { val (r, ff) = f(i / (steps * 6f)); val a = ff.coerceIn(0f, 1f) * w; val p = (cos(a) * r) to (sin(a) * r)
                if (last == null || hypot(p.first - last.first, p.second - last.second) >= .035f) { pts += p; last = p } } }
        when (kind) {
            0 -> curve(10) { t -> .55f to t }
            1 -> { curve(10) { t -> .35f to t }; curve(10) { t -> .75f to t } }
            2 -> curve(14) { t -> (.2f + .6f * t) to (.85f * sin(t * PI.toFloat())) }
            3 -> curve(14) { t -> (.6f + .18f * (1f - kotlin.math.abs(t * 2f - 1f))) to t }
            4 -> curve(10) { t -> (.15f + .8f * t) to (if (s.picture.mirror) .02f else .5f) }
            5 -> curve(16) { t -> (.3f + .5f * t) to (.5f + .45f * sin(t * 2 * PI.toFloat())) }
            6 -> curve(14) { t -> (.55f + .1f * sin(t * 2 * PI.toFloat())) to t }
            7 -> curve(14) { t -> (.12f + .8f * t) to t }
            8 -> curve(12) { t -> (.3f + .6f * t) to (1f - t) }
            else -> { curve(12) { t -> (.18f + .3f * t) to (.8f * sin(t * PI.toFloat())) }; curve(12) { t -> (.55f + .35f * t) to (.8f * sin(t * PI.toFloat())) } }
        }
        val guide = pts.map { (x, y) -> pack(x, y) }
        return s.copy(pattern = kind, guide = guide, covered = "0".repeat(guide.size))
    }

    fun progress(s: GlowState) = if (s.guide.isEmpty()) 0f else s.covered.count { it == '1' } / s.guide.size.toFloat()
    fun patternDone(s: GlowState) = progress(s) >= .9f

    /** Marks guide points that the stroke passes over anywhere on the circle (all slices count, as they are mirrors). */
    private fun cover(s: GlowState, covered: String, pts: List<Int>): String {
        val sb = StringBuilder(covered); val folded = pts.map { val (r, a) = fold(s.picture, ux(it), uy(it)); (cos(a) * r) to (sin(a) * r) }
        for ((k, g) in s.guide.withIndex()) { if (sb[k] == '1') continue; val gx = ux(g); val gy = uy(g)
            if (folded.any { (x, y) -> hypot(x - gx, y - gy) < REACH }) sb.setCharAt(k, '1') }
        return sb.toString()
    }

    fun stroke(s: GlowState, pts: List<Int>, keep: Boolean = true): GlowState {
        if (pts.size < 2) return s
        val cov = cover(s, s.covered, pts)
        val strokes = if (!keep) s.picture.strokes else (s.picture.strokes + GlowStroke(s.brush, s.colour, pts)).let { if (it.size > MAX_STROKES) it.drop(it.size - MAX_STROKES) else it }
        return s.copy(picture = s.picture.copy(strokes = strokes), covered = cov)
    }

    fun recount(s: GlowState): GlowState { var c = "0".repeat(s.guide.size); for (st in s.picture.strokes) c = cover(s, c, st.pts); return s.copy(covered = c) }
    fun undo(s: GlowState) = if (s.picture.strokes.isEmpty()) s else recount(s.copy(picture = s.picture.copy(strokes = s.picture.strokes.dropLast(1))))
    fun clear(s: GlowState) = s.copy(picture = s.picture.copy(strokes = emptyList()), covered = "0".repeat(s.guide.size))
    /** Changes the number of slices or the mirror: the drawing starts afresh and the pattern is laid for the new slices. */
    fun reshape(s: GlowState, segments: Int, mirror: Boolean) = lay(s.copy(picture = GlowPicture(segments, mirror)), s.pattern)

    fun advance(s: GlowState): GlowState {
        val n = s.copy(done = s.done + 1); if (won(n)) return n
        return lay(n.copy(picture = n.picture.copy(strokes = emptyList()), colour = (n.colour + 3) % (COLOURS - 1)), patternForPace(n.pace, Random(n.seed + n.done * 13)))
    }
    fun won(s: GlowState) = !s.endless && s.done >= 1
    fun stars(s: GlowState) = (3 - s.hints).coerceIn(1, 3)

    /** The first untraced stretch of the pattern, with a sentence on how to draw it. */
    fun hint(s: GlowState): Triple<Int, Int, String>? {
        val k = s.covered.indexOf('0'); if (k < 0) return null
        var end = k; while (end + 1 < s.guide.size && s.covered[end + 1] == '0' && hypot(ux(s.guide[end]) - ux(s.guide[end + 1]), uy(s.guide[end]) - uy(s.guide[end + 1])) < .08f) end++
        return Triple(k, end, "Trace the glowing dots, starting from the bright one.")
    }
}
