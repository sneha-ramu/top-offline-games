package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Peg Jump: classic peg solitaire. A peg jumps over a neighbour in a straight line into an empty hole, and the peg it jumped over is taken off.
 * The goal is one peg left. [board] is 0 English cross (33 holes), 1 French (37 holes), 2 triangle (15 holes).
 * [cells] holds 0 for an empty hole and the peg's own number (1 and up) for a peg, one number per hole of the board, so each marble keeps its colour. [skin] is 0 wood, 1 marble, 2 glass.
 * [classic] is the full board with one gap, as the game is sold in shops.
 */
@Serializable
data class PegJumpState(
    val level: Int, val endless: Boolean, val board: Int, val skin: Int, val start: List<Int>, val classic: Boolean = false,
    val cells: List<Int> = start, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

/** One jump: the peg in [from] goes over [over] into [to]. */
data class PegJumpMove(val from: Int, val over: Int, val to: Int)

object PegJump {
    val BoardNames = listOf("English board", "French board", "Triangle board")
    val SkinNames = listOf("Wood", "Marble", "Glass")

    /** One board: where every hole is (in board squares, the middle of the board at 0,0) and every straight line of three holes. */
    class Shape(val x: FloatArray, val y: FloatArray, val lines: List<PegJumpMove>, val middle: Int, val span: Float) {
        val size get() = x.size
        /** The lines that start at each hole. */
        val from: Array<List<PegJumpMove>> = Array(x.size) { h -> lines.filter { it.from == h } }
        /** The ways the board can be turned or mirrored onto itself, as where each hole goes. */
        val turns: List<IntArray> by lazy {
            val tri = x.any { kotlin.math.abs(it - kotlin.math.round(it)) > .1f }
            val maps: List<(Float, Float) -> Pair<Float, Float>> = if (tri) (0 until 6).map { k -> val a = k / 2 * 2.0943951f; val c = kotlin.math.cos(a); val s = kotlin.math.sin(a); val f = k % 2 == 1
                { px: Float, py: Float -> val qx = if (f) -px else px; (qx * c - py * s) to (qx * s + py * c) } }
                else listOf({ a: Float, b: Float -> a to b }, { a, b -> -b to a }, { a, b -> -a to -b }, { a, b -> b to -a }, { a, b -> -a to b }, { a, b -> a to -b }, { a, b -> b to a }, { a, b -> -b to -a })
            maps.mapNotNull { f -> val out = IntArray(size) { -1 }
                for (i in 0 until size) { val (qx, qy) = f(x[i], y[i]); out[i] = (0 until size).firstOrNull { j -> kotlin.math.abs(x[j] - qx) < .05f && kotlin.math.abs(y[j] - qy) < .05f } ?: -1 }
                out.takeIf { o -> o.all { it >= 0 } } }
        }
    }

    /** A set of board states kept as bare numbers, so millions fit in little memory. Stops growing past [most]. */
    private class StateSet(private val most: Int = 1 shl 23) {
        private var keys = LongArray(1 shl 16); private var n = 0
        private fun slot(k: Long, t: LongArray): Int { var h = (k * -7046029254386353131L ushr 40).toInt() and (t.size - 1); while (t[h] != 0L && t[h] != k) h = (h + 1) and (t.size - 1); return h }
        operator fun contains(k: Long) = keys[slot(k, keys)] == k
        fun add(k: Long) {
            if (n * 2 >= keys.size) { if (keys.size >= most) return; val old = keys; keys = LongArray(old.size * 2); for (o in old) if (o != 0L) keys[slot(o, keys)] = o }
            val h = slot(k, keys); if (keys[h] == 0L) { keys[h] = k; n++ }
        }
    }

    val Shapes: List<Shape> by lazy { listOf(square(english = true), square(english = false), triangle()) }

    private fun square(english: Boolean): Shape {
        fun on(r: Int, c: Int): Boolean {
            if (r !in 0..6 || c !in 0..6) return false
            return if (english) !((r < 2 || r > 4) && (c < 2 || c > 4)) else when (r) { 0, 6 -> c in 2..4; 1, 5 -> c in 1..5; else -> true }
        }
        val at = HashMap<Int, Int>(); val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
        for (r in 0..6) for (c in 0..6) if (on(r, c)) { at[r * 7 + c] = xs.size; xs += c - 3f; ys += r - 3f }
        val lines = ArrayList<PegJumpMove>()
        for (r in 0..6) for (c in 0..6) if (on(r, c)) for ((dr, dc) in listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0)) if (on(r + dr, c + dc) && on(r + 2 * dr, c + 2 * dc))
            lines += PegJumpMove(at.getValue(r * 7 + c), at.getValue((r + dr) * 7 + c + dc), at.getValue((r + 2 * dr) * 7 + c + 2 * dc))
        return Shape(xs.toFloatArray(), ys.toFloatArray(), lines, at.getValue(24), 7f)
    }

    private fun triangle(): Shape {
        val n = 5
        fun idx(r: Int, i: Int) = r * (r + 1) / 2 + i
        fun on(r: Int, i: Int) = r in 0 until n && i in 0..r
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val h = .8660254f
        for (r in 0 until n) for (i in 0..r) { xs += i - r / 2f; ys += (r - (n - 1) * 2f / 3f) * h }
        val lines = ArrayList<PegJumpMove>()
        for (r in 0 until n) for (i in 0..r) for ((dr, di) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0, 1 to 1, -1 to -1))
            if (on(r + dr, i + di) && on(r + 2 * dr, i + 2 * di)) lines += PegJumpMove(idx(r, i), idx(r + dr, i + di), idx(r + 2 * dr, i + 2 * di))
        return Shape(xs.toFloatArray(), ys.toFloatArray(), lines, idx(2, 1), 5.6f)
    }

    fun shape(s: PegJumpState) = Shapes[s.board]
    fun pegs(s: PegJumpState) = s.cells.count { it != 0 }
    fun won(s: PegJumpState) = pegs(s) == 1
    fun moves(s: PegJumpState): List<PegJumpMove> = shape(s).lines.filter { s.cells[it.from] != 0 && s.cells[it.over] != 0 && s.cells[it.to] == 0 }
    fun stuck(s: PegJumpState) = !won(s) && moves(s).isEmpty()
    /** The jump from [from] to [to], if the rules allow it now. */
    fun jumpFor(s: PegJumpState, from: Int, to: Int): PegJumpMove? = shape(s).from.getOrNull(from)?.firstOrNull { it.to == to && s.cells[it.from] != 0 && s.cells[it.over] != 0 && s.cells[to] == 0 }
    fun canMove(s: PegJumpState, from: Int) = shape(s).from.getOrNull(from)?.any { s.cells[it.from] != 0 && s.cells[it.over] != 0 && s.cells[it.to] == 0 } == true

    fun jump(s: PegJumpState, m: PegJumpMove): PegJumpState {
        if (s.cells[m.from] == 0 || s.cells[m.over] == 0 || s.cells[m.to] != 0) return s
        val (c, l) = s.log.move(s.cells, mapOf(m.from to 0, m.over to 0, m.to to s.cells[m.from])); return s.copy(cells = c, log = l)
    }

    /** The pegs taken off so far, in the order they went, for the groove. */
    fun taken(s: PegJumpState): List<Int> {
        val order = ArrayList<Int>()
        for (m in s.log.past) { order.removeAll { it in m.now }; order += m.was.filter { it != 0 && it !in m.now } }
        val gone = s.start.filter { it != 0 && it !in s.cells }; order.retainAll(gone.toSet())
        return order.distinct() + gone.filter { it !in order }
    }
    fun undo(s: PegJumpState): PegJumpState { val (c, l) = s.log.undo(s.cells) ?: return s; return s.copy(cells = c, log = l) }
    fun redo(s: PegJumpState): PegJumpState { val (c, l) = s.log.redo(s.cells) ?: return s; return s.copy(cells = c, log = l) }
    fun restart(s: PegJumpState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l) }

    fun stars(s: PegJumpState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }
    /** A classic board finished in its middle hole: the finish the puzzle books ask for. */
    fun perfect(s: PegJumpState) = s.classic && won(s) && s.cells[shape(s).middle] != 0
    fun score(s: PegJumpState) = (s.start.count { it != 0 } * 12 + (if (perfect(s)) 120 else 0) - s.hints * 10).coerceAtLeast(20)

    // ==================== SOLVING ====================

    private fun mask(cells: List<Int>): Long { var m = 0L; for (i in cells.indices) if (cells[i] != 0) m = m or (1L shl i); return m }

    /**
     * The jumps from [cells] to one peg, or null when there is none or the search ran past [budget] positions. Positions that are known to fail
     * are kept so that no position is tried twice. Jumps towards the middle are tried first, which finds an answer quickly on the classic boards.
     */
    /** True when the last [solve] gave up because it ran out of steps, not because there is no way. */
    var ranOut = false; private set
    fun solve(board: Int, cells: List<Int>, budget: Int = 400_000): List<PegJumpMove>? {
        val sh = Shapes[board]; val dead = StateSet(); var left = budget; val path = ArrayList<PegJumpMove>(); val turns = sh.turns
        // A state and its turned or mirrored copies are all as good or as bad, so they are remembered as one.
        fun plain(m: Long): Long { var best = m; for (t in turns) { var o = 0L; var r = m; var i = 0; while (r != 0L) { if (r and 1L != 0L) o = o or (1L shl t[i]); r = r ushr 1; i++ }; if (o < best) best = o }; return best }
        val order = sh.lines.sortedBy { sh.x[it.to] * sh.x[it.to] + sh.y[it.to] * sh.y[it.to] - (sh.x[it.from] * sh.x[it.from] + sh.y[it.from] * sh.y[it.from]) }
        val bit = LongArray(sh.size) { 1L shl it }
        fun go(m: Long): Boolean {
            if (m.countOneBits() == 1) return true
            val key = plain(m); if (key in dead) return false
            if (--left < 0) return false
            for (l in order) {
                if (m and bit[l.from] != 0L && m and bit[l.over] != 0L && m and bit[l.to] == 0L) {
                    path += l
                    if (go(m and bit[l.from].inv() and bit[l.over].inv() or bit[l.to])) return true
                    path.removeAt(path.size - 1)
                    if (left < 0) return false
                }
            }
            dead.add(key); return false
        }
        val found = go(mask(cells)); ranOut = !found && left < 0
        return if (found) path.toList() else null
    }

    // ==================== MAKING ====================

    class Plan(val board: Int, val pegs: Int, val classic: Boolean)
    /** The hole left empty on each classic board: the middle of the English board; on the others a hole from which one peg can still be reached. */
    val ClassicGap = intArrayOf(16, 2, 0)

    fun plan(level: Int): Plan {
        val board = listOf(0, 0, 2, 0, 1, 2, 0, 1, 2)[(level - 1) % 9]
        if (level >= 15 && level % 15 == 0) return Plan(listOf(2, 0, 1)[(level / 15 - 1) % 3], 0, true)
        val cap = intArrayOf(26, 28, 11)[board]
        val pegs = when { level <= 3 -> 2 + level; level <= 12 -> 4 + level / 2; level <= 40 -> 8 + (level - 12) / 3; else -> 17 + (level * 7919 % 9) }
        return Plan(board, pegs.coerceAtMost(cap), false)
    }

    /** A board that can be cleared down to one peg: it is built backwards from one peg, taking jumps back one by one. */
    fun build(board: Int, pegs: Int, rng: Random): List<Int> {
        val sh = Shapes[board]
        repeat(400) {
            val c = IntArray(sh.size); val end = if (rng.nextInt(3) == 0) sh.middle else rng.nextInt(sh.size); c[end] = 1; var count = 1
            while (count < pegs) {
                // Undo a jump: a peg in `to` goes back to `from`, and the peg it took comes back to `over`.
                val back = sh.lines.filter { c[it.to] == 1 && c[it.over] == 0 && c[it.from] == 0 }
                if (back.isEmpty()) break
                // Lean towards backward jumps that keep the pegs together, so the puzzle has more than one way in.
                val pick = back.sortedBy { l -> -(sh.lines.count { k -> (k.from == l.from || k.over == l.from) && c[k.to] == 1 }) + rng.nextFloat() * 2.6f }.first()
                c[pick.to] = 0; c[pick.over] = 1; c[pick.from] = 1; count++
            }
            if (count == pegs) { val ids = (1..pegs).shuffled(rng); var k = 0; return c.map { if (it == 1) ids[k++] else 0 } }
        }
        error("no board")
    }

    fun classicStart(board: Int): List<Int> = List(Shapes[board].size) { if (it == ClassicGap[board]) 0 else it + 1 }

    fun new(level: Int, seed: Int, endless: Boolean = false, board: Int = -1, pegs: Int = 0, classic: Boolean = false, skin: Int = -1, done: Int = 0, points: Int = 0): PegJumpState {
        val p = if (board >= 0) Plan(board, pegs, classic) else plan(level); val rng = Random(seed)
        val start = if (p.classic) classicStart(p.board) else build(p.board, p.pegs.coerceIn(2, intArrayOf(26, 28, 11)[p.board]), rng)
        val sk = if (skin >= 0) skin else (level - 1) / 3 % 3
        return PegJumpState(level, endless, p.board, sk, start, p.classic, done = done, points = points)
    }

    /** Endless: [size] 0 short, 1 long, 2 the classic full boards; [board] 3 means a different board each time. */
    fun endless(seed: Int, size: Int, board: Int, skin: Int, done: Int, points: Int): PegJumpState {
        val rng = Random(seed); val b = if (board in 0..2) board else rng.nextInt(3)
        val cap = intArrayOf(26, 28, 11)[b]
        val pegs = if (size == 0) (6 + rng.nextInt(5) + done.coerceAtMost(6) / 2).coerceAtMost(cap) else (if (b == 2) 10 + rng.nextInt(2) else 16 + rng.nextInt(9)).coerceAtMost(cap)
        return new(1, seed, true, b, pegs, size == 2, if (skin in 0..2) skin else rng.nextInt(3), done, points)
    }

    // ==================== HINTS ====================

    /** The next jump on a way to one peg, or a kind word that the board can't be finished from here. */
    fun hint(s: PegJumpState): LogicHint? {
        if (won(s)) return null
        val all = moves(s); if (all.isEmpty()) return LogicHint("No jumps are left. Undo a jump or two and try another way.", emptySet(), wrong = true)
        val way = solve(s.board, s.cells, 800_000)
        if (way == null && ranOut) {
            // Too many pegs to see all the way to the end: offer a sound jump toward the middle that keeps the game going.
            val sh = shape(s); val mx = sh.x[sh.middle]; val my = sh.y[sh.middle]
            fun far(i: Int) = (sh.x[i] - mx) * (sh.x[i] - mx) + (sh.y[i] - my) * (sh.y[i] - my)
            val m = all.maxBy { moves(jump(s, it)).size * 3f - far(it.to) + far(it.from) * .5f }
            return LogicHint("Try this jump: it keeps plenty of jumps open.", setOf(m.from), setOf(m.over, m.to), m.to)
        }
        if (way == null) return LogicHint("One peg can't be reached from here. Undo a jump or two and try another way.", emptySet(), wrong = true)
        val m = way.first(); return LogicHint("Jump this peg over its neighbour into the gap.", setOf(m.from), setOf(m.over, m.to), m.to)
    }
}
