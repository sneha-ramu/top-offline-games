package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Skyline (Skyscrapers): a Latin square of building heights. A clue on the edge says how many buildings you see looking in from there:
 * a taller one hides every shorter one behind it. [clues] hold 4n numbers, 0 for none: along the top left to right, down the right side,
 * along the bottom left to right, down the left side. Playing is the Latin grid's own, on [base].
 */
@Serializable
data class SkylineState(val level: Int, val grade: Int, val endless: Boolean, val clues: List<Int>, val base: LatinGrid, val hardest: Int = 0, val done: Int = 0, val points: Int = 0)

object Skyline {
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")
    val Skills = listOf("Singles", "Edge clues", "Whole lines", "Pairs")
    val Sides = listOf("top", "right", "bottom", "left")

    /** The squares a clue looks along, nearest first. */
    fun view(n: Int, k: Int): IntArray { val side = k / n; val j = k % n
        return when (side) { 0 -> IntArray(n) { it * n + j }; 1 -> IntArray(n) { j * n + (n - 1 - it) }; 2 -> IntArray(n) { (n - 1 - it) * n + j }; else -> IntArray(n) { j * n + it } } }
    /** How many buildings show when looking along [heights]. */
    fun seen(heights: List<Int>): Int { var top = 0; var k = 0; for (h in heights) if (h > top) { top = h; k++ }; return k }
    fun clueAll(n: Int, full: IntArray) = List(4 * n) { k -> seen(view(n, k).map { full[it] }) }

    /** Clues that the filled-in squares already break. */
    fun broken(s: SkylineState): Set<Int> { val n = s.base.n; val v = Latin.values(s.base)
        return s.clues.indices.filter { k -> s.clues[k] != 0 && view(n, k).let { line -> line.all { v[it] != 0 } && seen(line.map { v[it] }) != s.clues[k] } }.toSet() }
    /** Clues whose line is full and right. */
    fun happy(s: SkylineState): Set<Int> { val n = s.base.n; val v = Latin.values(s.base)
        return s.clues.indices.filter { k -> s.clues[k] != 0 && view(n, k).let { line -> line.all { v[it] != 0 } && seen(line.map { v[it] }) == s.clues[k] } }.toSet() }

    /** Every way to fill [line] that fits the squares' options, both clues at its ends ([a] from the near end, [b] from the far end). */
    private fun ways(n: Int, line: IntArray, v: IntArray, c: IntArray, a: Int, b: Int, out: (IntArray) -> Unit) {
        val pick = IntArray(n)
        fun go(k: Int, used: Int, top: Int, seenSoFar: Int) {
            if (a != 0) { if (seenSoFar > a) return; val taller = ((1 shl n) - 1) and used.inv() and ((1 shl top) - 1).inv(); if (seenSoFar + taller.countOneBits().coerceAtMost(n - k) < a) return }
            if (k == n) { if (a != 0 && seenSoFar != a) return; if (b != 0 && seen(pick.reversed()) != b) return; out(pick); return }
            val i = line[k]; var opts = (if (v[i] != 0) 1 shl (v[i] - 1) else c[i]) and used.inv()
            while (opts != 0) { val bit = opts and -opts; opts = opts and bit.inv(); val h = bit.countTrailingZeroBits() + 1; pick[k] = h; go(k + 1, used or bit, maxOf(top, h), seenSoFar + if (h > top) 1 else 0) }
        }
        go(0, 0, 0, 0)
    }

    /** The easiest step: singles (0), what one edge clue says (1), every way a whole line can go (2), pairs (3). */
    fun step(n: Int, clues: List<Int>, v: IntArray, c: IntArray, upTo: Int = 3): LatinStep? {
        Latin.singles(n, v, c)?.let { return it }
        if (upTo < 1) return null
        for (k in clues.indices) { val q = clues[k]; if (q == 0) continue; val line = view(n, k); val from = Sides[k / n]
            if (q == 1 && v[line[0]] == 0 && c[line[0]] and (1 shl (n - 1)) != 0) return LatinStep(1, "Only one shows from the $from, so the tallest, $n, stands at the front.", setOf(line[0]), setOf(), n)
            if (q == n) { val i = line.indices.firstOrNull { v[line[it]] == 0 }; if (i != null && c[line[i]] and (1 shl i) != 0) return LatinStep(1, "All $n show from the $from, so they rise 1, 2, 3 in order. This one is ${i + 1}.", setOf(line[i]), setOf(), i + 1) }
            // A building d squares in can be at most n - q + 1 + d tall, or too few would show.
            for (d in 0 until minOf(q - 1, n)) { val i = line[d]; if (v[i] != 0) continue; val most = n - q + 1 + d; val cut = c[i] and ((1 shl most) - 1).inv()
                if (cut != 0) return LatinStep(1, "$q must show from the $from. Taller than $most ${if (d == 0) "at the front" else "this near the front"} hides too many, so not ${bitsOf(cut).joinToString(" or ") { "${it + 1}" }}.", setOf(i), setOf(), strike = mapOf(i to cut)) }
        }
        if (upTo < 2) return null
        for (k in 0 until 2 * n) { // Each line once, with both its clues.
            val near = if (k < n) k else 3 * n + (k - n); val far = if (k < n) 2 * n + k else n + (k - n)
            val a = clues[near]; val b = clues[far]; if (a == 0 && b == 0) continue; val line = view(n, near); if (line.all { v[it] != 0 }) continue
            val seen = IntArray(n); var count = 0
            ways(n, line, v, c, a, b) { p -> count++; for (j in 0 until n) seen[j] = seen[j] or (1 shl (p[j] - 1)) }
            if (count == 0) continue
            val strike = line.indices.filter { v[line[it]] == 0 && c[line[it]] and seen[it].inv() != 0 }.associate { line[it] to (c[line[it]] and seen[it].inv()) }
            if (strike.isNotEmpty()) { val what = if (k < n) "column" else "row"; val clue = listOfNotNull(if (a != 0) "$a from the ${Sides[near / n]}" else null, if (b != 0) "$b from the ${Sides[far / n]}" else null).joinToString(" and ")
                val words = if (count == 1) "This $what can only be filled one way and still show $clue." else "Of the ways this $what can show $clue, none puts these numbers here."
                return LatinStep(2, words, strike.keys, line.toSet() - strike.keys, strike = strike) }
        }
        if (upTo < 3) return null
        return Latin.pairs(n, v, c, 3, false)
    }

    class Plan(val n: Int, val grade: Int, val keepClues: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(4, 0, .85f)
        level <= 10 -> Plan(5, if (level <= 6) 0 else 1, .7f)
        level % 7 == 0 -> Plan(5, 1, .6f)
        level <= 22 -> Plan(6, 2, .55f)
        else -> Plan(if (level <= 40) 6 else 7, 3, .45f)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> plan(2); 1 -> plan(9); 2 -> plan(16); else -> plan(45) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): SkylineState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed); val n = p.n
        val full = Latin.fill(n, rng); val clues = clueAll(n, full).toIntArray(); val given = IntArray(n * n)
        fun ok(): Int { val v = given.copyOf(); val cl = clues.toList(); return Latin.solve(n, v) { a, b -> step(n, cl, a, b, p.grade + 1) } }
        // All clues sometimes still leave a choice: show a number or two until plain steps finish it.
        while (ok() < 0) { val v = given.copyOf(); Latin.solve(n, v) { a, b -> step(n, clues.toList(), a, b, p.grade + 1) }; val open = (0 until n * n).filter { v[it] == 0 }; val i = open[rng.nextInt(open.size)]; given[i] = full[i] }
        val keep = (4 * n * p.keepClues).toInt()
        for (k in clues.indices.shuffled(rng)) { if (clues.count { it != 0 } <= keep) break; val q = clues[k]; clues[k] = 0; if (ok() < 0) clues[k] = q }
        val base = LatinGrid(n, given.toList(), full.toList())
        return SkylineState(level, p.grade, endless, clues.toList(), base, ok(), done, points)
    }

    fun won(s: SkylineState) = Latin.won(s.base)
    fun stars(s: SkylineState) = Latin.stars(s.base)
    fun score(s: SkylineState) = (s.base.n * s.base.n * 4 + s.grade * 60 - (s.base.hints + s.base.slips) * 10).coerceAtLeast(40)
    fun allNotes(s: SkylineState): SkylineState {
        val n = s.base.n; val v = Latin.values(s.base); val c = Latin.options(n, v, s.base.ruled)
        for (k in s.clues.indices) { val q = s.clues[k]; if (q == 0) continue; val line = view(n, k); for (d in 0 until minOf(q - 1, n)) c[line[d]] = c[line[d]] and ((1 shl (n - q + 1 + d)) - 1) }
        return s.copy(base = Latin.writeNotes(s.base, c))
    }
    fun hint(s: SkylineState): LogicHint? {
        Latin.mistake(s.base)?.let { return it }
        val n = s.base.n; val v = Latin.values(s.base); if (v.all { it != 0 }) return null
        val st = step(n, s.clues, v, Latin.options(n, v, s.base.ruled))
            ?: return (0 until n * n).first { v[it] == 0 }.let { LogicHint("This one is hard to see. The answer here is ${s.base.answer[it]}.", setOf(it), put = s.base.answer[it]) }
        return Latin.toHint(st)
    }
}
