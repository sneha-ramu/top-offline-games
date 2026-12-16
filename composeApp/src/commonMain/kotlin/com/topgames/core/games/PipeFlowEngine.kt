package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Pipe Flow board of [n] by [n] tiles. [answer] holds each tile's pipe ends in the one right way round, as bits (1 up, 2 right, 4 down, 8 left).
 * [cells] says how many quarter turns to the right each tile is from that. Water comes out of [source]. With [wrap] a pipe that leaves one edge
 * comes back in at the other. [par] is the fewest taps (each turns one tile a quarter to the right) from [start].
 */
@Serializable
data class PipeFlowState(
    val level: Int, val grade: Int, val endless: Boolean, val n: Int, val wrap: Boolean, val source: Int,
    val answer: List<Int>, val start: List<Int>, val par: Int,
    val cells: List<Int> = start, val locks: List<Int> = List(answer.size) { 0 }, val taps: Int = 0,
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object PipeFlow {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    private val Opp = intArrayOf(4, 8, 1, 2) // up <-> down, right <-> left, by bit index
    fun bit(d: Int) = 1 shl d
    /** [m] turned a quarter to the right [k] times. */
    fun turn(m: Int, k: Int): Int { var x = m; repeat(((k % 4) + 4) % 4) { x = ((x shl 1) or (x shr 3)) and 15 }; return x }
    /** How many different ways round a pipe has: a straight one looks the same after half a turn. */
    fun period(m: Int) = if (m == 5 || m == 10) 2 else if (m == 15 || m == 0) 1 else 4
    fun pipe(s: PipeFlowState, i: Int) = turn(s.answer[i], s.cells[i])
    /** The tile beyond [i] in way [d], or -1 off the board. */
    fun next(n: Int, wrap: Boolean, i: Int, d: Int): Int {
        val x = i % n; val y = i / n
        return when (d) {
            0 -> if (y > 0) i - n else if (wrap) i + n * (n - 1) else -1
            1 -> if (x < n - 1) i + 1 else if (wrap) i - (n - 1) else -1
            2 -> if (y < n - 1) i + n else if (wrap) i - n * (n - 1) else -1
            else -> if (x > 0) i - 1 else if (wrap) i + (n - 1) else -1
        }
    }

    /** The tiles water reaches from the source, each with its distance in tiles; -1 where it doesn't get. */
    fun flow(s: PipeFlowState): IntArray {
        val dist = IntArray(s.answer.size) { -1 }; dist[s.source] = 0; val q = ArrayDeque<Int>(); q += s.source
        while (q.isNotEmpty()) { val c = q.removeFirst(); val m = pipe(s, c); for (d in 0..3) if (m and bit(d) != 0) { val e = next(s.n, s.wrap, c, d); if (e >= 0 && dist[e] < 0 && pipe(s, e) and Opp[d] != 0) { dist[e] = dist[c] + 1; q += e } } }
        return dist
    }
    /** Pipe ends that point at nothing: off the board or at a tile that doesn't point back. As (tile, way). */
    fun loose(s: PipeFlowState): List<Pair<Int, Int>> = buildList { for (i in s.answer.indices) { val m = pipe(s, i); for (d in 0..3) if (m and bit(d) != 0) { val e = next(s.n, s.wrap, i, d); if (e < 0 || pipe(s, e) and Opp[d] == 0) add(i to d) } } }
    fun solved(s: PipeFlowState) = flow(s).all { it >= 0 } && loose(s).isEmpty()
    fun stars(s: PipeFlowState) = when { s.taps <= s.par -> 3; s.taps <= s.par + maxOf(3, s.par / 3) -> 2; else -> 1 }
    fun score(s: PipeFlowState) = (s.par * 6 + s.n * s.n * 3 + (if (s.wrap) 60 else 0) + 30 - (s.taps - s.par).coerceAtLeast(0) * 3 - s.hints * 12).coerceAtLeast(30)
    /** Taps still needed on tile [i] to put it right. */
    fun need(s: PipeFlowState, i: Int): Int { val p = period(s.answer[i]); return (p - s.cells[i] % p) % p }

    fun tap(s: PipeFlowState, i: Int, by: Int = 1): PipeFlowState {
        if (s.locks[i] != 0) return s
        val (c, l) = s.log.move(s.cells, mapOf(i to (s.cells[i] + by) % 4)); return s.copy(cells = c, log = l, taps = s.taps + by)
    }
    fun lock(s: PipeFlowState, i: Int) = s.copy(locks = s.locks.toMutableList().also { it[i] = 1 - it[i] })
    fun undo(s: PipeFlowState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, taps = s.taps - 1) } ?: s
    fun redo(s: PipeFlowState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, taps = s.taps + 1) } ?: s
    fun restart(s: PipeFlowState) = if (s.cells == s.start) s.copy(locks = List(s.answer.size) { 0 }) else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, taps = 0, locks = List(s.answer.size) { 0 }) }

    // ==================== SOLVING ====================

    /** Each tile keeps the turns it may still take as bits; the rules strike out turns that can't be right. */
    private class Solver(val n: Int, val wrap: Boolean, val shapes: List<Int>) {
        val size = n * n; val nb = Array(size) { i -> IntArray(4) { d -> next(n, wrap, i, d) } }
        fun start() = IntArray(size) { i -> var m = 0; for (k in 0 until period(shapes[i])) m = m or (1 shl k); m }
        fun ends(i: Int, k: Int) = turn(shapes[i], k)
        /** Can tile [i] take turn [k] next to what its neighbours may still do? */
        fun fits(i: Int, k: Int, o: IntArray): Boolean {
            val m = ends(i, k)
            for (d in 0..3) {
                val e = nb[i][d]; val mine = m and bit(d) != 0
                if (e < 0) { if (mine) return false else continue }
                var yes = false; var no = false; for (q in 0..3) if (o[e] and (1 shl q) != 0) { if (ends(e, q) and Opp[d] != 0) yes = true else no = true }
                if (mine && !yes || !mine && !no) return false
                // Two dead ends that only meet each other would be cut off from the rest.
                if (mine && size > 2 && shapes[i].countOneBits() == 1 && shapes[e].countOneBits() == 1) return false
            }
            return true
        }
        /** One pass over every tile, judged on the board as it was at the start of the pass. False when a tile has no turn left. */
        fun pass(o: IntArray): Pair<Boolean, Boolean> {
            val before = o.copyOf(); var changed = false
            for (i in 0 until size) { var keep = 0; for (k in 0..3) if (o[i] and (1 shl k) != 0 && fits(i, k, before)) keep = keep or (1 shl k); if (keep == 0) return false to false; if (keep != o[i]) { o[i] = keep; changed = true } }
            return true to changed
        }
        fun narrow(o: IntArray): Boolean { while (true) { val (ok, changed) = pass(o); if (!ok) return false; if (!changed) return whole(o) } }
        /** No loop among the sure joins, and no closed group smaller than the board. */
        fun whole(o: IntArray): Boolean {
            val up = IntArray(size) { it }
            fun root(a: Int): Int { var x = a; while (up[x] != x) { up[x] = up[up[x]]; x = up[x] }; return x }
            val fixed = BooleanArray(size) { o[it].countOneBits() == 1 }
            for (i in 0 until size) if (fixed[i]) { val m = ends(i, o[i].countTrailingZeroBits()); for (d in 1..2) if (m and bit(d) != 0) { val e = nb[i][d]; if (e >= 0 && fixed[e]) { val a = root(i); val b = root(e); if (a == b) return false; up[a] = b } } }
            val open = BooleanArray(size)
            for (i in 0 until size) { val r = root(i); if (!fixed[i]) { open[r] = true; continue }; val m = ends(i, o[i].countTrailingZeroBits()); for (d in 0..3) if (m and bit(d) != 0) { val e = nb[i][d]; if (e >= 0 && !fixed[e]) open[r] = true } }
            val groups = (0 until size).map { root(it) }.toSet()
            return groups.size == 1 || groups.all { open[it] }
        }
        fun count(limit: Int, found: ((IntArray) -> Unit)?): Int {
            var got = 0
            fun go(o: IntArray) {
                if (got >= limit || !narrow(o)) return
                var best = -1; var few = 9; for (i in 0 until size) { val c = o[i].countOneBits(); if (c in 2 until few) { few = c; best = i } }
                if (best < 0) { got++; found?.invoke(IntArray(size) { ends(it, o[it].countTrailingZeroBits()) }); return }
                for (k in 0..3) if (o[best] and (1 shl k) != 0) { if (got >= limit) return; val e = o.copyOf(); e[best] = 1 shl k; go(e) }
            }
            go(start()); return got
        }
        /** In which pass each tile is settled by the plain rules alone; 99 for tiles that need looking further ahead. */
        fun rounds(): IntArray {
            val o = start(); val r = IntArray(size) { if (o[it].countOneBits() == 1) 0 else 99 }; var k = 0
            while (true) { k++; val (ok, changed) = pass(o); if (!ok || !changed) break; for (i in 0 until size) if (r[i] == 99 && o[i].countOneBits() == 1) r[i] = k }
            return r
        }
    }

    /** Counts the ways the tiles [shapes] can be turned so every pipe meets another, no loop closes and all hang together, up to [limit]. */
    fun count(n: Int, wrap: Boolean, shapes: List<Int>, limit: Int = 2, found: ((IntArray) -> Unit)? = null): Int = Solver(n, wrap, shapes).count(limit, found)

    // ==================== MAKING ====================

    class Plan(val n: Int, val wrap: Boolean, val grade: Int)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(3, false, 0)
        level <= 8 -> Plan(4, false, 0)
        level <= 18 -> Plan(5, false, 1)
        level <= 35 -> Plan(6, false, 1)
        level % 5 == 0 && level < 120 -> Plan(5, false, 1)
        level <= 60 -> Plan(7, false, 2)
        level <= 90 -> Plan(if (level % 3 == 0) 6 else 8, level % 3 == 0, 3)
        level % 2 == 0 -> Plan(7, true, 4)
        else -> Plan(9, false, 4)
    }
    fun sizePlan(n: Int, wrap: Boolean) = Plan(n, wrap, when { n <= 4 -> 0; n == 5 -> 1; n <= 6 -> 2; n <= 7 -> 3; else -> 4 })

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, wrap: Boolean = false, done: Int = 0, points: Int = 0): PipeFlowState {
        val p = if (size > 0) sizePlan(size, wrap) else plan(level); val rng = Random(seed); val n = p.n
        while (true) {
            val source = if (p.wrap) rng.nextInt(n * n) else (n / 2) * n + (n - 1) / 2
            val tree = grow(n, p.wrap, source, rng)
            val fixed = settle(n, p.wrap, tree, rng) ?: continue
            // Turn every tile away from its right way, a random amount.
            val start = List(n * n) { i -> val per = period(fixed[i]); if (per == 1) 0 else rng.nextInt(1, per) + per * rng.nextInt(0, 4 / per) }
            val s = PipeFlowState(level, p.grade, endless, n, p.wrap, source, fixed, start.map { it % 4 }, 0, done = done, points = points)
            val par = (0 until n * n).sumOf { need(s, it) }
            return s.copy(par = par)
        }
    }

    /** A random tree through every tile, branching from the source, with no tile of four pipe ends. */
    private fun grow(n: Int, wrap: Boolean, source: Int, rng: Random): IntArray {
        val m = IntArray(n * n); val inTree = BooleanArray(n * n); inTree[source] = true; val edge = ArrayList<Pair<Int, Int>>()
        fun add(i: Int) { for (d in 0..3) { val e = next(n, wrap, i, d); if (e >= 0 && !inTree[e]) edge += i to d } }
        add(source); var count = 1
        while (count < n * n) {
            // Mostly grow from a recent tile for long winding pipes, sometimes from anywhere for branches.
            val k = if (rng.nextFloat() < .6f) (edge.size - 1 - rng.nextInt(minOf(edge.size, 4))) else rng.nextInt(edge.size)
            val (i, d) = edge.removeAt(k); val e = next(n, wrap, i, d)
            if (inTree[e] || m[i].countOneBits() >= 3) continue
            m[i] = m[i] or bit(d); m[e] = m[e] or Opp[d]; inTree[e] = true; count++; add(e)
        }
        return m
    }

    /** Changes the tree where another answer hides until the answer is the only one. Null when that takes too long. */
    private fun settle(n: Int, wrap: Boolean, tree: IntArray, rng: Random): List<Int>? {
        val m = tree.copyOf()
        for (round in 0 until 120) {
            var other: IntArray? = null
            val c = count(n, wrap, m.toList(), 2) { if (!it.contentEquals(m)) other = it }
            if (c == 1) return m.toList()
            val o = other ?: return null
            // A tile where the other answer differs: cut one of its joins and join its part to the rest somewhere else.
            val diff = (0 until n * n).filter { o[it] != m[it] }; val a = diff[rng.nextInt(diff.size)]
            val joins = (0..3).filter { m[a] and bit(it) != 0 }; val d = joins[rng.nextInt(joins.size)]; val b = next(n, wrap, a, d)
            m[a] = m[a] and bit(d).inv(); m[b] = m[b] and Opp[d].inv()
            val side = part(n, wrap, m, a); val choices = ArrayList<Pair<Int, Int>>()
            for (i in side) for (dd in 0..3) { val e = next(n, wrap, i, dd); if (e >= 0 && e !in side && !(i == a && dd == d) && m[i].countOneBits() < 3 && m[e].countOneBits() < 3) choices += i to dd }
            if (choices.isEmpty()) { m[a] = m[a] or bit(d); m[b] = m[b] or Opp[d]; continue }
            val (i, dd) = choices[rng.nextInt(choices.size)]; val e = next(n, wrap, i, dd); m[i] = m[i] or bit(dd); m[e] = m[e] or Opp[dd]
        }
        return null
    }
    private fun part(n: Int, wrap: Boolean, m: IntArray, from: Int): Set<Int> {
        val seen = HashSet<Int>(); val q = ArrayDeque<Int>(); q += from; seen += from
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) if (m[c] and bit(d) != 0) { val e = next(n, wrap, c, d); if (e >= 0 && seen.add(e)) q += e } }
        return seen
    }

    // ==================== HINTS ====================

    /**
     * A tile that is not yet right, the one the plain rules settle soonest, turned the right way.
     * [LogicHint.at] is the tile, [LogicHint.put] how many taps, [LogicHint.because] the neighbours that decide it.
     */
    fun hint(s: PipeFlowState): LogicHint? {
        if (solved(s)) return null
        val n = s.n; val wrong = (0 until n * n).filter { need(s, it) != 0 && s.locks[it] == 0 }
        if (wrong.isEmpty()) { val l = (0 until n * n).firstOrNull { need(s, it) != 0 } ?: return null; return LogicHint("This tile is pinned the wrong way round. Hold it to unpin it, then turn it.", setOf(l), wrong = true) }
        val round = Solver(n, s.wrap, s.answer).rounds()
        fun edges(i: Int) = (0..3).count { next(n, s.wrap, i, it) < 0 }
        fun right(i: Int) = need(s, i) == 0
        val i = wrong.minWith(compareBy<Int> { round[it] }.thenByDescending { t -> (0..3).count { val e = next(n, s.wrap, t, it); e < 0 || right(e) } })
        val near = (0..3).map { next(n, s.wrap, i, it) }.filter { it >= 0 }
        val because = near.filter { round[it] < round[i] }.toSet()
        val words = when {
            round[i] == 0 -> "This kind of tile looks the same whichever way it faces."
            round[i] == 1 && edges(i) >= 2 -> "In a corner no pipe may point off the board, so it turns this way."
            round[i] == 1 && edges(i) == 1 -> "No pipe may point off the edge, so this tile can only face one way."
            round[i] == 1 -> "Two dead ends may never meet, so this tile can only face one way."
            round[i] < 99 -> "Its neighbours are settled: turn it to meet their pipes."
            else -> "Any other way would close a loop or cut tiles off."
        }
        return LogicHint(words, setOf(i), because, need(s, i))
    }
    fun follow(s: PipeFlowState, h: LogicHint): PipeFlowState { val i = h.at.first(); return if (h.wrong) lock(s, i) else tap(s, i, h.put) }
}
