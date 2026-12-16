package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Draughts on the 32 dark squares, counted from the dark side's near row: square = row * 4 + place in the row. Dark moves first and up the board.
 * A move is the list of squares the piece stands on, first to last, so a triple jump has four.
 */
@Serializable
data class CheckersState(
    val level: Int,
    val moves: List<List<Int>> = emptyList(),
    /** Which colour the player at the bottom has against the computer. */
    val dark: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

enum class CheckersEnd { WON, REPETITION, QUIET }

class CheckersMove(val path: IntArray, val taken: IntArray)

/** 0 empty, 1 dark man, 2 dark king, 3 light man, 4 light king. */
class CheckersBoard(val sq: IntArray = IntArray(32) { if (it < 12) 1 else if (it >= 20) 3 else 0 }, var dark: Boolean = true) {
    /** Moves without a capture or a step of a man; 80 in a row is a draw. */
    var quiet = 0

    fun copy() = CheckersBoard(sq.copyOf(), dark).also { it.quiet = quiet }
    fun key(): Long { var k = if (dark) sideKey else 0L; for (i in 0..31) if (sq[i] != 0) k = k xor zobrist[sq[i] * 32 + i]; return k }
    private fun mine(v: Int, d: Boolean) = if (d) v == 1 || v == 2 else v >= 3

    /** Every legal move. If anything can be taken, only those moves count. */
    fun moves(): List<CheckersMove> {
        val out = ArrayList<CheckersMove>(); val path = IntArray(14); val taken = IntArray(13)
        for (s in 0..31) if (mine(sq[s], dark)) { val v = sq[s]; path[0] = s; sq[s] = 0; jump(s, v, 0, path, taken, out); sq[s] = v }
        if (out.isNotEmpty()) return out
        for (s in 0..31) { val v = sq[s]; if (!mine(v, dark)) continue; for (d in first(v)..last(v)) { val t = step[s * 4 + d]; if (t >= 0 && sq[t] == 0) out += CheckersMove(intArrayOf(s, t), none) } }
        return out
    }
    private fun first(v: Int) = if (v == 3) 2 else 0
    private fun last(v: Int) = if (v == 1) 1 else 3
    private fun jump(s: Int, v: Int, n: Int, path: IntArray, taken: IntArray, out: ArrayList<CheckersMove>) {
        var more = false
        for (d in first(v)..last(v)) {
            val over = step[s * 4 + d]; if (over < 0) continue; val t = step[over * 4 + d]; if (t < 0 || sq[t] != 0 || !mine(sq[over], !dark)) continue
            if ((0 until n).any { taken[it] == over }) continue
            more = true; taken[n] = over; path[n + 1] = t
            // A man that reaches the far row becomes a king and stops there.
            if (v and 1 == 1 && crowns(v, t)) out += CheckersMove(path.copyOf(n + 2), taken.copyOf(n + 1)) else jump(t, v, n + 1, path, taken, out)
        }
        if (!more && n > 0) out += CheckersMove(path.copyOf(n + 1), taken.copyOf(n))
    }
    private fun crowns(v: Int, t: Int) = if (v == 1) t >= 28 else v == 3 && t < 4

    fun play(m: CheckersMove) {
        val a = m.path.first(); val b = m.path.last(); val v = sq[a]; sq[a] = 0; for (t in m.taken) sq[t] = 0
        sq[b] = if (crowns(v, b)) v + 1 else v; quiet = if (m.taken.isNotEmpty() || v and 1 == 1) 0 else quiet + 1; dark = !dark
    }

    /** How good this is for the side to move. A man is worth 100. */
    fun value(): Int {
        var v = 0; var darkN = 0; var lightN = 0; var kings = 0
        for (s in 0..31) when (sq[s]) {
            1 -> { darkN++; val r = s / 4; v += 100 + r * r / 2 + centre[s] + (if (r == 0) 9 else 0) }
            3 -> { lightN++; val r = 7 - s / 4; v -= 100 + r * r / 2 + centre[s] + (if (r == 0) 9 else 0) }
            2 -> { darkN++; kings++; v += 158 + centre[s] * 2 }
            4 -> { lightN++; kings++; v -= 158 + centre[s] * 2 }
        }
        // The side with more pieces wants to trade, and to come close.
        val lead = darkN - lightN; if (lead != 0) v += lead * (24 - darkN - lightN) * 3
        if (kings > 0 && darkN + lightN <= 8 && lead != 0) { var far = 0; for (a in 0..31) if (sq[a] == 2) for (b in 0..31) if (sq[b] >= 3) far += maxOf(abs(a / 4 - b / 4), abs(col(a) - col(b))); for (a in 0..31) if (sq[a] == 4) for (b in 0..31) if (sq[b] in 1..2) far += maxOf(abs(a / 4 - b / 4), abs(col(a) - col(b))); v += if (lead > 0) -far else far }
        return (if (dark) v else -v) + 3
    }

    companion object {
        private val none = IntArray(0)
        fun col(s: Int) = (s % 4) * 2 + (s / 4) % 2
        /** Neighbour of a square: 0 up left, 1 up right, 2 down left, 3 down right, seen from the dark side. */
        val step = IntArray(128) { i -> val s = i / 4; val d = i % 4; val r = s / 4 + if (d < 2) 1 else -1; val c = col(s) + if (d % 2 == 0) -1 else 1; if (r in 0..7 && c in 0..7) r * 4 + c / 2 else -1 }
        private val centre = IntArray(32) { val c = col(it); val r = it / 4; (if (c in 2..5) 4 else 0) + (if (r in 2..5) 3 else 0) - (if (c == 0 || c == 7) 2 else 0) }
        private val rng = Random(77); private val zobrist = LongArray(160) { rng.nextLong() }; private val sideKey = rng.nextLong()
    }
}

private class CheckersMind(private val clock: SearchClock) {
    private val size = 1 shl 15; private val tKey = LongArray(size); private val tData = IntArray(size); private val tBest = IntArray(size); private var nodes = 0; var out = false
    fun look(b: CheckersBoard, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
        if (nodes++ and 511 == 0 && clock.late()) out = true
        if (out) return 0
        val all = b.moves(); if (all.isEmpty()) return -9000 + ply
        if (b.quiet >= 80) return 0
        val taking = all[0].taken.isNotEmpty()
        if ((depth <= 0 && !taking) || ply > 48) return b.value()
        val k = b.key(); val slot = (k xor (k ushr 31)).toInt() and (size - 1); var first = -1
        if (tKey[slot] == k) { first = tBest[slot]; val d = tData[slot]; val v = (d shr 10) - 20000; if (depth > 0 && (d shr 2) and 255 >= depth && abs(v) < 8000) when (d and 3) { 0 -> return v; 1 -> if (v >= beta) return v; 2 -> if (v <= alpha0) return v } }
        var alpha = alpha0; var best = -20000; var bestAt = 0
        for (n in all.indices) {
            val i = if (first in all.indices) (if (n == 0) first else if (n <= first) n - 1 else n) else n
            val c = b.copy(); c.play(all[i]); val v = -look(c, if (all.size == 1) depth else depth - 1, -beta, -alpha, ply + 1); if (out) return 0
            if (v > best) { best = v; bestAt = i; if (v > alpha) alpha = v; if (alpha >= beta) break }
        }
        tKey[slot] = k; tBest[slot] = bestAt; tData[slot] = ((best + 20000) shl 10) or (depth.coerceIn(0, 255) shl 2) or (if (best >= beta) 1 else if (best > alpha0) 0 else 2)
        return best
    }
}

object Checkers {
    fun board(moves: List<List<Int>>): CheckersBoard = CheckersBoard().also { b -> for (m in moves) b.play(find(b, m)) }
    private fun find(b: CheckersBoard, path: List<Int>) = b.moves().first { it.path.contentEquals(path.toIntArray()) }
    fun legal(b: CheckersBoard) = b.moves()
    fun darkToMove(s: CheckersState) = s.moves.size % 2 == 0

    fun ended(s: CheckersState, b: CheckersBoard = board(s.moves)): CheckersEnd? {
        if (b.moves().isEmpty()) return CheckersEnd.WON
        if (b.quiet >= 80) return CheckersEnd.QUIET
        if (b.quiet >= 8) { val keys = ArrayList<Long>(); val c = CheckersBoard(); keys += c.key(); for (m in s.moves) { c.play(find(c, m)); keys += c.key() }; if (keys.takeLast(b.quiet + 1).count { it == keys.last() } >= 3) return CheckersEnd.REPETITION }
        return null
    }

    class Plan(val careless: Float, val unsure: Int, val depth: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .55f, 3 to .38f, 6 to .22f, 10 to .10f, 16 to .03f, 20 to 0f),
        unsure = rise(level, 1 to 90f, 6 to 45f, 12 to 20f, 18 to 8f, 24 to 0f).toInt(),
        depth = when { level <= 3 -> 1; level <= 7 -> 2; level <= 11 -> 3; level <= 15 -> 4; level <= 19 -> 5; level <= 23 -> 6; level <= 28 -> 8; else -> 24 },
        ms = rise(level, 1 to 200f, 20 to 450f, 40 to 800f).toInt()
    )

    fun think(s: CheckersState, strength: Int = s.strength, stop: () -> Boolean = { false }): List<Int> {
        val b = board(s.moves); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729); val all = b.moves()
        if (all.size == 1) return all[0].path.toList()
        if (rng.nextFloat() < p.careless) return all[rng.nextInt(all.size)].path.toList()
        return best(b, p.depth, p.ms, stop) { (rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure + rng.nextFloat() * 3f }
    }
    private fun best(b: CheckersBoard, depth: Int, ms: Int, stop: () -> Boolean, sway: () -> Float): List<Int> {
        val mind = CheckersMind(SearchClock(ms, stop)); var order = b.moves().map { it to 0f }; var best = order[0].first; val sways = order.associate { it.first to sway() }
        for (d in 1..depth) {
            var alpha = -20000; val next = ArrayList<Pair<CheckersMove, Float>>()
            for ((m, _) in order) { val c = b.copy(); c.play(m); val v = -mind.look(c, d - 1, -20000, -(alpha - 120).coerceAtLeast(-20000), 1); if (mind.out) break; if (v > alpha) alpha = v; next += m to v + sways.getValue(m) }
            if (mind.out) { if (next.size > 1) best = next.maxBy { it.second }.first; break }
            order = next.sortedByDescending { it.second }; best = order[0].first; if (abs(alpha) > 8000) break
        }
        return best.path.toList()
    }
    fun hint(s: CheckersState, stop: () -> Boolean = { false }) = best(board(s.moves), 24, 550, stop) { 0f }

    fun play(s: CheckersState, path: List<Int>) = s.copy(moves = s.moves + listOf(path))
    fun canUndo(s: CheckersState) = if (s.friend) s.moves.isNotEmpty() else s.moves.size > (if (s.dark) 0 else 1)
    fun undo(s: CheckersState): CheckersState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val mine = if (s.dark) 0 else 1; var n = s.moves.size - 1; while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = CheckersState(level, dark = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: CheckersState, youWon: Boolean?, seed: Int) = CheckersState(s.level, dark = if (s.friend) true else !s.dark, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: CheckersState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: CheckersState, left: Int, level: Int = s.level) = 200 + level * 40 + left * 25 - s.helps.coerceAtMost(8) * 20
}
