package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A round of Ultimate Noughts as the squares played: board * 9 + square, both counted row by row from the top left. Crosses move first. */
@Serializable
data class UltimateState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** True when the player at the bottom has crosses, which move first. */
    val cross: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** Nine small boards in a big one. 1 is a cross, 2 a nought. [small] is 0 while a board is open, then 1 or 2 for its owner, 3 when it filled up without one. */
class UltimateBoard {
    val cells = IntArray(81); val small = IntArray(9)
    /** The board the side to move must play in, or -1 for any open board. */
    var next = -1; private set
    var turn = 1; private set
    var count = 0; private set
    var winner = 0; private set
    private val undoMove = IntArray(81); private val undoNext = IntArray(81); private val undoSmall = IntArray(81); private val undoWinner = IntArray(81)

    fun over() = winner != 0 || legalCount() == 0
    fun open(b: Int) = small[b] == 0 && (next < 0 || next == b)

    fun legal(): IntArray {
        val out = IntArray(81); var n = 0
        if (next >= 0) { val o = next * 9; for (i in 0..8) if (cells[o + i] == 0) out[n++] = o + i }
        else for (b in 0..8) if (small[b] == 0) { val o = b * 9; for (i in 0..8) if (cells[o + i] == 0) out[n++] = o + i }
        return out.copyOf(n)
    }
    private fun legalCount(): Int { var n = 0; if (next >= 0) { for (i in 0..8) if (cells[next * 9 + i] == 0) n++ } else for (b in 0..8) if (small[b] == 0) for (i in 0..8) if (cells[b * 9 + i] == 0) n++; return n }

    fun play(m: Int) {
        val b = m / 9; val sq = m % 9
        undoMove[count] = m; undoNext[count] = next; undoSmall[count] = small[b]; undoWinner[count] = winner
        cells[m] = turn
        if (Ultimate.three(cells, b * 9, turn, sq)) { small[b] = turn; if (Ultimate.bigThree(small, turn, b)) winner = turn }
        else if ((0..8).all { cells[b * 9 + it] != 0 }) small[b] = 3
        next = if (small[sq] == 0) sq else -1
        count++; turn = 3 - turn
        if (winner == 0 && legalCount() == 0) winner = 3
    }
    fun undo() {
        count--; turn = 3 - turn; val m = undoMove[count]; cells[m] = 0; small[m / 9] = undoSmall[count]; next = undoNext[count]; winner = undoWinner[count]
    }
}

object Ultimate {
    val lines = arrayOf(intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8), intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8), intArrayOf(0, 4, 8), intArrayOf(2, 4, 6))
    private val through = Array(9) { s -> lines.filter { s in it }.toTypedArray() }
    fun three(cells: IntArray, o: Int, who: Int, sq: Int) = through[sq].any { l -> cells[o + l[0]] == who && cells[o + l[1]] == who && cells[o + l[2]] == who }
    fun bigThree(small: IntArray, who: Int, b: Int) = through[b].any { l -> small[l[0]] == who && small[l[1]] == who && small[l[2]] == who }

    fun board(moves: List<Int>) = UltimateBoard().also { b -> for (m in moves) b.play(m) }
    /** The line of three small boards that won, or of three squares that won the last small board. */
    fun bigLine(b: UltimateBoard): IntArray? = if (b.winner == 1 || b.winner == 2) lines.firstOrNull { l -> l.all { b.small[it] == b.winner } } else null
    fun smallLine(b: UltimateBoard, board: Int): IntArray? { val w = b.small[board]; return if (w == 1 || w == 2) lines.firstOrNull { l -> l.all { b.cells[board * 9 + it] == w } } else null }

    // ==================== THE COMPUTER ====================

    private const val WIN = 1_000_000
    private val place = intArrayOf(3, 2, 3, 2, 4, 2, 3, 2, 3)

    /** How good the boards look for [who]: boards won where they count, lines of boards, and two in a row inside open boards. */
    private fun side(b: UltimateBoard, who: Int): Int {
        val them = 3 - who; var v = 0
        for (i in 0..8) if (b.small[i] == who) v += 90 * place[i]
        for (l in lines) {
            var mine = 0; var dead = false
            for (i in l) { val s = b.small[i]; if (s == who) mine++ else if (s != 0) dead = true }
            if (!dead) v += when (mine) { 2 -> 260; 1 -> 30; else -> 0 }
        }
        for (k in 0..8) {
            if (b.small[k] != 0) continue; val o = k * 9; var local = 0
            for (l in lines) { var m = 0; var t = 0; for (i in l) { val c = b.cells[o + i]; if (c == who) m++ else if (c == them) t++ }; if (t == 0) local += when (m) { 2 -> 9; 1 -> 1; else -> 0 } }
            if (b.cells[o + 4] == who) local += 3
            v += local * (place[k] + 1) / 2
        }
        return v
    }
    fun value(b: UltimateBoard): Int { val me = b.turn; var v = side(b, me) - side(b, 3 - me); if (b.next < 0) v += 40; return v }

    /** A move that wins a small board at once, for [who], in board [k]. */
    private fun canTake(b: UltimateBoard, k: Int, who: Int): Boolean {
        if (b.small[k] != 0) return false; val o = k * 9
        for (l in lines) { var m = 0; var e = 0; for (i in l) { val c = b.cells[o + i]; if (c == who) m++ else if (c == 0) e++ }; if (m == 2 && e == 1) return true }
        return false
    }

    private class Mind(private val clock: SearchClock, private val wobble: Int, private val rng: Random) {
        private var nodes = 0; var out = false
        fun look(b: UltimateBoard, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            if (nodes++ and 1023 == 0 && clock.late()) out = true
            if (out) return 0
            if (b.winner != 0) return if (b.winner == 3) 0 else if (b.winner == b.turn) WIN - ply else -(WIN - ply)
            val all = b.legal(); if (all.isEmpty()) return 0
            if (depth <= 0) return value(b) + if (wobble > 0) rng.nextInt(-wobble, wobble + 1) else 0
            var alpha = alpha0; var best = -WIN * 2
            for (m in order(b, all)) {
                b.play(m); val v = -look(b, depth - 1, -beta, -alpha, ply + 1); b.undo(); if (out) return 0
                if (v > best) { best = v; if (v > alpha) { alpha = v; if (alpha >= beta) break } }
            }
            return best
        }
    }
    /** Moves that take a small board first; moves that give the other side a free choice, or a board it can take at once, last. */
    fun order(b: UltimateBoard, all: IntArray): List<Int> {
        val me = b.turn; val them = 3 - me
        return all.map { m ->
            val k = m / 9; var s = place[m % 9]
            b.play(m)
            if (b.winner == me) s += 10_000 else { if (b.small[k] == me) s += 100; val n = b.next; if (n < 0) s -= 30 else if (canTake(b, n, them)) s -= 60 }
            b.undo(); m to s
        }.sortedByDescending { it.second }.map { it.first }
    }

    class Plan(val careless: Float, val depth: Int, val wobble: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .92f, 3 to .6f, 6 to .28f, 9 to .08f, 12 to 0f),
        depth = when { level <= 2 -> 1; level <= 5 -> 2; level <= 8 -> 3; level <= 11 -> 4; level <= 15 -> 5; level <= 19 -> 6; level <= 24 -> 7; level <= 29 -> 8; else -> 14 },
        wobble = rise(level, 1 to 120f, 8 to 70f, 14 to 30f, 20 to 10f, 25 to 0f).toInt(),
        ms = rise(level, 1 to 150f, 15 to 400f, 25 to 650f, 30 to 900f).toInt()
    )

    /** The computer's move. A beginner plays almost anywhere; higher up it looks further ahead and avoids sending you to a board you can take. */
    fun think(s: UltimateState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val all = b.legal(); if (all.size <= 1) return all.firstOrNull() ?: -1
        if (rng.nextFloat() < p.careless) {
            // Even a beginner takes a small board it sees half the time.
            if (rng.nextFloat() < .3f + strength * .05f) all.firstOrNull { m -> b.cells[m] = b.turn; val t = three(b.cells, m / 9 * 9, b.turn, m % 9); b.cells[m] = 0; t }?.let { return it }
            return all[rng.nextInt(all.size)]
        }
        if (s.moves.isEmpty()) return 40
        return best(b, p.depth, p.ms, p.wobble, rng, stop)
    }
    private fun best(b: UltimateBoard, depth: Int, ms: Int, wobble: Int, rng: Random, stop: () -> Boolean): Int {
        val clock = SearchClock(ms, stop); val mind = Mind(clock, wobble, rng); var list = order(b, b.legal()); var best = list[0]
        for (d in 1..depth) {
            val scores = ArrayList<Pair<Int, Int>>(); var alpha = -WIN * 2
            for (m in list) { b.play(m); val v = -mind.look(b, d - 1, -WIN * 2, -alpha + 1, 1); b.undo(); if (mind.out) break; scores += m to v; if (v > alpha) alpha = v }
            if (scores.isNotEmpty()) best = scores.maxBy { it.second }.first
            if (mind.out) break
            list = scores.sortedByDescending { it.second }.map { it.first }
            if (scores.maxOf { it.second } > WIN - 200 || scores.all { kotlin.math.abs(it.second) > WIN - 200 }) break
        }
        return best
    }
    fun hint(s: UltimateState, stop: () -> Boolean = { false }) = best(board(s.moves), 14, 650, 0, Random(1), stop)

    fun play(s: UltimateState, m: Int) = s.copy(moves = s.moves + m)
    fun undo(s: UltimateState): UltimateState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: UltimateState) = if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0
    private fun lastOwn(s: UltimateState): Int { var last = -1; s.moves.indices.forEach { i -> if ((i % 2 == 0) == s.cross) last = i }; return last }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = UltimateState(level, cross = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: UltimateState, youWon: Boolean?, seed: Int) = UltimateState(s.level, cross = if (s.friend) true else !s.cross, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: UltimateState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: UltimateState, level: Int = s.level) = 120 + level * 40 + (81 - s.moves.size) * 2 - s.helps.coerceAtMost(8) * 15
}
