package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Memory Grid: some tiles light up, then go dark; tap them back. A clean round adds a tile, a slip takes one away.
 * [phase] 0 showing the pattern, 1 tapping it back, 2 the round is over and the answer is shown.
 * [turned] means the grid turns a quarter clockwise after the pattern is shown, so the taps must follow the turn.
 */
@Serializable
data class GridState(
    val level: Int = 1,
    val endless: Boolean = false,
    val seed: Int = 1,
    val round: Int = 0,
    val tiles: Int = 3,
    val pattern: List<Int> = emptyList(),
    val turned: Boolean = false,
    val found: List<Int> = emptyList(),
    val misses: List<Int> = emptyList(),
    val phase: Int = 0,
    val results: List<Int> = emptyList(),
    val score: Int = 0,
    val bestTiles: Int = 0,
    val settled: Boolean = false,
)

object MemoryGrid {
    const val Rounds = 8
    const val MaxMisses = 3
    const val Goal = 5

    /** How many tiles a level starts with. */
    fun startTiles(level: Int) = (3 + (level - 1) / 2).coerceAtMost(14)
    /** The side of the grid for a number of tiles: about a third of the cells light up. */
    fun side(tiles: Int) = when { tiles <= 3 -> 3; tiles <= 5 -> 4; tiles <= 8 -> 5; tiles <= 11 -> 6; tiles <= 15 -> 7; else -> 8 }
    /** From level 8 some rounds turn the grid after the pattern is shown; more of them as levels rise. */
    fun turns(level: Int, endless: Boolean, round: Int, seed: Int): Boolean {
        val chance = if (endless) 25 else when { level < 8 -> 0; level < 14 -> 30; else -> 50 }
        return chance > 0 && Random(seed * 31 + round * 977).nextInt(100) < chance
    }
    /** How long the pattern stays lit, in milliseconds. */
    fun showFor(tiles: Int) = 900 + tiles * 140

    fun new(level: Int): GridState = deal(GridState(level = level, seed = levelSeed(level, 613), tiles = startTiles(level)))
    fun endless(seed: Int): GridState = deal(GridState(endless = true, seed = seed, tiles = 3))

    /** Lights a fresh pattern for the current round. */
    fun deal(s: GridState): GridState {
        val n = side(s.tiles); val r = Random(s.seed * 7919 + s.round * 104729 + s.tiles)
        val cells = (0 until n * n).shuffled(r).take(s.tiles).sorted()
        return s.copy(pattern = cells, turned = turns(s.level, s.endless, s.round, s.seed), found = emptyList(), misses = emptyList(), phase = 0)
    }

    /** Where a cell of the pattern sits once the grid has turned a quarter clockwise. */
    fun turn(cell: Int, n: Int): Int { val row = cell / n; val col = cell % n; return col * n + (n - 1 - row) }
    /** The cells to tap back, as the grid now stands. */
    fun targets(s: GridState): List<Int> { val n = side(s.tiles); return if (s.turned) s.pattern.map { turn(it, n) } else s.pattern }

    fun recall(s: GridState) = if (s.phase == 0) s.copy(phase = 1) else s

    /** Any cell may be tapped. A right one stays lit; a wrong one is marked. Three wrong taps end the round. Taps on marked cells change nothing. */
    fun tap(s: GridState, cell: Int): GridState {
        if (s.phase != 1 || s.settled || cell in s.found || cell in s.misses) return s
        val t = targets(s)
        return if (cell in t) {
            val f = s.found + cell
            if (f.size == t.size) finish(s.copy(found = f)) else s.copy(found = f)
        } else {
            val m = s.misses + cell
            if (m.size >= MaxMisses) finish(s.copy(misses = m)) else s.copy(misses = m)
        }
    }

    private fun finish(s: GridState): GridState {
        val clean = s.misses.isEmpty() && s.found.size == s.pattern.size
        val gain = if (clean) s.tiles * 10 else s.found.size * 2
        return s.copy(phase = 2, results = s.results + (if (clean) 1 else 0), score = s.score + gain, bestTiles = if (clean) maxOf(s.bestTiles, s.tiles) else s.bestTiles)
    }

    fun lastClean(s: GridState) = s.results.lastOrNull() == 1
    fun levelDone(s: GridState) = !s.endless && s.phase == 2 && s.results.size >= Rounds

    /** On to the next round: one more tile after a clean round, one fewer after a slip. */
    fun next(s: GridState): GridState {
        if (s.phase != 2 || levelDone(s)) return s
        val tiles = if (lastClean(s)) minOf(s.tiles + 1, 20) else maxOf(3, s.tiles - 1)
        return deal(s.copy(round = s.round + 1, tiles = tiles))
    }

    fun cleanCount(s: GridState) = s.results.count { it == 1 }
    fun won(s: GridState) = cleanCount(s) >= Goal
    fun stars(s: GridState) = when (cleanCount(s)) { Rounds -> 3; Rounds - 1 -> 2; else -> 1 }
    fun praise(s: GridState) = when (stars(s)) { 3 -> "A perfect memory!"; 2 -> "Sharp memory!"; else -> "Well remembered!" }
}
