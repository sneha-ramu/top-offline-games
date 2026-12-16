package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Shared by all logic and number puzzles. No Compose in here; the matching screen parts are in ui/games/LogicKit.kt.
//
// How to use it for a new puzzle
//  1. Keep the board as `cells: List<Int>` in your @Serializable state, one number per cell (pack notes into it with shifts if you need them).
//  2. Keep a `log: GridLog` beside it. Every move is `val (cells, log) = s.log.move(s.cells, mapOf(cell to newValue, ...))`,
//     undo is `s.log.undo(s.cells)`, redo is `s.log.redo(s.cells)` (null when there is nothing left). One move may change many cells.
//  3. Generate a full answer first, then take clues away for as long as your own step-by-step solver still finishes. A solver that only
//     makes certain steps and finishes has proved that there is exactly one answer. For rules too odd for that, count answers with
//     `countAnswers(domains, limit = 2) { narrow }`.
//  4. The same solver gives the hints: return a `LogicHint` with one plain sentence, the cells it is about and the cells that prove it.
//  5. Level -> difficulty: `levelSeed(level, salt)` makes the same level the same puzzle every time.

/** One move: which cells changed, what was in them and what is in them now. */
@Serializable
data class GridMove(val at: List<Int>, val was: List<Int>, val now: List<Int>)

/** Undo and redo for any board kept as a list of numbers. */
@Serializable
data class GridLog(val past: List<GridMove> = emptyList(), val next: List<GridMove> = emptyList()) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = next.isNotEmpty()

    /** Lays [changes] on the board and remembers how to take them back. Nothing changes when [changes] change nothing. */
    fun move(cells: List<Int>, changes: Map<Int, Int>): Pair<List<Int>, GridLog> {
        val real = changes.filter { (i, v) -> cells[i] != v }; if (real.isEmpty()) return cells to this
        val at = real.keys.toList()
        return cells.with(at, at.map { real.getValue(it) }) to GridLog((past + GridMove(at, at.map { cells[it] }, at.map { real.getValue(it) })).takeLast(LONGEST))
    }
    fun undo(cells: List<Int>): Pair<List<Int>, GridLog>? = past.lastOrNull()?.let { m -> cells.with(m.at, m.was) to GridLog(past.dropLast(1), next + m) }
    fun redo(cells: List<Int>): Pair<List<Int>, GridLog>? = next.lastOrNull()?.let { m -> cells.with(m.at, m.now) to GridLog(past + m, next.dropLast(1)) }

    private fun List<Int>.with(at: List<Int>, to: List<Int>) = toMutableList().also { b -> at.forEachIndexed { k, i -> b[i] = to[k] } }
    companion object { const val LONGEST = 400 }
}

/**
 * The next step a person could find. [words] is one plain sentence. [at] are the cells it is about, [because] the cells that prove it.
 * [put] is what goes into [at], or [strike] says what can be ruled out where. [wrong] points at a mistake to take back.
 */
data class LogicHint(val words: String, val at: Set<Int>, val because: Set<Int> = emptySet(), val put: Int = 0, val strike: Map<Int, Int> = emptyMap(), val wrong: Boolean = false)

/** The same level always gives the same puzzle; [salt] keeps two games apart. */
fun levelSeed(level: Int, salt: Int): Int = ((level * 92821L + salt * 68917L + 7) % 2147483629L).toInt().coerceAtLeast(1)

/** A straight line from [from] to [to] as [k] goes 0..1, for difficulty that rises gently. */
fun ramp(from: Int, to: Int, k: Float): Int = (from + (to - from) * k.coerceIn(0f, 1f)).let { if (it >= 0) (it + .5f).toInt() else -((-it + .5f).toInt()) }

/**
 * Counts answers, but never more than [limit]. [domains] holds the still possible values of each cell as bits.
 * [narrow] removes values that break a rule and returns false when some cell has none left; it is called after every guess.
 */
fun countAnswers(domains: IntArray, limit: Int = 2, rng: Random? = null, found: ((IntArray) -> Unit)? = null, narrow: (IntArray) -> Boolean): Int {
    var n = 0
    fun go(d: IntArray) {
        if (!narrow(d)) return
        var best = -1; var few = 99
        for (i in d.indices) { val c = d[i].countOneBits(); if (c == 0) return; if (c in 2 until few) { few = c; best = i } }
        if (best < 0) { n++; found?.invoke(d); return }
        val values = bitsOf(d[best]).let { if (rng != null) it.shuffled(rng) else it }
        for (b in values) { if (n >= limit) return; val e = d.copyOf(); e[best] = 1 shl b; go(e) }
    }
    go(domains.copyOf()); return n
}

/** The places of the set bits, lowest first. */
fun bitsOf(mask: Int): List<Int> = buildList { var m = mask; while (m != 0) { add(m.countTrailingZeroBits()); m = m and (m - 1) } }
