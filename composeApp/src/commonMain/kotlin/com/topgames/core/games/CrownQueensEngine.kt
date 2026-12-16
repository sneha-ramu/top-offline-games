package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** One crown board. [regions] tells which colour each cell has, [answer] in which column the crown of each row stands. */
@Serializable
data class CrownState(
    val level: Int, val seed: Int, val endless: Boolean, val n: Int, val regions: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(n * n) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val slips: Int = 0, val done: Int = 0, val points: Int = 0
) {
    fun home(i: Int) = answer[i / n] == i % n
    companion object { const val OPEN = 0; const val MARK = 1; const val CROWN = 2 }
}

object Crowns {
    val Names = listOf("pink", "blue", "yellow", "green", "lilac", "orange", "mint", "red", "grey", "brown")

    // ---------- making boards ----------
    private fun near(n: Int, i: Int) = buildList { val x = i % n; val y = i / n; if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y > 0) add(i - n); if (y < n - 1) add(i + n) }
    private fun place(n: Int, rng: Random): IntArray { while (true) { val p = (0 until n).shuffled(rng); if ((0 until n - 1).all { abs(p[it] - p[it + 1]) > 1 }) return p.toIntArray() } }
    private fun grow(n: Int, queens: IntArray, rng: Random): IntArray {
        val r = IntArray(n * n) { -1 }; val edge = List(n) { mutableListOf<Int>() }; val pull = FloatArray(n) { .12f + rng.nextFloat() * rng.nextFloat() }; var left = n * n
        fun take(i: Int, c: Int) { r[i] = c; left--; for (j in near(n, i)) if (r[j] < 0) edge[c].add(j) }
        for (y in 0 until n) take(y * n + queens[y], y)
        while (left > 0) {
            var t = rng.nextFloat() * (0 until n).sumOf { if (edge[it].isEmpty()) 0.0 else pull[it].toDouble() }.toFloat(); var c = -1
            for (k in 0 until n) if (edge[k].isNotEmpty()) { c = k; t -= pull[k]; if (t <= 0f) break }
            val j = edge[c].removeAt(rng.nextInt(edge[c].size)); if (r[j] < 0) take(j, c)
        }
        return r
    }
    /** Finds up to [limit] ways to place the crowns. */
    fun answers(n: Int, r: IntArray, limit: Int = 2): List<IntArray> {
        val out = mutableListOf<IntArray>(); val at = IntArray(n)
        fun go(y: Int, cols: Int, regs: Int) { if (y == n) { out += at.copyOf(); return }; for (x in 0 until n) { if (out.size >= limit) return; val g = r[y * n + x]; if (cols shr x and 1 != 0 || regs shr g and 1 != 0 || y > 0 && abs(at[y - 1] - x) < 2) continue; at[y] = x; go(y + 1, cols or (1 shl x), regs or (1 shl g)) } }
        go(0, 0, 0); return out
    }
    private fun holds(n: Int, r: IntArray, c: Int, without: Int): Boolean { val all = r.indices.filter { r[it] == c && it != without }; if (all.isEmpty()) return false; val seen = hashSetOf(all[0]); val todo = ArrayDeque(listOf(all[0])); while (todo.isNotEmpty()) for (j in near(n, todo.removeFirst())) if (j != without && r[j] == c && seen.add(j)) todo.add(j); return seen.size == all.size }

    /** Colours grown around a hidden answer, then border cells change sides until no second answer is left. */
    private fun board(n: Int, rng: Random): Pair<IntArray, IntArray> {
        while (true) {
            val q = place(n, rng); val r = grow(n, q, rng)
            for (turn in 0 until 70) {
                val other = answers(n, r, 3).firstOrNull { !it.contentEquals(q) }; if (other == null) { if ((0 until n).all { c -> r.count { it == c } > 1 } || rng.nextInt(3) == 0) return q to r; break }
                val move = (0 until n).filter { other[it] != q[it] }.map { it * n + other[it] }.shuffled(rng).firstOrNull { i -> near(n, i).any { r[it] != r[i] } && holds(n, r, r[i], i) } ?: break
                r[move] = near(n, move).map { r[it] }.filter { it != r[move] }.random(rng)
            }
        }
    }

    class Plan(val n: Int, val from: Int, val to: Int)
    /** Board size and how deep the hardest step may go (0 only counting, 1 and 2 looking one crown ahead, 3 and 4 groups of colours). */
    fun plan(level: Int) = when { level <= 4 -> Plan(5, 0, 1); level <= 12 -> Plan(6, 0, if (level < 8) 1 else 2); level <= 25 -> Plan(7, 1, 2); level <= 45 -> Plan(8, 1, if (level < 34) 2 else 3); level <= 75 -> Plan(9, 1, if (level < 58) 2 else 4); else -> Plan(8 + level % 3, 2, 4) }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): CrownState {
        val p = if (size > 0) Plan(size, if (size > 5) 1 else 0, 4) else plan(level); val rng = Random(seed); var kept: CrownState? = null; var off = 99
        for (turn in 0 until 400) {
            val (q, r) = board(p.n, rng); val s = CrownState(level, seed, endless, p.n, r.toList(), q.toList(), done = done, points = points); val h = hardest(s) ?: continue
            val o = if (h < p.from) p.from - h else if (h > p.to) h - p.to else 0; if (o < off) { off = o; kept = s }; if (off == 0 || turn > 24 && kept != null) break
        }
        return kept!!
    }
    /** The hardest step needed, or null when the steps alone don't reach the end. */
    fun hardest(start: CrownState): Int? { var s = start; var h = 0; repeat(400) { if (won(s)) return h; val step = step(s) ?: return null; h = maxOf(h, step.first); s = follow(s, step.second) }; return null }

    // ---------- rules ----------
    /** All cells that a crown on [i] rules out. */
    fun blocks(s: CrownState, i: Int): Set<Int> { val n = s.n; val x = i % n; val y = i / n; return s.cells.indices.filter { j -> j != i && (j % n == x || j / n == y || s.regions[j] == s.regions[i] || abs(j % n - x) < 2 && abs(j / n - y) < 2) }.toSet() }
    fun crowns(s: CrownState) = s.cells.indices.filter { s.cells[it] == CrownState.CROWN }
    /** Crowns that stand in each other's way. */
    fun clashes(s: CrownState): Set<Int> { val c = crowns(s); return c.filter { i -> val b = blocks(s, i); c.any { it in b } }.toSet() }
    /** Cells ruled out by the crowns that stand, so they can be marked by themselves. */
    fun ruled(s: CrownState): Set<Int> = crowns(s).flatMap { blocks(s, it) }.toSet()
    fun won(s: CrownState) = crowns(s).let { it.size == s.n && it.all { i -> s.home(i) } }
    fun set(s: CrownState, changes: Map<Int, Int>): CrownState { val (c, l) = s.log.move(s.cells, changes); return if (c === s.cells) s else s.copy(cells = c, log = l) }
    fun undo(s: CrownState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: CrownState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun stars(s: CrownState) = when (s.hints) { 0 -> 3; 1, 2 -> 2; else -> 1 }
    fun score(s: CrownState) = (s.n * s.n * 5 + 100 - s.hints * 20).coerceAtLeast(60)

    // ---------- hints ----------
    private class Line(val kind: Int, val k: Int, val cells: Set<Int>)
    private fun List<String>.said() = if (size < 2) joinToString() else dropLast(1).joinToString(", ") + " and " + last()
    fun hint(s: CrownState): LogicHint? {
        val bad = s.cells.indices.filter { s.cells[it] == CrownState.CROWN && !s.home(it) }.toSet(); if (bad.isNotEmpty()) return LogicHint(if (bad.size == 1) "This crown can't stand here. Take it away first." else "These crowns can't stand here. Take them away first.", bad, wrong = true)
        val lost = s.cells.indices.filter { s.cells[it] == CrownState.MARK && s.home(it) }.toSet(); if (lost.isNotEmpty()) return LogicHint("This square is marked as empty, but it may still hold a crown. Clear the mark.", setOf(lost.first()), wrong = true)
        return step(s)?.second
    }
    /** The easiest certain step from here and how hard it is. */
    private fun step(s: CrownState): Pair<Int, LogicHint>? {
        val n = s.n; val ruled = ruled(s); val has = crowns(s); val free = s.cells.indices.filter { s.cells[it] == CrownState.OPEN && it !in ruled }.toSet()
        val lines = buildList { for (k in 0 until n) { add(Line(2, k, (0 until n * n).filter { s.regions[it] == k }.toSet())); add(Line(0, k, (0 until n).map { k * n + it }.toSet())); add(Line(1, k, (0 until n).map { it * n + k }.toSet())) } }.filter { l -> has.none { it in l.cells } }
        fun name(l: Line) = when (l.kind) { 0 -> "row ${l.k + 1}"; 1 -> "column ${l.k + 1}"; else -> Names[l.k] }
        val rooms = lines.associateWith { l -> l.cells.filter { it in free }.toSet() }; if (rooms.any { it.value.isEmpty() }) return null
        rooms.entries.firstOrNull { it.value.size == 1 }?.let { (l, r) -> return 0 to LogicHint(if (l.kind == 2) "Only one ${name(l)} square is still free, so its crown goes there." else "Only one square in ${name(l)} is still free, so the crown goes there.", r, l.cells, put = CrownState.CROWN) }
        // One crown ahead: a crown there would leave a line without any room.
        val stops = HashMap<Int, Set<Int>>(); var best: Pair<Int, LogicHint>? = null
        for ((l, r) in rooms) {
            if (r.size > n) continue; val out = free.filter { i -> i !in l.cells && stops.getOrPut(i) { blocks(s, i) }.containsAll(r) }.toSet(); if (out.isEmpty()) continue
            val row = r.map { it / n }.toSet(); val col = r.map { it % n }.toSet(); val home = r.map { s.regions[it] }.toSet(); val depth = if (r.size <= 3) 1 else 2
            val words = when {
                l.kind == 2 && row.size == 1 && out.all { it / n == row.first() } -> "All free ${name(l)} squares are in row ${row.first() + 1}, so no other colour can have its crown in that row."
                l.kind == 2 && col.size == 1 && out.all { it % n == col.first() } -> "All free ${name(l)} squares are in column ${col.first() + 1}, so no other colour can have its crown in that column."
                l.kind != 2 && home.size == 1 && out.all { s.regions[it] == home.first() } -> "The crown of ${name(l)} must be ${Names[home.first()]}, so ${Names[home.first()]} has none elsewhere."
                else -> "A crown ${if (out.size == 1) "here" else "on these squares"} would leave no room for ${if (l.kind == 2) "the ${name(l)} crown" else "one in ${name(l)}"}."
            }
            if (best == null || depth < best.first || depth == best.first && out.size > best.second.at.size) best = depth to LogicHint(words, out, r, put = CrownState.MARK)
        }
        if (best != null) return best
        // Two or three lines share the same two or three others.
        for (m in 2..3) for ((a, b) in listOf(2 to 0, 2 to 1, 0 to 2, 1 to 2)) {
            val from = rooms.filter { it.key.kind == a }.entries.toList(); val to = rooms.filter { it.key.kind == b }.entries.toList()
            fun pick(at: Int, taken: List<Map.Entry<Line, Set<Int>>>): LogicHint? {
                if (taken.size == m) {
                    val all = taken.flatMap { it.value }.toSet(); val hit = to.filter { e -> e.value.any { it in all } }; if (hit.size != m) return null; val out = hit.flatMap { it.value }.toSet() - all; if (out.isEmpty()) return null
                    val ours = taken.map { name(it.key) }.said(); val theirs = hit.map { if (b == 2) name(it.key) else "${it.key.k + 1}" }.said(); val place = if (b == 0) "rows" else "columns"
                    return LogicHint(if (a == 2) "The $ours crowns fill $place $theirs between them, so no other colour fits there." else "The crowns of ${if (a == 0) "rows" else "columns"} ${taken.map { "${it.key.k + 1}" }.said()} must be $theirs, so those colours have none elsewhere.", out, all, put = CrownState.MARK)
                }
                for (k in at until from.size) if (from[k].value.map { if (b == 0) it / n else if (b == 1) it % n else s.regions[it] }.toSet().size <= m) pick(k + 1, taken + from[k])?.let { return it }
                return null
            }
            pick(0, emptyList())?.let { return m + 1 to it }
        }
        return null
    }
    fun follow(s: CrownState, h: LogicHint): CrownState = set(s, h.at.associateWith { if (h.wrong) CrownState.OPEN else h.put })
}
