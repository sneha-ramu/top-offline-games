package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** The size of a Sudoku: 9 with boxes of 3 by 3, or 6 with boxes two high and three wide. Knows every row, column and box. */
class SudokuSize(val n: Int, val boxHigh: Int, val boxWide: Int) {
    val count = n * n
    val all = (1 shl n) - 1
    private val across = n / boxWide
    fun box(i: Int) = i / n / boxHigh * across + i % n / boxWide
    /** Rows first, then columns, then boxes. */
    val units: Array<IntArray> = Array(3 * n) { u ->
        (0 until count).filter { i -> when (u / n) { 0 -> i / n == u; 1 -> i % n == u - n; else -> box(i) == u - 2 * n } }.toIntArray()
    }
    val unitsOf: Array<IntArray> = Array(count) { i -> intArrayOf(i / n, n + i % n, 2 * n + box(i)) }
    val peers: Array<IntArray> = Array(count) { i -> unitsOf[i].flatMap { units[it].toList() }.distinct().filter { it != i }.toIntArray() }
    /** Where a box and a line cross: the shared squares, the rest of the box, the rest of the line. */
    val crossings: List<Array<IntArray>> = (2 * n until 3 * n).flatMap { b -> (0 until 2 * n).mapNotNull { l ->
        val both = units[b].filter { it in units[l] }; if (both.isEmpty()) null else arrayOf(both.toIntArray(), units[b].filter { it !in both }.toIntArray(), units[l].filter { it !in both }.toIntArray())
    } }
    fun unitName(u: Int) = when (u / n) { 0 -> "row"; 1 -> "column"; else -> "box" }
}

/** [cells] hold a number in the low four bits and pencil notes above them. [ruled] are notes that hints have proved wrong. */
@Serializable
data class SudokuState(
    val level: Int, val grade: Int, val size: Int, val endless: Boolean,
    val given: List<Int>, val answer: List<Int>, val cells: List<Int>, val ruled: List<Int>,
    val log: GridLog = GridLog(), val slips: Int = 0, val hints: Int = 0,
    /** Endless: puzzles finished so far and their points. */
    val done: Int = 0, val points: Int = 0
)

class SudokuPuzzle(val given: IntArray, val answer: IntArray, val hardest: Int)

object Sudoku {
    val Nine = SudokuSize(9, 3, 3)
    val Six = SudokuSize(6, 2, 3)
    fun sizeOf(s: SudokuState) = if (s.size == 9) Nine else Six

    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    // The steps a person can make, from plain to clever. A grade says which steps a puzzle may ask for.
    private const val LAST = 0; private const val BOX = 1; private const val LINE = 2; private const val ONLY = 3
    private const val LOCKED = 4; private const val PAIR = 5; private const val HIDDEN_PAIR = 6; private const val TRIPLE = 7; private const val CROSS = 8; private const val WING = 9
    private val most = intArrayOf(BOX, LINE, ONLY, HIDDEN_PAIR, WING)
    private fun least(size: SudokuSize, grade: Int) = if (size.n == 9) intArrayOf(0, 0, 0, LOCKED, TRIPLE)[grade] else intArrayOf(0, 0, 0, ONLY)[grade]

    // ==================== MAKING ====================

    /** How hard level [level] is and how many numbers it starts with. Every fifth level is a rest. */
    fun plan(size: SudokuSize, level: Int): Pair<Int, Int> = if (size.n == 9) when {
        level <= 5 -> 0 to 52 - level * 2
        level <= 16 -> 1 to ramp(42, 34, (level - 6) / 10f)
        level <= 34 -> 2 to ramp(34, 28, (level - 17) / 17f)
        level % 5 == 0 -> 2 to 30
        level <= 60 -> 3 to ramp(31, 26, (level - 35) / 25f)
        level % 2 == 0 -> 3 to 25
        else -> 4 to 25
    } else when {
        level <= 5 -> 0 to 23 - level
        level <= 15 -> 1 to ramp(18, 14, (level - 6) / 9f)
        level <= 30 -> 2 to ramp(14, 10, (level - 16) / 14f)
        level % 5 == 0 -> 1 to 14
        else -> 3 to ramp(12, 8, (level - 31) / 30f)
    }
    fun cluesFor(size: SudokuSize, grade: Int) = if (size.n == 9) intArrayOf(44, 36, 30, 26, 24)[grade] else intArrayOf(19, 15, 11, 9, 8)[grade]

    fun new(size: SudokuSize, level: Int, seed: Int, endless: Boolean = false, grade: Int? = null, done: Int = 0, points: Int = 0): SudokuState {
        val (g, clues) = if (endless) (grade ?: 1).let { it to cluesFor(size, it) } else plan(size, level)
        val p = make(size, seed, g, clues)
        return SudokuState(level, g, size.n, endless, p.given.toList(), p.answer.toList(), p.given.toList(), List(size.count) { 0 }, done = done, points = points)
    }

    /**
     * Takes numbers away from a full grid for as long as the step-by-step solver still finishes with the steps of this grade.
     * Those steps are always certain, so a puzzle it can finish has exactly one answer.
     */
    fun make(size: SudokuSize, seed: Int, grade: Int, clues: Int): SudokuPuzzle {
        val rng = Random(seed); var best: SudokuPuzzle? = null; val least = least(size, grade)
        for (turn in 0 until if (least > 0) 24 else 1) {
            val full = fill(size, rng); val given = full.copyOf(); var left = size.count; var hardest = 0
            val order = (0 until size.count).shuffled(rng)
            for (i in order) {
                if (left <= clues && (least == 0 || hardest >= least)) break
                val j = size.count - 1 - i; if (given[i] == 0 && given[j] == 0) continue
                val a = given[i]; val b = given[j]; given[i] = 0; given[j] = 0
                val h = solve(size, given, most[grade])
                if (h < 0) { given[i] = a; given[j] = b } else { left = given.count { it != 0 }; hardest = h }
            }
            val p = SudokuPuzzle(given, full, hardest)
            if (best == null || hardest > best.hardest) best = p
            if (hardest >= least) return p
        }
        return best!!
    }

    private fun fill(size: SudokuSize, rng: Random): IntArray {
        val out = IntArray(size.count)
        countAnswers(IntArray(size.count) { size.all }, 1, rng, { d -> for (i in d.indices) out[i] = d[i].countTrailingZeroBits() + 1 }) { d -> narrow(size, d) }
        return out
    }
    private fun narrow(size: SudokuSize, d: IntArray): Boolean {
        do {
            var changed = false
            for (i in d.indices) if (d[i].countOneBits() == 1) for (p in size.peers[i]) if (d[p] and d[i] != 0) { d[p] = d[p] and d[i].inv(); if (d[p] == 0) return false; if (d[p].countOneBits() == 1) changed = true }
        } while (changed)
        return true
    }
    /** For tests: how many answers these numbers allow, counted the slow and certain way. */
    fun answers(size: SudokuSize, given: List<Int>): Int = countAnswers(IntArray(size.count) { if (given[it] == 0) size.all else 1 shl (given[it] - 1) }, 2) { narrow(size, it) }

    // ==================== SOLVING LIKE A PERSON ====================

    /** What may still go into each empty cell, as bits; 0 for filled ones. */
    private fun options(size: SudokuSize, v: IntArray, ruled: List<Int>? = null) = IntArray(size.count) { i -> if (v[i] != 0) 0 else { var m = size.all; for (p in size.peers[i]) if (v[p] != 0) m = m and (1 shl (v[p] - 1)).inv(); if (ruled != null) m and ruled[i].inv() else m } }

    /** Finishes the grid with steps up to [upTo]; gives the cleverest step it needed, or -1 when that is not enough. */
    fun solve(size: SudokuSize, given: IntArray, upTo: Int): Int {
        val v = given.copyOf(); val c = options(size, v); var left = v.count { it == 0 }; var hardest = 0
        fun put(i: Int, bit: Int) { v[i] = bit.countTrailingZeroBits() + 1; c[i] = 0; left--; for (p in size.peers[i]) c[p] = c[p] and bit.inv() }
        while (left > 0) {
            var moved = false
            for (u in size.units.lastIndex downTo if (upTo >= LINE) 0 else size.n * 2) {
                var once = 0; var more = 0
                for (i in size.units[u]) { more = more or (once and c[i]); once = once or c[i] }
                val one = once and more.inv()
                if (one != 0) { val bit = one and -one; val i = size.units[u].first { c[it] and bit != 0 }; put(i, bit); moved = true; hardest = maxOf(hardest, if (u < size.n * 2) LINE else BOX) }
            }
            if (moved) continue
            if (upTo >= ONLY) for (i in v.indices) if (v[i] == 0 && c[i].countOneBits() == 1) { put(i, c[i]); moved = true; hardest = maxOf(hardest, ONLY) }
            if (moved) continue
            if (upTo >= LOCKED) for (x in size.crossings) {
                var a = 0; var b = 0; var l = 0; for (i in x[0]) a = a or c[i]; for (i in x[1]) b = b or c[i]; for (i in x[2]) l = l or c[i]
                val fromLine = a and b.inv() and l; val fromBox = a and l.inv() and b
                if (fromLine != 0) { for (i in x[2]) c[i] = c[i] and fromLine.inv(); moved = true }
                if (fromBox != 0) { for (i in x[1]) c[i] = c[i] and fromBox.inv(); moved = true }
            }
            if (moved) { hardest = maxOf(hardest, LOCKED); continue }
            for (skill in PAIR..upTo) { val s = clever(size, c, skill); if (s != null) { for ((i, m) in s.strike) c[i] = c[i] and m.inv(); hardest = maxOf(hardest, skill); moved = true; break } }
            if (!moved) return -1
        }
        return hardest
    }

    private class Strike(val strike: Map<Int, Int>, val because: Set<Int>, val unit: Int, val other: Int, val mask: Int)

    /** One clever step of kind [skill] that rules something out, or null. */
    private fun clever(size: SudokuSize, c: IntArray, skill: Int): Strike? {
        val n = size.n; val units = size.units
        fun strike(cells: Iterable<Int>, mask: Int) = cells.filter { c[it] and mask != 0 }.associateWith { c[it] and mask }
        when (skill) {
            LOCKED -> for (u in units.indices) for (d in 0 until n) {
                val bit = 1 shl d; val at = units[u].filter { c[it] and bit != 0 }; if (at.size !in 2..maxOf(size.boxHigh, size.boxWide)) continue
                for (o in if (u >= 2 * n) listOf(size.unitsOf[at[0]][0], size.unitsOf[at[0]][1]) else listOf(size.unitsOf[at[0]][2])) if (at.all { it in units[o] }) {
                    val s = strike(units[o].filter { it !in at }, bit); if (s.isNotEmpty()) return Strike(s, at.toSet(), u, o, bit)
                }
            }
            PAIR, TRIPLE -> { val k = if (skill == PAIR) 2 else 3
                for (u in units.indices) { val open = units[u].filter { c[it] != 0 && c[it].countOneBits() <= k }; if (open.size < k) continue
                    for (set in choose(open, k)) { val mask = set.fold(0) { m, i -> m or c[i] }; if (mask.countOneBits() != k) continue
                        val s = strike(units[u].filter { it !in set }, mask); if (s.isNotEmpty()) return Strike(s, set.toSet(), u, -1, mask) } } }
            HIDDEN_PAIR -> for (u in units.indices) { val two = (0 until n).filter { d -> units[u].count { c[it] and (1 shl d) != 0 } == 2 }
                for (set in choose(two, 2)) { val mask = (1 shl set[0]) or (1 shl set[1]); val at = units[u].filter { c[it] and mask != 0 }; if (at.size != 2) continue
                    val s = at.filter { c[it] and mask.inv() != 0 }.associateWith { c[it] and mask.inv() }; if (s.isNotEmpty()) return Strike(s, at.toSet(), u, -1, mask) } }
            CROSS -> for (d in 0 until n) { val bit = 1 shl d
                for (side in 0..1) { val lines = (0 until n).map { u -> units[side * n + u].filter { c[it] and bit != 0 } }.filter { it.size == 2 }
                    for (two in choose(lines, 2)) { val a = two[0].map { size.unitsOf[it][1 - side] }; if (a != two[1].map { size.unitsOf[it][1 - side] }) continue
                        val at = (two[0] + two[1]).toSet(); val s = strike(a.flatMap { units[it].toList() }.filter { it !in at }, bit); if (s.isNotEmpty()) return Strike(s, at, two[0][0], -1, bit) } } }
            WING -> for (p in c.indices) if (c[p].countOneBits() == 2) { val wings = size.peers[p].filter { c[it].countOneBits() == 2 && (c[it] and c[p]).countOneBits() == 1 }
                for ((a, b) in choose(wings, 2)) { val z = c[a] and c[b] and c[p].inv(); if (z.countOneBits() != 1 || (c[a] or c[b] or c[p]).countOneBits() != 3 || c[a] == c[b]) continue
                    val s = strike(size.peers[a].filter { it != p && it != b && it in size.peers[b] }, z); if (s.isNotEmpty()) return Strike(s, setOf(p, a, b), -1, -1, z) } }
        }
        return null
    }
    private fun <T> choose(from: List<T>, k: Int): List<List<T>> = if (k == 0) listOf(emptyList()) else from.indices.flatMap { i -> choose(from.drop(i + 1), k - 1).map { listOf(from[i]) + it } }

    // ==================== PLAYING ====================

    fun value(cell: Int) = cell and 15
    fun notes(cell: Int) = cell shr 4
    fun fixed(s: SudokuState, i: Int) = s.given[i] != 0
    fun left(s: SudokuState, v: Int) = s.size - s.cells.count { value(it) == v }
    fun filled(s: SudokuState) = s.cells.count { value(it) != 0 }
    fun full(s: SudokuState) = s.cells.all { value(it) != 0 }
    fun won(s: SudokuState) = s.cells.indices.all { value(s.cells[it]) == s.answer[it] }
    fun wrong(s: SudokuState, i: Int) = value(s.cells[i]).let { it != 0 && it != s.answer[i] }
    fun stars(s: SudokuState) = when { s.hints + s.slips <= 1 -> 3; s.hints + s.slips <= 5 -> 2; else -> 1 }
    fun score(s: SudokuState) = ((s.grade + 1) * (if (s.size == 9) 200 else 100) - (s.hints + s.slips) * 10).coerceAtLeast(50)

    private fun SudokuState.play(changes: Map<Int, Int>): SudokuState = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }

    /** Writes [v] (or wipes it when it is already there). With [tidy] the same note goes from the row, column and box, in the same step. */
    fun put(s: SudokuState, i: Int, v: Int, tidy: Boolean): SudokuState {
        if (fixed(s, i)) return s
        if (value(s.cells[i]) == v) return s.play(mapOf(i to 0))
        val bit = 1 shl (v + 3); val changes = HashMap<Int, Int>(); changes[i] = v
        if (tidy) for (p in sizeOf(s).peers[i]) if (value(s.cells[p]) == 0 && s.cells[p] and bit != 0) changes[p] = s.cells[p] and bit.inv()
        return s.play(changes).let { if (v != s.answer[i]) it.copy(slips = it.slips + 1) else it }
    }
    fun note(s: SudokuState, i: Int, v: Int): SudokuState = if (fixed(s, i) || value(s.cells[i]) != 0) s else s.play(mapOf(i to (s.cells[i] xor (1 shl (v + 3)))))
    fun wipe(s: SudokuState, i: Int): SudokuState = if (fixed(s, i)) s else s.play(mapOf(i to 0))
    fun undo(s: SudokuState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: SudokuState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    /** Every note that is still possible, in one step. */
    fun allNotes(s: SudokuState): SudokuState { val c = options(sizeOf(s), IntArray(s.cells.size) { value(s.cells[it]) }, s.ruled); return s.play(c.indices.filter { value(s.cells[it]) == 0 }.associateWith { c[it] shl 4 }) }
    /** Cells that break a rule against each other right now. */
    fun clashes(s: SudokuState): Set<Int> = buildSet { for (i in s.cells.indices) { val v = value(s.cells[i]); if (v != 0 && sizeOf(s).peers[i].any { value(s.cells[it]) == v }) add(i) } }

    /** The easiest next step and why it is right. Null only when the grid is full and right. [name] says a number in words or pictures. */
    fun hint(s: SudokuState, name: (Int) -> String = { "$it" }): LogicHint? {
        val size = sizeOf(s); val n = size.n
        s.cells.indices.firstOrNull { wrong(s, it) }?.let { return LogicHint("The ${name(value(s.cells[it])).removePrefix("the ")} here is not right. Take it out and look again.", setOf(it), wrong = true) }
        val v = IntArray(size.count) { value(s.cells[it]) }; val c = options(size, v, s.ruled)
        if (v.all { it != 0 }) return null
        for (u in size.units.indices) { val open = size.units[u].filter { v[it] == 0 }; if (open.size == 1) return LogicHint("This is the last free square in its ${size.unitName(u)}. Only ${name(s.answer[open[0]])} is missing.", open.toSet(), size.units[u].toSet() - open.toSet(), s.answer[open[0]]) }
        for (u in size.units.lastIndex downTo 0) for (d in 0 until n) { val at = size.units[u].filter { c[it] and (1 shl d) != 0 }
            if (at.size == 1) { val blocked = size.units[u].filter { v[it] == 0 && it != at[0] }; val proof = blocked.flatMap { b -> size.peers[b].filter { v[it] == d + 1 } }.toSet()
                return LogicHint("In this ${size.unitName(u)}, ${name(d + 1)} can only go here. The other free squares are blocked.", at.toSet(), proof, d + 1) } }
        for (i in v.indices) if (v[i] == 0 && c[i].countOneBits() == 1) { val d = c[i].countTrailingZeroBits() + 1; return LogicHint("Only ${name(d)} fits here. Its row, column and box rule out all the others.", setOf(i), size.peers[i].filter { v[it] != 0 }.distinctBy { v[it] }.toSet(), d) }
        for (skill in LOCKED..WING) { val k = clever(size, c, skill) ?: continue; val names = bitsOf(k.mask).map { name(it + 1) }; val list = names.dropLast(1).joinToString(", ") + (if (names.size > 1) " and " else "") + names.last()
            val words = when (skill) {
                LOCKED -> "In this ${size.unitName(k.unit)}, $list must be in one of these squares, so it can't be elsewhere in the ${size.unitName(k.other)}."
                PAIR, TRIPLE -> "These ${if (skill == PAIR) "two" else "three"} squares share $list, so no other square in the ${size.unitName(k.unit)} can have them."
                HIDDEN_PAIR -> "In this ${size.unitName(k.unit)}, $list fit only in these two squares, so nothing else can go there."
                CROSS -> "$list must be at two corners of this square shape, so it can't be elsewhere along those lines."
                else -> "Whatever goes in the middle square, one of the other two is $list, so it can't be where both reach."
            }
            return LogicHint(words, k.strike.keys, k.because, strike = k.strike)
        }
        // Only reached if a saved game came from somewhere else: give one number away.
        val i = v.indices.first { v[it] == 0 }; return LogicHint("This one is hard to see. The answer here is ${name(s.answer[i])}.", setOf(i), put = s.answer[i])
    }

    /** Does what the hint says: writes the number, takes a mistake back, or rules notes out (and remembers that for later hints). */
    fun follow(s: SudokuState, h: LogicHint, tidy: Boolean): SudokuState = when {
        h.wrong -> s.play(h.at.associateWith { 0 })
        h.put != 0 -> put(s.copy(), h.at.first(), h.put, tidy)
        else -> s.copy(ruled = s.ruled.mapIndexed { i, m -> m or (h.strike[i] ?: 0) }).play(h.strike.filterKeys { value(s.cells[it]) == 0 && notes(s.cells[it]) != 0 }.mapValues { (i, m) -> s.cells[i] and (m shl 4).inv() })
    }
}
