package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Tubes hold up to four layers, bottom first. A layer is a colour number from 0. */
@Serializable
data class LiquidSortState(
    val level: Int,
    val tubes: List<List<Int>>,
    val colours: Int,
    val moves: Int = 0,
    /** The best way the solver found when the puzzle was made. */
    val par: Int = 0,
    val past: List<LiquidPour> = emptyList(),
    val extra: Int = 1,
    val hints: Int = 5,
    val helps: Int = 0,
    val seed: Int = 1,
    val endless: Boolean = false,
    /** Endless: puzzles solved and points so far. */
    val solved: Int = 0,
    val score: Int = 0,
    /** The rest of a way that ends well, for hints. Forgotten as soon as the player goes another way. */
    val plan: List<LiquidPour> = emptyList()
)

@Serializable
data class LiquidPour(val from: Int, val to: Int, val count: Int)

object LiquidSort {
    const val DEPTH = 4
    const val MAX_COLOURS = 12

    fun coloursFor(level: Int): Int = when {
        level <= 1 -> 2; level <= 3 -> 3; level <= 6 -> 4; level <= 11 -> 5; level <= 18 -> 6; level <= 28 -> 7; level <= 42 -> 8; level <= 60 -> 9
        else -> 9 + (level / 7) % 4 // from here on the sizes change like the weather
    }.let { if (level > 8 && level % 5 == 0) it - 1 else it } // every fifth one is a breather

    /** Every puzzle is solved here before anybody sees it. */
    fun new(level: Int, seed: Int, endless: Boolean = false, solved: Int = 0, score: Int = 0): LiquidSortState {
        val hard = if (endless) 4 + solved else level; val n = coloursFor(hard).coerceIn(2, MAX_COLOURS)
        var turn = 0
        while (true) {
            val rng = Random(seed * 7919L + level * 104729L + solved * 613L + turn * 31L)
            val all = (0 until n * DEPTH).map { it / DEPTH }.shuffled(rng); val names = (0 until maxOf(6, n)).shuffled(rng).take(n)
            val tubes = all.map { names[it] }.chunked(DEPTH) + List(if (n == 2) 1 else 2) { emptyList() }
            turn++
            if (tubes.any { full(it) }) continue
            val way = solve(tubes) ?: continue
            return LiquidSortState(level, tubes, n, par = way.size, seed = seed, endless = endless, solved = solved, score = score)
        }
    }

    fun full(t: List<Int>) = t.size == DEPTH && t.all { it == t[0] }
    fun won(s: LiquidSortState) = s.tubes.all { it.isEmpty() || full(it) }
    /** Equal layers on top, which move together. */
    fun top(t: List<Int>): Int { var n = 0; while (n < t.size && t[t.size - 1 - n] == t.last()) n++; return n }
    /** How many layers would move, 0 when the pour is not allowed. */
    fun fits(tubes: List<List<Int>>, a: Int, b: Int): Int {
        if (a == b) return 0; val f = tubes[a]; val t = tubes[b]; if (f.isEmpty() || t.size == DEPTH || t.isNotEmpty() && t.last() != f.last()) return 0
        return minOf(top(f), DEPTH - t.size)
    }
    private fun moved(tubes: List<List<Int>>, a: Int, b: Int, n: Int): List<List<Int>> { val c = tubes[a].last(); return tubes.mapIndexed { i, t -> when (i) { a -> t.dropLast(n); b -> t + List(n) { c }; else -> t } } }

    fun pour(s: LiquidSortState, a: Int, b: Int): LiquidSortState? { val n = fits(s.tubes, a, b); return if (n == 0) null else s.copy(tubes = moved(s.tubes, a, b, n), moves = s.moves + 1, past = (s.past + LiquidPour(a, b, n)).takeLast(200), plan = if (s.plan.firstOrNull().let { it?.from == a && it.to == b }) s.plan.drop(1) else emptyList()) }
    fun undo(s: LiquidSortState): LiquidSortState? { val p = s.past.lastOrNull() ?: return null; return s.copy(tubes = moved(s.tubes, p.to, p.from, p.count), moves = (s.moves - 1).coerceAtLeast(0), past = s.past.dropLast(1), plan = emptyList()) }
    fun addTube(s: LiquidSortState): LiquidSortState? = if (s.extra <= 0) null else s.copy(tubes = s.tubes + listOf(emptyList()), extra = s.extra - 1, helps = s.helps + 1, plan = emptyList())
    /** True when at least one pour changes anything worth changing. */
    fun canGoOn(s: LiquidSortState) = useful(s.tubes).isNotEmpty()

    /** Finds a way that ends well and keeps it, so that one hint after another really arrives. From a dead end there is none. */
    fun planned(s: LiquidSortState): LiquidSortState? = if (s.plan.isNotEmpty()) s else solve(s.tubes)?.takeIf { it.isNotEmpty() }?.let { s.copy(plan = it) }

    /** Pours that lead somewhere: never a single-coloured tube into an empty one, never two empty tubes for the same thing. */
    private fun useful(tubes: List<List<Int>>): List<LiquidPour> {
        val out = ArrayList<LiquidPour>(); for (a in tubes.indices) {
            val f = tubes[a]; if (f.isEmpty() || full(f)) continue; val one = top(f) == f.size; var emptySeen = false
            for (b in tubes.indices) { val n = fits(tubes, a, b); if (n == 0) continue; if (tubes[b].isEmpty()) { if (one || emptySeen) continue; emptySeen = true }; out += LiquidPour(a, b, n) }
        }
        return out
    }

    /** Looks for a way to the end, the most promising pours first. Null means there is none, or it is too well hidden to be fair. */
    fun solve(start: List<List<Int>>, most: Int = 60_000): List<LiquidPour>? {
        fun done(t: List<List<Int>>) = t.all { it.isEmpty() || full(it) }
        val seen = HashSet<String>(); val way = ArrayList<LiquidPour>(); var looked = 0
        fun name(t: List<List<Int>>) = t.map { x -> x.joinToString("") { ('a' + it).toString() } }.sorted().joinToString("|")
        fun worth(t: List<List<Int>>, p: LiquidPour): Int { val f = t[p.from]; val g = t[p.to]; return (if (g.size + p.count == DEPTH && top(g) == g.size) 60 else 0) + (if (g.isNotEmpty()) 20 else -20) + (if (p.count == top(f)) 10 else -15) + (if (p.count == f.size) 25 else 0) + (if (f.size > p.count && t.any { o -> o.isNotEmpty() && o !== f && o.size < DEPTH && o.last() == f[f.size - 1 - p.count] }) 8 else 0) }
        fun go(t: List<List<Int>>): Boolean {
            if (done(t)) return true; if (!seen.add(name(t)) || ++looked > most || way.size > 220) return false
            for (p in useful(t).sortedByDescending { worth(t, it) }) { way += p; if (go(moved(t, p.from, p.to, p.count))) return true; way.removeAt(way.lastIndex); if (looked > most) return false }
            return false
        }
        return if (go(start)) way.toList() else null
    }

    fun points(s: LiquidSortState) = (s.colours * 60 + (s.par * 2 - s.moves).coerceIn(0, 60) * 5 - s.helps * 20).coerceAtLeast(100)
    fun stars(s: LiquidSortState) = when { s.helps == 0 && s.moves <= s.par + s.colours / 2 + 2 -> 3; s.helps <= 2 && s.moves <= s.par * 2 -> 2; else -> 1 }
}
