package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Just enough to step back to the last choice. */
@Serializable
data class LudoBack(val pawns: List<List<Int>>, val turn: Int, val die: Int, val sixes: Int, val tries: Int, val seed: Int)

/**
 * A round of Ludo. Seats 0..3 go clockwise from the bottom left. A pawn's place: -1 in the yard, 0..50 on the ring counted from its own start,
 * 51..55 in its home lane, 56 home.
 */
@Serializable
data class LudoState(
    val level: Int,
    /** For each seat: 0 nobody, 1 a person, 2 the computer. */
    val seats: List<Int>,
    val quick: Boolean = true,
    val pawns: List<List<Int>>,
    val turn: Int = 0,
    /** 0 while the die still has to be thrown. */
    val die: Int = 0,
    val sixes: Int = 0,
    /** Throws already used while every pawn waits in the yard; three are allowed. */
    val tries: Int = 0,
    val seed: Int = 1,
    val winner: Int = -1,
    val helps: Int = 0,
    val turns: Int = 0,
    val back: LudoBack? = null,
    val wins: List<Int> = listOf(0, 0, 0, 0),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** What a move does: the places the pawn steps on, who is sent back, and the state afterwards. */
class LudoStep(val state: LudoState, val seat: Int, val pawn: Int, val from: Int, val to: Int, val hit: List<Pair<Int, Int>>, val again: Boolean)

object Ludo {
    const val HOME = 56
    /** The 52 squares of the ring as (column, row) on a board of 15 by 15, from the first seat's start. */
    val Ring: List<Pair<Int, Int>> = buildList {
        fun run(x: Int, y: Int, dx: Int, dy: Int, n: Int) = repeat(n) { add(x + dx * it to y + dy * it) }
        run(6, 13, 0, -1, 5); run(5, 8, -1, 0, 6); add(0 to 7); run(0, 6, 1, 0, 6); run(6, 5, 0, -1, 6); add(7 to 0); run(8, 0, 0, 1, 6); run(9, 6, 1, 0, 6); add(14 to 7); run(14, 8, -1, 0, 6); run(8, 9, 0, 1, 6); add(7 to 14); add(6 to 14)
    }
    private fun turned(seat: Int, x: Int, y: Int): Pair<Int, Int> { var a = x; var b = y; repeat(seat) { val t = a; a = 14 - b; b = t }; return a to b }
    /** Places counted from the seat's own start, for its pawns on the ring, in the home lane and home. */
    fun cell(seat: Int, at: Int): Pair<Int, Int> = if (at <= 50) Ring[(at + seat * 13) % 52] else turned(seat, 7, 13 - (at - 51))
    fun ring(seat: Int, at: Int) = if (at in 0..50) (at + seat * 13) % 52 else -1
    /** Squares where nobody can be caught: the four starts and the four stars. */
    val Safe = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    fun need(quick: Boolean) = if (quick) 2 else 4
    fun new(level: Int, seed: Int, seats: List<Int>, quick: Boolean, endless: Boolean = false, friend: Boolean = false, wins: List<Int> = listOf(0, 0, 0, 0), strength: Int = level): LudoState {
        val on = seats.indices.filter { seats[it] > 0 }; val first = FairDice.pick(seed, on.size)
        return LudoState(level, seats, quick, List(4) { s -> if (seats[s] == 0) emptyList() else if (quick) listOf(0, -1, -1, -1) else listOf(-1, -1, -1, -1) }, turn = if (level <= 3 && !endless && !friend) on.first() else on[first.face], seed = first.next, endless = endless, friend = friend, wins = wins, strength = strength)
    }
    /** Who plays in a level: one rival to begin with, later two and three. */
    fun rivals(level: Int) = when { level <= 2 -> listOf(1, 0, 2, 0); level % 3 == 0 -> listOf(1, 2, 2, 0); level % 3 == 1 -> listOf(1, 2, 2, 2); else -> listOf(1, 0, 2, 0) }

    private fun leaves(s: LudoState, die: Int) = die == 6 || (s.quick && die == 1)

    /** A wall: two pawns of one colour on a square that is not safe. Nobody else may land there or go past. */
    fun wall(s: LudoState, ring: Int, mover: Int): Boolean = ring !in Safe && s.pawns.indices.any { o -> o != mover && s.pawns[o].count { ring(o, it) == ring } >= 2 }

    fun canMove(s: LudoState, pawn: Int, die: Int = s.die, seat: Int = s.turn): Boolean {
        val at = s.pawns[seat].getOrNull(pawn) ?: return false
        if (at == HOME || die == 0) return false
        if (at < 0) return leaves(s, die)
        if (at + die > HOME) return false
        for (k in 1..die) { val r = ring(seat, at + k); if (r >= 0 && wall(s, r, seat)) return false }
        return true
    }
    fun legal(s: LudoState): List<Int> = if (s.die == 0 || s.winner >= 0) emptyList() else s.pawns[s.turn].indices.filter { canMove(s, it) }
    /** Pawns on the same place are the same choice. */
    fun choices(s: LudoState): List<Int> = legal(s).distinctBy { s.pawns[s.turn][it] }

    /** Throws the die. A third six in a row is taken away: the turn is over. */
    fun roll(s: LudoState): LudoState { val r = FairDice.roll(s.seed); return s.copy(die = r.face, seed = r.next, sixes = if (r.face == 6) s.sixes + 1 else 0) }
    fun tooManySixes(s: LudoState) = s.die == 6 && s.sixes >= 3
    /** Nothing can move: throw again while all pawns wait in the yard (three tries), or the next player's turn. */
    fun pass(s: LudoState): LudoState {
        val waiting = s.pawns[s.turn].all { it < 0 || it == HOME }
        return if (!tooManySixes(s) && waiting && s.tries < 2 && s.die != 6) s.copy(die = 0, tries = s.tries + 1, sixes = 0) else after(s)
    }
    private fun after(s: LudoState): LudoState { var t = s.turn; do t = (t + 1) % 4 while (s.seats[t] == 0); return s.copy(turn = t, die = 0, sixes = 0, tries = 0, turns = s.turns + 1) }

    fun move(s: LudoState, pawn: Int, keep: Boolean = false): LudoStep {
        val seat = s.turn; val from = s.pawns[seat][pawn]; val to = if (from < 0) 0 else from + s.die; val r = ring(seat, to)
        val hit = if (r < 0 || r in Safe) emptyList() else s.pawns.indices.filter { it != seat }.flatMap { o -> s.pawns[o].indices.filter { ring(o, s.pawns[o][it]) == r }.map { o to it } }
        val pawns = s.pawns.mapIndexed { o, list -> list.mapIndexed { i, at -> if (o == seat && i == pawn) to else if ((o to i) in hit) -1 else at } }
        val won = pawns[seat].count { it == HOME } >= need(s.quick); val again = !won && (s.die == 6 || hit.isNotEmpty() || to == HOME)
        val n = s.copy(pawns = pawns, winner = if (won) seat else -1, wins = if (won) s.wins.mapIndexed { i, w -> if (i == seat) w + 1 else w } else s.wins, tries = 0, back = if (keep) LudoBack(s.pawns, s.turn, s.die, s.sixes, s.tries, s.seed) else s.back)
        return LudoStep(if (won) n else if (again) n.copy(die = 0) else after(n), seat, pawn, from, to, hit, again)
    }
    fun undo(s: LudoState): LudoState = s.back?.let { b -> s.copy(pawns = b.pawns, turn = b.turn, die = b.die, sixes = b.sixes, tries = b.tries, seed = b.seed, back = null, helps = s.helps + 1) } ?: s

    /** How likely a pawn standing here is caught before it can move on, about. */
    private fun danger(s: LudoState, seat: Int, at: Int): Float {
        val r = ring(seat, at); if (r < 0 || r in Safe) return 0f
        if (s.pawns[seat].count { it == at } >= 2) return 0f
        var d = 0f
        for (o in s.pawns.indices) if (o != seat) for (p in s.pawns[o]) {
            if (p < 0) { val gap = (r - o * 13 + 52) % 52; if (gap in 1..6) d += .03f; continue }
            if (p > 50) continue
            val gap = (r - ring(o, p) + 52) % 52; if (gap == 0 || p + gap > 50) continue; if (gap <= 6) d += 1f / 6f + (if (gap == 6) .02f else 0f) else if (gap <= 12) d += .05f
        }
        return d.coerceAtMost(.9f)
    }
    private fun worth(at: Int) = if (at < 0) 0f else 7f + at

    /** Looks at what each move gains and risks; nobody sees the die before it is thrown. */
    fun value(s: LudoState, pawn: Int): Float {
        val seat = s.turn; val step = move(s, pawn); val n = step.state; var v = 0f
        if (n.winner == seat) return 1000f
        for (o in s.pawns.indices) { if (s.seats[o] == 0) continue; for (p in n.pawns[o]) { val w = worth(p); if (o == seat) { v += w + (if (p == HOME) 14f else if (p > 50) 6f else 0f); v -= danger(n, seat, p) * (w + 10f) } else v -= w * .55f } }
        val r = ring(seat, step.to); if (r >= 0 && r !in Safe && n.pawns[seat].count { it == step.to } >= 2) v += 4f
        if (step.again && s.die != 6) v += 6f
        // Pawns just ahead are a chance to catch one next time.
        for (p in n.pawns[seat]) { val a = ring(seat, p); if (a < 0) continue; for (o in n.pawns.indices) if (o != seat) for (q in n.pawns[o]) { val b = ring(o, q); if (b < 0 || b in Safe) continue; val gap = (b - a + 52) % 52; if (gap in 1..6 && p + gap <= 50) v += worth(q) * .06f } }
        return v
    }
    fun best(s: LudoState): Int = choices(s).maxByOrNull { value(s, it) } ?: -1
    fun think(s: LudoState, strength: Int = s.strength): Int {
        val all = choices(s); if (all.size <= 1) return all.firstOrNull() ?: -1
        val rng = Random(s.seed * 7919 + s.turns); val careless = rise(strength, 1 to .80f, 4 to .50f, 10 to .22f, 18 to .06f, 25 to 0f)
        return if (rng.nextFloat() < careless) all[rng.nextInt(all.size)] else best(s)
    }
    fun stars(s: LudoState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    /** More for every square your rivals still had to go. */
    fun score(s: LudoState) = 100 + s.strength * 20 + s.seats.indices.filter { it != 0 && s.seats[it] > 0 }.sumOf { o -> s.pawns[o].sumOf { HOME - it.coerceAtLeast(0) } } - s.helps.coerceAtMost(6) * 15
}
