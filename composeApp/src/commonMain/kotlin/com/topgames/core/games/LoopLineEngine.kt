package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Loop Line board of [w] by [h] squares. Edges are numbered: first the across edges, row by row ((h + 1) rows of [w]),
 * then the down edges ((h) rows of w + 1). [answer] is 1 on the edges of the loop. [clues] holds each square's number, -1 for none.
 * [edges] keeps the player's marks: 0 empty, [LoopLine.LINE] or [LoopLine.CROSS].
 */
@Serializable
data class LoopLineState(
    val level: Int, val grade: Int, val w: Int, val h: Int, val endless: Boolean,
    val answer: List<Int>, val clues: List<Int>,
    val edges: List<Int> = List(answer.size) { 0 },
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object LoopLine {
    const val LINE = 1; const val CROSS = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    /** The shape of a board: which edges meet at each corner and which edges ring each square. */
    class Grid(val w: Int, val h: Int) {
        val across = (h + 1) * w; val count = across + h * (w + 1)
        fun top(x: Int, y: Int) = y * w + x
        fun left(x: Int, y: Int) = across + y * (w + 1) + x
        /** The four edges of square (x, y): top, right, bottom, left. */
        val ring = Array(w * h) { c -> val x = c % w; val y = c / w; intArrayOf(top(x, y), left(x + 1, y), top(x, y + 1), left(x, y)) }
        /** The edges at corner (x, y), for corners 0..(w+1)*(h+1). */
        val corner = Array((w + 1) * (h + 1)) { v -> val x = v % (w + 1); val y = v / (w + 1); buildList { if (x > 0) add(top(x - 1, y)); if (x < w) add(top(x, y)); if (y > 0) add(left(x, y - 1)); if (y < h) add(left(x, y)) }.toIntArray() }
        /** The two corners of an edge. */
        val ends = Array(count) { e -> if (e < across) { val y = e / w; val x = e % w; intArrayOf(y * (w + 1) + x, y * (w + 1) + x + 1) } else { val k = e - across; val y = k / (w + 1); val x = k % (w + 1); intArrayOf(y * (w + 1) + x, (y + 1) * (w + 1) + x) } }
        /** The squares on either side of an edge (-1 outside). */
        val sides = Array(count) { e -> if (e < across) { val y = e / w; val x = e % w; intArrayOf(if (y > 0) (y - 1) * w + x else -1, if (y < h) y * w + x else -1) } else { val k = e - across; val y = k / (w + 1); val x = k % (w + 1); intArrayOf(if (x > 0) y * w + x - 1 else -1, if (x < w) y * w + x else -1) } }
    }
    private val grids = HashMap<Long, Grid>()
    fun grid(w: Int, h: Int) = grids.getOrPut(w * 1000L + h) { Grid(w, h) }
    fun grid(s: LoopLineState) = grid(s.w, s.h)

    // ==================== SOLVING ====================

    /** The simple rules over squares and corners, plus not closing a loop too early. Only places next to a changed edge are looked at again. False on a contradiction. */
    private fun simple(g: Grid, clues: List<Int>, e: IntArray): Boolean {
        val cellQ = ArrayDeque<Int>(); val cornerQ = ArrayDeque<Int>(); val inCell = BooleanArray(clues.size); val inCorner = BooleanArray(g.corner.size)
        for (c in clues.indices) if (clues[c] >= 0) { inCell[c] = true; cellQ += c }
        for (v in g.corner.indices) { inCorner[v] = true; cornerQ += v }
        fun set(k: Int, v: Int): Boolean {
            if (e[k] == v) return true; if (e[k] != 0) return false; e[k] = v
            for (c in g.sides[k]) if (c >= 0 && clues[c] >= 0 && !inCell[c]) { inCell[c] = true; cellQ += c }
            for (x in g.ends[k]) if (!inCorner[x]) { inCorner[x] = true; cornerQ += x }
            return true
        }
        while (true) {
            while (cellQ.isNotEmpty() || cornerQ.isNotEmpty()) {
                if (cellQ.isNotEmpty()) {
                    val c = cellQ.removeFirst(); inCell[c] = false; val n = clues[c]; val r = g.ring[c]; var lines = 0; var free = 0
                    for (k in r) { if (e[k] == LINE) lines++ else if (e[k] == 0) free++ }
                    if (lines > n || lines + free < n) return false
                    if (free > 0 && lines == n) { for (k in r) if (e[k] == 0) set(k, CROSS) } else if (free > 0 && lines + free == n) for (k in r) if (e[k] == 0) set(k, LINE)
                } else {
                    val v = cornerQ.removeFirst(); inCorner[v] = false; val cs = g.corner[v]; var lines = 0; var free = 0
                    for (k in cs) { if (e[k] == LINE) lines++ else if (e[k] == 0) free++ }
                    if (lines > 2 || lines == 1 && free == 0) return false
                    if (free == 0) continue
                    if (lines == 2 || lines == 0 && free == 1) { for (k in cs) if (e[k] == 0) set(k, CROSS) } else if (lines == 1 && free == 1) for (k in cs) if (e[k] == 0) set(k, LINE)
                }
            }
            val k = closer(g, clues, e) ?: return true; if (k < 0) return false; set(k, CROSS)
        }
    }
    /**
     * An empty edge that would close a loop while other lines lie outside it (so it must be crossed), or null.
     * -1 when the lines already hold a closed loop and something else. Once the loop is closed, every empty edge is crossed.
     */
    private fun closer(g: Grid, clues: List<Int>, e: IntArray): Int? {
        val comp = IntArray(g.corner.size) { -1 }; var id = 0; var loops = 0
        for (v in g.corner.indices) {
            if (comp[v] >= 0 || g.corner[v].none { e[it] == LINE }) continue
            val todo = ArrayDeque(listOf(v)); comp[v] = id; var ends = 0
            while (todo.isNotEmpty()) { val a = todo.removeFirst(); val deg = g.corner[a].count { e[it] == LINE }; if (deg == 1) ends++; for (k in g.corner[a]) if (e[k] == LINE) { val o = if (g.ends[k][0] == a) g.ends[k][1] else g.ends[k][0]; if (comp[o] < 0) { comp[o] = id; todo += o } } }
            if (ends == 0) loops++
            id++
        }
        if (loops > 0) return if (id > 1) -1 else e.indices.firstOrNull { e[it] == 0 }
        if (id <= 1) {
            // One piece: closing it is only allowed when that finishes the puzzle.
            for (k in e.indices) if (e[k] == 0) { val (a, b) = g.ends[k].let { it[0] to it[1] }; if (comp[a] >= 0 && comp[a] == comp[b] && g.corner[a].count { e[it] == LINE } == 1 && g.corner[b].count { e[it] == LINE } == 1) { val t = e.copyOf(); t[k] = LINE; if (!done(g, clues, t, true)) return k } }
            return null
        }
        for (k in e.indices) if (e[k] == 0) { val a = g.ends[k][0]; val b = g.ends[k][1]; if (comp[a] >= 0 && comp[a] == comp[b]) return k }
        return null
    }
    /** All clues met and the lines make one loop. With [ignoreFree], empty edges count as crossed. */
    private fun done(g: Grid, clues: List<Int>, e: IntArray, ignoreFree: Boolean = false): Boolean {
        if (!ignoreFree && e.any { it == 0 }) return false
        for (c in clues.indices) if (clues[c] >= 0 && g.ring[c].count { e[it] == LINE } != clues[c]) return false
        return oneLoop(g, e)
    }
    /** Do the lines make exactly one closed loop? */
    fun oneLoop(g: Grid, e: IntArray): Boolean {
        val lines = e.indices.filter { e[it] == LINE }; if (lines.isEmpty()) return false
        for (cs in g.corner) { val d = cs.count { e[it] == LINE }; if (d != 0 && d != 2) return false }
        val seen = HashSet<Int>(); val todo = ArrayDeque(listOf(g.ends[lines[0]][0]))
        var edges = 0
        while (todo.isNotEmpty()) { val a = todo.removeFirst(); if (!seen.add(a)) continue; for (k in g.corner[a]) if (e[k] == LINE) { edges++; val o = if (g.ends[k][0] == a) g.ends[k][1] else g.ends[k][0]; if (o !in seen) todo += o } }
        return edges / 2 == lines.size
    }
    private fun trial(g: Grid, clues: List<Int>, e: IntArray): Boolean {
        val first = e.indices.filter { k -> e[k] == 0 && (g.ends[k].any { v -> g.corner[v].any { e[it] == LINE } } || g.sides[k].any { it >= 0 && clues[it] >= 0 }) }
        val seen = first.toHashSet()
        for (k in first + e.indices.filter { e[it] == 0 && it !in seen }) for (v in listOf(LINE, CROSS)) { if (e[k] != 0) break; val t = e.copyOf(); t[k] = v; if (!simple(g, clues, t)) { e[k] = 3 - v; return true } }
        return false
    }
    /** Solves as far as [skill] allows (0 simple rules, 1 trying an edge). Null on a contradiction. */
    fun settle(g: Grid, clues: List<Int>, start: IntArray, skill: Int): IntArray? {
        val e = start.copyOf()
        while (true) { if (!simple(g, clues, e)) return null; if (skill < 1 || e.none { it == 0 } || !trial(g, clues, e)) return e }
    }
    fun hardest(s: LoopLineState): Int { val g = grid(s); for (k in 0..1) { val e = settle(g, s.clues, IntArray(g.count), k); if (e != null && done(g, s.clues, e)) return k }; return -1 }

    /** For tests: how many loops fit the clues (at most 2). */
    fun answers(s: LoopLineState): Int {
        val g = grid(s); var got = 0
        fun go(e0: IntArray) {
            if (got >= 2) return
            val e = settle(g, s.clues, e0, 1) ?: return
            val k = e.indices.firstOrNull { k -> e[k] == 0 && g.ends[k].any { v -> g.corner[v].count { e[it] == LINE } == 1 } } ?: e.indices.firstOrNull { e[it] == 0 }
            if (k == null) { if (done(g, s.clues, e)) got++; return }
            for (v in listOf(LINE, CROSS)) { val t = e.copyOf(); t[k] = v; go(t) }
        }
        go(IntArray(g.count)); return got
    }

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val grade: Int, val skill: Int, val keep: Float)
    fun plan(level: Int): Plan = when {
        level <= 4 -> Plan(5, 5, 0, 0, .12f)
        level <= 12 -> Plan(5, 5, 1, 0, .1f)
        level <= 24 -> Plan(6, 6, 1, 0, .05f)
        level % 5 == 0 && level < 90 -> Plan(5, 5, 2, 1, 0f)
        level <= 45 -> Plan(7, 7, 2, 1, .05f)
        level <= 70 -> Plan(8, 8, 3, 1, 0f)
        level <= 100 -> Plan(8, 10, 3, 1, 0f)
        level % 2 == 0 -> Plan(10, 10, 4, 1, 0f)
        else -> Plan(9, 9, 4, 1, 0f)
    }
    fun sizePlan(n: Int) = when { n <= 5 -> Plan(5, 5, 1, 0, .1f); n <= 7 -> Plan(7, 7, 2, 1, .05f); n <= 8 -> Plan(8, 8, 3, 1, 0f); else -> Plan(10, 10, 4, 1, 0f) }

    /** A shape of squares with no holes and no corner-only touches: its border is one loop. */
    private fun shape(w: Int, h: Int, rng: Random): BooleanArray {
        val inside = BooleanArray(w * h); val target = (w * h * (.42f + rng.nextFloat() * .16f)).toInt()
        inside[rng.nextInt(w * h)] = true; var count = 1
        fun near(c: Int) = listOf(c - 1, c + 1, c - w, c + w).filter { it in 0 until w * h && (it / w == c / w || it % w == c % w) }
        fun outsideJoined(): Boolean {
            // Outside squares must all reach the edge of the board.
            val seen = BooleanArray(w * h); val todo = ArrayDeque<Int>()
            for (c in 0 until w * h) if (!inside[c] && (c % w == 0 || c % w == w - 1 || c / w == 0 || c / w == h - 1)) { seen[c] = true; todo += c }
            while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (d in near(c)) if (!inside[d] && !seen[d]) { seen[d] = true; todo += d } }
            return (0 until w * h).all { inside[it] || seen[it] }
        }
        fun pinched(c: Int): Boolean {
            val x = c % w; val y = c / w
            for (dx in listOf(-1, 1)) for (dy in listOf(-1, 1)) { val x2 = x + dx; val y2 = y + dy; if (x2 !in 0 until w || y2 !in 0 until h) continue
                val diag = inside[y2 * w + x2]; val a = inside[y * w + x2]; val b = inside[y2 * w + x]; if (diag && !a && !b) return true; if (!diag && a && b) return true }
            return false
        }
        var tries = 0
        while (count < target && tries++ < w * h * 30) {
            val edge = (0 until w * h).filter { !inside[it] && near(it).any { d -> inside[d] } }; if (edge.isEmpty()) break
            val c = edge.random(rng); inside[c] = true
            if (pinched(c) || !outsideJoined()) inside[c] = false else count++
        }
        return inside
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): LoopLineState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed)
        var best: LoopLineState? = null; var bestHard = -1
        repeat(4) { val s = make(p, rng, level, endless); val k = hardest(s); if (k > bestHard) { best = s; bestHard = k }; if (k >= p.skill) return s.copy(done = done, points = points) }
        return best!!.copy(done = done, points = points)
    }

    private fun make(p: Plan, rng: Random, level: Int, endless: Boolean): LoopLineState {
        val g = grid(p.w, p.h); val inside = shape(p.w, p.h, rng)
        val answer = IntArray(g.count) { k -> val (a, b) = g.sides[k].let { it[0] to it[1] }; if ((a >= 0 && inside[a]) != (b >= 0 && inside[b])) 1 else 0 }
        val clues = IntArray(p.w * p.h) { c -> g.ring[c].count { answer[it] == 1 } }
        fun solves(skill: Int = p.skill) = settle(g, clues.toList(), IntArray(g.count), skill)?.let { done(g, clues.toList(), it) } == true
        // Drop clues while the solver still finishes; 3s and 0s first, so the ones left are more varied.
        val rank = IntArray(clues.size) { if (clues[it] == 0 || clues[it] == 3) rng.nextInt(2) else 1 + rng.nextInt(2) }; val order = clues.indices.shuffled(rng).sortedBy { rank[it] }
        // First with the simple rules (quick), then the clues left with the full solver.
        for (c in order) { val v = clues[c]; clues[c] = -1; if (!solves(0)) clues[c] = v }
        if (p.skill > 0) for (c in order) { val v = clues[c]; if (v < 0) continue; clues[c] = -1; if (!solves()) clues[c] = v }
        val gone = clues.indices.filter { clues[it] < 0 }.shuffled(rng); for (c in gone.take((gone.size * p.keep).toInt())) clues[c] = g.ring[c].count { answer[it] == 1 }
        return LoopLineState(level, p.grade, p.w, p.h, endless, answer.toList(), clues.toList())
    }

    // ==================== PLAYING ====================

    fun won(s: LoopLineState): Boolean { val g = grid(s); val e = IntArray(g.count) { if (s.edges[it] == LINE) LINE else 0 }; return e.indices.all { (e[it] == LINE) == (s.answer[it] == 1) } || done(g, s.clues, IntArray(g.count) { if (e[it] == LINE) LINE else CROSS }) }
    fun stars(s: LoopLineState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: LoopLineState) = (s.w * s.h * 3 + s.grade * 60 + 40 - s.hints * 12).coerceAtLeast(40)
    fun lines(s: LoopLineState) = s.edges.count { it == LINE }

    private fun LoopLineState.play(changes: Map<Int, Int>): LoopLineState = log.move(edges, changes).let { (c, l) -> copy(edges = c, log = l) }
    fun mark(s: LoopLineState, k: Int, v: Int): LoopLineState = if (s.edges[k] == v) s else s.play(mapOf(k to v))
    fun markAll(s: LoopLineState, changes: Map<Int, Int>): LoopLineState = changes.filter { s.edges[it.key] != it.value }.let { if (it.isEmpty()) s else s.play(it) }
    fun clear(s: LoopLineState) = s.play(s.edges.indices.filter { s.edges[it] != 0 }.associateWith { 0 })
    fun undo(s: LoopLineState) = s.log.undo(s.edges)?.let { (c, l) -> s.copy(edges = c, log = l) } ?: s
    fun redo(s: LoopLineState) = s.log.redo(s.edges)?.let { (c, l) -> s.copy(edges = c, log = l) } ?: s

    /** Squares whose number is broken: too many lines, or too many crosses. Corners with three or more lines. */
    fun breaks(s: LoopLineState): Pair<Set<Int>, Set<Int>> {
        val g = grid(s); val e = s.edges
        val cells = s.clues.indices.filter { c -> val n = s.clues[c]; n >= 0 && (g.ring[c].count { e[it] == LINE } > n || g.ring[c].count { e[it] == CROSS } > 4 - n) }.toSet()
        val corners = g.corner.indices.filter { v -> g.corner[v].count { e[it] == LINE } > 2 }.toSet()
        return cells to corners
    }
    /** Squares whose number is met exactly. */
    fun met(s: LoopLineState): Set<Int> { val g = grid(s); return s.clues.indices.filter { c -> s.clues[c] >= 0 && g.ring[c].count { s.edges[it] == LINE } == s.clues[c] }.toSet() }
    /** Do the player's lines close into one loop (right or not)? */
    fun closed(s: LoopLineState) = oneLoop(grid(s), IntArray(s.edges.size) { if (s.edges[it] == LINE) LINE else 0 })

    private fun num(n: Int) = listOf("0", "1", "2", "3")[n]

    /**
     * The easiest next step and why. [LogicHint.at] holds edges, [LogicHint.because] squares (as -1 - corner for a corner),
     * [LogicHint.put] the mark to make. [LogicHint.wrong] marks a line or cross that must go.
     */
    fun hint(s: LoopLineState): LogicHint? {
        if (won(s)) return null
        val g = grid(s); val e = s.edges.toIntArray()
        e.indices.firstOrNull { e[it] == LINE && s.answer[it] == 0 }?.let { return LogicHint("This line is not part of the loop. Take it away.", setOf(it), wrong = true) }
        e.indices.firstOrNull { e[it] == CROSS && s.answer[it] == 1 }?.let { return LogicHint("The loop passes along here, so this cross is wrong. Take it away.", setOf(it), wrong = true) }
        fun say(k: Set<Int>, v: Int, words: String, because: Set<Int>) = LogicHint(words, k, because, v)
        for (c in s.clues.indices) {
            val n = s.clues[c]; if (n < 0) continue; val r = g.ring[c]; val lines = r.count { e[it] == LINE }; val free = r.filter { e[it] == 0 }.toSet(); if (free.isEmpty()) continue
            if (n == 0) return say(free, CROSS, "A 0 has no lines around it, so all its sides are crossed.", setOf(c))
            if (lines == n) return say(free, CROSS, "This ${num(n)} already has $n line${if (n == 1) "" else "s"}, so its other sides are crossed.", setOf(c))
            if (lines + free.size == n) return say(free, LINE, "This ${num(n)} needs $n lines and only that many sides are left, so they are all lines.", setOf(c))
        }
        for ((v, cs) in g.corner.withIndex()) {
            val lines = cs.count { e[it] == LINE }; val free = cs.filter { e[it] == 0 }.toSet(); if (free.isEmpty()) continue
            if (lines == 2) return say(free, CROSS, "Two lines already meet at this corner. The loop can't branch, so the rest are crossed.", setOf(-1 - v))
            if (lines == 1 && free.size == 1) return say(free, LINE, "A line can't stop at a corner, and this is the only way on.", setOf(-1 - v))
            if (lines == 0 && free.size == 1) return say(free, CROSS, "A line here would have nowhere to go from this corner, so it is crossed.", setOf(-1 - v))
        }
        val clues = s.clues
        val k0 = closer(g, clues, e.copyOf())
        if (k0 != null && k0 >= 0) { val shut = oneLoop(g, IntArray(e.size) { if (e[it] == LINE) LINE else 0 })
            return if (shut) say(e.indices.filter { e[it] == 0 }.toSet(), CROSS, "The loop is already closed, so every other side is crossed.", emptySet()) else say(setOf(k0), CROSS, "A line here would close a loop with other lines left out of it. So it is crossed.", emptySet()) }
        // Trying an edge.
        for (k in e.indices) if (e[k] == 0) for (v in listOf(LINE, CROSS)) { val t = e.copyOf(); t[k] = v; if (!simple(g, clues, t)) { val near = g.sides[k].filter { it >= 0 && clues[it] >= 0 }.toSet()
            return say(setOf(k), 3 - v, if (v == LINE) "If this were a line, a number or corner nearby could no longer be met. So it is crossed." else "If this were crossed, a number or corner nearby could no longer be met. So it is a line.", near) } }
        val k = e.indices.first { e[it] == 0 }; return say(setOf(k), if (s.answer[k] == 1) LINE else CROSS, "This one is hard to see. Here the loop ${if (s.answer[k] == 1) "passes" else "does not pass"}.", emptySet())
    }
    fun follow(s: LoopLineState, h: LogicHint): LoopLineState = if (h.wrong) markAll(s, h.at.associateWith { 0 }) else markAll(s, h.at.associateWith { h.put })
}
