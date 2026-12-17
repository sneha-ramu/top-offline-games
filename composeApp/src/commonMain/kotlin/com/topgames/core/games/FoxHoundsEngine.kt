package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Fox and hounds on the dark squares of an 8 x 8 board. Squares 0..63 from the top left. The four hounds start on the top row
 * and may only step diagonally down; the fox starts on the bottom row and steps diagonally any way. Nobody is taken.
 * The fox moves first. It wins by getting past the hounds; the hounds win when the fox cannot move.
 * A move is from + 64 * to.
 */
@Serializable
data class FoxState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** You play the fox (otherwise the hounds). With friends the first player is the fox. */
    val fox: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

enum class FoxEnd { FOX, HOUNDS }

/** A position: the fox's square, the four hounds' squares and who moves. */
class FoxPlace(var fox: Int, val hounds: IntArray, var foxToMove: Boolean) {
    fun copy() = FoxPlace(fox, hounds.copyOf(), foxToMove)
    fun free(s: Int) = s != fox && hounds.none { it == s }
    fun foxMoves(out: MutableList<Int> = ArrayList(4)): MutableList<Int> { val r = fox / 8; val c = fox % 8; for ((dr, dc) in Steps) { val a = r + dr; val b = c + dc; if (a in 0..7 && b in 0..7 && free(a * 8 + b)) out += fox + 64 * (a * 8 + b) }; return out }
    fun houndMoves(out: MutableList<Int> = ArrayList(8)): MutableList<Int> { for (h in hounds) { val r = h / 8; val c = h % 8; if (r == 7) continue; for (dc in intArrayOf(-1, 1)) { val b = c + dc; if (b in 0..7 && free((r + 1) * 8 + b)) out += h + 64 * ((r + 1) * 8 + b) } }; return out }
    fun legal(): MutableList<Int> = if (foxToMove) foxMoves() else houndMoves()
    fun make(m: Int) { val a = m % 64; val b = m / 64; if (foxToMove) fox = b else { val i = hounds.indexOf(a); hounds[i] = b }; foxToMove = !foxToMove }
    fun unmake(m: Int) { val a = m % 64; val b = m / 64; foxToMove = !foxToMove; if (foxToMove) fox = a else { val i = hounds.indexOf(b); hounds[i] = a } }
    /** The fox is level with or above every hound: they can never come back for it. */
    fun escaped() = hounds.all { it / 8 >= fox / 8 }
    fun ended(): FoxEnd? = when { escaped() -> FoxEnd.FOX; foxToMove && foxMoves().isEmpty() -> FoxEnd.HOUNDS; !foxToMove && houndMoves().isEmpty() -> FoxEnd.FOX; else -> null }
    fun key(): Long { var bits = 0L; for (h in hounds) bits = bits or (1L shl h); return bits xor ((fox + 1).toLong() * -7046029254386353131L) xor (if (foxToMove) 0x5bd1e995L else 0L) }

    /** How many steps the fox needs to get past the hounds if they stood still; 99 when it is shut in. Also how much room it has. */
    fun way(): Pair<Int, Int> {
        val top = hounds.minOf { it / 8 }; val seen = IntArray(64) { -1 }; val queue = IntArray(64); var head = 0; var tail = 0
        seen[fox] = 0; queue[tail++] = fox; var best = 99
        while (head < tail) { val s = queue[head++]; val d = seen[s]; if (s / 8 <= top && d < best) best = d; val r = s / 8; val c = s % 8; for ((dr, dc) in Steps) { val a = r + dr; val b = c + dc; if (a !in 0..7 || b !in 0..7) continue; val t = a * 8 + b; if (seen[t] >= 0 || hounds.any { it == t }) continue; seen[t] = d + 1; queue[tail++] = t } }
        return best to tail
    }
    companion object {
        val Steps = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        fun start() = FoxPlace(60, intArrayOf(1, 3, 5, 7), true)
    }
}

private class FoxMind(val clock: SearchClock) {
    private val table = HashMap<Long, Int>(1 shl 14); var stopped = false
    /** From the fox's side: plus is good for the fox. */
    fun value(p: FoxPlace): Int {
        val (d, room) = p.way(); if (d == 99) return -400 - (64 - room) * 4 + p.fox / 8
        val back = p.hounds.sumOf { it / 8 }; val spread = p.hounds.maxOf { it / 8 } - p.hounds.minOf { it / 8 }
        return 200 - d * 18 + room * 2 + spread * 8 - back
    }
    fun search(p: FoxPlace, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
        if (ply > 0 && (ply and 3) == 0 && clock.late()) { stopped = true; return 0 }
        val sign = if (p.foxToMove) 1 else -1
        when (p.ended()) { FoxEnd.FOX -> return sign * (2000 - ply); FoxEnd.HOUNDS -> return -sign * (2000 - ply); null -> {} }
        if (depth <= 0) return sign * value(p)
        val k = p.key() * 31 + depth; table[k]?.let { if (ply > 0) return it }
        var alpha = alpha0; var best = -9999; val moves = p.legal()
        moves.sortByDescending { m -> p.make(m); val v = -sign * value(p); p.unmake(m); -v }
        for (m in moves) { p.make(m); val v = -search(p, depth - 1, -beta, -alpha, ply + 1); p.unmake(m); if (stopped) return 0; if (v > best) best = v; if (v > alpha) alpha = v; if (alpha >= beta) break }
        if (best > alpha0 && best < beta) table[k] = best
        return best
    }
    fun choose(p: FoxPlace, depth: Int, sway: () -> Int): Int {
        val moves = p.legal(); if (moves.size == 1) return moves[0]
        var pick = moves[0]
        for (d in 1..depth) {
            var best = -99999; var bestMove = pick; table.clear()
            for (m in moves) { p.make(m); val raw = -search(p, d - 1, -9999, 9999, 1); val v = raw + (if (kotlin.math.abs(raw) < 1500) sway() else 0); p.unmake(m); if (stopped) break; if (v > best) { best = v; bestMove = m } }
            if (stopped) break; pick = bestMove; if (best > 1500) break
        }
        return pick
    }
}

object FoxHounds {
    fun place(moves: List<Int>): FoxPlace { val p = FoxPlace.start(); for (m in moves) p.make(m); return p }
    fun from(m: Int) = m % 64
    fun to(m: Int) = m / 64
    fun ended(p: FoxPlace) = p.ended()
    fun squareName(s: Int) = "${'a' + s % 8}${8 - s / 8}"

    class Plan(val careless: Float, val depth: Int, val ms: Int)
    /** The computer as hounds gives a little room now and then, less as levels rise, but never none: a fox can always hope. */
    fun plan(level: Int, hounds: Boolean) = if (hounds) Plan(rise(level, 1 to .55f, 4 to .35f, 10 to .18f, 20 to .09f, 30 to .05f), when { level <= 3 -> 2; level <= 8 -> 4; level <= 16 -> 7; else -> 10 }, rise(level, 1 to 150f, 20 to 500f).toInt())
        else Plan(rise(level, 1 to .55f, 4 to .32f, 10 to .14f, 18 to .04f, 26 to 0f), when { level <= 3 -> 2; level <= 8 -> 4; level <= 16 -> 8; else -> 14 }, rise(level, 1 to 150f, 20 to 600f).toInt())

    fun think(s: FoxState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val p = place(s.moves); val legal = p.legal(); if (legal.isEmpty()) return 0; if (legal.size == 1) return legal[0]
        val plan = plan(strength, !p.foxToMove); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        if (rng.nextFloat() < plan.careless) {
            // A slip, but not a silly one: never a move that loses at once.
            val fine = legal.filter { m -> p.make(m); val bad = if (p.foxToMove) p.escaped() else p.ended() == FoxEnd.HOUNDS; p.unmake(m); !bad }
            val pool = fine.ifEmpty { legal }; return pool[rng.nextInt(pool.size)]
        }
        return FoxMind(SearchClock(plan.ms, stop)).choose(p, plan.depth) { rng.nextInt(7) - 3 }
    }
    fun hint(s: FoxState, stop: () -> Boolean = { false }): Int { val p = place(s.moves); val legal = p.legal(); if (legal.isEmpty()) return 0; return FoxMind(SearchClock(700, stop)).choose(p, 16) { 0 } }

    fun play(s: FoxState, m: Int) = s.copy(moves = s.moves + m)
    /** Whose move is it: true for the fox. */
    fun foxToMove(s: FoxState) = s.moves.size % 2 == 0
    fun canUndo(s: FoxState) = if (s.friend) s.moves.isNotEmpty() else s.moves.size > (if (s.fox) 0 else 1)
    fun undo(s: FoxState): FoxState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val mine = if (s.fox) 0 else 1; var n = s.moves.size - 1; while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    /** Odd levels you are the fox, even levels the hounds. */
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = FoxState(level, fox = friend || level % 2 == 1, seed = seed, endless = endless, friend = friend)
    fun next(s: FoxState, youWon: Boolean?, seed: Int) = FoxState(s.level, fox = if (s.friend) true else !s.fox, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: FoxState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: FoxState, level: Int = s.level) = 150 + level * 40 + (40 - s.moves.size).coerceAtLeast(0) * 4 - s.helps.coerceAtMost(8) * 20
}
