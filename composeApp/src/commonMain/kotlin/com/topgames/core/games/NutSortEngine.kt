package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Nuts & Bolts: coloured nuts sit on upright bolts. Lift the top nut (with any nuts of the same colour right under it)
 * and drop it on a bolt whose top nut has the same colour, or on an empty bolt, as long as there is room. A level is
 * done when every bolt is either empty or full of one colour. Bolts are listed bottom nut first.
 * Every deal is checked with [solve] before it is given, so a level can always be finished from its start; Undo
 * and one extra bolt per level get the player out of any corner they paint themselves into.
 */
@Serializable data class NutMove(val from: Int, val to: Int, val count: Int)

@Serializable data class NutSortState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val bolts: List<List<Int>> = emptyList(), val cap: Int = 4, val colours: Int = 2,
    val moves: Int = 0, val past: List<NutMove> = emptyList(),
    val extra: Int = 1, val hints: Int = 3, val helps: Int = 0,
    /** Endless: puzzles finished so far and the running score. */
    val solved: Int = 0, val score: Int = 0
) {
    val isUsable get() = bolts.isNotEmpty() && bolts.all { it.size <= cap } && bolts.flatten().all { it in 0 until colours }
}

object NutSort {
    const val MOST_COLOURS = 10

    /** How a level is made: colours, nuts per bolt and empty bolts. Gentle at first, no last level. */
    fun shape(level: Int): Triple<Int, Int, Int> = when {
        level <= 1 -> Triple(2, 3, 1)
        level == 2 -> Triple(3, 3, 2)
        level == 3 -> Triple(3, 4, 2)
        level <= 6 -> Triple(4, 4, 2)
        level <= 10 -> Triple(5, 4, 2)
        level <= 15 -> Triple(6, 4, 2)
        level <= 22 -> Triple(7, 4, 2)
        level <= 30 -> Triple(8, 4, 2)
        level <= 40 -> Triple(9, if (level % 3 == 0) 5 else 4, 2)
        else -> Triple(MOST_COLOURS, if (level % 2 == 0) 5 else 4, 2)
    }

    /** Endless grows with each puzzle solved. */
    fun endlessShape(solved: Int) = shape(4 + solved * 2)

    fun new(level: Int, seed: Int, endless: Boolean = false, solved: Int = 0, score: Int = 0): NutSortState {
        val (colours, cap, empty) = if (endless) endlessShape(solved) else shape(level)
        val base = if (endless) seed * 7919 + solved * 104729 else level * 3571 + 17
        for (v in 0 until 60) {
            val r = Random(base + v * 613)
            val nuts = (0 until colours).flatMap { c -> List(cap) { c } }.shuffled(r)
            val bolts = nuts.chunked(cap) + List(empty) { emptyList<Int>() }
            if (bolts.any { it.size == cap && it.distinct().size == 1 }) continue
            // A deal should not start with long runs: they make it too easy.
            if (bolts.sumOf { b -> b.zipWithNext().count { (a, c) -> a == c } } > colours / 2 + 1) continue
            if (solve(bolts, cap, 60_000) != null) return NutSortState(level, endless, seed, bolts, cap, colours, extra = 1, hints = 3, solved = solved, score = score)
        }
        // Never happens in practice; a deal one step from done is still a fair puzzle.
        val bolts = (0 until colours).map { c -> List(cap) { c } }.toMutableList<List<Int>>().also { it[0] = it[0].dropLast(1) + 1 % colours; it[1] = it[1].dropLast(1) + 0 } + List(empty) { emptyList<Int>() }
        return NutSortState(level, endless, seed, bolts, cap, colours, solved = solved, score = score)
    }

    /** How many nuts would move from [from] to [to]; 0 when the move is not allowed. */
    fun fits(bolts: List<List<Int>>, cap: Int, from: Int, to: Int): Int {
        if (from == to || from !in bolts.indices || to !in bolts.indices) return 0
        val a = bolts[from]; val b = bolts[to]; if (a.isEmpty() || b.size >= cap || full(a, cap)) return 0
        val c = a.last(); if (b.isNotEmpty() && b.last() != c) return 0
        return minOf(run(a), cap - b.size)
    }

    /** Nuts of one colour on top of a bolt. */
    fun run(b: List<Int>): Int { if (b.isEmpty()) return 0; var n = 1; while (n < b.size && b[b.size - 1 - n] == b.last()) n++; return n }

    fun full(b: List<Int>, cap: Int) = b.size == cap && b.all { it == b[0] }

    fun move(s: NutSortState, from: Int, to: Int): NutSortState? {
        val n = fits(s.bolts, s.cap, from, to); if (n == 0) return null
        val b = s.bolts.toMutableList(); val take = b[from].takeLast(n); b[from] = b[from].dropLast(n); b[to] = b[to] + take
        return s.copy(bolts = b, moves = s.moves + 1, past = (s.past + NutMove(from, to, n)).takeLast(400))
    }

    fun undo(s: NutSortState): NutSortState? {
        val m = s.past.lastOrNull() ?: return null
        val b = s.bolts.toMutableList(); val take = b[m.to].takeLast(m.count); b[m.to] = b[m.to].dropLast(m.count); b[m.from] = b[m.from] + take
        return s.copy(bolts = b, past = s.past.dropLast(1))
    }

    /** One more empty bolt, once a level. */
    fun addBolt(s: NutSortState): NutSortState? = if (s.extra <= 0) null else s.copy(bolts = s.bolts + listOf(emptyList()), extra = s.extra - 1, helps = s.helps + 1)

    fun won(s: NutSortState) = s.bolts.all { it.isEmpty() || full(it, s.cap) }

    /** True while at least one move is possible (a move back counts: Undo is always there too). */
    fun canGoOn(s: NutSortState) = s.bolts.indices.any { f -> s.bolts.indices.any { t -> fits(s.bolts, s.cap, f, t) > 0 } }

    /** A next move that leads to a finish from here, or null when this position cannot be finished. */
    fun hint(s: NutSortState): NutMove? = solve(s.bolts, s.cap, 120_000)?.firstOrNull()

    /** Three stars without help; Undo is free. */
    fun stars(s: NutSortState) = when (s.helps) { 0 -> 3; 1 -> 2; else -> 1 }
    fun points(s: NutSortState) = 100 + s.colours * 40 + stars(s) * 50

    /**
     * Depth-first search with a memory of positions seen (bolts sorted, so the same picture in another order counts once).
     * Moves that finish a colour or stack on the same colour are tried first. Returns the moves, or null.
     */
    fun solve(start: List<List<Int>>, cap: Int, budget: Int): List<NutMove>? {
        val seen = HashSet<String>(); var left = budget
        val path = ArrayList<NutMove>()
        fun key(b: List<List<Int>>) = b.map { it.joinToString(",") }.sorted().joinToString("|")
        fun done(b: List<List<Int>>) = b.all { it.isEmpty() || full(it, cap) }
        fun go(b: List<List<Int>>): Boolean {
            if (done(b)) return true
            if (--left <= 0) return false
            if (!seen.add(key(b))) return false
            val options = ArrayList<Pair<Int, NutMove>>()
            for (f in b.indices) { val a = b[f]; if (a.isEmpty() || full(a, cap)) continue
                val single = a.all { it == a[0] }
                var emptyTried = false
                for (t in b.indices) { val n = fits(b, cap, f, t); if (n == 0) continue
                    val target = b[t]
                    if (target.isEmpty()) { if (single || emptyTried) continue; emptyTried = true }
                    var score = 0
                    if (target.isNotEmpty()) score += 10
                    if (n == run(a)) score += 4
                    if (target.size + n == cap && (target + a.takeLast(n)).all { it == a.last() }) score += 20
                    if (a.size - n > 0 && run(a.dropLast(n)) >= 1) score += 1
                    options += score to NutMove(f, t, n) } }
            options.sortByDescending { it.first }
            for ((_, m) in options) {
                val nb = b.toMutableList(); val take = nb[m.from].takeLast(m.count); nb[m.from] = nb[m.from].dropLast(m.count); nb[m.to] = nb[m.to] + take
                path += m; if (go(nb)) return true; path.removeAt(path.size - 1)
                if (left <= 0) return false
            }
            return false
        }
        return if (go(start)) path.toList() else null
    }
}
