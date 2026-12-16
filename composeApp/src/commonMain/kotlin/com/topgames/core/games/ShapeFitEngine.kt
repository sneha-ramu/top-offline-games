package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Shape Fit board: a silhouette of [w] by [h] squares ([board] is 1 inside it) to fill exactly with [pieces]. Each piece is a list of
 * squares packed as y * 16 + x in its first way round. [cells] holds, for every piece, first its quarter turns (0 to 3) and then, after all the
 * turns, the square its top-left corner sits on, or -1 while it waits in the tray.
 */
@Serializable
data class ShapeFitState(
    val level: Int, val grade: Int, val endless: Boolean, val w: Int, val h: Int, val board: List<Int>, val pieces: List<List<Int>>,
    val start: List<Int>, val answer: List<Int>, val cells: List<Int> = start, val moves: Int = 0, val log: GridLog = GridLog(),
    val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object ShapeFit {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    fun count(s: ShapeFitState) = s.pieces.size
    fun turn(s: ShapeFitState, p: Int) = s.cells[p]
    fun spot(s: ShapeFitState, p: Int) = s.cells[s.pieces.size + p]
    fun placedCount(s: ShapeFitState) = s.pieces.indices.count { spot(s, it) >= 0 }

    /** The squares of [shape] turned a quarter to the right [k] times, moved so its top-left corner is at 0, 0. As (x, y). */
    fun shape(shape: List<Int>, k: Int): List<Pair<Int, Int>> {
        var pts = shape.map { (it % 16) to (it / 16) }
        repeat(((k % 4) + 4) % 4) { pts = pts.map { (x, y) -> -y to x } }
        val mx = pts.minOf { it.first }; val my = pts.minOf { it.second }
        return pts.map { (x, y) -> (x - mx) to (y - my) }.sortedWith(compareBy({ it.second }, { it.first }))
    }
    fun extent(shape: List<Int>, k: Int): Pair<Int, Int> { val p = shape(shape, k); return (p.maxOf { it.first } + 1) to (p.maxOf { it.second } + 1) }
    /** The board squares piece [p] covers turned [k] times with its corner on [at], or null when it would hang off the silhouette. */
    fun covers(s: ShapeFitState, p: Int, k: Int, at: Int): List<Int>? {
        val ax = at % s.w; val ay = at / s.w
        return shape(s.pieces[p], k).map { (x, y) -> val cx = ax + x; val cy = ay + y; if (cx !in 0 until s.w || cy !in 0 until s.h || s.board[cy * s.w + cx] == 0) return null; cy * s.w + cx }
    }
    /** Which piece covers each board square, -1 for none. */
    fun cover(s: ShapeFitState, except: Int = -1): IntArray {
        val c = IntArray(s.w * s.h) { -1 }
        for (p in s.pieces.indices) if (p != except && spot(s, p) >= 0) covers(s, p, turn(s, p), spot(s, p))?.forEach { c[it] = p }
        return c
    }
    fun fits(s: ShapeFitState, p: Int, k: Int, at: Int): Boolean { val sq = covers(s, p, k, at) ?: return false; val c = cover(s, p); return sq.all { c[it] < 0 } }
    fun solved(s: ShapeFitState): Boolean { val c = cover(s); return s.board.indices.all { s.board[it] == 0 || c[it] >= 0 } }
    fun stars(s: ShapeFitState) = when { s.hints == 0 && s.moves <= s.pieces.size + 2 -> 3; s.hints <= 1 -> 2; else -> 1 }
    fun score(s: ShapeFitState) = (s.board.sum() * 4 + s.pieces.size * 10 - s.hints * 15 - (s.moves - s.pieces.size).coerceAtLeast(0)).coerceAtLeast(20)

    private fun set(s: ShapeFitState, change: Map<Int, Int>): ShapeFitState { val (c, l) = s.log.move(s.cells, change); return s.copy(cells = c, log = l, moves = s.moves + 1) }
    /** Puts piece [p], turned [k] times, with its corner on [at]; null when it doesn't fit there. */
    fun place(s: ShapeFitState, p: Int, k: Int, at: Int): ShapeFitState? = if (!fits(s, p, k, at)) null else set(s, mapOf(p to ((k % 4) + 4) % 4, s.pieces.size + p to at))
    fun lift(s: ShapeFitState, p: Int, k: Int = turn(s, p)) = set(s, mapOf(p to ((k % 4) + 4) % 4, s.pieces.size + p to -1))
    /** Turns piece [p] a quarter. On the board it turns about its middle and stays if it still fits; otherwise it goes back to the tray turned. */
    fun rotate(s: ShapeFitState, p: Int): ShapeFitState {
        val k = (turn(s, p) + 1) % 4; val at = spot(s, p); if (at < 0) return set(s, mapOf(p to k))
        val (ow, oh) = extent(s.pieces[p], turn(s, p)); val (nw, nh) = extent(s.pieces[p], k)
        val cx = at % s.w + (ow - nw) / 2; val cy = at / s.w + (oh - nh) / 2
        for ((dx, dy) in listOf(0 to 0, 0 to 1, 1 to 0, 0 to -1, -1 to 0)) { val x = cx + dx; val y = cy + dy; if (x in 0 until s.w && y in 0 until s.h && fits(s, p, k, y * s.w + x)) return set(s, mapOf(p to k, s.pieces.size + p to y * s.w + x)) }
        return lift(s, p, k)
    }
    fun undo(s: ShapeFitState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves - 1) } ?: s
    fun redo(s: ShapeFitState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves + 1) } ?: s
    fun restart(s: ShapeFitState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, moves = 0) }

    // ==================== SOLVING ====================

    /**
     * Fills the empty squares with the pieces still in the tray, always trying the empty square with the fewest ways to fill it first.
     * Gives the first way found as (piece, turns, corner) for each piece put down, or null when there is none. Counts up to [limit] ways in [found].
     */
    fun solve(s: ShapeFitState, limit: Int = 1, found: IntArray? = null): List<Triple<Int, Int, Int>>? {
        val c = cover(s); val empty = BooleanArray(s.w * s.h) { s.board[it] == 1 && c[it] < 0 }
        val free = s.pieces.indices.filter { spot(s, it) < 0 }.toMutableList()
        // Every way each free piece can lie, as squares; turns that look the same are kept once.
        val ways = HashMap<Int, List<Pair<Int, IntArray>>>()
        for (p in free) { val seen = HashSet<List<Pair<Int, Int>>>(); val list = ArrayList<Pair<Int, IntArray>>(); for (k in 0..3) { val sh = shape(s.pieces[p], k); if (!seen.add(sh)) continue; for (at in 0 until s.w * s.h) { val sq = covers(s, p, k, at) ?: continue; if (sq.all { empty[it] }) list += (k * 10000 + at) to sq.toIntArray() } }; ways[p] = list }
        if (empty.count { it } != free.sumOf { s.pieces[it].size }) return null
        val used = BooleanArray(s.pieces.size); val picked = ArrayList<Triple<Int, Int, Int>>(); var best: List<Triple<Int, Int, Int>>? = null; var got = 0
        // Pieces with the same shape are tried only once at each step.
        val sameAs = IntArray(s.pieces.size) { it }; for (a in free) for (b in free) if (b < a && sameAs[a] == a && (0..3).any { shape(s.pieces[a], it) == shape(s.pieces[b], 0) }) sameAs[a] = sameAs[b]
        fun go(): Boolean {
            var at = -1; var few = Int.MAX_VALUE
            for (q in empty.indices) if (empty[q]) {
                var n = 0; for (p in free) if (!used[p]) for ((_, sq) in ways[p]!!) if (q in sq && sq.all { empty[it] }) { n++; if (n >= few) break }
                if (n < few) { few = n; at = q }; if (few == 0) return false
            }
            if (at < 0) { got++; if (best == null) best = picked.toList(); return got >= limit }
            val tried = HashSet<Int>()
            for (p in free) if (!used[p] && tried.add(sameAs[p])) for ((code, sq) in ways[p]!!) if (at in sq && sq.all { empty[it] }) {
                used[p] = true; sq.forEach { empty[it] = false }; picked += Triple(p, code / 10000, code % 10000)
                val stop = go(); picked.removeAt(picked.size - 1); sq.forEach { empty[it] = true }; used[p] = false; if (stop) return true
            }
            return false
        }
        go(); found?.set(0, got); return best
    }

    // ==================== MAKING ====================

    class Plan(val pieces: Int, val small: Int, val big: Int, val w: Int, val h: Int, val holes: Int, val grade: Int)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(3, 3, 4, 4, 3, 0, 0)
        level <= 6 -> Plan(4, 3, 4, 4, 4, 1, 0)
        level <= 12 -> Plan(5, 3, 5, 5, 5, 2, 1)
        level <= 24 -> Plan(6, 4, 5, 6, 5, 3, 1)
        level % 6 == 0 -> Plan(5, 4, 5, 5, 5, 2, 1)
        level <= 45 -> Plan(7, 4, 5, 7, 6, 4, 2)
        level <= 80 -> Plan(8, 4, 5, 8, 6, 5, 3)
        else -> Plan(9, 4, 5, 8, 7, 6, 4)
    }
    fun gradePlan(g: Int) = listOf(plan(3), plan(10), plan(30), plan(60), plan(100))[g.coerceIn(0, 4)]

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): ShapeFitState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed)
        while (true) {
            val sizes = List(p.pieces) { rng.nextInt(p.small, p.big + 1) }; val area = sizes.sum()
            val board = silhouette(p, area, rng) ?: continue
            val (w, h) = p.w to (board.size / p.w)
            val parts = split(w, h, board, sizes, rng) ?: continue
            // Pieces as shapes, each turned a random way in the tray; the answer is where they really go.
            val shapes = parts.map { sq -> val mx = sq.minOf { it % w }; val my = sq.minOf { it / w }; sq.map { (it / w - my) * 16 + (it % w - mx) } }
            if (shapes.groupBy { sh -> (0..3).minOf { k -> shape(sh, k).toString() } }.values.any { it.size > 2 }) continue
            val order = shapes.indices.shuffled(rng); val pieces = order.map { shapes[it] }
            val answer = order.map { val sq = parts[it]; (sq.minOf { q -> q / w }) * w + sq.minOf { q -> q % w } }
            val k = List(pieces.size) { rng.nextInt(4) }
            // Give each piece its own turn back: the answer turns are 0 for the shapes as cut.
            val s = ShapeFitState(level, p.grade, endless, w, h, board, pieces, k + List(pieces.size) { -1 }, List(pieces.size) { 0 } + answer, done = done, points = points)
            if (solve(s) == null) continue
            return s
        }
    }
    /** A rectangle with bites taken from its edges until it has [area] squares, still in one piece. Null when that fails. */
    private fun silhouette(p: Plan, area: Int, rng: Random): List<Int>? {
        var h = p.h; while (p.w * h < area) h++
        val b = MutableList(p.w * h) { 1 }; var left = p.w * h - area; var tries = 0
        while (left > 0 && tries++ < 400) {
            val edge = b.indices.filter { b[it] == 1 && (0..3).any { d -> val x = it % p.w + listOf(0, 1, 0, -1)[d]; val y = it / p.w + listOf(-1, 0, 1, 0)[d]; x !in 0 until p.w || y !in 0 until h || b[y * p.w + x] == 0 } }
            val q = edge[rng.nextInt(edge.size)]; b[q] = 0
            if (!joined(p.w, h, b) || (0 until h).any { y -> (0 until p.w).none { b[y * p.w + it] == 1 } } || (0 until p.w).any { x -> (0 until h).none { b[it * p.w + x] == 1 } }) { b[q] = 1; continue }
            left--
        }
        return if (left == 0) b else null
    }
    private fun joined(w: Int, h: Int, b: List<Int>): Boolean {
        val first = b.indexOf(1); if (first < 0) return false; val seen = BooleanArray(b.size); val q = ArrayDeque<Int>(); q += first; seen[first] = true; var n = 1
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (e in listOf(if (c >= w) c - w else -1, if (c % w < w - 1) c + 1 else -1, if (c < w * (h - 1)) c + w else -1, if (c % w > 0) c - 1 else -1)) if (e >= 0 && b[e] == 1 && !seen[e]) { seen[e] = true; n++; q += e } }
        return n == b.count { it == 1 }
    }
    /** Cuts the silhouette into pieces of the given sizes by growing each from the tightest corner left. Null when it gets stuck. */
    private fun split(w: Int, h: Int, board: List<Int>, sizes: List<Int>, rng: Random): List<List<Int>>? {
        repeat(60) {
            val free = BooleanArray(board.size) { board[it] == 1 }; val out = ArrayList<List<Int>>(); var ok = true
            fun near(c: Int) = listOf(if (c >= w) c - w else -1, if (c % w < w - 1) c + 1 else -1, if (c < w * (h - 1)) c + w else -1, if (c % w > 0) c - 1 else -1).filter { it >= 0 && free[it] }
            for (size in sizes.shuffled(rng)) {
                val seed = free.indices.filter { free[it] }.minByOrNull { near(it).size * 10 + rng.nextInt(10) } ?: run { ok = false; null } ?: break
                val piece = arrayListOf(seed); free[seed] = false
                while (piece.size < size) { val opts = piece.flatMap { near(it) }.distinct(); if (opts.isEmpty()) break; val c = opts[rng.nextInt(opts.size)]; piece += c; free[c] = false }
                if (piece.size < size) { ok = false; break }
                out += piece
            }
            if (ok && free.none { it }) return out
        }
        return null
    }

    // ==================== HINTS ====================

    /**
     * The next piece to put down. A piece on the board that leaves no way to finish is pointed out first. [LogicHint.at] holds the piece,
     * [LogicHint.because] the squares it goes on, [LogicHint.put] its turns and corner as turns * 10000 + corner.
     */
    fun hint(s: ShapeFitState): LogicHint? {
        if (solved(s)) return null
        val way = solve(s)
        if (way == null) {
            // Take off the piece whose removal lets the rest fit, the most recently placed first.
            val placed = s.pieces.indices.filter { spot(s, it) >= 0 }
            val bad = placed.firstOrNull { solve(lift(s, it)) != null } ?: placed.lastOrNull() ?: return null
            return LogicHint("With this piece here the rest can't fit. Take it off.", setOf(bad), covers(s, bad, turn(s, bad), spot(s, bad))!!.toSet(), wrong = true)
        }
        // The empty square with the fewest ways to fill it, and the piece that fills it in the way found.
        val c = cover(s); val counts = HashMap<Int, Int>()
        for ((p, k, at) in way) for (q in covers(s, p, k, at)!!) counts[q] = 0
        var tight = -1; var few = Int.MAX_VALUE
        for (q in counts.keys) {
            var n = 0; for (p in s.pieces.indices) if (spot(s, p) < 0) for (k in 0..3) for (at in 0 until s.w * s.h) { val sq = covers(s, p, k, at) ?: continue; if (q in sq && sq.all { c[it] < 0 }) n++ }
            if (n < few) { few = n; tight = q }
        }
        val (p, k, at) = way.first { (pp, kk, aa) -> tight in covers(s, pp, kk, aa)!! }
        val sq = covers(s, p, k, at)!!
        val edge = (0..3).count { d -> val x = tight % s.w + listOf(0, 1, 0, -1)[d]; val y = tight / s.w + listOf(-1, 0, 1, 0)[d]; x !in 0 until s.w || y !in 0 until s.h || s.board[y * s.w + x] == 0 || c[y * s.w + x] >= 0 }
        val words = when {
            edge >= 3 -> "This square is walled in on three sides. This piece fills it."
            edge == 2 -> "Start in this tight corner: this piece fits it snugly."
            else -> "This piece fits here, turned like this."
        }
        return LogicHint(words, setOf(p), sq.toSet(), k * 10000 + at)
    }
    fun follow(s: ShapeFitState, h: LogicHint): ShapeFitState { val p = h.at.first(); return if (h.wrong) lift(s, p) else place(s, p, h.put / 10000, h.put % 10000) ?: s }
}
