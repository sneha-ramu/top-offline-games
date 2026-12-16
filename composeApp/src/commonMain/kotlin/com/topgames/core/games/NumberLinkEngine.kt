package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** [power] 1 shows 2, 2 shows 4 and so on. [id] stays while the marble falls. */
@Serializable
data class LinkBead(val id: Int, val power: Int)

@Serializable
data class NumberLinkState(
    val level: Int,
    /** Row by row from the top. */
    val board: List<LinkBead>,
    val cols: Int = 5,
    val rows: Int = 7,
    val goal: Int = 0,
    val count: Int = 1,
    /** New marbles are between these two powers. */
    val low: Int = 1,
    val high: Int = 4,
    val score: Int = 0,
    val moves: Int = 0,
    val par: Int = 0,
    val top: Int = 1,
    val nextId: Int = 1,
    val undos: Int = 5,
    val hints: Int = 5,
    val mixes: Int = 2,
    val helps: Int = 0,
    val seed: Int = 1,
    val endless: Boolean = false,
    val past: List<List<LinkBead>> = emptyList(),
    val pastScores: List<Int> = emptyList()
)

class LinkMove(
    val state: NumberLinkState, val chain: List<Int>, val made: LinkBead, val madeAt: Int,
    /** id -> row it falls from, above the board for new ones. */
    val from: Map<Int, Int>,
    /** Where the new marble lies after the fall. */
    val restsAt: Int, val points: Int, val raised: Boolean
)

object NumberLink {
    class Plan(val goal: Int, val count: Int, val cols: Int, val rows: Int, val low: Int, val high: Int)

    fun plan(level: Int): Plan = when (level) {
        1 -> Plan(5, 2, 5, 6, 1, 2); 2 -> Plan(6, 2, 5, 6, 1, 2); 3 -> Plan(7, 2, 5, 7, 1, 3); 4 -> Plan(6, 4, 5, 7, 1, 3); 5 -> Plan(8, 1, 5, 7, 1, 4); 6 -> Plan(7, 3, 5, 7, 1, 5); 7 -> Plan(9, 1, 5, 7, 1, 5); 8 -> Plan(8, 2, 6, 7, 1, 5)
        // Later the numbers grow, so a level stays about as long and never looks the same.
        else -> { val up = ((level - 9) / 6).coerceAtMost(12); when (level % 6) { 3 -> Plan(9 + up, 2, 5, 7, 1 + up, 5 + up); 4 -> Plan(10 + up, 1, 5, 7, 1 + up, 5 + up); 5 -> Plan(8 + up, 4, 6, 7, 1 + up, 5 + up); 0 -> Plan(10 + up, 1, 6, 7, 1 + up, 5 + up); 1 -> Plan(9 + up, 1, 4, 6, 1 + up, 4 + up); else -> Plan(9 + up, 3, 5, 8, 1 + up, 5 + up) } }
    }

    fun new(level: Int, seed: Int, endless: Boolean = false): NumberLinkState {
        val p = if (endless) Plan(0, 1, 5, 7, 1, 4) else plan(level); val rng = Random(seed * 37L + level); var id = 1
        val board = List(p.cols * p.rows) { LinkBead(id++, draw(p.low, p.high, rng)) }
        val s = NumberLinkState(level, paired(board, p.cols, rng), p.cols, p.rows, p.goal, p.count, p.low, p.high, top = board.maxOf { it.power }, nextId = id, seed = seed, endless = endless)
        if (endless) return s
        val tries = (1..3).map { k -> var x = s.copy(seed = seed + k * 17); while (!won(x) && x.moves < 220) x = link(x, best(x, 500))!!.state; x.moves }
        return s.copy(par = (tries.average()).roundToInt().coerceAtLeast(if (level <= 4) 7 else 5))
    }

    private fun draw(low: Int, high: Int, rng: Random): Int { var p = low; while (p < high && rng.nextFloat() < .56f) p++; return p }
    fun near(a: Int, b: Int, cols: Int) = a != b && abs(a / cols - b / cols) <= 1 && abs(a % cols - b % cols) <= 1
    private fun around(i: Int, cols: Int, rows: Int): List<Int> { val out = ArrayList<Int>(8); for (dy in -1..1) for (dx in -1..1) { val x = i % cols + dx; val y = i / cols + dy; if ((dx != 0 || dy != 0) && x in 0 until cols && y in 0 until rows) out += y * cols + x }; return out }
    fun hasPair(b: List<LinkBead>, cols: Int) = b.indices.any { i -> around(i, cols, b.size / cols).any { b[it].power == b[i].power } }
    /** Makes sure that there is always something to link. */
    private fun paired(b: List<LinkBead>, cols: Int, rng: Random, may: (Int) -> Boolean = { true }): List<LinkBead> { if (hasPair(b, cols)) return b; val i = b.indices.filter(may).ifEmpty { b.indices.toList() }.random(rng); val o = around(i, cols, b.size / cols).minBy { b[it].power }; return b.toMutableList().also { it[i] = it[i].copy(power = b[o].power) } }

    /** May [next] follow this chain? The first two are equal, after that equal or double. */
    fun fits(s: NumberLinkState, chain: List<Int>, next: Int): Boolean {
        if (next in chain) return false; val last = chain.lastOrNull() ?: return true; if (!near(last, next, s.cols)) return false
        val a = s.board[last].power; val b = s.board[next].power; return b == a || chain.size >= 2 && b == a + 1
    }
    /** What a chain becomes: its sum, rounded up to the next number of the game. */
    fun result(s: NumberLinkState, chain: List<Int>): Int { val sum = chain.sumOf { 1L shl s.board[it].power }; var p = 1; while ((1L shl p) < sum) p++; return p }

    fun won(s: NumberLinkState) = !s.endless && s.board.count { it.power >= s.goal } >= s.count
    fun stars(s: NumberLinkState) = when { s.moves <= s.par * 1.15f + 1 && s.helps <= 1 -> 3; s.moves <= s.par * 1.8f + 2 -> 2; else -> 1 }
    fun points(s: NumberLinkState) = (100 + (s.par * 2 - s.moves).coerceIn(0, 100) * 5 + s.goal * 20).coerceAtLeast(100)

    fun link(s: NumberLinkState, chain: List<Int>): LinkMove? {
        if (chain.size < 2 || chain.distinct().size != chain.size) return null; for (i in 1 until chain.size) if (!fits(s, chain.take(i), chain[i])) return null
        val rng = Random(s.seed * 1_000_003L + s.moves * 7919L + s.nextId * 13L); var id = s.nextId; val power = result(s, chain); val at = chain.last(); val made = LinkBead(id++, power); val top = maxOf(s.top, power)
        // In endless the small numbers leave for good as the big ones grow.
        val low = if (s.endless) maxOf(s.low, top - 9) else s.low; val high = if (s.endless) maxOf(s.high, (low + 4)) else s.high; val raised = low > s.low
        val rest = s.board.toMutableList<LinkBead?>(); chain.forEach { rest[it] = null }; rest[at] = made; val from = HashMap<Int, Int>(); val out = arrayOfNulls<LinkBead>(s.board.size); val fresh = HashSet<Int>()
        for (c in 0 until s.cols) { var y = s.rows - 1; for (r in s.rows - 1 downTo 0) rest[r * s.cols + c]?.let { b -> if (r != y) from[b.id] = r; out[y * s.cols + c] = if (b.power < low) b.copy(power = low) else b; y-- }; val gap = y + 1; for (r in y downTo 0) { val b = LinkBead(id++, draw(low, high, rng)); from[b.id] = r - gap; out[r * s.cols + c] = b; fresh += r * s.cols + c } }
        val board = paired(out.map { it!! }, s.cols, rng) { it in fresh }; val points = 1 shl power.coerceAtMost(24)
        return LinkMove(s.copy(board = board, low = low, high = high, score = (s.score + points).coerceAtMost(1_900_000_000), moves = s.moves + 1, top = top, nextId = id, past = (s.past + listOf(s.board)).takeLast(5), pastScores = (s.pastScores + s.score).takeLast(5)), chain, made, at, from, board.indexOfFirst { it.id == made.id }, points, raised)
    }
    fun undo(s: NumberLinkState): NumberLinkState? { val b = s.past.lastOrNull() ?: return null; if (s.undos <= 0) return null; return s.copy(board = b, score = s.pastScores.lastOrNull() ?: s.score, moves = (s.moves - 1).coerceAtLeast(0), undos = s.undos - 1, helps = s.helps + 1, past = s.past.dropLast(1), pastScores = s.pastScores.dropLast(1)) }
    fun mix(s: NumberLinkState): NumberLinkState? { if (s.mixes <= 0) return null; val rng = Random(s.seed * 131L + s.moves + s.mixes * 7L); val sorted = s.board.sortedBy { it.power + rng.nextFloat() * 1.6f }; val n = s.cols; val snake = s.board.indices.map { i -> val r = i / n; r * n + if (r % 2 == 0) i % n else n - 1 - i % n }; val out = s.board.toMutableList(); sorted.forEachIndexed { i, b -> out[snake[i]] = b }; return s.copy(board = paired(out, n, rng), mixes = s.mixes - 1, helps = s.helps + 1, past = emptyList(), pastScores = emptyList()) }

    /** The chain with the biggest result found within [most] looks. */
    fun best(s: NumberLinkState, most: Int = 4000): List<Int> {
        var top: List<Int> = emptyList(); var worth = -1.0; val each = (most / s.board.size).coerceAtLeast(20); val sides = s.board.indices.map { around(it, s.cols, s.rows) }
        for (i in s.board.indices) { var looked = 0; val chain = ArrayList<Int>(); val used = BooleanArray(s.board.size)
            fun go(c: Int, sum: Long) { chain += c; used[c] = true; looked++; if (chain.size >= 2) { var p = 1; while ((1L shl p) < sum) p++; val v = p * 10.0 + (1L shl p) / sum.toDouble() * 4 - (if (p == s.board[chain.last()].power) 30 else 0) + chain.size * .4; if (v > worth) { worth = v; top = chain.toList() } }
                if (looked < each) for (n in sides[c]) if (!used[n]) { val a = s.board[c].power; val b = s.board[n].power; if (b == a || chain.size >= 2 && b == a + 1) go(n, sum + (1L shl b)) }; chain.removeAt(chain.lastIndex); used[c] = false }
            go(i, 1L shl s.board[i].power) }
        return top
    }
}
