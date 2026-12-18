package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Nine men's morris. 24 points on three squares: ring r (0 outer, 1 middle, 2 inner), place k clockwise from the top left
 * (0 top left, 1 top middle, 2 top right, 3 right middle, 4 bottom right, 5 bottom middle, 6 bottom left, 7 left middle); point = r * 8 + k.
 * Each side places nine pieces, then slides them along the lines; with three left a side may fly anywhere.
 * Three in a line (a mill) takes one rival piece. Fewer than three pieces, or no move, loses.
 * A game is the list of whole turns, each one Int: see [Mill.code].
 */
@Serializable
data class MillState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** The colour at the bottom: 1 light (moves first), 2 dark. */
    val you: Int = 1,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** A position, replayed from the moves. */
class MillBoard {
    val cells = IntArray(24)
    /** Pieces still to place, by colour (index 1 and 2). */
    val hand = intArrayOf(0, 9, 9)
    val onBoard = intArrayOf(0, 0, 0)
    var turn = 1
    /** Turns since the last piece was taken (counted once both sides are moving). */
    var quiet = 0
    val seen = HashMap<Long, Int>()
    var repeated = 0

    fun copy(): MillBoard { val b = MillBoard(); cells.copyInto(b.cells); hand.copyInto(b.hand); onBoard.copyInto(b.onBoard); b.turn = turn; b.quiet = quiet; return b }
    fun left(c: Int) = hand[c] + onBoard[c]
    fun placing(c: Int = turn) = hand[c] > 0
    fun flying(c: Int = turn) = hand[c] == 0 && onBoard[c] == 3
    fun key(): Long { var k = turn.toLong(); for (p in 0 until 24) k = k * 3 + cells[p]; return k * 31 + hand[1] * 10 + hand[2] }
}

object Mill {
    /** Neighbours along the lines. */
    val Near: Array<IntArray> = Array(24) { p -> val r = p / 8; val k = p % 8
        buildList { add(r * 8 + (k + 1) % 8); add(r * 8 + (k + 7) % 8); if (k % 2 == 1) { if (r > 0) add(p - 8); if (r < 2) add(p + 8) } }.toIntArray() }
    /** All sixteen lines of three. */
    val Lines: List<IntArray> = buildList {
        for (r in 0..2) for (s in 0..3) { val a = s * 2; add(intArrayOf(r * 8 + a, r * 8 + a + 1, r * 8 + (a + 2) % 8)) }
        for (k in listOf(1, 3, 5, 7)) add(intArrayOf(k, 8 + k, 16 + k))
    }
    val LinesAt: Array<List<IntArray>> = Array(24) { p -> Lines.filter { p in it } }

    /** One whole turn: from (-1 when placing), to, and the rival piece taken (-1 if none). */
    fun code(from: Int, to: Int, take: Int = -1) = (from + 1) * 625 + to * 25 + (take + 1)
    fun from(m: Int) = m / 625 - 1
    fun to(m: Int) = m / 25 % 25
    fun take(m: Int) = m % 25 - 1

    fun inMill(cells: IntArray, p: Int): Boolean { val c = cells[p]; if (c == 0) return false; for (l in LinesAt[p]) if (cells[l[0]] == c && cells[l[1]] == c && cells[l[2]] == c) return true; return false }
    /** Whether moving [from] (or placing, -1) to [to] closes a line for the side to move. */
    fun closes(b: MillBoard, from: Int, to: Int): Boolean {
        val me = b.turn; for (l in LinesAt[to]) { var ok = true; for (q in l) if (q != to && (b.cells[q] != me || q == from)) { ok = false; break }; if (ok) return true }; return false
    }
    /** Rival pieces that may be taken: any not in a mill, or any at all when every one is in a mill. */
    fun takeable(cells: IntArray, rival: Int): List<Int> {
        val all = (0 until 24).filter { cells[it] == rival }; val free = all.filter { !inMill(cells, it) }
        return free.ifEmpty { all }
    }

    fun apply(b: MillBoard, m: Int) {
        val f = from(m); val t = to(m); val k = take(m); val me = b.turn; val you = 3 - me
        if (f < 0) { b.hand[me]--; b.onBoard[me]++ } else b.cells[f] = 0
        b.cells[t] = me
        if (k >= 0) { b.cells[k] = 0; b.onBoard[you]-- }
        b.quiet = if (k >= 0 || b.hand[1] + b.hand[2] > 0) 0 else b.quiet + 1
        b.turn = you
        val key = b.key(); val n = (b.seen[key] ?: 0) + 1; b.seen[key] = n; if (n > b.repeated) b.repeated = n
    }
    fun board(s: MillState): MillBoard { val b = MillBoard(); for (m in s.moves) apply(b, m); return b }

    /** Every legal whole turn for the side to move. */
    fun moves(b: MillBoard): List<Int> {
        val me = b.turn; val out = ArrayList<Int>(48)
        fun add(f: Int, t: Int) { if (closes(b, f, t)) { val c = b.cells.copyOf(); if (f >= 0) c[f] = 0; c[t] = me; for (k in takeable(c, 3 - me)) out += code(f, t, k) } else out += code(f, t) }
        when {
            b.placing(me) -> for (t in 0 until 24) if (b.cells[t] == 0) add(-1, t)
            b.flying(me) -> for (f in 0 until 24) if (b.cells[f] == me) for (t in 0 until 24) if (b.cells[t] == 0) add(f, t)
            else -> for (f in 0 until 24) if (b.cells[f] == me) for (t in Near[f]) if (b.cells[t] == 0) add(f, t)
        }
        return out
    }
    /** Where the piece at [from] (or a new piece, -1) may go. */
    fun targets(b: MillBoard, from: Int): List<Int> = when {
        b.placing() -> if (from < 0) (0 until 24).filter { b.cells[it] == 0 } else emptyList()
        from < 0 || b.cells[from] != b.turn -> emptyList()
        b.flying() -> (0 until 24).filter { b.cells[it] == 0 }
        else -> Near[from].filter { b.cells[it] == 0 }
    }
    fun movable(b: MillBoard): Set<Int> = if (b.placing()) emptySet() else (0 until 24).filter { b.cells[it] == b.turn && targets(b, it).isNotEmpty() }.toSet()

    /** 0 still playing, 1 or 2 the winner, 3 a draw. */
    fun result(b: MillBoard): Int {
        val me = b.turn
        if (b.left(me) < 3) return 3 - me
        if (!b.placing(me) && moves(b).isEmpty()) return 3 - me
        if (b.repeated >= 3 || b.quiet >= 100) return 3
        return 0
    }
    fun result(s: MillState) = result(board(s))
    fun over(s: MillState) = result(s) != 0

    fun play(s: MillState, m: Int): MillState { val b = board(s); return if (result(b) == 0 && m in moves(b)) s.copy(moves = s.moves + m) else s }
    fun mine(s: MillState) = s.friend || board(s).turn == s.you
    fun canUndo(s: MillState) = !over(s) && (if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0)
    fun undo(s: MillState): MillState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    private fun lastOwn(s: MillState): Int { var last = -1; for (i in s.moves.indices) if ((if (i % 2 == 0) 1 else 2) == s.you) last = i; return last }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false, you: Int = 1, strength: Int = level) = MillState(level, you = you, seed = seed, endless = endless, friend = friend, strength = strength)
    fun next(s: MillState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.endless, s.friend, if (s.friend) 1 else 3 - s.you,
        when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }).copy(tally = s.tally)
    fun stars(s: MillState): Int { val b = board(s); val mine = b.left(s.you); return when { s.helps == 0 && mine >= 6 -> 3; s.helps <= 2 && mine >= 4 -> 2; else -> 1 } }
    fun score(s: MillState, level: Int = s.level): Int { val b = board(s); return 200 + level * 40 + b.left(s.you) * 20 - s.helps.coerceAtMost(8) * 15 }

    // ==================== THE COMPUTER ====================

    class Plan(val depth: Int, val ms: Int, val noise: Int, val blunder: Float)
    fun plan(level: Int) = Plan(
        depth = when { level <= 1 -> 1; level <= 3 -> 2; level <= 5 -> 3; level <= 8 -> 4; level <= 12 -> 5; level <= 17 -> 6; level <= 23 -> 7; else -> 8 },
        ms = rise(level, 1 to 150f, 8 to 600f, 16 to 1400f, 24 to 2200f).toInt(),
        noise = rise(level, 1 to 90f, 3 to 45f, 6 to 18f, 10 to 6f, 14 to 0f).toInt(),
        blunder = rise(level, 1 to .30f, 3 to .14f, 6 to .05f, 9 to 0f)
    )

    /** Score from the point of view of the side to move. */
    fun judge(b: MillBoard): Int {
        val me = b.turn; val you = 3 - me
        val r = result(b); if (r == me) return 100_000; if (r == you) return -100_000; if (r == 3) return 0
        var v = (b.left(me) - b.left(you)) * 120
        var twoMe = 0; var twoYou = 0; var millMe = 0; var millYou = 0
        for (l in Lines) { var a = 0; var c = 0; var e = 0; for (q in l) when (b.cells[q]) { me -> a++; you -> c++; else -> e++ }
            if (a == 3) millMe++; if (c == 3) millYou++; if (a == 2 && e == 1) twoMe++; if (c == 2 && e == 1) twoYou++ }
        v += (millMe - millYou) * 14 + twoMe * 18 - twoYou * 22
        if (!b.placing(me) || !b.placing(you)) {
            var mobMe = 0; var mobYou = 0; var stuckMe = 0; var stuckYou = 0
            for (p in 0 until 24) { val c = b.cells[p]; if (c == 0) continue; var free = 0; for (q in Near[p]) if (b.cells[q] == 0) free++; if (c == me) { mobMe += free; if (free == 0) stuckMe++ } else { mobYou += free; if (free == 0) stuckYou++ } }
            if (!b.flying(me) && !b.flying(you)) v += (mobMe - mobYou) * 5 + (stuckYou - stuckMe) * 8
            if (b.flying(you) && !b.flying(me)) v += twoMe * 10
        }
        // Points where three lines meet in the middle ring are worth a little more while placing.
        if (b.placing(me)) for (p in intArrayOf(9, 11, 13, 15)) { if (b.cells[p] == me) v += 4 else if (b.cells[p] == you) v -= 4 }
        return v
    }

    private class Search(val clock: SearchClock) {
        var stopped = false; var nodes = 0
        fun order(b: MillBoard, list: List<Int>): List<Int> = list.sortedByDescending { m -> (if (Mill.take(m) >= 0) 1000 else 0) + (if (closes(b, Mill.from(m), Mill.to(m))) 0 else blockScore(b, Mill.to(m))) }
        private fun blockScore(b: MillBoard, t: Int): Int { val you = 3 - b.turn; var s = 0; for (l in LinesAt[t]) { var c = 0; var e = 0; for (q in l) if (b.cells[q] == you) c++ else if (b.cells[q] == 0) e++; if (c == 2) s += 50 }; return s }
        fun neg(b: MillBoard, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            nodes++; if (nodes and 1023 == 0 && clock.late()) stopped = true
            if (stopped) return 0
            val r = result(b); if (r != 0) return if (r == 3) 0 else if (r == b.turn) 100_000 - ply else -100_000 + ply
            if (depth <= 0) return judge(b)
            var alpha = alpha0; var best = -1_000_000
            for (m in order(b, moves(b))) {
                val c = b.copy(); apply(c, m)
                val v = -neg(c, depth - 1, -beta, -alpha, ply + 1)
                if (v > best) best = v; if (v > alpha) alpha = v; if (alpha >= beta) break
            }
            return best
        }
    }

    /** The computer's whole turn. Looks deeper, with less slack, as the level rises. */
    fun think(s: MillState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s); val list = moves(b); if (list.isEmpty()) return -1
        val p = plan(strength); val rng = Random(s.seed * 9176 + s.moves.size * 31)
        if (list.size == 1) return list[0]
        if (rng.nextFloat() < p.blunder) { val safe = list.filter { take(it) < 0 }; if (safe.isNotEmpty()) return safe.random(rng) }
        val search = Search(SearchClock(p.ms, stop)); var scores = list.associateWith { 0 }; var order = search.order(b, list)
        for (d in 1..p.depth) {
            val now = HashMap<Int, Int>(); var alpha = -1_000_000
            for (m in order) {
                val c = b.copy(); apply(c, m)
                val v = -search.neg(c, d - 1, -1_000_000, -alpha + p.noise + 1, 1)
                if (search.stopped) break
                now[m] = v; if (v > alpha) alpha = v
            }
            if (search.stopped && now.size < order.size) { if (now.isNotEmpty()) scores = scores + now; break }
            scores = now; order = order.sortedByDescending { scores[it] ?: -1_000_000 }
            if (alpha > 90_000) break
        }
        val top = scores.values.max(); val near = scores.filter { it.value >= top - p.noise }.keys.toList()
        return if (near.size > 1 && p.noise > 0) near.random(rng) else scores.maxBy { it.value }.key
    }
    fun hint(s: MillState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 18, stop)
}
