package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Hex on a rhombus of [size] by [size] cells. Red (side 0) joins the top edge to the bottom, Blue (side 1) the left edge to the right.
 * Red always moves first; [youRed] says which colour the person has. [moves] are cell numbers (row * size + column), or
 * [HexBridges.SWAP] as the second move when the swap rule is on: the first red stone is mirrored and turns blue, and Red moves again.
 */
@Serializable
data class HexBridgesState(
    val level: Int,
    val size: Int = 7,
    val moves: List<Int> = emptyList(),
    val youRed: Boolean = true,
    val swapRule: Boolean = false,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** A position: cells hold -1 (empty), 0 (red) or 1 (blue). */
class HexBridgesBoard(val n: Int) {
    val cells = IntArray(n * n) { -1 }
    var turn = 0
    var count = 0
    fun copy() = HexBridgesBoard(n).also { it.cells.indices.forEach { i -> it.cells[i] = cells[i] }; it.turn = turn; it.count = count }
    fun play(c: Int) { cells[c] = turn; turn = 1 - turn; count++ }
    fun swap() { val c = cells.indexOfFirst { it == 0 }; cells[c] = -1; cells[(c % n) * n + c / n] = 1; turn = 0 }
    fun empty() = cells.indices.filter { cells[it] < 0 }
    /** The side that has joined its two edges, or -1. */
    fun winner(): Int = if (HexBridges.joins(this, 0)) 0 else if (HexBridges.joins(this, 1)) 1 else -1
}

object HexBridges {
    const val SWAP = 9999

    private val neighbourCache = HashMap<Int, Array<IntArray>>()
    fun neighbours(n: Int): Array<IntArray> = neighbourCache.getOrPut(n) {
        Array(n * n) { c -> val r = c / n; val q = c % n
            listOf(-1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0).mapNotNull { (dr, dq) -> val rr = r + dr; val qq = q + dq; if (rr in 0 until n && qq in 0 until n) rr * n + qq else null }.toIntArray() }
    }
    /** For each cell and each of its neighbours, the cells next to both (two inside the board, fewer at the edge). */
    private val commonCache = HashMap<Int, Array<Array<IntArray>>>()
    private fun common(n: Int): Array<Array<IntArray>> = commonCache.getOrPut(n) { val nb = neighbours(n); Array(n * n) { x -> Array(nb[x].size) { k -> val y = nb[x][k]; nb[x].filter { it in nb[y] }.toIntArray() } } }

    /** True when [side]'s stones join its two edges. */
    fun joins(b: HexBridgesBoard, side: Int): Boolean = path(b, side) != null
    /** The shortest line of [side]'s stones from one of its edges to the other, or null. */
    fun path(b: HexBridgesBoard, side: Int): List<Int>? {
        val n = b.n; val nb = neighbours(n); val from = IntArray(n * n) { -2 }; val queue = IntArray(n * n); var h = 0; var t = 0
        for (k in 0 until n) { val c = if (side == 0) k else k * n; if (b.cells[c] == side) { from[c] = -1; queue[t++] = c } }
        while (h < t) { val c = queue[h++]
            if (if (side == 0) c / n == n - 1 else c % n == n - 1) { val out = ArrayList<Int>(); var x = c; while (x >= 0) { out += x; x = from[x] }; return out }
            for (m in nb[c]) if (from[m] == -2 && b.cells[m] == side) { from[m] = c; queue[t++] = m } }
        return null
    }

    fun board(s: HexBridgesState): HexBridgesBoard { val b = HexBridgesBoard(s.size); for (m in s.moves) if (m == SWAP) b.swap() else b.play(m); return b }
    /** Which colour made each move (0 red, 1 blue). */
    fun movers(s: HexBridgesState): List<Int> { var t = 0; return s.moves.map { m -> val who = t; t = if (m == SWAP) 0 else 1 - t; who } }
    fun canSwap(s: HexBridgesState) = s.swapRule && s.moves.size == 1
    fun personSide(s: HexBridgesState) = if (s.youRed) 0 else 1

    // ==================== THE COMPUTER ====================

    /** A playout: fills the board at random, answering any break into a bridge, and says who won. */
    private class Playout(val n: Int) {
        val nb = neighbours(n); val cm = common(n); val order = IntArray(n * n); val at = IntArray(n * n); val cells = IntArray(n * n)
        val seen = BooleanArray(n * n); val queue = IntArray(n * n)
        fun run(start: HexBridgesBoard, first: Int, rng: Random): Int {
            var k = 0; for (c in 0 until n * n) { cells[c] = start.cells[c]; if (cells[c] < 0) { order[k] = c; at[c] = k; k++ } }
            for (i in k - 1 downTo 1) { val j = rng.nextInt(i + 1); val a = order[i]; order[i] = order[j]; order[j] = a; at[order[i]] = i; at[order[j]] = j }
            var turn = start.turn; var pos = 0; var last = first
            while (pos < k) {
                var pick = -1
                if (last >= 0) { val xs = nb[last]; for (q in xs.indices) { val y = xs[q]; if (cells[y] >= 0) continue; val two = cm[last][q]; if (two.size == 2 && cells[two[0]] == turn && cells[two[1]] == turn) { pick = y; break } } }
                if (pick < 0) pick = order[pos] else { val j = at[pick]; val a = order[pos]; order[pos] = pick; order[j] = a; at[a] = j; at[pick] = pos }
                cells[pick] = turn; pos++; last = pick; turn = 1 - turn
            }
            // The board is full, so exactly one side has joined its edges: check red.
            seen.fill(false); var h = 0; var t = 0
            for (q in 0 until n) if (cells[q] == 0) { seen[q] = true; queue[t++] = q }
            while (h < t) { val c = queue[h++]; if (c / n == n - 1) return 0; for (m in nb[c]) if (!seen[m] && cells[m] == 0) { seen[m] = true; queue[t++] = m } }
            return 1
        }
    }
    private class Node(val move: Int, val player: Int, val parent: Node?) {
        var kids: Array<Node>? = null; var n = 0; var w = 0f
        var amafN = IntArray(0); var amafW = FloatArray(0)
    }

    class Plan(val careless: Float, val runs: Int, val ms: Int, val sure: Boolean)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .93f, 3 to .55f, 5 to .25f, 8 to .06f, 10 to 0f),
        runs = rise(level, 1 to 4f, 4 to 150f, 8 to 600f, 13 to 2000f, 19 to 6000f, 25 to 14000f, 32 to 30000f, 40 to 60000f).toInt(),
        ms = rise(level, 1 to 200f, 20 to 700f, 40 to 1400f).toInt(),
        sure = level >= 3
    )

    /** The computer's move for the side to move: Monte Carlo tree search with all-moves-as-first, on random fills of the board. */
    fun think(b: HexBridgesBoard, strength: Int, salt: Int, stop: () -> Boolean = { false }): Int {
        val empty = b.empty(); val rng = Random(salt * 7919 + b.count * 104729); val p = plan(strength)
        if (empty.size == 1) return empty[0]
        if (rng.nextFloat() < p.careless) return empty[rng.nextInt(empty.size)]
        if (p.sure) {
            // Win at once, or stop a win at once.
            for (c in empty) { b.cells[c] = b.turn; val w = joins(b, b.turn); b.cells[c] = -1; if (w) return c }
            val threats = empty.filter { c -> b.cells[c] = 1 - b.turn; val w = joins(b, 1 - b.turn); b.cells[c] = -1; w }
            if (threats.size == 1) return threats[0]
        }
        if (b.count == 0) { val m = b.n / 2; return m * b.n + m }
        val n = b.n; val play = Playout(n); val root = Node(-1, 1 - b.turn, null); val clock = SearchClock(p.ms, stop)
        val work = b.copy(); val path = ArrayList<Node>(64); val k = 600f
        var runs = 0
        while (runs < p.runs && !(runs and 63 == 0 && runs > 0 && clock.late())) {
            // Walk down from the root.
            for (c in 0 until n * n) work.cells[c] = b.cells[c]; work.turn = b.turn; path.clear(); path += root; var node = root
            while (true) {
                if (node.kids == null) {
                    if (node !== root && node.n == 0) break
                    val e = (0 until n * n).filter { work.cells[it] < 0 }; val parent = node
                    node.kids = Array(e.size) { Node(e[it], work.turn, parent) }; node.amafN = IntArray(e.size); node.amafW = FloatArray(e.size)
                }
                val kids = node.kids!!
                if (kids.isEmpty()) break
                var best = 0; var bv = -1f; val logN = ln((node.n + 1).toFloat())
                for (i in kids.indices) { val c = kids[i]; val q = if (c.n > 0) c.w / c.n else .5f; val an = node.amafN[i]; val aq = if (an > 0) node.amafW[i] / an else .5f
                    val beta = sqrt(k / (3f * c.n + k)); val v = (1 - beta) * q + beta * aq + .25f * sqrt(logN / (c.n + 1)); if (v > bv) { bv = v; best = i } }
                node = kids[best]; work.cells[node.move] = work.turn; work.turn = 1 - work.turn; path += node
                if (node.n == 0) break
            }
            val winner = play.run(work, node.move, rng)
            val colours = play.cells
            for (x in path) { x.n++; if (winner == x.player) x.w += 1f
                val kids = x.kids ?: continue; val mover = 1 - x.player
                for (i in kids.indices) if (colours[kids[i].move] == mover) { x.amafN[i]++; if (winner == mover) x.amafW[i] += 1f } }
            runs++
        }
        val kids = root.kids ?: return empty[rng.nextInt(empty.size)]
        return kids.maxByOrNull { it.n * 1000f + (if (it.n > 0) it.w / it.n else 0f) }!!.move
    }
    fun think(s: HexBridgesState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s)
        if (canSwap(s) && wantsSwap(s, b, strength)) return SWAP
        if (s.swapRule && s.moves.isEmpty()) {
            // A fair opening under the swap rule: a cell on the outer ring, away from the corners, that is not worth swapping.
            val n = s.size; val ring = (0 until n * n).filter { c -> val r = c / n; val q = c % n; (r == 0 || r == n - 1 || q == 0 || q == n - 1) && r + q in 2..2 * n - 4 && !(r == 0 && q == n - 1) && !(r == n - 1 && q == 0) }
            return ring[Random(s.seed).nextInt(ring.size)]
        }
        return think(b, strength, s.seed + s.moves.size * 31, stop)
    }
    /** Under the swap rule the computer takes over a first stone that is too strong: one away from the edges. */
    fun wantsSwap(s: HexBridgesState, b: HexBridgesBoard, strength: Int): Boolean {
        val c = s.moves[0]; val r = c / s.size; val q = c % s.size; val n = s.size
        val central = r in 1 until n - 1 && q in 1 until n - 1 && !(r + q <= 1 || r + q >= 2 * n - 3)
        if (strength < 5) return Random(s.seed).nextFloat() < .4f && central
        return central
    }
    fun hint(s: HexBridgesState, stop: () -> Boolean = { false }): Int { val b = board(s); return think(b, 26, s.seed + 77, stop) }

    fun sizeFor(level: Int) = when { level < 10 -> 7; level < 25 -> 9; else -> 11 }
    fun play(s: HexBridgesState, c: Int) = s.copy(moves = s.moves + c)
    fun undo(s: HexBridgesState): HexBridgesState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val who = movers(s); val me = personSide(s)
        // The person's colour can change hands with a swap; undo back to before the person's last move.
        var i = who.lastIndexOf(me); if (i < 0) return s
        return s.copy(moves = s.moves.take(i), helps = s.helps + 1)
    }
    fun canUndo(s: HexBridgesState) = if (s.friend) s.moves.isNotEmpty() else movers(s).contains(personSide(s))
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false, swapRule: Boolean = false, strength: Int = level) =
        HexBridgesState(level, size = sizeFor(if (endless) strength else level), youRed = friend || level % 2 == 1 || level == 2, swapRule = swapRule, seed = seed, endless = endless, friend = friend, strength = strength)
    fun stars(s: HexBridgesState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: HexBridgesState, level: Int = s.level) = 150 + level * 40 + s.size * 10 - s.helps.coerceAtMost(8) * 15
}
