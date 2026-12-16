package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A round of Reversi as the list of squares played, 0 (top left) to 63; a turn without a move is skipped by itself. */
@Serializable
data class ReversiState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** True when the player at the bottom has the black discs, which move first. */
    val black: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** Two sets of 64 squares. [me] belongs to the side to move. */
class ReversiBoard(var black: Long = 1L shl 28 or (1L shl 35), var white: Long = 1L shl 27 or (1L shl 36), var blackMoves: Boolean = true) {
    val me get() = if (blackMoves) black else white
    val you get() = if (blackMoves) white else black
    fun full() = black or white == -1L
    fun over() = Reversi.moves(black, white) == 0L && Reversi.moves(white, black) == 0L
    fun copy() = ReversiBoard(black, white, blackMoves)
    /** Lays a disc, turns what it traps, and gives the turn to the other side, or back if that side cannot move. Returns the turned discs. */
    fun play(s: Int): Long {
        val f = Reversi.flips(me, you, s); val all = f or (1L shl s)
        if (blackMoves) { black = black or all; white = white and f.inv() } else { white = white or all; black = black and f.inv() }
        blackMoves = !blackMoves; if (Reversi.moves(me, you) == 0L) blackMoves = !blackMoves
        return f
    }
}

object Reversi {
    private const val NOT_A = 0xFEFEFEFEFEFEFEFEUL; private const val NOT_H = 0x7F7F7F7F7F7F7F7FUL
    private fun move(x: Long, d: Int): Long = when (d) { 0 -> x shl 8; 1 -> x ushr 8; 2 -> (x shl 1) and NOT_A.toLong(); 3 -> (x ushr 1) and NOT_H.toLong(); 4 -> (x shl 9) and NOT_A.toLong(); 5 -> (x ushr 9) and NOT_H.toLong(); 6 -> (x shl 7) and NOT_H.toLong(); else -> (x ushr 7) and NOT_A.toLong() }

    /** Every square where [me] may lay a disc, as a set of bits. */
    fun moves(me: Long, you: Long): Long {
        val free = (me or you).inv(); var out = 0L
        for (d in 0..7) { var x = move(me, d) and you; x = x or (move(x, d) and you); x = x or (move(x, d) and you); x = x or (move(x, d) and you); x = x or (move(x, d) and you); x = x or (move(x, d) and you); out = out or (move(x, d) and free) }
        return out
    }
    fun flips(me: Long, you: Long, s: Int): Long { var out = 0L; val at = 1L shl s; for (d in 0..7) { var x = move(at, d); var line = 0L; while (x and you != 0L) { line = line or x; x = move(x, d) }; if (x and me != 0L) out = out or line }; return out }

    fun board(moves: List<Int>) = ReversiBoard().also { b -> for (m in moves) b.play(m) }
    fun legal(b: ReversiBoard): List<Int> { val m = moves(b.me, b.you); return (0..63).filter { m ushr it and 1L != 0L } }
    fun count(x: Long) = x.countOneBits()

    private val weight = intArrayOf(120, -22, 18, 8, -38, -4, -2, 14, 3, 3)          // corner, beside it, edge.. by kind of square
    private val kind = IntArray(64) { val r = minOf(it / 8, 7 - it / 8); val c = minOf(it % 8, 7 - it % 8); val a = minOf(r, c); val b = maxOf(r, c); when { a == 0 -> b; a == 1 -> if (b == 1) 4 else 5 + (if (b == 2) 0 else 1); a == 2 -> if (b == 2) 7 else 8; else -> 9 } }
    private val sets = LongArray(10).also { for (i in 0..63) it[kind[i]] = it[kind[i]] or (1L shl i) }
    private val corners = longArrayOf(1L, 1L shl 7, 1L shl 56, 1L shl 63)
    private val beside = longArrayOf((1L shl 1) or (1L shl 8) or (1L shl 9), (1L shl 6) or (1L shl 14) or (1L shl 15), (1L shl 48) or (1L shl 49) or (1L shl 57), (1L shl 54) or (1L shl 55) or (1L shl 62))

    /** Corners, room to move, few discs on the outside, and at the very end the count. */
    fun value(me: Long, you: Long): Int {
        var v = 0; for (k in 0..9) { var w = weight[k]; if (k == 1 || k == 4) continue; if (k == 0) w = 130; v += w * (count(me and sets[k]) - count(you and sets[k])) }
        // Next to an empty corner is dangerous; next to a taken one it is good.
        for (i in 0..3) { val c = corners[i]; val near = beside[i]; if ((me or you) and c == 0L) v -= 26 * (count(me and near) - count(you and near)) else v += (if (me and c != 0L) 12 else -12) * count((if (me and c != 0L) me else you) and near) }
        val a = count(moves(me, you)); val b = count(moves(you, me)); v += 9 * (a - b) + (if (a == 0) -30 else 0) + (if (b == 0) 30 else 0)
        val free = (me or you).inv(); var round = 0L; for (d in 0..7) round = round or move(free, d); v -= 5 * (count(me and round) - count(you and round))
        return v
    }

    private class Mind(private val clock: SearchClock) {
        private val size = 1 shl 16; private val kMe = LongArray(size); private val kYou = LongArray(size); private val data = IntArray(size); private val first = ByteArray(size); private var nodes = 0; var out = false
        /** [end]: play it out and count discs. */
        fun look(me: Long, you: Long, depth: Int, alpha0: Int, beta: Int, passed: Boolean, end: Boolean): Int {
            if (nodes++ and 1023 == 0 && clock.late()) out = true
            if (out) return 0
            if (depth <= 0 && !end) return value(me, you)
            val m = moves(me, you)
            if (m == 0L) { if (passed || moves(you, me) == 0L) return (count(me) - count(you)) * (if (end) 1 else 200); return -look(you, me, depth, -beta, -alpha0, true, end) }
            val left = 64 - count(me or you); val h = me * -0x61c8864680b583ebL xor (you * -0x3d4d51c2d82b14b1L); val slot = (h ushr 40).toInt() and (size - 1); var best1 = -1; val kindNow = if (end) 1 else 0
            if (left > 3 && kMe[slot] == me && kYou[slot] == you) { best1 = first[slot].toInt(); val d = data[slot]; if (d and 1 == kindNow && (end || (d shr 3) and 63 >= depth)) { val v = (d shr 9) - 60000; when ((d shr 1) and 3) { 0 -> return v; 1 -> if (v >= beta) return v; 2 -> if (v <= alpha0) return v } } }
            var alpha = alpha0; var best = -60000; var top = -1; var rest = m; var group = 0
            while (rest != 0L) {
                var s: Int
                if (group == 0) { group = 1; if (best1 >= 0 && m ushr best1 and 1L != 0L) s = best1 else continue }
                else { var pick = 0L; while (pick == 0L) { pick = rest and sets[order[group - 1]]; if (pick == 0L) group++ }; s = pick.countTrailingZeroBits() }
                rest = rest and (1L shl s).inv(); val f = flips(me, you, s)
                val v = -look(you and f.inv(), me or f or (1L shl s), depth - 1, -beta, -alpha, false, end); if (out) return 0
                if (v > best) { best = v; top = s; if (v > alpha) alpha = v; if (alpha >= beta) break }
            }
            if (left > 3) { kMe[slot] = me; kYou[slot] = you; first[slot] = top.toByte(); data[slot] = ((best + 60000) shl 9) or (depth.coerceIn(0, 63) shl 3) or ((if (best >= beta) 1 else if (best > alpha0) 0 else 2) shl 1) or kindNow }
            return best
        }
    }
    private val order = intArrayOf(0, 2, 3, 7, 8, 9, 6, 5, 1, 4)

    class Plan(val blind: Float, val careless: Float, val greedy: Float, val unsure: Int, val depth: Int, val end: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        blind = rise(level, 1 to .95f, 4 to .70f, 8 to .40f, 12 to .12f, 15 to 0f),
        careless = rise(level, 1 to .55f, 3 to .45f, 6 to .34f, 10 to .24f, 15 to .07f, 19 to 0f),
        greedy = rise(level, 1 to 1f, 4 to .85f, 8 to .50f, 12 to .18f, 15 to 0f),
        unsure = rise(level, 1 to 90f, 8 to 60f, 14 to 24f, 20 to 6f, 24 to 0f).toInt(),
        depth = when { level <= 11 -> 1; level <= 14 -> 2; level <= 17 -> 3; level <= 21 -> 4; level <= 26 -> 5; level <= 31 -> 6; else -> 20 },
        end = rise(level, 8 to 0f, 12 to 6f, 25 to 12f, 40 to 18f).toInt(), ms = rise(level, 1 to 200f, 20 to 400f, 40 to 800f).toInt()
    )

    /** The computer's move. A beginner grabs as many discs as it can and does not know what a corner is worth, the two classic mistakes. */
    fun think(s: ReversiState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val every = legal(b); val all = if (rng.nextFloat() < p.blind) every.filter { corners.none { c -> c == 1L shl it } }.ifEmpty { every } else every
        if (all.size <= 1) return all.firstOrNull() ?: -1
        if (rng.nextFloat() < p.careless) return all[rng.nextInt(all.size)]
        if (rng.nextFloat() < p.greedy) return all.maxBy { count(flips(b.me, b.you, it)) + rng.nextFloat() }
        return best(b, p.depth, p.end, p.ms, stop) { (rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure + rng.nextFloat() }
    }
    private fun best(b: ReversiBoard, depth: Int, end: Int, ms: Int, stop: () -> Boolean, sway: () -> Float): Int {
        val all = legal(b).sortedBy { order.indexOf(kind[it]) }; val clock = SearchClock(ms, stop); val mind = Mind(clock); val left = 64 - count(b.me or b.you); var list = all.map { it to 0f }; var best = all[0]; val sways = all.associateWith { sway() }
        fun round(d: Int, final: Boolean): Boolean {
            var alpha = -60000; val next = ArrayList<Pair<Int, Float>>()
            for ((s, _) in list) { val f = flips(b.me, b.you, s); val margin = if (final) 0 else 100; val v = -mind.look(b.you and f.inv(), b.me or f or (1L shl s), d - 1, -60000, -(alpha - margin).coerceAtLeast(-60000), false, final); if (mind.out) break; if (v > alpha) alpha = v; next += s to if (final) v.toFloat() else v + sways.getValue(s) }
            if (next.isNotEmpty() && (!mind.out || next.size > 1)) best = next.maxBy { it.second }.first
            if (!mind.out) list = next.sortedByDescending { it.second }; return !mind.out
        }
        for (d in 1..minOf(depth, if (left <= end) 4 else depth, left)) if (!round(d, false)) return best
        if (left <= end) round(left, true)
        return best
    }
    fun hint(s: ReversiState, stop: () -> Boolean = { false }) = best(board(s.moves), 12, 12, 550, stop) { 0f }

    fun play(s: ReversiState, at: Int) = s.copy(moves = s.moves + at)
    /** Back to the player's last own choice. */
    fun undo(s: ReversiState): ReversiState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: ReversiState) = if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0
    private fun lastOwn(s: ReversiState): Int { val b = ReversiBoard(); var last = -1; s.moves.forEachIndexed { i, m -> if (b.blackMoves == s.black) last = i; b.play(m) }; return last }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = ReversiState(level, black = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: ReversiState, youWon: Boolean?, seed: Int) = ReversiState(s.level, black = if (s.friend) true else !s.black, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: ReversiState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: ReversiState, yours: Int, level: Int = s.level) = 100 + level * 40 + yours * 5 - s.helps.coerceAtMost(8) * 15
}
