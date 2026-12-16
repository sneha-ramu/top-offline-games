package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * A game of Mancala (Kalah), six pits a side. The moves are the pits played, 0..5 counted from each player's left.
 * The player at the bottom is always south; [first] says whether south moved first.
 */
@Serializable
data class MancalaState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    val first: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false,
    val seeds: Int = 4
)

/** What one move did, step by step, for the screen to show. */
class MancalaSowing(val from: Int, val path: List<Int>, val captureFrom: Int, val captured: Int, val extra: Boolean, val sweep: Boolean, val before: IntArray, val after: IntArray)

/** Pits 0..5 are south's, 6 south's store, 7..12 north's (north's own left is 7), 13 north's store. */
class MancalaBoard(seeds: Int = 4) {
    val a = IntArray(14) { if (it == 6 || it == 13) 0 else seeds }
    /** 0 south, 1 north. */
    var turn = 0
    var over = false; private set
    fun copy() = MancalaBoard(0).also { b -> a.copyInto(b.a); b.turn = turn; b.over = over }
    fun pit(side: Int, i: Int) = if (side == 0) i else 7 + i
    fun store(side: Int) = if (side == 0) 6 else 13
    fun legal(): List<Int> = if (over) emptyList() else (0..5).filter { a[pit(turn, it)] > 0 }
    fun can(i: Int) = !over && i in 0..5 && a[pit(turn, i)] > 0

    /** Plays pit [i] of the side to move, and says what happened. */
    fun play(i: Int, trace: Boolean = false): MancalaSowing? {
        val before = if (trace) a.copyOf() else null
        val me = turn; val from = pit(me, i); var n = a[from]; a[from] = 0; var pos = from; val skip = store(1 - me)
        val path = if (trace) ArrayList<Int>(n) else null
        while (n > 0) { pos = (pos + 1) % 14; if (pos == skip) continue; a[pos]++; n--; path?.add(pos) }
        var captureFrom = -1; var captured = 0
        val mine = if (me == 0) pos in 0..5 else pos in 7..12
        if (mine && a[pos] == 1 && a[12 - pos] > 0) { captureFrom = pos; captured = a[12 - pos] + 1; a[store(me)] += captured; a[pos] = 0; a[12 - pos] = 0 }
        val extra = pos == store(me)
        if (!extra) turn = 1 - me
        var sweep = false
        if ((0..5).all { a[it] == 0 } || (7..12).all { a[it] == 0 }) { for (k in 0..5) { a[6] += a[k]; a[k] = 0 }; for (k in 7..12) { a[13] += a[k]; a[k] = 0 }; over = true; sweep = true }
        return if (trace) MancalaSowing(from, path!!, captureFrom, captured, extra && !over, sweep, before!!, a.copyOf()) else null
    }
    /** 1 south won, 2 north won, 3 a draw, 0 still playing. */
    val winner get() = if (!over) 0 else if (a[6] > a[13]) 1 else if (a[13] > a[6]) 2 else 3
}

object Mancala {
    fun board(s: MancalaState) = MancalaBoard(s.seeds).also { b -> b.turn = if (s.first) 0 else 1; for (m in s.moves) b.play(m) }
    /** Who made each move: 0 south, 1 north. */
    fun movers(s: MancalaState): List<Int> { val b = MancalaBoard(s.seeds); b.turn = if (s.first) 0 else 1; return s.moves.map { m -> val t = b.turn; b.play(m); t } }
    /** What playing pit [i] now would do, without changing anything. */
    fun preview(s: MancalaState, i: Int): MancalaSowing? { val b = board(s); return if (b.can(i)) b.play(i, true) else null }

    // ==================== THE COMPUTER ====================

    private const val WIN = 100_000

    /** From the side to move: store difference, with a little for seeds still on its side and for moves that end in its store. */
    private fun value(b: MancalaBoard): Int {
        val me = b.turn; val my = b.store(me); val their = b.store(1 - me)
        if (b.over) return if (b.a[my] > b.a[their]) WIN + b.a[my] - b.a[their] else if (b.a[my] < b.a[their]) -WIN + b.a[my] - b.a[their] else 0
        var mine = 0; var theirs = 0; var free = 0
        for (i in 0..5) { val p = b.pit(me, i); mine += b.a[p]; theirs += b.a[b.pit(1 - me, i)]; if (b.a[p] == 6 - i) free++ }
        return (b.a[my] - b.a[their]) * 100 + (mine - theirs) * 12 + free * 30
    }

    private class Mind(private val clock: SearchClock) {
        private var nodes = 0; var out = false
        fun look(b: MancalaBoard, depth: Int, alpha0: Int, beta: Int): Int {
            if (nodes++ and 255 == 0 && clock.late()) out = true
            if (out) return 0
            if (b.over || depth <= 0) return value(b)
            var alpha = alpha0; var best = -WIN * 4
            for (i in order(b)) {
                val c = b.copy(); c.play(i)
                val v = if (c.turn == b.turn) look(c, depth - 1, alpha, beta) else -look(c, depth - 1, -beta, -alpha)
                if (out) return 0
                if (v > best) { best = v; if (v > alpha) { alpha = v; if (alpha >= beta) break } }
            }
            return best
        }
    }
    /** Moves that end in the store first, then the rest from the right. */
    private fun order(b: MancalaBoard): List<Int> = b.legal().sortedByDescending { i -> val n = b.a[b.pit(b.turn, i)]; if ((n - (6 - i)) % 13 == 0) 100 + i else i }

    class Plan(val careless: Float, val depth: Int, val wobble: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .80f, 3 to .55f, 6 to .28f, 9 to .10f, 12 to 0f),
        depth = when { level <= 2 -> 1; level <= 4 -> 2; level <= 6 -> 3; level <= 9 -> 4; level <= 12 -> 5; level <= 16 -> 6; level <= 21 -> 8; level <= 27 -> 11; else -> 30 },
        wobble = rise(level, 1 to 140f, 8 to 80f, 14 to 40f, 20 to 20f, 26 to 5f, 30 to 0f).toInt(),
        ms = rise(level, 1 to 150f, 15 to 400f, 25 to 650f, 30 to 900f).toInt()
    )

    /** The computer's pit. A beginner sows from anywhere and only sometimes spots a free turn; higher up it searches deeper. */
    fun think(s: MancalaState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val all = b.legal(); if (all.size <= 1) return all.firstOrNull() ?: -1
        if (rng.nextFloat() < p.careless) {
            if (rng.nextFloat() < .25f + strength * .06f) all.firstOrNull { i -> b.a[b.pit(b.turn, i)] == 6 - i }?.let { return it }
            return all[rng.nextInt(all.size)]
        }
        val mind = Mind(SearchClock(p.ms, stop)); var best = all[0]; var list = order(b)
        for (d in 1..p.depth) {
            val scores = ArrayList<Pair<Int, Int>>()
            for (i in list) { val c = b.copy(); c.play(i); val v = if (c.turn == b.turn) mind.look(c, d - 1, -WIN * 4, WIN * 4) else -mind.look(c, d - 1, -WIN * 4, WIN * 4); if (mind.out) break; scores += i to v + if (p.wobble > 0) rng.nextInt(p.wobble) else 0 }
            // A search cut short counts only if it looked at the last answer first and found something better.
            if (scores.size == all.size) best = scores.maxBy { it.second }.first
            else if (scores.size > 1 && d > 1 && scores[0].first == best) best = scores.maxBy { it.second }.first
            if (mind.out) break
            list = scores.sortedByDescending { it.second }.map { it.first }
        }
        return best
    }
    fun hint(s: MancalaState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 30, stop)

    fun play(s: MancalaState, i: Int) = s.copy(moves = s.moves + i)
    fun undo(s: MancalaState): MancalaState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: MancalaState) = if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0
    /** The start of the person's last turn (a turn may hold several moves after free turns). */
    private fun lastOwn(s: MancalaState): Int {
        val who = movers(s); var i = who.lastIndexOf(0); if (i < 0) return -1
        while (i > 0 && who[i - 1] == 0) i--; return i
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = MancalaState(level, first = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: MancalaState, youWon: Boolean?, seed: Int) = MancalaState(s.level, first = if (s.friend) true else !s.first, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend, seeds = s.seeds,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: MancalaState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: MancalaState, level: Int = s.level): Int { val b = board(s); return 120 + level * 40 + (b.a[6] - b.a[13]).coerceAtLeast(0) * 6 - s.helps.coerceAtMost(8) * 15 }
}
