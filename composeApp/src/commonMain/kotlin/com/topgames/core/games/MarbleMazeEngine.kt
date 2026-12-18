package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Marble Maze: a wooden tray with walls and holes. Tilt the tray to roll the marble from the start to the cup.
 * The maze is [cols] by [rows] cells, each one step wide. [walls] holds, for each cell, bit 1 when its right side is shut and
 * bit 2 when its lower side is shut (the outer border is always shut). [holes] are cells with a hole in them, each with a
 * nudge off the middle in tenths ([nudge], two numbers per hole). The marble's place and speed are kept so a game can carry on.
 */
@Serializable
data class MarbleMazeState(
    val level: Int, val endless: Boolean, val cols: Int, val rows: Int, val walls: List<Int>, val holes: List<Int>, val nudge: List<Int>,
    val start: Int, val goal: Int, val x: Float = 0f, val y: Float = 0f, val vx: Float = 0f, val vy: Float = 0f,
    val falls: Int = 0, val hints: Int = 0, val seconds: Int = 0, val done: Int = 0, val points: Int = 0
)

/** The marble while it rolls. */
class MarbleBall(var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f)

/** What happened in one step: nothing, a knock on a wall (how hard), a fall into hole [hole], or the cup. */
data class MarbleEvent(val knock: Float = 0f, val hole: Int = -1, val home: Boolean = false)

object MarbleMaze {
    const val R = .27f          // the marble
    const val HALF = .07f       // half a wall's thickness
    const val HOLE = .30f       // a hole
    const val CUP = .30f        // the cup at the goal
    const val PULL = 15f        // how fast the marble speeds up on a full tilt, steps per second per second

    fun cx(s: MarbleMazeState, c: Int) = c % s.cols + .5f
    fun cy(s: MarbleMazeState, c: Int) = c / s.cols + .5f
    fun holeAt(s: MarbleMazeState, i: Int) = (cx(s, s.holes[i]) + s.nudge[i * 2] / 10f) to (cy(s, s.holes[i]) + s.nudge[i * 2 + 1] / 10f)
    fun open(s: MarbleMazeState, a: Int, b: Int): Boolean {
        val (lo, hi) = if (a < b) a to b else b to a
        return if (hi - lo == 1 && hi % s.cols != 0) s.walls[lo] and 1 == 0 else if (hi - lo == s.cols) s.walls[lo] and 2 == 0 else false
    }
    fun next(s: MarbleMazeState, c: Int) = buildList { val x = c % s.cols; val y = c / s.cols
        if (x > 0) add(c - 1); if (x < s.cols - 1) add(c + 1); if (y > 0) add(c - s.cols); if (y < s.rows - 1) add(c + s.cols) }.filter { open(s, c, it) }

    /** The way from [from] to the goal through open sides, cell by cell, or empty when there is none. */
    fun path(s: MarbleMazeState, from: Int, avoidHoles: Boolean = true): List<Int> {
        val back = IntArray(s.cols * s.rows) { -1 }; back[from] = from; val q = ArrayDeque(listOf(from)); val bad = if (avoidHoles) s.holes.toSet() else emptySet()
        while (q.isNotEmpty()) { val c = q.removeFirst(); if (c == s.goal) break; for (n in next(s, c)) if (back[n] < 0 && n !in bad) { back[n] = c; q.addLast(n) } }
        if (back[s.goal] < 0) return emptyList()
        val out = ArrayList<Int>(); var c = s.goal; while (c != from) { out += c; c = back[c] }; out += from; return out.reversed()
    }
    fun cellOf(s: MarbleMazeState, x: Float, y: Float) = y.toInt().coerceIn(0, s.rows - 1) * s.cols + x.toInt().coerceIn(0, s.cols - 1)

    /** Every wall as a line from (x1, y1) to (x2, y2), four numbers each. Touching walls along a row are joined. */
    fun segments(s: MarbleMazeState): FloatArray {
        val out = ArrayList<Float>()
        fun add(a: Float, b: Float, c: Float, d: Float) { out += a; out += b; out += c; out += d }
        add(0f, 0f, s.cols.toFloat(), 0f); add(0f, s.rows.toFloat(), s.cols.toFloat(), s.rows.toFloat()); add(0f, 0f, 0f, s.rows.toFloat()); add(s.cols.toFloat(), 0f, s.cols.toFloat(), s.rows.toFloat())
        for (y in 0 until s.rows) { var run = -1
            for (x in 0..s.cols) { val shut = x < s.cols && y < s.rows - 1 && s.walls[y * s.cols + x] and 2 != 0
                if (shut && run < 0) run = x; if (!shut && run >= 0) { add(run.toFloat(), y + 1f, x.toFloat(), y + 1f); run = -1 } } }
        for (x in 0 until s.cols - 1) { var run = -1
            for (y in 0..s.rows) { val shut = y < s.rows && s.walls[y * s.cols + x] and 1 != 0
                if (shut && run < 0) run = y; if (!shut && run >= 0) { add(x + 1f, run.toFloat(), x + 1f, y.toFloat()); run = -1 } } }
        return out.toFloatArray()
    }

    /**
     * Rolls the marble on for [dt] seconds with the tray tilted by ([tx], [ty]), each -1..1. Walls bounce it back a little;
     * the lip of a hole draws it in; the cup catches it when it rolls in gently enough.
     */
    fun step(s: MarbleMazeState, seg: FloatArray, b: MarbleBall, tx: Float, ty: Float, dt: Float): MarbleEvent {
        var knock = 0f; val n = (dt / (1f / 240f)).toInt().coerceIn(1, 12); val h = dt / n
        for (k in 0 until n) {
            b.vx += tx * PULL * h; b.vy += ty * PULL * h
            // Rolling slows it gently; a tilt never stops it dead.
            val drag = 1f - 1.15f * h; b.vx *= drag; b.vy *= drag
            val sp = sqrt(b.vx * b.vx + b.vy * b.vy); if (sp > 9f) { b.vx *= 9f / sp; b.vy *= 9f / sp }
            // The lip of a hole leans in.
            for (i in s.holes.indices) { val (hx, hy) = holeAt(s, i); val dx = hx - b.x; val dy = hy - b.y; val d = sqrt(dx * dx + dy * dy)
                if (d < HOLE + R * .55f && d > 1e-4f) { val pull = 9f * (1f - d / (HOLE + R * .55f)); b.vx += dx / d * pull * h; b.vy += dy / d * pull * h } }
            b.x += b.vx * h; b.y += b.vy * h
            var i = 0
            while (i < seg.size) {
                val ax = seg[i]; val ay = seg[i + 1]; val bx = seg[i + 2]; val by = seg[i + 3]; i += 4
                if (b.x < minOf(ax, bx) - 1f || b.x > maxOf(ax, bx) + 1f || b.y < minOf(ay, by) - 1f || b.y > maxOf(ay, by) + 1f) continue
                val ex = bx - ax; val ey = by - ay; val len2 = ex * ex + ey * ey
                val t = (((b.x - ax) * ex + (b.y - ay) * ey) / len2).coerceIn(0f, 1f); val px = ax + ex * t; val py = ay + ey * t
                val dx = b.x - px; val dy = b.y - py; val d = sqrt(dx * dx + dy * dy); val reach = R + HALF
                if (d < reach && d > 1e-5f) {
                    val nx = dx / d; val ny = dy / d; b.x = px + nx * reach; b.y = py + ny * reach
                    val vn = b.vx * nx + b.vy * ny
                    if (vn < 0f) { b.vx -= 1.38f * vn * nx; b.vy -= 1.38f * vn * ny; knock = maxOf(knock, -vn) }
                }
            }
            for (j in s.holes.indices) { val (hx, hy) = holeAt(s, j); val dx = hx - b.x; val dy = hy - b.y; if (dx * dx + dy * dy < (HOLE - R * .25f) * (HOLE - R * .25f)) return MarbleEvent(knock, hole = j) }
            val gx = cx(s, s.goal) - b.x; val gy = cy(s, s.goal) - b.y
            if (gx * gx + gy * gy < CUP * CUP && b.vx * b.vx + b.vy * b.vy < 49f) return MarbleEvent(knock, home = true)
        }
        return MarbleEvent(knock)
    }

    fun ball(s: MarbleMazeState) = MarbleBall(s.x, s.y, s.vx, s.vy)
    fun keep(s: MarbleMazeState, b: MarbleBall) = s.copy(x = b.x, y = b.y, vx = b.vx, vy = b.vy)
    /** Back to the start after a fall. */
    fun fell(s: MarbleMazeState) = s.copy(x = cx(s, s.start), y = cy(s, s.start), vx = 0f, vy = 0f, falls = s.falls + 1)
    fun restart(s: MarbleMazeState) = s.copy(x = cx(s, s.start), y = cy(s, s.start), vx = 0f, vy = 0f, falls = 0, seconds = 0)

    fun stars(s: MarbleMazeState) = when { s.falls == 0 && s.hints == 0 -> 3; s.falls <= 2 && s.hints <= 1 -> 2; else -> 1 }
    fun score(s: MarbleMazeState) = (s.cols * s.rows + s.holes.size * 12 - s.falls * 6 - s.hints * 10).coerceAtLeast(10)

    // ==================== MAKING ====================

    /** Size and holes for a level: small and open at first, then bigger with more holes, a few loops always left in. */
    fun plan(level: Int): Triple<Int, Int, Int> {
        val l = level - 1
        val cols = (4 + l / 3).coerceAtMost(9); val rows = (cols * 4 + 2) / 3 + (l % 3 == 2).let { if (it) 1 else 0 }
        val holes = when { level == 1 -> 0; level <= 3 -> 1; else -> (1 + l / 2).coerceAtMost(cols * rows / 5) }
        return Triple(cols, rows.coerceAtMost(12), holes)
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Triple<Int, Int, Int>? = null, done: Int = 0, points: Int = 0): MarbleMazeState {
        val (cols, rows, holeCount) = size ?: plan(level); val rng = Random(seed); val n = cols * rows
        // A maze with one way through, dug from a random cell...
        val walls = IntArray(n) { 3 }; val seen = BooleanArray(n); val stack = ArrayDeque<Int>()
        fun dig(a: Int, b: Int) { val (lo, hi) = if (a < b) a to b else b to a; walls[lo] = walls[lo] and (if (hi - lo == 1) 2 else 1) }
        val first = rng.nextInt(n); seen[first] = true; stack.addLast(first)
        while (stack.isNotEmpty()) {
            val c = stack.last(); val x = c % cols; val y = c / cols
            val options = buildList { if (x > 0) add(c - 1); if (x < cols - 1) add(c + 1); if (y > 0) add(c - cols); if (y < rows - 1) add(c + cols) }.filter { !seen[it] }
            if (options.isEmpty()) { stack.removeLast(); continue }
            val nx = options[rng.nextInt(options.size)]; dig(c, nx); seen[nx] = true; stack.addLast(nx)
        }
        // ...then a few extra openings, so there is more than one way round and the tray feels open.
        repeat(n / 6) { val c = rng.nextInt(n); val x = c % cols; val y = c / cols; if (rng.nextBoolean() && x < cols - 1) dig(c, c + 1) else if (y < rows - 1) dig(c, c + cols) }
        // Start in the top row, the cup as far away as the maze allows along the bottom.
        val start = rng.nextInt(cols)
        val base = MarbleMazeState(level, endless, cols, rows, walls.toList(), emptyList(), emptyList(), start, start)
        val far = distances(base, start); val goal = (n - cols until n).maxBy { far[it] * 10 + rng.nextInt(10) }
        var s = base.copy(goal = goal, x = cx(base, start), y = cy(base, start))
        // Holes go where the marble is likely to roll by, but never so as to shut the way: the way round them stays open.
        val holes = ArrayList<Int>(); val nudge = ArrayList<Int>()
        val way = path(s, start).toSet()
        val near = (0 until n).filter { it != start && it != goal && it !in way && next(s, it).any { o -> o in way } }.shuffled(rng)
        val rest = (0 until n).filter { it != start && it != goal && it !in way && it !in near }.shuffled(rng)
        for (c in near + rest) {
            if (holes.size >= holeCount) break
            // A hole off to one side of its cell, toward the open side it is entered from, so it catches a careless roll.
            val opens = next(s, c); val o = opens.firstOrNull { it in way } ?: opens.firstOrNull() ?: continue
            val dx = (o % cols) - (c % cols); val dy = (o / cols) - (c / cols)
            val t = s.copy(holes = holes + c, nudge = nudge + listOf(dx * 1, dy * 1))
            if (path(t, start).isEmpty()) continue
            holes += c; nudge += dx * 1; nudge += dy * 1; s = t
        }
        return s.copy(done = done, points = points)
    }
    private fun distances(s: MarbleMazeState, from: Int): IntArray {
        val d = IntArray(s.cols * s.rows) { -1 }; d[from] = 0; val q = ArrayDeque(listOf(from))
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (o in next(s, c)) if (d[o] < 0) { d[o] = d[c] + 1; q.addLast(o) } }
        return d
    }
    /** Endless: [size] 0 small, 1 middle, 2 big, 3 growing. */
    fun endless(seed: Int, size: Int, done: Int, points: Int): MarbleMazeState {
        val dims = when (size) { 0 -> Triple(5, 7, 2); 1 -> Triple(7, 9, 5); 2 -> Triple(9, 12, 9); else -> plan(4 + done * 2) }
        return new(1, seed, true, dims, done, points)
    }

    /** The way to the cup from where the marble is, cell by cell, round the holes. */
    fun hint(s: MarbleMazeState): LogicHint? {
        val from = cellOf(s, s.x, s.y); if (from == s.goal) return null
        val p = path(s, from).ifEmpty { path(s, from, false) }; if (p.isEmpty()) return null
        return LogicHint("Follow the glowing trail to the cup. Tilt gently round the corners.", p.toSet(), put = p.getOrElse(1) { s.goal })
    }

    /** Which way to tilt to roll toward the middle of [cell] from the marble: a steady hand, not a shove. For tests and the guide. */
    fun steer(s: MarbleMazeState, b: MarbleBall, cell: Int): Pair<Float, Float> {
        val dx = cx(s, cell) - b.x; val dy = cy(s, cell) - b.y
        val tx = (dx * 2.2f - b.vx * .55f).coerceIn(-1f, 1f); val ty = (dy * 2.2f - b.vy * .55f).coerceIn(-1f, 1f)
        return tx to ty
    }
    fun near(a: Float, b: Float) = abs(a - b) < .5f
}
