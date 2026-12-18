package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tangram: the seven classic pieces (two big triangles, a middle one, two small ones, a square and a slanted one) laid into a shadow shape.
 * Sizes are in steps where a small triangle's short side is 1. [figure] picks a picture from [Tangram.Figures], or -1 for a made-up shape kept
 * in [shape]. [cells] holds four numbers per piece: middle x and y in thousandths of a step, the turn in eighths of a circle, and 1 when flipped.
 * A piece that is still in the tray has x below 0 is not used: the tray is simply part of the table, below the shadow.
 */
@Serializable
data class TangramState(
    val level: Int, val endless: Boolean, val figure: Int, val mirror: Boolean, val shape: List<Int>, val use: List<Int>, val start: List<Int>,
    val cells: List<Int> = start, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object Tangram {
    /** The table is [W] steps wide and [H] high; the shadow sits in the upper part, the tray below. */
    const val W = 10f; const val H = 12.6f; const val TRAY = 7.8f
    /** Which kind each of the seven pieces is: 0 big, 1 middle, 2 small triangle, 3 square, 4 slanted. */
    val Kind = intArrayOf(0, 0, 1, 2, 2, 3, 4)
    val Names = listOf("big triangle", "big triangle", "middle triangle", "small triangle", "small triangle", "square", "slanted piece")
    private val Base: List<List<Pair<Float, Float>>> = listOf(
        listOf(0f to 0f, 2f to 0f, 0f to 2f), listOf(0f to 0f, 2f to 0f, 1f to 1f), listOf(0f to 0f, 1f to 0f, 0f to 1f),
        listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f), listOf(0f to 0f, 1f to 0f, 2f to 1f, 1f to 1f)
    ).map { v -> val cx = v.sumOf { it.first.toDouble() }.toFloat() / v.size; val cy = v.sumOf { it.second.toDouble() }.toFloat() / v.size; v.map { (x, y) -> (x - cx) to (y - cy) } }

    /** The corners of a piece of [kind] with its middle at x, y, turned [turn] eighths and flipped when [flip]. */
    fun corners(kind: Int, x: Float, y: Float, turn: Int, flip: Boolean): List<Pair<Float, Float>> {
        val a = turn * Math.PI.toFloat() / 4f; val c = cos(a); val s = sin(a)
        return Base[kind].map { (px, py) -> val fx = if (flip) -px else px; (x + fx * c - py * s) to (y + fx * s + py * c) }
    }
    /** The same with any turn in radians and a flip that can be part-way: [flipX] 1 is as made, -1 flipped. For drawing a piece as it moves. */
    fun cornersAt(kind: Int, x: Float, y: Float, angle: Float, flipX: Float): List<Pair<Float, Float>> {
        val c = cos(angle); val s = sin(angle)
        return Base[kind].map { (px, py) -> val fx = px * flipX; (x + fx * c - py * s) to (y + fx * s + py * c) }
    }
    fun pose(s: TangramState, p: Int) = s.cells.subList(p * 4, p * 4 + 4)
    fun corners(s: TangramState, p: Int): List<Pair<Float, Float>> { val q = pose(s, p); return corners(Kind[p], q[0] / 1000f, q[1] / 1000f, q[2], q[3] == 1) }

    // ==================== FIGURES ====================

    /** One piece of a figure, by its corners on the table grid. */
    class Part(val kind: Int, val pts: List<Pair<Float, Float>>)
    class Figure(val name: String, val parts: List<Part>, val eye: Pair<Float, Float>? = null)

    private const val HALF = 0.70710678f
    /** Reads "1+2h", "-h" or ".5" as a number. */
    private fun num(t: String): Float = t.replace("-", "+-").split("+").filter { it.isNotEmpty() }.sumOf { term ->
        if (term.endsWith("h")) { val k = term.dropLast(1); ((if (k == "-") -1f else if (k.isEmpty()) 1f else k.toFloat()) * HALF).toDouble() } else term.toDouble()
    }.toFloat()
    private fun fig(name: String, spec: String, eye: Pair<Float, Float>? = null) = Figure(name, spec.split(";").map { it.trim() }.filter { it.isNotEmpty() }.map { p ->
        val bits = p.split(" ").filter { it.isNotEmpty() }; val kind = "LMSQP".indexOf(bits[0][0])
        Part(kind, bits.drop(1).map { xy -> val (a, b) = xy.split(","); num(a) to num(b) })
    }, eye)

    /** Pictures, easy ones first; the first three use only some of the pieces. "h" in a number is half the long side of a small triangle, about 0.707. */
    val Figures: List<Figure> = listOf(
        fig("a square", "L 0,0 2,0 0,2; L 2,2 0,2 2,0"),
        fig("a tent", "L 2,2 0,2 2,0; L 2,2 2,0 4,2"),
        fig("a little boat", "L 2,3 2,1 4,3; S 2,3 1,3 2,4; S 2,4 2,3 3,4; M 2,3 4,3 3,4"),
        fig("a house", "L 2,2 2,0 0,2; L 2,2 2,0 4,2; Q 1,2 2,2 2,3 1,3; P 2,2 3,3 3,4 2,3; S 3,2 2,2 3,3; M 1,4 3,4 2,3; S 1,3 2,3 1,4"),
        fig("a pine tree", "M 0,0 -1,1 1,1; S -1.5,2 -.5,1 -.5,2; S -.5,1 -.5,2 .5,2; P -.5,1 .5,1 1.5,2 .5,2; L 0,2 -2,4 0,4; L 0,2 2,4 0,4; Q -.5,4 .5,4 .5,5 -.5,5"),
        fig("a sailing boat", "L 0,2 0,0 2,2; L -.25,2 -.25,0 -2.25,2; S -2,2 -1,2 -1,3; Q -1,2 0,2 0,3 -1,3; S 0,2 1,3 0,3; M 0,2 2,2 1,3; P 2,2 3,2 2,3 1,3"),
        fig("a fish", "L -2h,0 0,-2h 0,2h; L 2h,0 0,-2h 0,2h; M 2h,0 1+2h,-1 1+2h,1; S h,-h 0,-2h 2h,-2h; S h,h 0,2h 2h,2h; Q -2h,0 -3h,-h -2h,-2h -h,-h; P -2h,0 -h,h -3h,h -4h,0"),
        fig("a rocket", "M -1,1 1,1 0,0; L -1,1 1,1 -1,3; L 1,1 1,3 -1,3; S -1,3 -2,3 -1,2; S 1,3 2,3 1,2; Q -.5,3 .5,3 .5,4 -.5,4; P -.5,4 .5,4 -.5,5 -1.5,5"),
        fig("a cat", "S 0,-h -h,0 -h,-2h; S 0,-h h,0 h,-2h; Q 0,-h h,0 0,h -h,0; M -1,1+h 1,1+h 0,h; L -1,1+h 1,1+h 1,3+h; L -1,1+h -1,3+h 1,3+h; P 1,3+h 2,3+h 3,2+h 2,2+h"),
    )
    val Pictures = Figures.size

    /** The parts of a level's shape: a picture (perhaps mirrored) or a made-up shape. */
    fun parts(s: TangramState): List<Part> =
        if (s.figure >= 0) Figures[s.figure].parts.let { if (s.mirror) it.map { p -> Part(p.kind, p.pts.map { (x, y) -> -x to y }) } else it }
        else (0 until s.shape.size / 4).map { i -> val k = s.shape[i * 4]; Part(Kind[k], corners(Kind[k], s.shape[i * 4 + 1] / 1000f, s.shape[i * 4 + 2] / 1000f, s.shape[i * 4 + 3], false).map { (x, y) -> snapTo(x) to snapTo(y) }) }
    private fun snapTo(v: Float) = kotlin.math.round(v * 2f) / 2f

    /** Where the shadow is drawn: its parts moved so that the whole shape sits in the middle of the upper table. */
    fun target(s: TangramState): List<Part> {
        val ps = parts(s); val xs = ps.flatMap { it.pts.map { p -> p.first } }; val ys = ps.flatMap { it.pts.map { p -> p.second } }
        val dx = (W / 2 - (xs.min() + xs.max()) / 2).let { kotlin.math.round(it) }; val dy = (TRAY / 2 + .1f - (ys.min() + ys.max()) / 2).let { kotlin.math.round(it) }
        return ps.map { p -> Part(p.kind, p.pts.map { (x, y) -> (x + dx) to (y + dy) }) }
    }

    /** Which piece fills which part of the shape in our own answer. */
    fun answer(s: TangramState): Map<Int, Part> {
        val t = target(s); val out = HashMap<Int, Part>(); val left = s.use.toMutableList()
        for (part in t) { val p = left.first { Kind[it] == part.kind }; left.remove(p); out[p] = part }
        return out
    }

    /** The pose (middle x, y in thousandths, turn, flip) that puts a piece of [kind] exactly onto [part]. */
    fun poseFor(kind: Int, part: Part): List<Int> {
        val cx = part.pts.map { it.first }.average().toFloat(); val cy = part.pts.map { it.second }.average().toFloat()
        for (flip in listOf(false, true)) for (turn in 0 until 8) { val c = corners(kind, cx, cy, turn, flip); if (same(c, part.pts)) return listOf(kotlin.math.round(cx * 1000).toInt(), kotlin.math.round(cy * 1000).toInt(), turn, if (flip) 1 else 0) }
        error("no pose")
    }
    private fun same(a: List<Pair<Float, Float>>, b: List<Pair<Float, Float>>) = a.size == b.size && a.all { p -> b.any { q -> abs(p.first - q.first) < .02f && abs(p.second - q.second) < .02f } }
    /** A piece lies exactly on a part of our answer, or on any part of the same kind. */
    fun inPlace(s: TangramState, p: Int): Boolean { val c = corners(s, p); return target(s).any { it.kind == Kind[p] && same(c, it.pts) } }

    // ==================== PLAYING ====================

    fun move(s: TangramState, p: Int, x: Float, y: Float, turn: Int, flip: Boolean): TangramState {
        val (c, l) = s.log.move(s.cells, mapOf(p * 4 to kotlin.math.round(x * 1000).toInt(), p * 4 + 1 to kotlin.math.round(y * 1000).toInt(), p * 4 + 2 to ((turn % 8) + 8) % 8, p * 4 + 3 to if (flip) 1 else 0)); return s.copy(cells = c, log = l)
    }
    fun undo(s: TangramState): TangramState { val (c, l) = s.log.undo(s.cells) ?: return s; return s.copy(cells = c, log = l) }
    fun redo(s: TangramState): TangramState { val (c, l) = s.log.redo(s.cells) ?: return s; return s.copy(cells = c, log = l) }
    fun restart(s: TangramState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l) }

    /**
     * Pulls a dropped piece onto a nearby corner of the shadow or of another piece, so that edges meet cleanly.
     * Returns the new middle, or the same one when nothing is near.
     */
    fun snap(s: TangramState, p: Int, x: Float, y: Float, turn: Int, flip: Boolean, reach: Float = .38f): Pair<Float, Float> {
        val mine = corners(Kind[p], x, y, turn, flip)
        val anchors = target(s).flatMap { it.pts } + s.use.filter { it != p }.flatMap { corners(s, it) }
        var best: Pair<Float, Float>? = null; var bd = reach * reach
        for ((vx, vy) in mine) for ((ax, ay) in anchors) { val dx = ax - vx; val dy = ay - vy; val d = dx * dx + dy * dy; if (d < bd) { bd = d; best = dx to dy } }
        return best?.let { (x + it.first) to (y + it.second) } ?: (x to y)
    }

    private fun inside(pts: List<Pair<Float, Float>>, x: Float, y: Float): Boolean {
        var pos = 0; var neg = 0
        for (i in pts.indices) { val (ax, ay) = pts[i]; val (bx, by) = pts[(i + 1) % pts.size]; val c = (bx - ax) * (y - ay) - (by - ay) * (x - ax); if (c > 1e-5f) pos++ else if (c < -1e-5f) neg++ }
        return pos == 0 || neg == 0
    }
    /** Inside, or within [tol] of the edge: hairline gaps between pieces laid side by side do not count as holes. */
    private fun near(pts: List<Pair<Float, Float>>, x: Float, y: Float, tol: Float): Boolean {
        var pos = 0; var neg = 0
        for (i in pts.indices) { val (ax, ay) = pts[i]; val (bx, by) = pts[(i + 1) % pts.size]; val l = kotlin.math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay)).coerceAtLeast(1e-4f)
            val d = ((bx - ax) * (y - ay) - (by - ay) * (x - ax)) / l; if (d > tol) pos++ else if (d < -tol) neg++ }
        return pos == 0 || neg == 0
    }
    /** How much of the shadow is covered, 0..1, and how much of the pieces lies outside it, counted on a fine grid. */
    fun cover(s: TangramState): Pair<Float, Float> {
        val t = target(s).map { it.pts }; val mine = s.use.map { corners(s, it) }
        val xs = t.flatMap { it.map { p -> p.first } }; val ys = t.flatMap { it.map { p -> p.second } }
        var inT = 0; var hit = 0; var out = 0; val step = .1f
        var y = ys.min() - 1f + step * .437f
        while (y < ys.max() + 1f) { var x = xs.min() - 1f + step * .561f
            while (x < xs.max() + 1f) { val a = t.any { inside(it, x, y) }; val b = mine.any { near(it, x, y, .012f) }; val c = mine.any { inside(it, x, y) }; if (a) { inT++; if (b) hit++ } else if (c && t.none { near(it, x, y, .012f) }) out++; x += step }
            y += step }
        return hit / inT.toFloat() to out / inT.toFloat()
    }
    fun solved(s: TangramState): Boolean { val (c, o) = cover(s); return c > .985f && o < .015f }
    fun placed(s: TangramState) = s.use.count { inPlace(s, it) }

    fun stars(s: TangramState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: TangramState) = (s.use.size * 14 - s.hints * 8).coerceAtLeast(15)

    // ==================== MAKING ====================

    /** The order of pictures: the easy three, then the full pictures; later levels mix mirrored pictures with made-up shapes. */
    fun plan(level: Int): Pair<Int, Boolean> = when {
        level <= Pictures -> (level - 1) to false
        level % 3 == 0 -> -1 to false
        else -> (3 + (level * 5 + level / 3) % (Pictures - 3)) to (level % 2 == 0)
    }

    /** Where the pieces wait in the tray at first: big pieces on the upper row, small ones below, each turned a little at random. */
    private fun tray(use: List<Int>, rng: Random): List<Int> {
        val out = MutableList(28) { 0 }; for (p in 0 until 7) { out[p * 4] = -9000; out[p * 4 + 1] = -9000 }
        val big = use.filter { Kind[it] <= 1 || Kind[it] == 4 }.shuffled(rng); val small = use.filter { Kind[it] == 2 || Kind[it] == 3 }.shuffled(rng)
        fun lay(row: List<Int>, y: Float) {
            val widths = row.map { if (Kind[it] == 2 || Kind[it] == 3) 1f else 2f }; val gap = (W - widths.sum()) / (row.size + 1); var x = gap
            row.forEachIndexed { k, p ->
                val turn = when (Kind[p]) { 1, 4 -> if (rng.nextBoolean()) 0 else 4; 3 -> 0; else -> rng.nextInt(4) * 2 }; val flip = Kind[p] == 4 && rng.nextBoolean()
                val c = corners(Kind[p], 0f, 0f, turn, flip); val mx = (c.minOf { it.first } + c.maxOf { it.first }) / 2; val my = (c.minOf { it.second } + c.maxOf { it.second }) / 2
                out[p * 4] = ((x + widths[k] / 2 - mx) * 1000).toInt(); out[p * 4 + 1] = ((y - my) * 1000).toInt(); out[p * 4 + 2] = turn; out[p * 4 + 3] = if (flip) 1 else 0
                x += widths[k] + gap
            }
        }
        lay(big, TRAY + 1.45f); lay(small, TRAY + 3.6f)
        return out
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, figure: Int = -2, mirror: Boolean = false, done: Int = 0, points: Int = 0): TangramState {
        val rng = Random(seed); val (f, m) = if (figure >= -1) figure to mirror else plan(level)
        val shape = if (f < 0) madeUp(rng) else emptyList()
        val use = if (f >= 0) Figures[f].parts.let { parts -> val left = (0..6).toMutableList(); parts.map { part -> left.first { Kind[it] == part.kind }.also { left.remove(it) } } }.sorted() else (0..6).toList()
        return TangramState(level, endless, f, m, shape, use, tray(use, rng), done = done, points = points)
    }
    /** Endless: [kind] 0 pictures, 1 made-up shapes, 2 both. */
    fun endless(seed: Int, kind: Int, done: Int, points: Int): TangramState {
        val rng = Random(seed); val made = kind == 1 || kind == 2 && rng.nextBoolean()
        return if (made) new(1, seed, true, -1, false, done, points) else new(1, seed, true, 3 + rng.nextInt(Pictures - 3), rng.nextBoolean(), done, points)
    }

    /**
     * A made-up shape: the seven pieces laid one by one on the grid, each touching the others along a side, none on top of another.
     * Kept as (piece, middle x, middle y in thousandths, turn) for each piece.
     * Each grid square is cut into four quarter triangles; every piece laid along the grid covers whole quarters, so overlaps are exact.
     */
    private fun madeUp(rng: Random): List<Int> {
        while (true) {
            val used = HashSet<Int>(); val out = ArrayList<Int>(); var ok = true
            for (p in listOf(0, 1, 2, 5, 6, 3, 4)) {
                val tries = ArrayList<Triple<List<Int>, Pair<Float, Float>, Int>>()
                for (turn in 0 until 8 step 2) for (gx in -4..4) for (gy in -4..4) {
                    val t = turn
                    // Middles that land the corners on whole grid points.
                    val probe = corners(Kind[p], 0f, 0f, t, false); val ox = probe[0].first - kotlin.math.floor(probe[0].first); val oy = probe[0].second - kotlin.math.floor(probe[0].second)
                    val cx = gx - ox; val cy = gy - oy; val qs = quarters(corners(Kind[p], cx, cy, t, false)) ?: continue
                    if (qs.any { it in used }) continue
                    val touch = if (used.isEmpty()) 1 else qs.count { q -> neighbours(q).any { it in used } }
                    if (touch == 0) continue
                    tries += Triple(qs, cx to cy, t)
                }
                if (tries.isEmpty()) { ok = false; break }
                // Prefer spots that touch a lot, so the shape stays compact, with a little chance in it.
                val pick = tries.map { it to it.first.count { q -> neighbours(q).any { n -> n in used } } + rng.nextFloat() * 3f }.maxBy { it.second }.first
                used += pick.first; out += p; out += kotlin.math.round(pick.second.first * 1000).toInt(); out += kotlin.math.round(pick.second.second * 1000).toInt(); out += pick.third
            }
            if (!ok) continue
            val pts = (0 until 7).flatMap { i -> corners(Kind[out[i * 4]], out[i * 4 + 1] / 1000f, out[i * 4 + 2] / 1000f, out[i * 4 + 3], false) }
            if (pts.maxOf { it.first } - pts.minOf { it.first } > 6f || pts.maxOf { it.second } - pts.minOf { it.second } > 5.5f) continue
            return out
        }
    }
    /** The quarter triangles a grid-laid piece covers, or null when it is not laid along the grid. Quarter q of square (x, y): 0 top, 1 right, 2 bottom, 3 left. */
    private fun quarters(pts: List<Pair<Float, Float>>): List<Int>? {
        if (pts.any { abs(it.first - kotlin.math.round(it.first)) > .01f || abs(it.second - kotlin.math.round(it.second)) > .01f }) return null
        val out = ArrayList<Int>()
        val x0 = pts.minOf { it.first }.toInt() - 1; val x1 = pts.maxOf { it.first }.toInt() + 1; val y0 = pts.minOf { it.second }.toInt() - 1; val y1 = pts.maxOf { it.second }.toInt() + 1
        for (gx in x0..x1) for (gy in y0..y1) for (q in 0..3) {
            val (mx, my) = when (q) { 0 -> .5f to .2f; 1 -> .8f to .5f; 2 -> .5f to .8f; else -> .2f to .5f }
            if (inside(pts, gx + mx, gy + my)) out += ((gx + 20) * 64 + (gy + 20)) * 4 + q
        }
        return out
    }
    private fun neighbours(q: Int): List<Int> {
        val cell = q / 4; val k = q % 4; val gx = cell / 64; val gy = cell % 64
        fun at(x: Int, y: Int, kk: Int) = (x * 64 + y) * 4 + kk
        val across = when (k) { 0 -> at(gx, gy - 1, 2); 1 -> at(gx + 1, gy, 3); 2 -> at(gx, gy + 1, 0); else -> at(gx - 1, gy, 1) }
        return listOf(across, at(gx, gy, (k + 1) % 4), at(gx, gy, (k + 3) % 4))
    }

    // ==================== HINTS ====================

    /** One piece that is not where our answer has it, and where it goes. */
    fun hint(s: TangramState): LogicHint? {
        if (solved(s)) return null
        val t = target(s)
        // A part already filled exactly by a piece of its kind counts as done; the first part still open gets a free piece of its kind.
        val sitting = t.indices.associateWith { k -> s.use.firstOrNull { Kind[it] == t[k].kind && same(corners(s, it), t[k].pts) } }
        val busy = sitting.values.filterNotNull().toSet()
        for (k in t.indices) {
            if (sitting[k] != null) continue
            val q = s.use.firstOrNull { Kind[it] == t[k].kind && it !in busy } ?: continue
            return LogicHint("The glowing ${Names[q]} goes on the outline shown.", setOf(q), put = k)
        }
        return LogicHint("Some pieces are not quite in. Undo or move them until the shadow is covered.", emptySet(), wrong = true)
    }
}
