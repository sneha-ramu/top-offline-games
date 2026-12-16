package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * A Latin square of [n] by [n] being solved: each row and column holds 1 to n once. Greater Than and Skyline both play on one.
 * [cells] hold a number in the low four bits and notes above them (bit 4 is the note 1). [ruled] are notes hints proved wrong.
 */
@Serializable
data class LatinGrid(
    val n: Int, val given: List<Int>, val answer: List<Int>, val cells: List<Int> = given, val ruled: List<Int> = List(n * n) { 0 },
    val log: GridLog = GridLog(), val slips: Int = 0, val hints: Int = 0
)

/** One step of plain reasoning: a number to [put] at [at], or notes to [strike]. [rank] says how hard it is to see. */
class LatinStep(val rank: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int = 0, val strike: Map<Int, Int> = emptyMap())

object Latin {
    private val linesBy = HashMap<Int, List<IntArray>>()
    /** Rows first, then columns. */
    fun lines(n: Int): List<IntArray> = linesBy.getOrPut(n) { (0 until n).map { r -> IntArray(n) { r * n + it } } + (0 until n).map { c -> IntArray(n) { it * n + c } } }
    fun lineName(n: Int, l: Int) = if (l < n) "row" else "column"
    fun peers(n: Int, i: Int) = (0 until n).map { i / n * n + it }.filter { it != i } + (0 until n).map { it * n + i % n }.filter { it != i }

    fun value(cell: Int) = cell and 15
    fun notes(cell: Int) = cell shr 4
    fun fixed(g: LatinGrid, i: Int) = g.given[i] != 0
    fun left(g: LatinGrid, v: Int) = g.n - g.cells.count { value(it) == v }
    fun filled(g: LatinGrid) = g.cells.count { value(it) != 0 }
    fun full(g: LatinGrid) = g.cells.all { value(it) != 0 }
    fun won(g: LatinGrid) = g.cells.indices.all { value(g.cells[it]) == g.answer[it] }
    fun wrong(g: LatinGrid, i: Int) = value(g.cells[i]).let { it != 0 && it != g.answer[i] }
    fun stars(g: LatinGrid) = when { g.hints + g.slips <= 1 -> 3; g.hints + g.slips <= 5 -> 2; else -> 1 }

    private fun LatinGrid.play(changes: Map<Int, Int>): LatinGrid = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }
    /** Writes [v], or wipes it when it is already there. With [tidy] the same note goes from the row and column too. */
    fun put(g: LatinGrid, i: Int, v: Int, tidy: Boolean): LatinGrid {
        if (fixed(g, i)) return g
        if (value(g.cells[i]) == v) return g.play(mapOf(i to 0))
        val bit = 1 shl (v + 3); val ch = HashMap<Int, Int>(); ch[i] = v
        if (tidy) for (p in peers(g.n, i)) if (value(g.cells[p]) == 0 && g.cells[p] and bit != 0) ch[p] = g.cells[p] and bit.inv()
        return g.play(ch).let { if (v != g.answer[i]) it.copy(slips = it.slips + 1) else it }
    }
    fun note(g: LatinGrid, i: Int, v: Int) = if (fixed(g, i) || value(g.cells[i]) != 0) g else g.play(mapOf(i to (g.cells[i] xor (1 shl (v + 3)))))
    fun wipe(g: LatinGrid, i: Int) = if (fixed(g, i)) g else g.play(mapOf(i to 0))
    fun undo(g: LatinGrid) = g.log.undo(g.cells)?.let { (c, l) -> g.copy(cells = c, log = l) } ?: g
    fun redo(g: LatinGrid) = g.log.redo(g.cells)?.let { (c, l) -> g.copy(cells = c, log = l) } ?: g
    /** Writes every note in [masks] (bit 0 is the number 1) on the open squares, in one step. */
    fun writeNotes(g: LatinGrid, masks: IntArray) = g.play((0 until g.n * g.n).filter { value(g.cells[it]) == 0 }.associateWith { masks[it] shl 4 })
    /** Does what a hint says: takes a mistake back, writes the number, or rules notes out and remembers that. */
    fun follow(g: LatinGrid, h: LogicHint, tidy: Boolean): LatinGrid = when {
        h.wrong -> g.play(h.at.associateWith { 0 })
        h.put != 0 -> put(g, h.at.first(), h.put, tidy)
        else -> g.copy(ruled = g.ruled.mapIndexed { i, m -> m or (h.strike[i] ?: 0) }).play(h.strike.filterKeys { value(g.cells[it]) == 0 && notes(g.cells[it]) != 0 }.mapValues { (i, m) -> g.cells[i] and (m shl 4).inv() })
    }
    fun values(g: LatinGrid) = IntArray(g.n * g.n) { value(g.cells[it]) }
    /** What each open square can still be, from its row and column and [ruled]. */
    fun options(n: Int, v: IntArray, ruled: List<Int>? = null): IntArray { val all = (1 shl n) - 1
        return IntArray(n * n) { i -> if (v[i] != 0) 0 else { var m = all; for (p in peers(n, i)) if (v[p] != 0) m = m and (1 shl (v[p] - 1)).inv(); if (ruled != null) m and ruled[i].inv() else m } } }
    /** A first hint when a number is wrong; null when all is well so far. */
    fun mistake(g: LatinGrid): LogicHint? = g.cells.indices.firstOrNull { wrong(g, it) }?.let { LogicHint("The ${value(g.cells[it])} here is not right. Take it out and look again.", setOf(it), wrong = true) }

    /** A random full square. */
    fun fill(n: Int, rng: Random): IntArray {
        val out = IntArray(n * n); val all = (1 shl n) - 1
        countAnswers(IntArray(n * n) { all }, 1, rng, { d -> for (i in d.indices) out[i] = d[i].countTrailingZeroBits() + 1 }) { d -> narrow(n, d) }
        return out
    }
    fun narrow(n: Int, d: IntArray): Boolean {
        do { var changed = false
            for (i in d.indices) if (d[i].countOneBits() == 1) for (p in peers(n, i)) if (d[p] and d[i] != 0) { d[p] = d[p] and d[i].inv(); if (d[p] == 0) return false; if (d[p].countOneBits() == 1) changed = true }
        } while (changed)
        return true
    }

    private fun list(m: Int): String { val d = bitsOf(m).map { "${it + 1}" }; return if (d.size <= 1) d.joinToString() else d.dropLast(1).joinToString(", ") + " and " + d.last() }

    /** The plain singles: the last square of a line, the only place for a number, the only number for a square. Rank 0. */
    fun singles(n: Int, v: IntArray, c: IntArray): LatinStep? {
        val lines = lines(n)
        for ((l, line) in lines.withIndex()) { val open = line.filter { v[it] == 0 }; if (open.size != 1) continue
            val d = (1..n).first { x -> line.none { v[it] == x } }; return LatinStep(0, "This is the last free square in its ${lineName(n, l)}. Only $d is missing.", open.toSet(), line.toSet() - open[0], d) }
        for ((l, line) in lines.withIndex()) for (b in 0 until n) { if (line.any { v[it] == b + 1 }) continue; val at = line.filter { c[it] and (1 shl b) != 0 }; if (at.size != 1) continue
            return LatinStep(0, "In this ${lineName(n, l)}, ${b + 1} can only go here.", at.toSet(), line.filter { v[it] == 0 && it != at[0] }.toSet(), b + 1) }
        for (i in v.indices) if (v[i] == 0 && c[i].countOneBits() == 1) { val d = c[i].countTrailingZeroBits() + 1
            return LatinStep(0, "Only $d is left for this square: every other number is ruled out.", setOf(i), peers(n, i).filter { v[it] != 0 }.toSet(), d) }
        return null
    }
    /** Two squares of a line that can only hold the same two numbers, or two numbers that fit only in the same two squares. */
    fun pairs(n: Int, v: IntArray, c: IntArray, rank: Int, hidden: Boolean): LatinStep? {
        for ((l, line) in lines(n).withIndex()) {
            if (!hidden) { val two = line.filter { v[it] == 0 && c[it].countOneBits() == 2 }
                for (x in two.indices) for (y in x + 1 until two.size) { val m = c[two[x]]; if (c[two[y]] != m) continue
                    val s = line.filter { it != two[x] && it != two[y] && c[it] and m != 0 }.associateWith { c[it] and m }
                    if (s.isNotEmpty()) return LatinStep(rank, "These two squares can only be ${list(m)}, so no other square in the ${lineName(n, l)} can have them.", s.keys, setOf(two[x], two[y]), strike = s) } }
            else { val nums = (0 until n).filter { b -> line.count { c[it] and (1 shl b) != 0 } == 2 }
                for (x in nums.indices) for (y in x + 1 until nums.size) { val m = (1 shl nums[x]) or (1 shl nums[y]); val at = line.filter { c[it] and m != 0 }; if (at.size != 2) continue
                    val s = at.filter { c[it] and m.inv() != 0 }.associateWith { c[it] and m.inv() }
                    if (s.isNotEmpty()) return LatinStep(rank, "In this ${lineName(n, l)}, ${list(m)} fit only in these two squares, so nothing else can go there.", s.keys, at.toSet(), strike = s) } }
        }
        return null
    }

    /** Solves with [step] alone. Returns the hardest rank used, or -1 if it got stuck; [v] holds what was found. */
    fun solve(n: Int, v: IntArray, step: (IntArray, IntArray) -> LatinStep?): Int {
        val c = options(n, v); var hardest = 0
        while (v.any { it == 0 }) {
            val st = step(v, c) ?: return -1
            hardest = maxOf(hardest, st.rank)
            if (st.put != 0) { val i = st.at.first(); if (c[i] and (1 shl (st.put - 1)) == 0) return -1; v[i] = st.put; c[i] = 0; for (p in peers(n, i)) c[p] = c[p] and (1 shl (st.put - 1)).inv() }
            else for ((i, m) in st.strike) c[i] = c[i] and m.inv()
            if ((v.indices).any { v[it] == 0 && c[it] == 0 }) return -1
        }
        return hardest
    }
    fun toHint(st: LatinStep) = LogicHint(st.words, st.at, st.because, st.put, st.strike)
}
