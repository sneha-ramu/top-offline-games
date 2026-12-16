package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Tents & Trees: a campsite of [w] by [h] squares. Every tree has its own tent on a square beside it (not corner to corner),
 * tents never touch each other, not even at a corner, and the numbers by the rows and columns say how many tents each holds.
 * [trees] hold 1 for a tree, [answer] 1 for a tent. [cells] is the player's camp: 0 open, 1 grass, 2 tent.
 */
@Serializable
data class TentsTreesState(
    val level: Int, val grade: Int, val w: Int, val h: Int, val endless: Boolean, val trees: List<Int>, val answer: List<Int>, val rows: List<Int>, val cols: List<Int>,
    val cells: List<Int> = List(w * h) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

object TentsTrees {
    const val OPEN = 0; const val GRASS = 1; const val TENT = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    class Camp(val w: Int, val h: Int, val trees: List<Int>, val rows: List<Int>, val cols: List<Int>) {
        val size = w * h
        val sides: Array<IntArray> = Array(size) { i -> val x = i % w; val y = i / w; buildList { if (y > 0) add(i - w); if (x > 0) add(i - 1); if (x < w - 1) add(i + 1); if (y < h - 1) add(i + w) }.toIntArray() }
        val around: Array<IntArray> = Array(size) { i -> val x = i % w; val y = i / w; buildList { for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && x + dx in 0 until w && y + dy in 0 until h) add((y + dy) * w + x + dx) }.toIntArray() }
        /** Rows first, then columns, each with how many tents it wants. */
        val lines: List<IntArray> = (0 until h).map { r -> IntArray(w) { r * w + it } } + (0 until w).map { c -> IntArray(h) { it * w + c } }
        val want: List<Int> = rows + cols
        val treeCells = (0 until size).filter { trees[it] == 1 }
        fun name(l: Int) = if (l < h) "row ${l + 1}" else "column ${l - h + 1}"
        fun touch(a: Int, b: Int) = abs(a % w - b % w) <= 1 && abs(a / w - b / w) <= 1
    }

    // ==================== SOLVING ====================
    // k[i]: 0 not known, 1 no tent, 2 tent.

    /** Runs of free squares along line [l] (squares that are open and could hold a tent). */
    private fun runs(c: Camp, k: IntArray, l: Int): List<List<Int>> { val out = ArrayList<List<Int>>(); var cur = ArrayList<Int>()
        for (i in c.lines[l]) { if (k[i] == 0) cur.add(i) else { if (cur.isNotEmpty()) out += cur; cur = ArrayList() } }; if (cur.isNotEmpty()) out += cur; return out }

    /** Trees whose tent is certain: the only tree beside a tent. Returns tree to tent, or null on a clash. */
    private fun pairs(c: Camp, k: IntArray): Map<Int, Int>? {
        val taken = HashMap<Int, Int>(); var changed = true
        while (changed) { changed = false
            for (t in 0 until c.size) if (k[t] == 2 && t !in taken.values) { val free = c.sides[t].filter { c.trees[it] == 1 && it !in taken }
                if (free.isEmpty()) return null; if (free.size == 1) { taken[free[0]] = t; changed = true } } }
        return taken
    }

    /** The plain rules until nothing changes. [skill] 0 counting and trees with one spot; 1 also runs in a line and paired trees. False on a clash. */
    private fun rules(c: Camp, k: IntArray, skill: Int, rounds: Int = 9999): Boolean {
        var changed = true; var left = rounds
        fun set(i: Int, v: Int): Boolean { if (k[i] == v) return true; if (k[i] != 0) return false; k[i] = v; changed = true; return true }
        for (i in 0 until c.size) if (c.trees[i] == 1 || c.sides[i].none { c.trees[it] == 1 }) { if (!set(i, 1)) return false }
        while (changed && left-- > 0) {
            changed = false
            for (i in 0 until c.size) if (k[i] == 2) for (j in c.around[i]) if (!set(j, 1)) return false
            for (l in c.lines.indices) { var tents = 0; var free = 0; for (i in c.lines[l]) { if (k[i] == 2) tents++ else if (k[i] == 0) free++ }
                val need = c.want[l] - tents; if (need < 0 || need > free) return false
                if (need == 0) { for (i in c.lines[l]) if (k[i] == 0 && !set(i, 1)) return false }
                else if (need == free) for (i in c.lines[l]) if (k[i] == 0 && !set(i, 2)) return false }
            if (changed) continue
            for (t in c.treeCells) { val spots = c.sides[t].filter { k[it] != 1 }; if (spots.isEmpty()) return false; if (spots.size == 1 && !set(spots[0], 2)) return false }
            if (changed || skill < 1) continue
            // Runs: a run of r free squares holds at most (r + 1) / 2 tents. When the line needs every one of them, odd runs fill every other square
            // and each pair of an even run takes one tent, which rules out the squares just beside the pair across the line.
            for (l in c.lines.indices) { val tents = c.lines[l].count { k[it] == 2 }; val need = c.want[l] - tents; if (need <= 0) continue
                val rs = runs(c, k, l); val most = rs.sumOf { (it.size + 1) / 2 }; if (most < need) return false
                if (most == need) for (r in rs) {
                    if (r.size % 2 == 1) { for (j in r.indices step 2) if (!set(r[j], 2)) return false }
                    else for (j in r.indices step 2) { val a = r[j]; val b = r[j + 1]; for (q in c.around[a]) if (q != b && q in c.around[b] && k[q] == 0 && !set(q, 1)) return false }
                } }
            if (changed) continue
            // Trees that already own a tent: open squares that touch only such trees can't be a tent.
            val taken = pairs(c, k) ?: return false
            for (i in 0 until c.size) if (k[i] == 0 && c.sides[i].filter { c.trees[it] == 1 }.all { it in taken }) { if (!set(i, 1)) return false }
        }
        return true
    }

    /** Solves as far as [skill] allows: 0 counting, 1 runs and pairs, 2 also a guess with a short look ahead. False on a clash. */
    fun settle(c: Camp, k: IntArray, skill: Int): Boolean {
        while (true) {
            if (!rules(c, k, minOf(skill, 1))) return false
            if (skill >= 2 && trial(c, k)) continue
            return true
        }
    }
    private fun trial(c: Camp, k: IntArray): Boolean {
        var any = false
        for (i in 0 until c.size) if (k[i] == 0) for (v in listOf(2, 1)) { val t = k.copyOf(); t[i] = v; if (!rules(c, t, 1, 8)) { k[i] = 3 - v; any = true; if (!rules(c, k, 1)) return true; break } }
        return any
    }
    /** True when every tree can have its own tent beside it, one each. */
    fun matched(c: Camp, tents: Set<Int>): Boolean {
        if (tents.size != c.treeCells.size) return false
        val mate = HashMap<Int, Int>()
        fun go(t: Int, seen: HashSet<Int>): Boolean { for (tr in c.sides[t]) if (c.trees[tr] == 1 && seen.add(tr)) { val o = mate[tr]; if (o == null || go(o, seen)) { mate[tr] = t; return true } }; return false }
        return tents.all { go(it, HashSet()) }
    }
    fun full(c: Camp, k: IntArray) = k.all { it != 0 } && matched(c, (0 until c.size).filter { k[it] == 2 }.toSet())
    fun hardest(c: Camp): Int { for (s in 0..2) { val k = IntArray(c.size); if (settle(c, k, s) && full(c, k)) return s }; return -1 }

    /** Up to [limit] tent layouts, by plain search. */
    fun answers(c: Camp, limit: Int = 2): List<Set<Int>> {
        val out = ArrayList<Set<Int>>()
        fun go(k: IntArray) {
            if (out.size >= limit || !rules(c, k, 0)) return
            val i = (0 until c.size).firstOrNull { k[it] == 0 }
            if (i == null) { val t = (0 until c.size).filter { k[it] == 2 }.toSet(); if (matched(c, t)) out += t; return }
            for (v in listOf(2, 1)) { val e = k.copyOf(); e[i] = v; go(e) }
        }
        go(IntArray(c.size)); return out
    }

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val grade: Int, val skill: Int, val fill: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(5, 5, 0, 0, .18f)
        level <= 8 -> Plan(6, 6, 0, 0, .19f)
        level <= 15 -> Plan(7, 7, 1, 1, .19f)
        level % 6 == 0 && level < 60 -> Plan(6, 6, 2, 2, .2f)
        level <= 28 -> Plan(8, 8, 2, 1, .19f)
        level <= 45 -> Plan(9, 9, 2, 2, .19f)
        level <= 70 -> Plan(10, 10, 3, 2, .19f)
        else -> Plan(12, 12, 4, 2, .19f)
    }
    fun sizePlan(n: Int) = when { n <= 5 -> Plan(5, 5, 0, 0, .18f); n <= 7 -> Plan(7, 7, 1, 1, .19f); n <= 8 -> Plan(8, 8, 2, 1, .19f); n <= 10 -> Plan(10, 10, 3, 2, .19f); else -> Plan(12, 12, 4, 2, .19f) }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): TentsTreesState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val w = p.w; val h = p.h; val n = w * h; var best: TentsTreesState? = null
        val empty = Camp(w, h, List(n) { 0 }, List(h) { 0 }, List(w) { 0 })
        for (turn in 0 until 600) {
            val tent = IntArray(n); val tree = IntArray(n); val goal = (n * p.fill).toInt()
            // Tents first, spread out and never touching; then a tree beside each one.
            for (i in (0 until n).shuffled(rng)) { if ((0 until n).count { tent[it] == 1 } >= goal) break; if (empty.around[i].none { tent[it] == 1 }) tent[i] = 1 }
            for (t in (0 until n).filter { tent[it] == 1 }.shuffled(rng)) { val spots = empty.sides[t].filter { tent[it] == 0 && tree[it] == 0 }; if (spots.isEmpty()) tent[t] = 0 else tree[spots[rng.nextInt(spots.size)]] = 1 }
            val rows = (0 until h).map { r -> (0 until w).count { tent[r * w + it] == 1 } }; val cols = (0 until w).map { x -> (0 until h).count { tent[it * w + x] == 1 } }
            val c = Camp(w, h, tree.toList(), rows, cols); val k = IntArray(n)
            if (!settle(c, k, p.skill) || !full(c, k)) continue
            if ((0 until n).any { (k[it] == 2) != (tent[it] == 1) }) continue
            val hard = hardest(c); val s = TentsTreesState(level, p.grade, w, h, endless, tree.toList(), tent.toList(), rows, cols, hardest = hard, done = done, points = points)
            if (hard >= p.skill) return s
            if (best == null || hard > best.hardest) best = s
            if (turn > 60) return best!!
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }

    // ==================== PLAYING ====================

    fun camp(s: TentsTreesState) = Camp(s.w, s.h, s.trees, s.rows, s.cols)
    fun won(s: TentsTreesState) = s.cells.indices.all { (s.cells[it] == TENT) == (s.answer[it] == 1) }
    fun stars(s: TentsTreesState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: TentsTreesState) = (s.w * s.h * 4 + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    /** Tents in each line, rows then columns. */
    fun counts(s: TentsTreesState): List<Int> = camp(s).lines.map { l -> l.count { s.cells[it] == TENT } }
    /** Trees that have a tent beside them, paired up one to one as far as they can be: tree to tent. */
    fun housed(s: TentsTreesState): Map<Int, Int> {
        val c = camp(s); val mate = HashMap<Int, Int>()
        fun go(t: Int, seen: HashSet<Int>): Boolean { for (tr in c.sides[t]) if (c.trees[tr] == 1 && seen.add(tr)) { val o = mate[tr]; if (o == null || go(o, seen)) { mate[tr] = t; return true } }; return false }
        for (t in s.cells.indices) if (s.cells[t] == TENT) go(t, HashSet())
        return mate
    }
    /** Plain mistakes: tents that touch, tents with no tree beside them, lines with too many tents, and trees walled in by grass. */
    fun clashes(s: TentsTreesState): Set<Int> {
        val c = camp(s); val out = HashSet<Int>()
        for (i in s.cells.indices) if (s.cells[i] == TENT) { if (c.around[i].any { s.cells[it] == TENT }) out += i; if (c.sides[i].none { c.trees[it] == 1 }) out += i }
        for (l in c.lines.indices) { val on = c.lines[l].filter { s.cells[it] == TENT }; if (on.size > c.want[l]) out += on }
        for (t in c.treeCells) if (c.sides[t].all { s.cells[it] == GRASS || c.trees[it] == 1 }) out += t
        return out
    }
    fun set(s: TentsTreesState, changes: Map<Int, Int>): TentsTreesState { val ok = changes.filterKeys { s.trees[it] == 0 }; val (c, l) = s.log.move(s.cells, ok); return if (c === s.cells) s else s.copy(cells = c, log = l) }
    fun clear(s: TentsTreesState) = set(s, s.cells.indices.filter { s.cells[it] != OPEN }.associateWith { OPEN })
    fun undo(s: TentsTreesState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: TentsTreesState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    /** Open squares that can't hold a tent anyway: next to a tent, beside no tree, or in a line that is full. */
    fun ruled(s: TentsTreesState): Set<Int> {
        val c = camp(s); val out = HashSet<Int>()
        for (i in s.cells.indices) if (s.cells[i] == OPEN && s.trees[i] == 0) { if (c.around[i].any { s.cells[it] == TENT } || c.sides[i].none { c.trees[it] == 1 }) out += i }
        for (l in c.lines.indices) if (c.lines[l].count { s.cells[it] == TENT } >= c.want[l]) out += c.lines[l].filter { s.cells[it] == OPEN && s.trees[it] == 0 }
        return out
    }

    // ==================== HINTS ====================

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    fun hint(s: TentsTreesState): LogicHint? {
        if (won(s)) return null
        s.cells.indices.firstOrNull { s.cells[it] == TENT && s.answer[it] == 0 }?.let { return LogicHint("This tent doesn't belong here. Take it away first.", setOf(it), put = OPEN, wrong = true) }
        s.cells.indices.firstOrNull { s.cells[it] == GRASS && s.answer[it] == 1 }?.let { return LogicHint("This square is marked as grass, but a tent goes here. Clear it.", setOf(it), put = OPEN, wrong = true) }
        val c = camp(s); val k = IntArray(c.size) { when { s.trees[it] == 1 -> 1; s.cells[it] == TENT -> 2; s.cells[it] == GRASS -> 1; else -> 0 } }
        return step(c, k)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 2) TENT else GRASS) }
            ?: s.answer.indices.firstOrNull { s.answer[it] == 1 && s.cells[it] != TENT }?.let { LogicHint("This one is hard to see: a tent goes here.", setOf(it), put = TENT) }
    }

    /** The first step a person would see, easiest kind first. */
    fun step(c: Camp, k: IntArray): Step? {
        val far = (0 until c.size).filter { k[it] == 0 && c.sides[it].none { j -> c.trees[j] == 1 } }
        if (far.isNotEmpty()) return Step(0, "Tents stand beside a tree. ${if (far.size == 1) "This square touches" else "These squares touch"} no tree, so ${if (far.size == 1) "it is" else "they are"} grass.", far.toSet(), emptySet(), 1)
        for (i in 0 until c.size) if (k[i] == 2) { val open = c.around[i].filter { k[it] == 0 }; if (open.isNotEmpty()) return Step(0, "Tents never touch, not even at a corner, so the squares around this tent are grass.", open.toSet(), setOf(i), 1) }
        for (l in c.lines.indices) { val tents = c.lines[l].count { k[it] == 2 }; val free = c.lines[l].filter { k[it] == 0 }; if (free.isEmpty()) continue
            val name = c.name(l).replaceFirstChar { it.uppercase() }
            if (tents == c.want[l]) return Step(0, if (c.want[l] == 0) "$name has no tents at all, so it is all grass." else "$name has ${if (c.want[l] == 1) "its one tent" else "all ${c.want[l]} of its tents"}, so the rest of it is grass.", free.toSet(), c.lines[l].filter { k[it] == 2 }.toSet(), 1)
            if (c.want[l] - tents == free.size) return Step(0, "$name needs ${c.want[l] - tents} more and has just ${if (free.size == 1) "one free square" else "${free.size} free squares"}, so ${if (free.size == 1) "it holds a tent" else "they all hold tents"}.", free.toSet(), c.lines[l].toSet(), 2) }
        for (t in c.treeCells) { val spots = c.sides[t].filter { k[it] != 1 }; if (spots.size == 1 && k[spots[0]] == 0) return Step(0, "This tree has only one free square beside it, so its tent goes there.", spots.toSet(), setOf(t), 2) }
        for (l in c.lines.indices) { val need = c.want[l] - c.lines[l].count { k[it] == 2 }; if (need <= 0) continue
            val rs = runs(c, k, l); if (rs.sumOf { (it.size + 1) / 2 } != need) continue; val name = c.name(l)
            for (r in rs) if (r.size % 2 == 1) return Step(1, "${name.replaceFirstChar { it.uppercase() }} needs $need more, which only fits with a tent on every other square here.", r.indices.step(2).map { r[it] }.toSet(), r.toSet(), 2)
            for (r in rs) if (r.size % 2 == 0) for (j in r.indices step 2) { val a = r[j]; val b = r[j + 1]; val q = c.around[a].filter { it != b && it in c.around[b] && k[it] == 0 }
                if (q.isNotEmpty()) return Step(1, "These two squares of $name share one tent. Either way it touches these squares, so they are grass.", q.toSet(), setOf(a, b), 1) } }
        pairs(c, k)?.let { taken -> val lone = (0 until c.size).filter { k[it] == 0 && c.sides[it].filter { j -> c.trees[j] == 1 }.all { j -> j in taken } }
            if (lone.isNotEmpty()) return Step(1, "The trees beside ${if (lone.size == 1) "this square" else "these squares"} already have their tents, so ${if (lone.size == 1) "it is" else "they are"} grass.", lone.toSet(), lone.flatMap { c.sides[it].filter { j -> c.trees[j] == 1 } }.toSet(), 1) }
        for (i in 0 until c.size) if (k[i] == 0) for (v in listOf(2, 1)) {
            val t = k.copyOf(); t[i] = v
            if (!settle(c, t, 1)) {
                val chain = (0 until c.size).filter { it != i && k[it] == 0 && t[it] == 2 }.sortedBy { abs(it % c.w - i % c.w) + abs(it / c.w - i / c.w) }.take(5).toSet()
                return Step(2, if (v == 2) "Suppose a tent stood here: the tents it forces soon break a rule. So this square is grass." else "Suppose this square were grass: a tree or a line would soon be short of tents. So a tent goes here.", setOf(i), chain, 3 - v)
            }
        }
        return null
    }

    fun follow(s: TentsTreesState, h: LogicHint): TentsTreesState = set(s, h.at.associateWith { if (h.wrong) OPEN else h.put })
}
