package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Greater Than (Futoshiki): a Latin square with signs between some neighbours. [signs] per square: bits 0-1 the sign to its right,
 * bits 2-3 the sign below it; 1 means this square is smaller, 2 bigger. Playing is the Latin grid's own, on [base].
 */
@Serializable
data class FutoState(val level: Int, val grade: Int, val endless: Boolean, val signs: List<Int>, val base: LatinGrid, val hardest: Int = 0, val done: Int = 0, val points: Int = 0)

object Futo {
    const val LESS = 1; const val MORE = 2
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")
    val Skills = listOf("Singles", "Signs", "Pairs", "Hidden pairs")

    fun right(s: List<Int>, i: Int) = s[i] and 3
    fun down(s: List<Int>, i: Int) = (s[i] shr 2) and 3
    /** Every sign as (small square, big square). */
    fun pairsOf(n: Int, signs: List<Int>): List<Pair<Int, Int>> = buildList {
        for (i in 0 until n * n) { when (right(signs, i)) { LESS -> add(i to i + 1); MORE -> add(i + 1 to i) }; when (down(signs, i)) { LESS -> add(i to i + n); MORE -> add(i + n to i) } }
    }
    /** Signs the numbers already break. */
    fun broken(s: FutoState): Set<Pair<Int, Int>> { val v = Latin.values(s.base); return pairsOf(s.base.n, s.signs).filter { (a, b) -> v[a] != 0 && v[b] != 0 && v[a] >= v[b] }.toSet() }

    private fun top(m: Int) = 32 - m.countLeadingZeroBits()
    private fun bottom(m: Int) = m.countTrailingZeroBits() + 1
    private fun digits(m: Int) = bitsOf(m).map { it + 1 }
    private fun range(m: Int): String { val d = digits(m); return when { d.size == 1 -> "${d[0]}"; d.size == 2 -> "${d[0]} or ${d[1]}"; d.zipWithNext().all { (a, b) -> b == a + 1 } -> "${d.first()} to ${d.last()}"; else -> d.dropLast(1).joinToString(", ") + " or " + d.last() } }

    /** The easiest step: singles (0), what the signs allow (1), pairs (2), hidden pairs (3). */
    fun step(n: Int, pairs: List<Pair<Int, Int>>, v: IntArray, c: IntArray, upTo: Int = 3): LatinStep? {
        Latin.singles(n, v, c)?.let { return it }
        if (upTo < 1) return null
        fun have(i: Int) = if (v[i] != 0) 1 shl (v[i] - 1) else c[i]
        for ((a, b) in pairs) {
            val big = have(b); val small = have(a); if (big == 0 || small == 0) continue
            // The smaller square must stay under the biggest the other can be, and the bigger one over the smallest.
            if (v[a] == 0) { val cut = c[a] and ((1 shl (top(big) - 1)) - 1).inv(); if (cut != 0) return LatinStep(1,
                if (v[b] != 0) "This square must be smaller than the ${v[b]} beside it, so it can't be ${range(cut)}." else "This square is smaller than its neighbour, which can be ${top(big)} at most. So it can't be ${range(cut)}.", setOf(a), setOf(b), strike = mapOf(a to cut)) }
            if (v[b] == 0) { val cut = c[b] and ((1 shl bottom(small)) - 1); if (cut != 0) return LatinStep(1,
                if (v[a] != 0) "This square must be bigger than the ${v[a]} beside it, so it can't be ${range(cut)}." else "This square is bigger than its neighbour, which is ${bottom(small)} at least. So it can't be ${range(cut)}.", setOf(b), setOf(a), strike = mapOf(b to cut)) }
        }
        if (upTo < 2) return null
        Latin.pairs(n, v, c, 2, false)?.let { return it }
        if (upTo < 3) return null
        return Latin.pairs(n, v, c, 3, true)
    }

    class Plan(val n: Int, val grade: Int, val keepGiven: Int, val keepSigns: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(4, 0, 4, .5f)
        level <= 8 -> Plan(5, 0, 2, .4f)
        level % 7 == 0 -> Plan(5, 1, 0, .3f)
        level <= 15 -> Plan(6, 1, 0, .3f)
        level <= 25 -> Plan(7, 1, 0, .25f)
        level <= 40 -> Plan(8, 2, 0, .2f)
        else -> Plan(9, if (level % 2 == 0) 3 else 2, 0, .15f)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> plan(5); 1 -> plan(12); 2 -> plan(30); else -> plan(44) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): FutoState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed); val n = p.n
        val full = Latin.fill(n, rng)
        // Start with every number and every sign, then take away whatever plain steps can still do without.
        val given = full.copyOf(); val signs = IntArray(n * n)
        for (i in 0 until n * n) { if (i % n < n - 1) signs[i] = signs[i] or (if (full[i] < full[i + 1]) LESS else MORE); if (i / n < n - 1) signs[i] = signs[i] or ((if (full[i] < full[i + n]) LESS else MORE) shl 2) }
        fun ok(): Int { val pairs = pairsOf(n, signs.toList()); val v = given.copyOf(); return Latin.solve(n, v) { a, b -> step(n, pairs, a, b, p.grade + 1) } }
        val items = ((0 until n * n).map { it } + (0 until n * n).flatMap { listOf(1000 + it, 2000 + it) }).shuffled(rng)
        val totalSigns = signs.sumOf { (if (it and 3 != 0) 1 else 0) + (if (it shr 2 != 0) 1 else 0) }; val keepSigns = (totalSigns * p.keepSigns).toInt()
        var givens = n * n; var hardest = 0
        // Numbers go first, so the signs carry the puzzle.
        for (it in items.sortedBy { if (it < 1000) 0 else 1 }) {
            if (it < 1000) { if (givens <= p.keepGiven) continue; val keep = given[it]; given[it] = 0; val h = ok(); if (h < 0) given[it] = keep else { givens--; hardest = h } }
            else { val i = it % 1000; val shift = if (it >= 2000) 2 else 0; val keep = signs[i]; if ((keep shr shift) and 3 == 0) continue
                if (signs.sumOf { s -> (if (s and 3 != 0) 1 else 0) + (if (s shr 2 != 0) 1 else 0) } <= keepSigns) continue
                signs[i] = keep and (3 shl shift).inv(); val h = ok(); if (h < 0) signs[i] = keep else hardest = h }
        }
        hardest = ok()
        val base = LatinGrid(n, given.toList(), full.toList())
        return FutoState(level, p.grade, endless, signs.toList(), base, hardest, done, points)
    }

    fun won(s: FutoState) = Latin.won(s.base)
    fun stars(s: FutoState) = Latin.stars(s.base)
    fun score(s: FutoState) = (s.base.n * s.base.n * 3 + s.grade * 60 - (s.base.hints + s.base.slips) * 10).coerceAtLeast(40)
    fun allNotes(s: FutoState): FutoState {
        val n = s.base.n; val v = Latin.values(s.base); val c = Latin.options(n, v, s.base.ruled); val pairs = pairsOf(n, s.signs)
        // Let the signs trim the notes as far as they go.
        var changed = true; while (changed) { changed = false; for ((a, b) in pairs) { val big = if (v[b] != 0) 1 shl (v[b] - 1) else c[b]; val small = if (v[a] != 0) 1 shl (v[a] - 1) else c[a]; if (big == 0 || small == 0) continue
            if (v[a] == 0) { val x = c[a] and ((1 shl (top(big) - 1)) - 1); if (x != c[a]) { c[a] = x; changed = true } }
            if (v[b] == 0) { val x = c[b] and ((1 shl bottom(small)) - 1).inv(); if (x != c[b]) { c[b] = x; changed = true } } } }
        return s.copy(base = Latin.writeNotes(s.base, c))
    }
    fun hint(s: FutoState): LogicHint? {
        Latin.mistake(s.base)?.let { return it }
        val n = s.base.n; val v = Latin.values(s.base); if (v.all { it != 0 }) return null
        val st = step(n, pairsOf(n, s.signs), v, Latin.options(n, v, s.base.ruled))
            ?: return (0 until n * n).first { v[it] == 0 }.let { LogicHint("This one is hard to see. The answer here is ${s.base.answer[it]}.", setOf(it), put = s.base.answer[it]) }
        return Latin.toHint(st)
    }
}
