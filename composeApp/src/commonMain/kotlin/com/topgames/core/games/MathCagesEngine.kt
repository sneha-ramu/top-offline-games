package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One board of Math Cages: every row and column holds 1..[n] once, and the numbers in each cage make its target with its sign.
 * [cage] tells which cage each square belongs to; [ops] and [targets] are per cage. [cells] keep a number in the low four bits
 * and notes above them, like Sudoku. [ruled] are notes that hints have proved wrong.
 */
@Serializable
data class MathCagesState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean,
    val cage: List<Int>, val ops: List<Int>, val targets: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(n * n) { 0 }, val ruled: List<Int> = List(n * n) { 0 },
    val log: GridLog = GridLog(), val slips: Int = 0, val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object MathCages {
    const val ONE = 0; const val ADD = 1; const val SUB = 2; const val MUL = 3; const val DIV = 4
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    fun sign(op: Int) = when (op) { ADD -> "+"; SUB -> "−"; MUL -> "×"; DIV -> "÷"; else -> "" }
    fun label(s: MathCagesState, k: Int) = "${s.targets[k]}${sign(s.ops[k])}"
    fun members(s: MathCagesState, k: Int) = s.cage.indices.filter { s.cage[it] == k }
    /** The square that carries the cage's label: the first one, reading like a book. */
    fun head(s: MathCagesState, k: Int) = s.cage.indexOf(k)

    // ==================== MAKING ====================

    /** Board size, biggest cage, how often each sign comes (+ − × ÷), most one-square cages, and the cleverest step allowed. */
    class Plan(val n: Int, val grade: Int, val biggest: Int, val weights: IntArray, val singles: Int, val skill: Int)

    private val PlusOnly = intArrayOf(1, 0, 0, 0); private val PlusMinus = intArrayOf(3, 2, 0, 0); private val AllSigns = intArrayOf(3, 2, 3, 2)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(4, 0, 2, PlusOnly, 4, 0)
        level <= 6 -> Plan(4, 0, 3, PlusMinus, 3, 0)
        level <= 10 -> Plan(4, 1, 3, AllSigns, 2, 0)
        level <= 16 -> Plan(5, 1, 3, AllSigns, 2, 1)
        level <= 24 -> Plan(5, 2, 4, AllSigns, 1, 2)
        level % 5 == 0 && level < 80 -> Plan(5, 1, 3, AllSigns, 2, 1)
        level <= 34 -> Plan(6, 2, 3, AllSigns, 2, 1)
        level <= 46 -> Plan(6, 2, 4, AllSigns, 1, 2)
        level <= 60 -> Plan(7, 3, 4, AllSigns, 1, 2)
        level <= 75 -> Plan(7, 3, 4, AllSigns, 0, 3)
        level % 5 == 0 -> Plan(6, 2, 4, AllSigns, 1, 2)
        level <= 100 -> Plan(8, 3, 4, AllSigns, 1, 3)
        level % 2 == 0 -> Plan(9, 4, 4, AllSigns, 1, 3)
        else -> Plan(8, 4, 4, AllSigns, 0, 3)
    }
    fun endlessPlan(n: Int): Plan = Plan(n, (n - 4).coerceIn(0, 4), if (n <= 4) 3 else 4, AllSigns, if (n <= 5) 2 else 1, if (n <= 5) 1 else 3)

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): MathCagesState {
        val p = if (size > 0) endlessPlan(size) else plan(level); val rng = Random(seed); var best: Made? = null
        for (turn in 0 until 400) {
            val m = make(p, rng) ?: continue
            if (best == null || m.hardest > best.hardest) best = m
            // Harder plans look a few times for a board that really asks for their cleverest step.
            if (m.hardest >= p.skill - (if (p.skill >= 3) 1 else 0) || turn >= 6) break
        }
        // Never seen, but a board must always come: allow every sign, more small cages and every step.
        val wide = Plan(p.n, p.grade, p.biggest, AllSigns, p.n * p.n, TRIAL)
        while (best == null) best = make(wide, rng)
        val m = best
        return MathCagesState(level, p.grade, p.n, endless, m.cage.toList(), m.ops.toList(), m.targets.toList(), m.answer.toList(), done = done, points = points)
    }

    private class Made(val cage: IntArray, val ops: IntArray, val targets: IntArray, val answer: IntArray, val hardest: Int)

    private fun near(n: Int, i: Int) = buildList { val x = i % n; val y = i / n; if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y > 0) add(i - n); if (y < n - 1) add(i + n) }

    /** A random full Latin square. */
    private fun latin(n: Int, rng: Random): IntArray {
        val out = IntArray(n * n); val g = Grid.of(n)
        countAnswers(IntArray(n * n) { (1 shl n) - 1 }, 1, rng, { d -> for (i in d.indices) out[i] = d[i].countTrailingZeroBits() + 1 }) { d ->
            do { var changed = false; for (i in d.indices) if (d[i].countOneBits() == 1) for (q in g.peers[i]) if (d[q] and d[i] != 0) { d[q] = d[q] and d[i].inv(); if (d[q] == 0) return@countAnswers false; changed = true } } while (changed); true
        }
        return out
    }

    private fun pickSize(p: Plan, rng: Random): Int { val r = rng.nextFloat(); return when (p.biggest) { 2 -> 2; 3 -> if (r < .55f) 2 else 3; else -> if (r < .38f) 2 else if (r < .74f) 3 else 4 } }

    /** Cuts the board into small connected cages. */
    private fun partition(n: Int, p: Plan, rng: Random): IntArray {
        val cage = IntArray(n * n) { -1 }; var k = 0
        for (start in (0 until n * n).shuffled(rng)) {
            if (cage[start] >= 0) continue
            val want = pickSize(p, rng); val cs = mutableListOf(start); cage[start] = k
            while (cs.size < want) { val ways = cs.flatMap { near(n, it) }.filter { cage[it] < 0 }.distinct(); if (ways.isEmpty()) break; val x = ways[rng.nextInt(ways.size)]; cage[x] = k; cs += x }
            k++
        }
        // Too many cages of one square give too much away: they join a small neighbour.
        val sizes = IntArray(k); for (c in cage) sizes[c]++
        var singles = sizes.count { it == 1 }
        for (i in (0 until n * n).shuffled(rng)) {
            if (singles <= p.singles) break
            if (sizes[cage[i]] != 1) continue
            val to = near(n, i).map { cage[it] }.filter { sizes[it] < p.biggest }.minByOrNull { sizes[it] } ?: continue
            sizes[cage[i]]--; cage[i] = to; sizes[to]++; singles--
        }
        return compact(cage)
    }
    private fun compact(cage: IntArray): IntArray { val ids = HashMap<Int, Int>(); return IntArray(cage.size) { ids.getOrPut(cage[it]) { ids.size } } }

    private fun target(op: Int, v: List<Int>) = when (op) { ONE -> v[0]; ADD -> v.sum(); MUL -> v.fold(1) { a, b -> a * b }; SUB -> maxOf(v[0], v[1]) - minOf(v[0], v[1]); else -> maxOf(v[0], v[1]) / minOf(v[0], v[1]) }
    private fun signs(v: List<Int>) = when { v.size == 1 -> listOf(ONE); v.size == 2 -> listOfNotNull(ADD, SUB, MUL, if (maxOf(v[0], v[1]) % minOf(v[0], v[1]) == 0) DIV else null); else -> listOfNotNull(ADD, if (v.fold(1) { a, b -> a * b } <= 9999) MUL else null) }
    private fun pickSign(p: Plan, v: List<Int>, rng: Random): Int {
        val can = signs(v); if (can.size == 1) return can[0]
        val w = can.map { p.weights[it - 1] }; val total = w.sum(); if (total == 0) return ADD
        var r = rng.nextInt(total); for ((j, op) in can.withIndex()) { r -= w[j]; if (r < 0) return op }; return can.last()
    }

    /** One try: a Latin square, cages and signs, then small repairs wherever the step-by-step solver gets stuck. */
    private fun make(p: Plan, rng: Random): Made? {
        val n = p.n; val answer = latin(n, rng); var cage = partition(n, p, rng)
        var k = cage.max() + 1; var ops = IntArray(k); var tg = IntArray(k)
        fun cells(c: Int) = cage.indices.filter { cage[it] == c }
        for (c in 0 until k) { val v = cells(c).map { answer[it] }; ops[c] = pickSign(p, v, rng); tg[c] = target(ops[c], v) }
        var singles = cage.indices.groupBy { cage[it] }.count { it.value.size == 1 }
        for (fix in 0 until 60) {
            val b = Board(n, cage, ops, tg)
            val out = solve(b, p.skill)
            if (out.hardest >= 0) return Made(cage, ops, tg, answer, out.hardest)
            if (out.stuck < 0) return null
            // Mend the cage around a square the solver could not settle: first a sign that allows fewer ways, then a smaller cage.
            val c = cage[out.stuck]; val cs = cells(c); val v = cs.map { answer[it] }
            val other = signs(v).filter { it != ops[c] && p.weights.getOrElse(it - 1) { 1 } > 0 }.minByOrNull { tuples(n, cs.toIntArray(), it, target(it, v)).size }
            val now = tuples(n, cs.toIntArray(), ops[c], tg[c]).size
            if (other != null && tuples(n, cs.toIntArray(), other, target(other, v)).size < now) { ops[c] = other; tg[c] = target(other, v); continue }
            if (cs.size == 2 && singles >= p.singles + 1) return null
            // Split off one end square, or two squares of a big cage.
            val part = splitOff(n, cs, rng) ?: return null
            if (part.size == 1) singles++
            val fresh = k++; for (i in part) cage[i] = fresh
            ops = ops.copyOf(k); tg = tg.copyOf(k)
            for (cc in listOf(c, fresh)) { val vv = cells(cc).map { answer[it] }; ops[cc] = pickSign(p, vv, rng); tg[cc] = target(ops[cc], vv) }
            if (cs.size - part.size == 1) singles++
        }
        return null
    }

    /** Squares that can leave a cage so both parts stay in one piece: one square from a small cage, two from a big one. */
    private fun splitOff(n: Int, cs: List<Int>, rng: Random): List<Int>? {
        fun whole(set: List<Int>): Boolean { if (set.isEmpty()) return false; val seen = hashSetOf(set[0]); val todo = ArrayDeque(listOf(set[0])); while (todo.isNotEmpty()) for (j in near(n, todo.removeFirst())) if (j in set && seen.add(j)) todo += j; return seen.size == set.size }
        if (cs.size >= 4) for (a in cs.shuffled(rng)) for (b in near(n, a).filter { it in cs }.shuffled(rng)) { val rest = cs - setOf(a, b); if (whole(rest)) return listOf(a, b) }
        return cs.shuffled(rng).firstOrNull { whole(cs - it) }?.let { listOf(it) }
    }

    // ==================== SOLVING ====================

    /** Rows and columns of an n by n board. */
    internal class Grid private constructor(val n: Int) {
        val lines: Array<IntArray> = Array(2 * n) { u -> IntArray(n) { j -> if (u < n) u * n + j else j * n + (u - n) } }
        val peers: Array<IntArray> = Array(n * n) { i -> (lines[i / n].toList() + lines[n + i % n].toList()).filter { it != i }.toIntArray() }
        companion object { private val made = HashMap<Int, Grid>(); fun of(n: Int) = made.getOrPut(n) { Grid(n) } }
    }

    /** Every way to fill the squares [cs] that makes [target] with [op], with no number twice in a row or column. */
    internal fun tuples(n: Int, cs: IntArray, op: Int, target: Int): List<IntArray> {
        val out = ArrayList<IntArray>(); val v = IntArray(cs.size)
        fun ok(j: Int, d: Int): Boolean { for (q in 0 until j) if (v[q] == d && (cs[q] / n == cs[j] / n || cs[q] % n == cs[j] % n)) return false; return true }
        fun go(j: Int, acc: Int) {
            if (j == cs.size) {
                val fits = when (op) { ONE -> v[0] == target; ADD, MUL -> acc == target; SUB -> maxOf(v[0], v[1]) - minOf(v[0], v[1]) == target; else -> maxOf(v[0], v[1]) == target * minOf(v[0], v[1]) }
                if (fits) out += v.copyOf(); return
            }
            for (d in 1..n) {
                if (!ok(j, d)) continue
                val a = when (op) { ADD -> acc + d; MUL -> acc * d; else -> 0 }
                if (op == ADD && a + (cs.size - j - 1) > target) continue
                if (op == MUL && target % a != 0) continue
                if (op == ONE && d != target) continue
                v[j] = d; go(j + 1, a)
            }
        }
        go(0, if (op == MUL) 1 else 0); return out
    }

    internal class Board(val n: Int, val cage: IntArray, val ops: IntArray, val targets: IntArray) {
        val g = Grid.of(n)
        val members: Array<IntArray> = Array(ops.size) { k -> cage.indices.filter { cage[it] == k }.toIntArray() }
        val tuples: Array<List<IntArray>> = Array(ops.size) { k -> tuples(n, members[k], ops[k], targets[k]) }
        val all = (1 shl n) - 1
    }
    internal fun board(s: MathCagesState) = Board(s.n, s.cage.toIntArray(), s.ops.toIntArray(), s.targets.toIntArray())

    private class Outcome(val hardest: Int, val stuck: Int)
    const val BASIC = 0; const val SUBSET = 1; const val CAGE_LINE = 2; const val TRIAL = 3

    /** Narrows to the end with steps up to [skill]. All steps are certain, so finishing proves there is one answer. */
    private fun solve(b: Board, skill: Int): Outcome {
        val c = IntArray(b.n * b.n) { b.all }; val alive = b.tuples.copyOf(); var hardest = 0
        while (true) {
            if (!basic(b, c, alive)) return Outcome(-1, -1)
            val open = c.indices.firstOrNull { c[it].countOneBits() > 1 } ?: return Outcome(hardest, -1)
            if (skill >= SUBSET && subsets(b, c) != null) { hardest = maxOf(hardest, SUBSET); continue }
            if (skill >= CAGE_LINE && cageLine(b, c, alive) != null) { hardest = maxOf(hardest, CAGE_LINE); continue }
            if (skill >= TRIAL && trial(b, c, alive) != null) { hardest = maxOf(hardest, TRIAL); continue }
            return Outcome(-1, open)
        }
    }

    /** Cage sums, numbers that stand alone and numbers with one place left, again and again. False when something can't be. */
    internal fun basic(b: Board, c: IntArray, alive: Array<List<IntArray>>): Boolean {
        val n = b.n
        do {
            var changed = false
            for (k in alive.indices) {
                val cs = b.members[k]
                val keep = alive[k].filter { t -> t.indices.all { j -> c[cs[j]] shr (t[j] - 1) and 1 != 0 } }
                if (keep.isEmpty()) return false
                if (keep.size != alive[k].size) alive[k] = keep
                for (j in cs.indices) { var m = 0; for (t in keep) m = m or (1 shl (t[j] - 1)); val now = c[cs[j]] and m; if (now != c[cs[j]]) { c[cs[j]] = now; changed = true } }
            }
            for (i in c.indices) if (c[i].countOneBits() == 1) for (q in b.g.peers[i]) if (c[q] and c[i] != 0) { c[q] = c[q] and c[i].inv(); if (c[q] == 0) return false; changed = true }
            for (line in b.g.lines) for (d in 0 until n) {
                val bit = 1 shl d; var at = -1; var count = 0
                for (i in line) if (c[i] and bit != 0) { count++; at = i }
                if (count == 0) return false
                if (count == 1 && c[at] != bit) { c[at] = bit; changed = true }
            }
        } while (changed)
        return true
    }

    private class Strike(val strike: Map<Int, Int>, val because: Set<Int>, val line: Int, val mask: Int, val cage: Int = -1)

    /** Two or three squares of a line that share two or three numbers between them keep those numbers to themselves. */
    private fun subsets(b: Board, c: IntArray): Strike? {
        for ((u, line) in b.g.lines.withIndex()) for (k in 2..3) {
            val open = line.filter { c[it].countOneBits() in 2..k }; if (open.size < k) continue
            for (set in choose(open, k)) {
                val mask = set.fold(0) { m, i -> m or c[i] }; if (mask.countOneBits() != k) continue
                val s = line.filter { it !in set && c[it] and mask != 0 }.associateWith { c[it] and mask }
                if (s.isNotEmpty()) { for ((i, m) in s) c[i] = c[i] and m.inv(); return Strike(s, set.toSet(), u, mask) }
            }
        }
        return null
    }

    /** When every way to fill a cage puts a number in the same line, no other square of that line can have it. */
    private fun cageLine(b: Board, c: IntArray, alive: Array<List<IntArray>>): Strike? {
        for (k in alive.indices) {
            val cs = b.members[k]; if (cs.size < 2) continue
            for ((u, line) in b.g.lines.withIndex()) {
                if (cs.none { it in line }) continue
                for (d in 1..b.n) {
                    if (!alive[k].all { t -> t.indices.any { j -> t[j] == d && cs[j] in line } }) continue
                    val bit = 1 shl (d - 1); val s = line.filter { it !in cs && c[it] and bit != 0 }.associateWith { bit }
                    if (s.isNotEmpty()) { for (i in s.keys) c[i] = c[i] and bit.inv(); return Strike(s, cs.toSet(), u, bit, k) }
                }
            }
        }
        return null
    }

    /** A square with two numbers left: if one of them leads to a dead end, it is the other. Gives the square and the number that is out. */
    private fun trial(b: Board, c: IntArray, alive: Array<List<IntArray>>): Pair<Int, Int>? {
        for (i in c.indices) {
            if (c[i].countOneBits() != 2) continue
            for (d in bitsOf(c[i])) {
                val t = c.copyOf(); t[i] = 1 shl d
                if (!basic(b, t, alive.copyOf())) { c[i] = c[i] and (1 shl d).inv(); return i to d + 1 }
            }
        }
        return null
    }

    private fun <T> choose(from: List<T>, k: Int): List<List<T>> = if (k == 0) listOf(emptyList()) else from.indices.flatMap { i -> choose(from.drop(i + 1), k - 1).map { listOf(from[i]) + it } }

    /** For tests: how many answers the cages allow (at most 2), counted the slow and certain way. */
    fun answers(s: MathCagesState): Int { val b = board(s); return countAnswers(IntArray(s.n * s.n) { b.all }, 2) { d -> basic(b, d, b.tuples.copyOf()) } }
    /** For tests: the cleverest step the solver needs for this board. */
    fun hardest(s: MathCagesState): Int = solve(board(s), TRIAL).hardest

    // ==================== PLAYING ====================

    fun value(cell: Int) = cell and 15
    fun notes(cell: Int) = cell shr 4
    fun left(s: MathCagesState, v: Int) = s.n - s.cells.count { value(it) == v }
    fun filled(s: MathCagesState) = s.cells.count { value(it) != 0 }
    fun full(s: MathCagesState) = s.cells.all { value(it) != 0 }
    fun won(s: MathCagesState) = s.cells.indices.all { value(s.cells[it]) == s.answer[it] }
    fun wrong(s: MathCagesState, i: Int) = value(s.cells[i]).let { it != 0 && it != s.answer[i] }
    fun stars(s: MathCagesState) = when { s.hints + s.slips <= 1 -> 3; s.hints + s.slips <= 5 -> 2; else -> 1 }
    fun score(s: MathCagesState) = (s.n * s.n * 6 + s.grade * 60 + 40 - (s.hints + s.slips) * 10).coerceAtLeast(50)

    /** Squares whose number is twice in their row or column. */
    fun clashes(s: MathCagesState): Set<Int> { val g = Grid.of(s.n); return s.cells.indices.filter { i -> val v = value(s.cells[i]); v != 0 && g.peers[i].any { value(s.cells[it]) == v } }.toSet() }
    /** 1 when a cage is full and makes its target, -1 when full and it doesn't, 0 while it has room. */
    fun cageDone(s: MathCagesState, k: Int): Int {
        val v = members(s, k).map { value(s.cells[it]) }; if (v.any { it == 0 }) return 0
        val ok = when (s.ops[k]) { ONE -> v[0] == s.targets[k]; ADD -> v.sum() == s.targets[k]; MUL -> v.fold(1) { a, b -> a * b } == s.targets[k]; SUB -> maxOf(v[0], v[1]) - minOf(v[0], v[1]) == s.targets[k]; else -> maxOf(v[0], v[1]) == s.targets[k] * minOf(v[0], v[1]) }
        return if (ok) 1 else -1
    }

    private fun MathCagesState.play(changes: Map<Int, Int>): MathCagesState = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }

    /** Writes [v] (or wipes it when it is already there). With [tidy] the same note goes from the row and column in the same step. */
    fun put(s: MathCagesState, i: Int, v: Int, tidy: Boolean): MathCagesState {
        if (value(s.cells[i]) == v) return s.play(mapOf(i to 0))
        val bit = 1 shl (v + 3); val changes = HashMap<Int, Int>(); changes[i] = v
        if (tidy) for (q in Grid.of(s.n).peers[i]) if (value(s.cells[q]) == 0 && s.cells[q] and bit != 0) changes[q] = s.cells[q] and bit.inv()
        return s.play(changes).let { if (v != s.answer[i]) it.copy(slips = it.slips + 1) else it }
    }
    fun note(s: MathCagesState, i: Int, v: Int): MathCagesState = if (value(s.cells[i]) != 0) s else s.play(mapOf(i to (s.cells[i] xor (1 shl (v + 3)))))
    fun wipe(s: MathCagesState, i: Int): MathCagesState = s.play(mapOf(i to 0))
    fun undo(s: MathCagesState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: MathCagesState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    /** What each free square may still hold from its row and column alone (and what hints ruled out), as bits. */
    private fun open(s: MathCagesState, b: Board, v: IntArray) = IntArray(s.n * s.n) { i -> if (v[i] != 0) 1 shl (v[i] - 1) else { var m = b.all; for (q in b.g.peers[i]) if (v[q] != 0) m = m and (1 shl (v[q] - 1)).inv(); m and s.ruled[i].inv() } }
    /** Every note that is still possible, in one step. */
    fun allNotes(s: MathCagesState): MathCagesState { val b = board(s); val v = IntArray(s.cells.size) { value(s.cells[it]) }; val c = open(s, b, v); return s.play(c.indices.filter { v[it] == 0 }.associateWith { c[it] shl 4 }) }

    private fun said(list: List<Int>) = if (list.size < 2) list.joinToString() else list.dropLast(1).joinToString(", ") + " and " + list.last()
    private fun lineName(n: Int, u: Int) = if (u < n) "row" else "column"

    /** The easiest next step and why it is right. Null only when the board is full and right. */
    fun hint(s: MathCagesState): LogicHint? {
        val n = s.n; val b = board(s); val g = b.g
        s.cells.indices.firstOrNull { wrong(s, it) }?.let { return LogicHint("The ${value(s.cells[it])} here is not right. Take it out and look again.", setOf(it), wrong = true) }
        val v = IntArray(n * n) { value(s.cells[it]) }; if (v.all { it != 0 }) return null
        val c = open(s, b, v)
        for (k in s.ops.indices) { val cs = b.members[k]; if (cs.size == 1 && v[cs[0]] == 0) return LogicHint("A cage of one square just holds its number, ${s.targets[k]}.", setOf(cs[0]), put = s.targets[k]) }
        for (k in s.ops.indices) { val cs = b.members[k]; val free = cs.filter { v[it] == 0 }; if (free.size == 1) return LogicHint("The rest of this cage is filled, so this square must be ${s.answer[free[0]]} to make ${label(s, k)}.", setOf(free[0]), cs.toSet() - free.toSet(), s.answer[free[0]]) }
        for ((u, line) in g.lines.withIndex()) { val free = line.filter { v[it] == 0 }; if (free.size == 1) return LogicHint("This is the last free square in its ${lineName(n, u)}. Only ${s.answer[free[0]]} is missing.", setOf(free[0]), line.toSet() - free.toSet(), s.answer[free[0]]) }
        for (i in c.indices) if (v[i] == 0 && c[i].countOneBits() == 1) { val d = c[i].countTrailingZeroBits() + 1; return LogicHint("Only $d fits here. Its row and column already hold all the others.", setOf(i), g.peers[i].filter { v[it] != 0 }.toSet(), d) }
        // Now the sums of the cages.
        val alive = Array(s.ops.size) { k -> val cs = b.members[k]; b.tuples[k].filter { t -> t.indices.all { j -> c[cs[j]] shr (t[j] - 1) and 1 != 0 } } }
        val cg = IntArray(n * n); for (k in alive.indices) { val cs = b.members[k]; for (j in cs.indices) { var m = 0; for (t in alive[k]) m = m or (1 shl (t[j] - 1)); cg[cs[j]] = m } }
        val both = IntArray(n * n) { if (v[it] != 0) c[it] else c[it] and cg[it] }
        for (i in c.indices) if (v[i] == 0 && both[i].countOneBits() == 1) {
            val d = both[i].countTrailingZeroBits() + 1; val k = s.cage[i]; val cs = b.members[k].toSet()
            return if (cg[i].countOneBits() == 1) LogicHint("To make ${label(s, k)} in this cage, this square can only be $d.", setOf(i), cs - i, d)
            else LogicHint("The ${label(s, k)} cage allows ${said(bitsOf(cg[i]).map { it + 1 })} here, and its row and column leave only $d.", setOf(i), cs - i + g.peers[i].filter { v[it] != 0 && (cg[i] shr (v[it] - 1)) and 1 != 0 }, d)
        }
        for ((u, line) in g.lines.withIndex()) for (d in 1..n) {
            if (line.any { v[it] == d }) continue
            val at = line.filter { v[it] == 0 && both[it] shr (d - 1) and 1 != 0 }
            if (at.size == 1) return LogicHint("In this ${lineName(n, u)}, $d can only go here. The other free squares can't take it.", setOf(at[0]), line.filter { v[it] == 0 && it != at[0] }.toSet(), d)
        }
        for (k in alive.indices) {
            val cs = b.members[k]; val strike = cs.filter { v[it] == 0 }.associateWith { c[it] and cg[it].inv() }.filterValues { it != 0 }
            if (strike.isNotEmpty()) { val gone = bitsOf(strike.values.fold(0) { a, m -> a or m }).map { it + 1 }; return LogicHint("No way to make ${label(s, k)} uses ${said(gone)} in ${if (strike.size == 1) "this square" else "these squares"}, so ${if (gone.size == 1) "it is" else "they are"} ruled out.", strike.keys, cs.toSet() - strike.keys, strike = strike) }
        }
        val work = both.copyOf()
        subsets(b, work)?.let { k -> val names = bitsOf(k.mask).map { it + 1 }; return LogicHint("These ${if (k.because.size == 2) "two" else "three"} squares share ${said(names)}, so no other square in the ${lineName(n, k.line)} can have them.", k.strike.keys, k.because, strike = k.strike) }
        cageLine(b, work, alive)?.let { k -> val d = k.mask.countTrailingZeroBits() + 1; return LogicHint("The ${label(s, k.cage)} cage must have a $d in this ${lineName(n, k.line)}, so no other square of the ${lineName(n, k.line)} can be $d.", k.strike.keys, k.because, strike = k.strike) }
        trial(b, work, alive)?.let { (i, out) -> val d = bitsOf(both[i]).map { it + 1 }.first { it != out }; return LogicHint("If this square were $out, a cage or line nearby would run out of numbers. So it must be $d.", setOf(i), g.peers[i].filter { v[it] == 0 }.toSet(), d) }
        val i = v.indices.first { v[it] == 0 }; return LogicHint("This one is hard to see. The answer here is ${s.answer[i]}.", setOf(i), put = s.answer[i])
    }

    /** Does what the hint says: writes the number, takes a mistake back, or rules notes out (and remembers that for later hints). */
    fun follow(s: MathCagesState, h: LogicHint, tidy: Boolean): MathCagesState = when {
        h.wrong -> s.play(h.at.associateWith { 0 })
        h.put != 0 -> put(s, h.at.first(), h.put, tidy)
        else -> s.copy(ruled = s.ruled.mapIndexed { i, m -> m or (h.strike[i] ?: 0) }).play(h.strike.filterKeys { value(s.cells[it]) == 0 && notes(s.cells[it]) != 0 }.mapValues { (i, m) -> s.cells[i] and (m shl 4).inv() })
    }
}
