package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Just enough to step back to the last choice. */
@Serializable
data class PachisiBack(val pieces: List<List<Int>>, val turn: Int, val throwN: Int, val shells: Int, val seed: Int, val graces: Int)

/**
 * Pachisi on a cross of cloth. Seats 0..3 sit at the bottom, right, top and left arm and go round the other way to the clock.
 * A piece's place: -1 waiting in the middle, 0..82 on its way (down its own middle lane, round the whole cross, back up the middle lane), 83 home.
 * Six cowrie shells are thrown: the number lying mouth up gives the move (none 25, one 10, otherwise the number). 6, 10 and 25 give another throw.
 */
@Serializable
data class PachisiState(
    val level: Int,
    /** For each seat: 0 nobody, 1 a person, 2 the computer. */
    val seats: List<Int>,
    val quick: Boolean = true,
    val pieces: List<List<Int>>,
    val turn: Int = 0,
    /** How far the throw lets a piece go; 0 while the shells still have to be thrown. */
    val throwN: Int = 0,
    /** How many shells lie mouth up after the last throw (-1 before any). */
    val shells: Int = -1,
    /** Which of the six shells lie mouth up, as bits; only for the picture. */
    val faces: Int = 0,
    val seed: Int = 1,
    val graces: Int = 0,
    val winner: Int = -1,
    val helps: Int = 0,
    val turns: Int = 0,
    val back: PachisiBack? = null,
    val wins: List<Int> = listOf(0, 0, 0, 0),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

class PachisiStep(val state: PachisiState, val seat: Int, val piece: Int, val from: Int, val to: Int, val hit: List<Pair<Int, Int>>, val again: Boolean)

object Pachisi {
    const val HOME = 83
    /** The board is 19 x 19 squares; the middle square is 8..10 both ways. */
    private fun turn(x: Int, y: Int, arm: Int): Pair<Int, Int> { var dx = x - 9; var dy = y - 9; repeat(arm) { val t = dx; dx = dy; dy = -t }; return (9 + dx) to (9 + dy) }
    /** Lane 0..2 and depth 0..7 (0 next to the middle) of an arm, as a square. */
    fun cell(arm: Int, lane: Int, depth: Int) = turn(8 + lane, 11 + depth, arm)
    /** A seat's way, square by square. */
    private val ways: List<List<Pair<Int, Int>>> = List(4) { a ->
        buildList {
            for (d in 0..7) add(cell(a, 1, d))
            for (d in 7 downTo 0) add(cell(a, 2, d))
            for (k in 1..3) { val b = (a + k) % 4; for (d in 0..7) add(cell(b, 0, d)); add(cell(b, 1, 7)); for (d in 7 downTo 0) add(cell(b, 2, d)) }
            for (d in 0..7) add(cell(a, 0, d))
            for (d in 7 downTo 1) add(cell(a, 1, d))
            add(cell(a, 1, 0))
        }
    }
    fun square(seat: Int, at: Int): Pair<Int, Int>? = if (at in 0 until HOME) ways[seat][at] else null
    /** Castles: nobody can be caught there. */
    val Castles: Set<Pair<Int, Int>> = (0..3).flatMap { a -> listOf(cell(a, 0, 4), cell(a, 2, 4), cell(a, 1, 7)) }.toSet()
    /** Every square of the cross. */
    val Squares: List<Pair<Int, Int>> = (0..3).flatMap { a -> (0..2).flatMap { l -> (0..7).map { d -> cell(a, l, d) } } }

    fun need(quick: Boolean) = if (quick) 2 else 4
    fun move(shells: Int) = when (shells) { 0 -> 25; 1 -> 10; else -> shells }
    /** One throw a turn; only the top throw, 25 (every shell mouth down), throws again. */
    fun grace(n: Int) = n == 25

    fun new(level: Int, seed: Int, seats: List<Int>, quick: Boolean, endless: Boolean = false, friend: Boolean = false, wins: List<Int> = listOf(0, 0, 0, 0), strength: Int = level): PachisiState {
        val on = seats.indices.filter { seats[it] > 0 }; val first = FairDice.pick(seed, on.size)
        return PachisiState(level, seats, quick, List(4) { s -> if (seats[s] == 0) emptyList() else List(need(quick)) { -1 } }, turn = if (level <= 3 && !endless && !friend) on.first() else on[first.face], seed = first.next, endless = endless, friend = friend, wins = wins, strength = strength)
    }
    /** Who plays in a level: one rival opposite to begin with, later three. Every fourth level is a long game. */
    fun rivals(level: Int) = when { level <= 3 -> listOf(1, 0, 2, 0); level % 3 == 1 -> listOf(1, 2, 2, 2); level % 3 == 2 -> listOf(1, 0, 2, 0); else -> listOf(1, 2, 0, 2) }
    fun quickLevel(level: Int) = level % 4 != 0

    /** Throws the six shells: each lies mouth up or down by itself. */
    fun throwShells(s: PachisiState): PachisiState {
        var seed = s.seed; var faces = 0
        repeat(6) { i -> val r = FairDice.pick(seed, 2); seed = r.next; if (r.face == 1) faces = faces or (1 shl i) }
        val up = faces.countOneBits(); val n = move(up)
        return s.copy(throwN = n, shells = up, faces = faces, seed = seed, graces = if (grace(n)) s.graces + 1 else 0)
    }

    fun canMove(s: PachisiState, piece: Int, n: Int = s.throwN, seat: Int = s.turn): Boolean {
        val at = s.pieces[seat].getOrNull(piece) ?: return false
        if (at == HOME || n == 0) return false
        return true
    }
    fun legal(s: PachisiState): List<Int> = if (s.throwN == 0 || s.winner >= 0) emptyList() else s.pieces[s.turn].indices.filter { canMove(s, it) }
    fun choices(s: PachisiState): List<Int> = legal(s).distinctBy { s.pieces[s.turn][it] }

    fun pass(s: PachisiState): PachisiState = after(s)
    private fun after(s: PachisiState): PachisiState { var t = s.turn; do t = (t + 1) % 4 while (s.seats[t] == 0); return s.copy(turn = t, throwN = 0, graces = 0, turns = s.turns + 1) }

    /** Any throw that reaches the middle brings a piece home, so nobody waits for a throw that cannot come. */
    fun target(at: Int, n: Int) = if (at < 0) n - 1 else minOf(at + n, HOME)

    fun step(s: PachisiState, piece: Int, keep: Boolean = false): PachisiStep {
        val seat = s.turn; val from = s.pieces[seat][piece]; val to = target(from, s.throwN); val sq = square(seat, to)
        val hit = if (sq == null || sq in Castles) emptyList() else s.pieces.indices.filter { it != seat }.flatMap { o -> s.pieces[o].indices.filter { square(o, s.pieces[o][it]) == sq }.map { o to it } }
        val pieces = s.pieces.mapIndexed { o, list -> list.mapIndexed { i, at -> if (o == seat && i == piece) to else if ((o to i) in hit) -1 else at } }
        val won = pieces[seat].all { it == HOME }; val again = !won && grace(s.throwN)
        val n = s.copy(pieces = pieces, winner = if (won) seat else -1, wins = if (won) s.wins.mapIndexed { i, w -> if (i == seat) w + 1 else w } else s.wins, back = if (keep) PachisiBack(s.pieces, s.turn, s.throwN, s.shells, s.seed, s.graces) else s.back)
        return PachisiStep(if (won) n else if (again) n.copy(throwN = 0) else after(n), seat, piece, from, to, hit, again)
    }
    fun undo(s: PachisiState): PachisiState = s.back?.let { b -> s.copy(pieces = b.pieces, turn = b.turn, throwN = b.throwN, shells = b.shells, seed = b.seed, graces = b.graces, back = null, helps = s.helps + 1) } ?: s

    /** The chance of each move from one throw, out of 64. */
    private val chance = mapOf(25 to 1, 10 to 6, 2 to 15, 3 to 20, 4 to 15, 5 to 6, 6 to 1)
    /** How likely a piece standing here is caught before it moves again, about. */
    private fun danger(s: PachisiState, seat: Int, at: Int): Float {
        val sq = square(seat, at) ?: return 0f; if (sq in Castles) return 0f
        var d = 0f
        for (o in s.pieces.indices) if (o != seat) for (p in s.pieces[o]) {
            if (p == HOME) continue
            for ((n, c) in chance) { val t = target(p, n); if (t <= HOME && square(o, t) == sq) d += c / 64f }
        }
        return d.coerceAtMost(.9f)
    }
    private fun worth(at: Int) = if (at < 0) 0f else 6f + at
    fun value(s: PachisiState, piece: Int): Float {
        val seat = s.turn; val st = step(s, piece); val n = st.state; var v = 0f
        if (n.winner == seat) return 10_000f
        for (o in s.pieces.indices) { if (s.seats[o] == 0) continue; for (p in n.pieces[o]) { val w = worth(p); if (o == seat) { v += w + (if (p == HOME) 20f else if (p >= 75) 8f else 0f); v -= danger(n, seat, p) * (w + 8f) } else v -= w * .6f } }
        return v
    }
    fun best(s: PachisiState): Int = choices(s).maxByOrNull { value(s, it) } ?: -1
    fun think(s: PachisiState, strength: Int = s.strength): Int {
        val all = choices(s); if (all.size <= 1) return all.firstOrNull() ?: -1
        val rng = Random(s.seed * 7919 + s.turns); val careless = rise(strength, 1 to .75f, 4 to .45f, 10 to .20f, 18 to .05f, 25 to 0f)
        return if (rng.nextFloat() < careless) all[rng.nextInt(all.size)] else best(s)
    }
    fun stars(s: PachisiState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: PachisiState) = 100 + s.strength * 20 + s.seats.indices.filter { it != 0 && s.seats[it] > 0 }.sumOf { o -> s.pieces[o].sumOf { HOME - it.coerceAtLeast(0) } } / 2 - s.helps.coerceAtMost(6) * 15
}
