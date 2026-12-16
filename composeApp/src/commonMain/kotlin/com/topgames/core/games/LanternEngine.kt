package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Lights Out board of [n] by [n] lanterns; [cells] holds 1 for a lit one. A tap flips a lantern and the ones above, below and beside it.
 * [par] is the fewest taps that put every lantern out from [start], found with sums of flips (each tap either happens or not).
 */
@Serializable
data class LanternState(
    val level: Int, val grade: Int, val endless: Boolean, val n: Int, val start: List<Int>, val par: Int,
    val cells: List<Int> = start, val taps: Int = 0, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object Lantern {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    /** The lanterns a tap on [i] flips: itself and its neighbours. */
    fun cross(n: Int, i: Int): List<Int> = buildList { add(i); val x = i % n; val y = i / n; if (y > 0) add(i - n); if (y < n - 1) add(i + n); if (x > 0) add(i - 1); if (x < n - 1) add(i + 1) }
    fun lit(s: LanternState) = s.cells.count { it != 0 }
    fun solved(s: LanternState) = s.cells.all { it == 0 }
    fun stars(s: LanternState) = when { s.taps <= s.par -> 3; s.taps <= s.par + maxOf(2, s.par / 2) -> 2; else -> 1 }
    fun score(s: LanternState) = (s.par * 18 + s.n * s.n * 2 + 40 - (s.taps - s.par).coerceAtLeast(0) * 5 - s.hints * 15).coerceAtLeast(30)

    fun tap(s: LanternState, i: Int): LanternState { val (c, l) = s.log.move(s.cells, cross(s.n, i).associateWith { 1 - s.cells[it] }); return s.copy(cells = c, log = l, taps = s.taps + 1) }
    fun undo(s: LanternState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, taps = s.taps - 1) } ?: s
    fun redo(s: LanternState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, taps = s.taps + 1) } ?: s
    fun restart(s: LanternState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, taps = 0) }

    /**
     * The fewest taps that put every lantern out, or null when that can't be done. Each lantern gives one sum: the taps on its cross, counted
     * odd or even, must match whether it is lit. Solved by elimination; when several tap sets work, the smallest wins.
     */
    fun solve(n: Int, cells: List<Int>): List<Int>? {
        val m = n * n; val rhs = 62
        val rows = LongArray(m) { i -> cross(n, i).fold(0L) { a, j -> a or (1L shl j) } or (cells[i].toLong() shl rhs) }
        val pivot = IntArray(m) { -1 }; var r = 0
        for (c in 0 until m) {
            val p = (r until m).firstOrNull { rows[it] and (1L shl c) != 0L } ?: continue
            val t = rows[p]; rows[p] = rows[r]; rows[r] = t
            for (q in 0 until m) if (q != r && rows[q] and (1L shl c) != 0L) rows[q] = rows[q] xor rows[r]
            pivot[r] = c; r++
        }
        for (q in r until m) if (rows[q] and (1L shl rhs) != 0L) return null
        val used = (0 until r).map { pivot[it] }.toSet(); val free = (0 until m).filter { it !in used }
        var best = -1L; var few = Int.MAX_VALUE
        for (pick in 0 until (1 shl free.size)) {
            var x = 0L; free.forEachIndexed { k, c -> if (pick and (1 shl k) != 0) x = x or (1L shl c) }
            for (q in 0 until r) { val c = pivot[q]; val rest = rows[q] and (1L shl c).inv() and ((1L shl m) - 1); val v = ((rows[q] ushr rhs) and 1L).toInt() xor ((rest and x).countOneBits() and 1); if (v == 1) x = x or (1L shl c) }
            val k = x.countOneBits(); if (k < few) { few = k; best = x }
        }
        return (0 until m).filter { best and (1L shl it) != 0L }
    }

    // ==================== MAKING ====================

    class Plan(val n: Int, val least: Int, val most: Int, val grade: Int)
    fun plan(level: Int): Plan = when {
        level == 1 -> Plan(3, 1, 2, 0)
        level <= 6 -> Plan(3, 2, 4, 0)
        level <= 14 -> Plan(4, 3, 5, 1)
        level <= 30 -> Plan(5, 4, 7, 1)
        level % 5 == 0 && level < 100 -> Plan(4, 4, 6, 1)
        level <= 50 -> Plan(5, 7, 10, 2)
        level <= 80 -> Plan(6, 8, 12, 2)
        level <= 120 -> Plan(6, 11, 16, 3)
        level % 2 == 0 -> Plan(7, 13, 20, 4)
        else -> Plan(6, 14, 20, 4)
    }
    fun sizePlan(n: Int) = when (n) { 3 -> Plan(3, 3, 5, 0); 4 -> Plan(4, 4, 7, 1); 5 -> Plan(5, 7, 12, 2); 6 -> Plan(6, 11, 18, 3); else -> Plan(7, 14, 26, 4) }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): LanternState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val m = p.n * p.n
        var best: Pair<List<Int>, Int>? = null
        for (attempt in 0 until 300) {
            val want = rng.nextInt(p.least, p.most + 1); val taps = (0 until m).shuffled(rng).take(want)
            val cells = IntArray(m).also { b -> for (t in taps) for (j in cross(p.n, t)) b[j] = 1 - b[j] }.toList()
            if (cells.all { it == 0 }) continue
            val par = solve(p.n, cells)!!.size
            if (par in p.least..p.most) { best = cells to par; break }
            if (best == null || kotlin.math.abs(par - want) < kotlin.math.abs(best.second - want)) best = cells to par
        }
        val (cells, par) = best!!
        return LanternState(level, p.grade, endless, p.n, cells, par, done = done, points = points)
    }

    // ==================== HINTS ====================

    /** One tap of the shortest way, the one that puts out the most lanterns. [LogicHint.at] is the tap, [LogicHint.because] the lanterns it flips. */
    fun hint(s: LanternState): LogicHint? {
        if (solved(s)) return null
        val way = solve(s.n, s.cells) ?: return null
        fun gain(i: Int): Int { var g = 0; for (j in cross(s.n, i)) g += if (s.cells[j] != 0) 1 else -1; return g }
        val t = way.maxBy { gain(it) }
        val off = cross(s.n, t).count { s.cells[it] != 0 }; val on = cross(s.n, t).size - off
        val words = when {
            way.size == 1 -> "One tap left: this one puts out the last lanterns."
            off >= 3 && on == 0 -> "Tap here: it puts out $off lanterns. ${way.size} taps finish the board."
            on > off -> "Tap here. It lights some for now, but ${way.size} taps still finish it."
            else -> "Tap here. It is one of ${way.size} taps that put them all out."
        }
        return LogicHint(words, setOf(t), cross(s.n, t).toSet())
    }
}
