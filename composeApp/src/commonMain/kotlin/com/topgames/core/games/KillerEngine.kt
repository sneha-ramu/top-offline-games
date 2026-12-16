package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Killer Sudoku: a 9 by 9 Sudoku whose squares are grouped in cages. The numbers in a cage add up to its sum and never repeat.
 * [cages] gives each square's cage, [sums] each cage's sum. Writing, notes, undo and following hints are the Sudoku engine's own, on [base].
 */
@Serializable
data class KillerState(
    val level: Int, val grade: Int, val endless: Boolean, val cages: List<Int>, val sums: List<Int>, val base: SudokuState,
    val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

/** One step of plain reasoning: a number to write in [put] at [at], or notes to [strike]. [rank] says how hard it is to see. */
class KillerStep(val rank: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int = 0, val strike: Map<Int, Int> = emptyMap())

object Killer {
    val Size = Sudoku.Nine
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard")
    /** How hard each kind of step is, and the names shown when a level is finished. */
    val Skills = listOf("Singles", "Cage sums", "The rule of 45", "Locked numbers", "Pairs")

    // ==================== CAGES ====================

    private val combosBy: Array<Array<List<Int>>> = Array(10) { k -> Array(46) { sum -> (0 until 512).filter { it.countOneBits() == k && digitsSum(it) == sum } } }
    private fun digitsSum(m: Int) = bitsOf(m).sumOf { it + 1 }
    /** Every set of [size] different numbers 1 to 9 that add up to [sum], as bit masks (bit 0 is the number 1). */
    fun combos(size: Int, sum: Int): List<Int> = if (size in 1..9 && sum in 0..45) combosBy[size][sum] else emptyList()
    fun digits(mask: Int) = bitsOf(mask).joinToString(" ") { "${it + 1}" }

    fun cageCells(cages: List<Int>): List<List<Int>> { val n = (cages.maxOrNull() ?: -1) + 1; val out = List(n) { ArrayList<Int>() }; for (i in cages.indices) out[cages[i]] += i; return out }
    /** The square that shows a cage's sum: its top left one. */
    fun labelCell(cells: List<Int>) = cells.minWith(compareBy({ it / 9 }, { it % 9 }))

    /** Cages whose numbers already break the rules: a number twice, more than the sum, or full with the wrong sum. */
    fun cageTrouble(s: KillerState): Set<Int> = buildSet {
        for ((k, cells) in cageCells(s.cages).withIndex()) {
            val v = cells.map { Sudoku.value(s.base.cells[it]) }.filter { it != 0 }; val total = v.sum()
            if (v.size != v.toSet().size || total > s.sums[k] || (v.size == cells.size && total != s.sums[k]) || (v.size == cells.size - 1 && s.sums[k] - total !in 1..9)) add(k)
        }
    }

    /** The ways a cage can still be filled, with whether each still fits the numbers already in it and around it. */
    fun helper(s: KillerState, cage: Int): List<Pair<Int, Boolean>> {
        val cells = cageCells(s.cages)[cage]; val have = cells.fold(0) { m, i -> Sudoku.value(s.base.cells[i]).let { if (it == 0) m else m or (1 shl (it - 1)) } }
        val v = IntArray(81) { Sudoku.value(s.base.cells[it]) }; val c = candidates(v, s.base.ruled)
        return combos(cells.size, s.sums[cage]).map { m -> m to (m and have == have && fits(cells, v, c, m)) }
    }

    // ==================== REASONING ====================

    private fun candidates(v: IntArray, ruled: List<Int>? = null) = IntArray(81) { i -> if (v[i] != 0) 0 else { var m = 511; for (p in Size.peers[i]) if (v[p] != 0) m = m and (1 shl (v[p] - 1)).inv(); if (ruled != null) m and ruled[i].inv() else m } }

    /** Can [cells] be filled with exactly the numbers in [m], each where it is still possible? */
    private fun fits(cells: List<Int>, v: IntArray, c: IntArray, m: Int): Boolean {
        var need = m; val open = ArrayList<Int>()
        for (i in cells) { if (v[i] != 0) { val b = 1 shl (v[i] - 1); if (need and b == 0) return false; need = need and b.inv() } else open += i }
        if (need.countOneBits() != open.size) return false
        fun go(k: Int, left: Int): Boolean { if (k == open.size) return true; var opts = c[open[k]] and left; while (opts != 0) { val b = opts and -opts; if (go(k + 1, left and b.inv())) return true; opts = opts and b.inv() }; return false }
        return go(0, need)
    }
    /** For each open square of a cage, the numbers that some way of filling the cage still allows there; and the ways themselves. */
    private fun allowed(cells: List<Int>, sum: Int, v: IntArray, c: IntArray): Pair<Map<Int, Int>, List<Int>> {
        val ways = combos(cells.size, sum).filter { fits(cells, v, c, it) }; val open = cells.filter { v[it] == 0 }; val out = HashMap<Int, Int>()
        for (i in open) out[i] = 0
        for (m in ways) { val left = m and cells.fold(0) { a, i -> if (v[i] != 0) a or (1 shl (v[i] - 1)) else a }.inv(); for (i in open) out[i] = out[i]!! or (c[i] and left) }
        return out to ways
    }

    private fun list(m: Int): String { val d = bitsOf(m).map { "${it + 1}" }; return if (d.size <= 1) d.joinToString() else d.dropLast(1).joinToString(", ") + " and " + d.last() }
    private fun squares(n: Int) = if (n == 1) "one square" else "$n squares"

    /**
     * The easiest step from here, or null when nothing plain is left (or the grid is full). [upTo] is the hardest rank allowed.
     * Ranks: 0 last squares and singles, 1 cage sums, 2 the rule of 45, 3 locked numbers, 4 pairs.
     */
    fun step(cagesOf: List<List<Int>>, sums: List<Int>, v: IntArray, c: IntArray, upTo: Int = 4): KillerStep? {
        val units = Size.units
        // The last open square of a cage.
        for ((k, cells) in cagesOf.withIndex()) { val open = cells.filter { v[it] == 0 }; if (open.size != 1) continue
            val d = sums[k] - cells.sumOf { v[it] }; if (d !in 1..9 || c[open[0]] and (1 shl (d - 1)) == 0) continue
            val words = if (cells.size == 1) "A cage of one square holds its own sum: this must be $d." else "This is the last open square of a cage that adds up to ${sums[k]}. The others make ${sums[k] - d}, so this is $d."
            return KillerStep(0, words, setOf(open[0]), cells.toSet() - open[0], d) }
        for (u in units.indices) { val open = units[u].filter { v[it] == 0 }; if (open.size != 1) continue
            val d = (1..9).first { x -> units[u].none { v[it] == x } }; return KillerStep(0, "This is the last free square in its ${Size.unitName(u)}. Only $d is missing.", open.toSet(), units[u].toSet() - open[0], d) }
        for (u in units.indices.reversed()) for (b in 0 until 9) { val at = units[u].filter { c[it] and (1 shl b) != 0 }; if (at.size != 1 || units[u].any { v[it] == b + 1 }) continue
            return KillerStep(0, "In this ${Size.unitName(u)}, ${b + 1} can only go here.", at.toSet(), units[u].filter { v[it] == 0 && it != at[0] }.toSet(), b + 1) }
        for (i in 0 until 81) if (v[i] == 0 && c[i].countOneBits() == 1) { val d = c[i].countTrailingZeroBits() + 1
            return KillerStep(0, "Only $d is left for this square: every other number is ruled out.", setOf(i), Size.peers[i].filter { v[it] != 0 }.toSet(), d) }
        if (upTo < 1) return null
        // What the cage sums allow.
        for ((k, cells) in cagesOf.withIndex()) { if (cells.all { v[it] != 0 }) continue
            val (ok, ways) = allowed(cells, sums[k], v, c); val strike = ok.filter { (i, m) -> c[i] and m.inv() != 0 }.mapValues { (i, m) -> c[i] and m.inv() }
            if (strike.isEmpty()) continue
            val n = cells.size; val head = "A cage of ${squares(n)} adding up to ${sums[k]}"
            val words = when {
                ways.size == 1 -> "$head can only hold ${list(ways[0])}."
                ways.size <= 3 -> "$head can only be ${ways.joinToString(" or ") { digits(it) }}. That rules some notes out."
                else -> "$head can't use ${list(strike.values.fold(0) { a, m -> a or m })} in these squares."
            }
            return KillerStep(1, words, strike.keys, cells.toSet(), strike = strike) }
        if (upTo < 2) return null
        // The rule of 45: a row, column or box holds 1 to 9, which add up to 45.
        for (u in units.indices) {
            val inU = units[u].toSet(); val inside = cagesOf.indices.filter { k -> cagesOf[k].all { it in inU } }
            val covered = inside.flatMap { cagesOf[it] }.toSet(); val rest = units[u].filter { it !in covered }
            val openRest = rest.filter { v[it] == 0 }
            if (openRest.size == 1 && inside.isNotEmpty()) { val d = 45 - inside.sumOf { sums[it] } - rest.sumOf { v[it] }; val i = openRest[0]
                if (d in 1..9 && c[i] and (1 shl (d - 1)) != 0) return KillerStep(2, "The cages wholly inside this ${Size.unitName(u)} add up to ${inside.sumOf { sums[it] }}${if (rest.size > 1) " and the other squares left over make ${rest.sumOf { v[it] }}" else ""}. A ${Size.unitName(u)} adds up to 45, so this square is $d.", setOf(i), covered, d) }
            val touching = cagesOf.indices.filter { k -> cagesOf[k].any { it in inU } }; val out = touching.flatMap { cagesOf[it] }.filter { it !in inU }
            val openOut = out.filter { v[it] == 0 }
            if (openOut.size == 1 && out.size <= 3) { val d = touching.sumOf { sums[it] } - 45 - out.sumOf { v[it] }; val i = openOut[0]
                if (d in 1..9 && c[i] and (1 shl (d - 1)) != 0) return KillerStep(2, "These cages cover the whole ${Size.unitName(u)} and stick out of it. Together they add up to ${touching.sumOf { sums[it] }}, and the ${Size.unitName(u)} is 45, so the square sticking out is $d.", setOf(i), units[u].toSet(), d) }
        }
        if (upTo < 3) return null
        // Locked numbers: where a box meets a row or column.
        for ((both, restBox, restLine) in Size.crossings) for (b in 0 until 9) { val bit = 1 shl b; if (both.none { c[it] and bit != 0 }) continue
            if (restBox.none { c[it] and bit != 0 }) { val s = restLine.filter { c[it] and bit != 0 }.associateWith { bit }; if (s.isNotEmpty()) return KillerStep(3, "In this box, ${b + 1} must be in one of these squares, so it can't be elsewhere in their ${if (both.map { it / 9 }.toSet().size == 1) "row" else "column"}.", s.keys, both.filter { c[it] and bit != 0 }.toSet(), strike = s) }
            if (restLine.none { c[it] and bit != 0 }) { val s = restBox.filter { c[it] and bit != 0 }.associateWith { bit }; if (s.isNotEmpty()) return KillerStep(3, "In this ${if (both.map { it / 9 }.toSet().size == 1) "row" else "column"}, ${b + 1} must be in this box, so it can't be anywhere else in the box.", s.keys, both.filter { c[it] and bit != 0 }.toSet(), strike = s) }
        }
        // A number every way of filling a cage needs, with all its places in one row, column or box.
        for ((k, cells) in cagesOf.withIndex()) { val (_, ways) = allowed(cells, sums[k], v, c); if (ways.isEmpty()) continue
            val placed = cells.fold(0) { a, i -> if (v[i] != 0) a or (1 shl (v[i] - 1)) else a }; val need = ways.fold(511) { a, m -> a and m } and placed.inv()
            for (b in bitsOf(need)) { val at = cells.filter { v[it] == 0 && c[it] and (1 shl b) != 0 }; if (at.isEmpty()) continue
                for (u in Size.unitsOf[at[0]]) { if (at.any { u !in Size.unitsOf[it] }) continue
                    val s = units[u].filter { it !in cells && c[it] and (1 shl b) != 0 }.associateWith { 1 shl b }
                    if (s.isNotEmpty()) return KillerStep(3, "This cage must hold a ${b + 1}, and it can only go in these squares, all in one ${Size.unitName(u)}. So nowhere else in that ${Size.unitName(u)} can be ${b + 1}.", s.keys, at.toSet(), strike = s) } } }
        if (upTo < 4) return null
        for (u in units.indices) { val two = units[u].filter { v[it] == 0 && c[it].countOneBits() == 2 }
            for (x in two.indices) for (y in x + 1 until two.size) { val m = c[two[x]]; if (c[two[y]] != m) continue
                val s = units[u].filter { it != two[x] && it != two[y] && c[it] and m != 0 }.associateWith { c[it] and m }
                if (s.isNotEmpty()) return KillerStep(4, "These two squares can only be ${list(m)}, so no other square in the ${Size.unitName(u)} can have them.", s.keys, setOf(two[x], two[y]), strike = s) } }
        return null
    }

    /** Solves by plain steps only. Returns the hardest rank used, or -1 if it got stuck; [v] holds what was found. */
    fun solve(cagesOf: List<List<Int>>, sums: List<Int>, v: IntArray, upTo: Int): Int {
        val c = candidates(v); var hardest = 0
        while (v.any { it == 0 }) {
            val st = step(cagesOf, sums, v, c, upTo) ?: return -1
            hardest = maxOf(hardest, st.rank)
            if (st.put != 0) { val i = st.at.first(); v[i] = st.put; c[i] = 0; for (p in Size.peers[i]) c[p] = c[p] and (1 shl (st.put - 1)).inv() }
            else for ((i, m) in st.strike) c[i] = c[i] and m.inv()
        }
        return hardest
    }

    // ==================== MAKING ====================

    class Plan(val grade: Int, val given: Int, val weights: List<Int>, val least: Int)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(0, 24 - level * 2, listOf(0, 1, 6, 3, 0, 0), 0)
        level <= 10 -> Plan(1, if (level <= 6) 8 else 4, listOf(0, 0, 5, 4, 1, 0), 1)
        level % 7 == 0 -> Plan(1, 4, listOf(0, 0, 5, 4, 1, 0), 1)
        level <= 25 -> Plan(2, 0, listOf(0, 0, 4, 4, 2, 1), 1)
        else -> Plan(3, 0, listOf(0, 0, 3, 4, 3, 2), 2)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> plan(2); 1 -> plan(8); 2 -> plan(16); else -> plan(30) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): KillerState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed)
        var best: Made? = null
        for (attempt in 0 until 12) { val m = make(p, rng); if (best == null || m.better(best, p)) best = m; if (m.given.count { it != 0 } <= p.given && m.hardest >= p.least) break }
        val m = best!!
        val base = SudokuState(level, p.grade, 9, endless, m.given.toList(), m.answer.toList(), m.given.toList(), List(81) { 0 })
        return KillerState(level, p.grade, endless, m.cages.toList(), m.sums, base, m.hardest, done, points)
    }
    private class Made(val cages: IntArray, val sums: List<Int>, val given: IntArray, val answer: IntArray, val hardest: Int) {
        fun better(o: Made, p: Plan): Boolean { val a = given.count { it != 0 }; val b = o.given.count { it != 0 }; return if (a != b) a < b else (hardest >= p.least) && o.hardest < p.least }
    }

    private fun make(p: Plan, rng: Random): Made {
        val full = IntArray(81); countAnswers(IntArray(81) { 511 }, 1, rng, { d -> for (i in d.indices) full[i] = d[i].countTrailingZeroBits() + 1 }) { d -> narrowSudoku(d) }
        val cages = partition(full, p.weights, rng); val given = IntArray(81)
        // Easy grades start with some numbers shown.
        for (i in (0 until 81).shuffled(rng).take(p.given)) given[i] = full[i]
        var splits = 0
        while (true) {
            val cagesOf = cageCells(cages.toList()); val sums = cagesOf.map { cs -> cs.sumOf { full[it] } }
            val v = given.copyOf(); val h = solve(cagesOf, sums, v, p.grade + 1)
            if (h >= 0) return Made(cages, sums, given, full, h)
            // Stuck: on harder grades split a big cage where it got stuck, else show one more number.
            val stuck = (0 until 81).filter { v[it] == 0 }
            val big = stuck.map { cages[it] }.distinct().filter { k -> cagesOf[k].size >= 4 }.maxByOrNull { cagesOf[it].size }
            if (p.given == 0 && splits < 8 && big != null && split(cages, cagesOf[big], rng)) { splits++; continue }
            val c = candidates(v); val i = stuck.maxBy { c[it].countOneBits() * 10 + rng.nextInt(10) }; given[i] = full[i]
        }
    }
    private fun narrowSudoku(d: IntArray): Boolean {
        do { var changed = false
            for (i in d.indices) if (d[i].countOneBits() == 1) for (p in Size.peers[i]) if (d[p] and d[i] != 0) { d[p] = d[p] and d[i].inv(); if (d[p] == 0) return false; if (d[p].countOneBits() == 1) changed = true }
        } while (changed)
        return true
    }
    private fun near(i: Int) = buildList { if (i % 9 > 0) add(i - 1); if (i % 9 < 8) add(i + 1); if (i >= 9) add(i - 9); if (i < 72) add(i + 9) }

    /** Groups the squares into joined cages of different numbers, sizes picked by [weights] (index is the size). */
    private fun partition(full: IntArray, weights: List<Int>, rng: Random): IntArray {
        val cage = IntArray(81) { -1 }; var next = 0; val total = weights.sum()
        for (start in (0 until 81).shuffled(rng)) { if (cage[start] >= 0) continue
            var roll = rng.nextInt(total); var want = 0; while (roll >= weights[want]) { roll -= weights[want]; want++ }
            val cells = arrayListOf(start); cage[start] = next; var used = 1 shl full[start]
            while (cells.size < want) { val opts = cells.flatMap { near(it) }.distinct().filter { cage[it] < 0 && used and (1 shl full[it]) == 0 }; if (opts.isEmpty()) break
                val j = opts[rng.nextInt(opts.size)]; cells += j; cage[j] = next; used = used or (1 shl full[j]) }
            next++ }
        // Lone squares join a neighbouring cage when they can.
        val cagesOf = cageCells(cage.toList()).map { it.toMutableList() }
        for (k in cagesOf.indices) { if (cagesOf[k].size != 1) continue; val i = cagesOf[k][0]
            val to = near(i).map { cage[it] }.distinct().filter { o -> cagesOf[o].size in 2..4 && cagesOf[o].none { full[it] == full[i] } }.minByOrNull { cagesOf[it].size } ?: continue
            cage[i] = to; cagesOf[to] += i; cagesOf[k].clear() }
        // Number the cages again without gaps.
        val ids = HashMap<Int, Int>(); for (i in 0 until 81) cage[i] = ids.getOrPut(cage[i]) { ids.size }
        return cage
    }
    /** Cuts a cage in two joined parts, both kept as cages. */
    private fun split(cage: IntArray, cells: List<Int>, rng: Random): Boolean {
        for (start in cells.shuffled(rng)) {
            val half = ArrayList<Int>(); val q = ArrayDeque(listOf(start)); val seen = hashSetOf(start)
            while (q.isNotEmpty() && half.size < cells.size / 2) { val c = q.removeFirst(); half += c; for (n in near(c)) if (n in cells && seen.add(n)) q += n }
            val rest = cells - half.toSet(); if (rest.isEmpty() || !joined(rest)) continue
            val id = (cage.maxOrNull() ?: 0) + 1; for (i in half) cage[i] = id; return true
        }
        return false
    }
    private fun joined(cells: List<Int>): Boolean { val seen = hashSetOf(cells[0]); val q = ArrayDeque(listOf(cells[0])); while (q.isNotEmpty()) { val c = q.removeFirst(); for (n in near(c)) if (n in cells && seen.add(n)) q += n }; return seen.size == cells.size }

    // ==================== PLAYING ====================

    fun won(s: KillerState) = Sudoku.won(s.base)
    fun stars(s: KillerState) = Sudoku.stars(s.base)
    fun score(s: KillerState) = ((s.grade + 2) * 220 - (s.base.hints + s.base.slips) * 12).coerceAtLeast(60)
    fun put(s: KillerState, i: Int, v: Int, tidy: Boolean) = s.copy(base = Sudoku.put(s.base, i, v, tidy))
    fun note(s: KillerState, i: Int, v: Int) = s.copy(base = Sudoku.note(s.base, i, v))
    fun wipe(s: KillerState, i: Int) = s.copy(base = Sudoku.wipe(s.base, i))
    fun undo(s: KillerState) = s.copy(base = Sudoku.undo(s.base))
    fun redo(s: KillerState) = s.copy(base = Sudoku.redo(s.base))
    /** Every note still possible, cage sums included, in one step. */
    fun allNotes(s: KillerState): KillerState {
        val v = IntArray(81) { Sudoku.value(s.base.cells[it]) }; val c = candidates(v, s.base.ruled)
        for ((k, cells) in cageCells(s.cages).withIndex()) { val (ok, _) = allowed(cells, s.sums[k], v, c); for ((i, m) in ok) c[i] = m }
        val ch = (0 until 81).filter { v[it] == 0 }.associateWith { c[it] shl 4 }
        val (cells, log) = s.base.log.move(s.base.cells, ch); return s.copy(base = s.base.copy(cells = cells, log = log))
    }

    /** The easiest next step from where the player is, said in one plain sentence, or a number to take out if one is wrong. */
    fun hint(s: KillerState): LogicHint? {
        s.base.cells.indices.firstOrNull { Sudoku.wrong(s.base, it) }?.let { return LogicHint("The ${Sudoku.value(s.base.cells[it])} here is not right. Take it out and look again.", setOf(it), wrong = true) }
        val v = IntArray(81) { Sudoku.value(s.base.cells[it]) }; if (v.all { it != 0 }) return null
        val st = step(cageCells(s.cages), s.sums, v, candidates(v, s.base.ruled))
            ?: return (0 until 81).first { v[it] == 0 }.let { LogicHint("This one is hard to see. The answer here is ${s.base.answer[it]}.", setOf(it), put = s.base.answer[it]) }
        return LogicHint(st.words, st.at, st.because, st.put, st.strike)
    }
    fun follow(s: KillerState, h: LogicHint, tidy: Boolean) = s.copy(base = Sudoku.follow(s.base, h, tidy))
}
