package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * A match of Draw Dominoes with the double-six set, 2 to 4 players. Player 0 is the person at the bottom; the others follow clockwise.
 * A round is its deal ([seed]) and the moves made: a play is tile * 2 + end (0 the left end, 1 the right), or DRAW, or PASS.
 */
@Serializable
data class DominoesState(
    val level: Int,
    val players: Int = 2,
    val seed: Int = 1,
    val moves: List<Int> = emptyList(),
    val scores: List<Int> = listOf(0, 0, 0, 0),
    val round: Int = 1,
    /** Who opens this round; -1 means the holder of the highest double. */
    val opener: Int = -1,
    val target: Int = 100,
    val helps: Int = 0,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** A tile on the table: [outer] is the number left open at its end of the line. */
class DominoesPlaced(val tile: Int, val inner: Int, val outer: Int) { val double get() = inner == outer }

/** A round played out from its deal. */
class DominoesRound(val players: Int, seed: Int, opener: Int) {
    val hands = List(players) { ArrayList<Int>() }
    val yard = ArrayList<Int>()
    var first = -1; private set
    val left = ArrayList<DominoesPlaced>(); val right = ArrayList<DominoesPlaced>()
    var turn = 0; private set
    var over = false; private set
    /** Who won the round (-1 for a tie when blocked) and how many points they took. */
    var winner = -1; private set
    var points = 0; private set
    var blocked = false; private set
    private var passes = 0
    /** The numbers each player was seen to be without (when they drew or passed). */
    val voids = List(players) { BooleanArray(7) }
    val count get() = (if (first >= 0) 1 else 0) + left.size + right.size

    init {
        val deck = (0 until 28).shuffled(Random(seed)); val per = if (players == 2) 7 else 5
        for (p in 0 until players) hands[p].addAll(deck.subList(p * per, p * per + per)); yard.addAll(deck.subList(players * per, 28))
        turn = if (opener in 0 until players) opener else {
            // The highest double opens; with no double out, the heaviest tile.
            val best = (0 until players).maxBy { p -> hands[p].maxOf { t -> val (a, b) = Dominoes.pair(t); if (a == b) 100 + a else a + b } }; best
        }
    }
    val leftEnd get() = if (left.isNotEmpty()) left.last().outer else Dominoes.pair(first).first
    val rightEnd get() = if (right.isNotEmpty()) right.last().outer else Dominoes.pair(first).second
    fun fits(t: Int, side: Int): Boolean { if (first < 0) return side == 1; val (a, b) = Dominoes.pair(t); val e = if (side == 0) leftEnd else rightEnd; return a == e || b == e }
    /** Plays that are possible now; if none, a draw; if the yard is empty too, a pass. */
    fun legal(): List<Int> {
        if (over) return emptyList()
        val out = ArrayList<Int>(); for (t in hands[turn]) for (side in 0..1) if (fits(t, side)) { if (first >= 0 && side == 1 && fits(t, 0) && leftEnd == rightEnd) continue; out += t * 2 + side }
        if (out.isNotEmpty()) return out
        return listOf(if (yard.isNotEmpty()) Dominoes.DRAW else Dominoes.PASS)
    }
    fun play(m: Int) {
        val p = turn
        when (m) {
            Dominoes.DRAW -> { if (first >= 0) { voids[p][leftEnd] = true; voids[p][rightEnd] = true }; hands[p] += yard.removeAt(yard.size - 1); return }
            Dominoes.PASS -> { if (first >= 0) { voids[p][leftEnd] = true; voids[p][rightEnd] = true }; passes++; if (passes >= players) finishBlocked() else turn = (turn + 1) % players; return }
        }
        val t = m / 2; val side = m % 2; hands[p].remove(t); passes = 0
        if (first < 0) first = t else { val (a, b) = Dominoes.pair(t); val e = if (side == 0) leftEnd else rightEnd; val outer = if (a == e) b else a; (if (side == 0) left else right) += DominoesPlaced(t, e, outer) }
        // A new tile clears what was known about the others for the numbers now open? No: what they lacked they still lack.
        if (hands[p].isEmpty()) { over = true; winner = p; points = (0 until players).filter { it != p }.sumOf { pips(it) }; return }
        turn = (turn + 1) % players
    }
    fun pips(p: Int) = hands[p].sumOf { val (a, b) = Dominoes.pair(it); a + b }
    private fun finishBlocked() {
        over = true; blocked = true; val low = (0 until players).minOf { pips(it) }; val best = (0 until players).filter { pips(it) == low }
        if (best.size > 1) { winner = -1; points = 0 } else { winner = best[0]; points = (0 until players).filter { it != winner }.sumOf { pips(it) } }
    }
    fun copyRound(): DominoesRound { val r = DominoesRound(players, 0, 0); r.copyFrom(this); return r }
    private fun copyFrom(o: DominoesRound) {
        for (p in 0 until players) { hands[p].clear(); hands[p].addAll(o.hands[p]); o.voids[p].copyInto(voids[p]) }
        yard.clear(); yard.addAll(o.yard); first = o.first; left.clear(); left.addAll(o.left); right.clear(); right.addAll(o.right)
        turn = o.turn; over = o.over; winner = o.winner; points = o.points; blocked = o.blocked; passes = o.passes
    }
}

object Dominoes {
    const val DRAW = 100; const val PASS = 101
    private val pairs = buildList { for (a in 0..6) for (b in a..6) add(a to b) }
    fun pair(t: Int) = pairs[t]
    fun tileOf(a: Int, b: Int) = pairs.indexOf(if (a <= b) a to b else b to a)

    fun round(s: DominoesState) = DominoesRound(s.players, s.seed, s.opener).also { r -> for (m in s.moves) r.play(m) }
    /** Who made each move. */
    fun movers(s: DominoesState): List<Int> { val r = DominoesRound(s.players, s.seed, s.opener); return s.moves.map { m -> val p = r.turn; r.play(m); p } }
    fun matchOver(s: DominoesState) = !s.endless && s.scores.any { it >= s.target }
    /** The player who is ahead when the match is over. */
    fun leader(s: DominoesState) = (0 until s.players).maxBy { s.scores[it] }

    // ==================== THE COMPUTER ====================

    /** How good a play looks to the player to move, without looking ahead. */
    private fun feel(r: DominoesRound, m: Int, careful: Boolean): Float {
        val t = m / 2; val side = m % 2; val (a, b) = pair(t); val me = r.turn; val hand = r.hands[me]
        var v = (a + b) * 1.0f
        if (a == b) v += 4f
        val newEnd = if (r.first < 0) -1 else { val e = if (side == 0) r.leftEnd else r.rightEnd; if (a == e) b else a }
        val ends = if (r.first < 0) listOf(a, b) else listOf(newEnd, if (side == 0) r.rightEnd else r.leftEnd)
        // Keep something to play next time: tiles left in hand that match the ends after this play.
        val follow = hand.count { x -> x != t && pair(x).let { (c, d) -> c in ends || d in ends } }
        v += follow * 2.2f
        // Numbers I hold many of are good to leave open.
        if (newEnd >= 0) v += hand.count { x -> x != t && pair(x).let { (c, d) -> c == newEnd || d == newEnd } } * 1.6f
        if (careful) {
            val next = (me + 1) % r.players
            if (ends.all { r.voids[next][it] }) v += 9f else if (ends.any { r.voids[next][it] }) v += 3f
            // Count what is already out: an end number with all seven tiles gone cannot be answered by anyone.
            if (newEnd >= 0) { val seen = (r.left + r.right).count { pl -> pair(pl.tile).let { it.first == newEnd || it.second == newEnd } } + (if (r.first >= 0 && pair(r.first).let { it.first == newEnd || it.second == newEnd }) 1 else 0) + hand.count { x -> x != t && pair(x).let { it.first == newEnd || it.second == newEnd } }
                if (seen >= 6) v += 5f }
        }
        return v
    }
    private fun greedy(r: DominoesRound, careful: Boolean, rng: Random?, noise: Float): Int {
        val all = r.legal(); if (all.size == 1) return all[0]
        return all.maxBy { feel(r, it, careful) + (rng?.nextFloat() ?: 0f) * noise }
    }

    /** Deals the tiles the player to move cannot see, in a way that agrees with what was seen. */
    private fun guess(r: DominoesRound, rng: Random): DominoesRound {
        val me = r.turn; val g = r.copyRound(); val hidden = ArrayList<Int>(); for (p in 0 until r.players) if (p != me) hidden += r.hands[p]; hidden += r.yard
        repeat(30) {
            hidden.shuffle(rng); var i = 0; var ok = true
            for (p in 0 until r.players) if (p != me) { val n = r.hands[p].size; val take = hidden.subList(i, i + n); if (take.any { t -> pair(t).let { r.voids[p][it.first] || r.voids[p][it.second] } }) ok = false; i += n }
            if (ok || it == 29) { i = 0; for (p in 0 until r.players) if (p != me) { val n = r.hands[p].size; g.hands[p].clear(); g.hands[p].addAll(hidden.subList(i, i + n)); i += n }; g.yard.clear(); g.yard.addAll(hidden.subList(i, hidden.size)); return g }
        }
        return g
    }
    /** Plays a round to its end with sensible moves; returns what it was worth to [me]. */
    private fun playout(r: DominoesRound, me: Int, rng: Random): Int {
        var n = 0
        while (!r.over && n++ < 200) r.play(greedy(r, true, rng, 2.5f))
        return when { r.winner == me -> r.points; r.winner < 0 -> 0; else -> -r.points }
    }

    class Plan(val careless: Float, val careful: Boolean, val noise: Float, val samples: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .85f, 3 to .6f, 6 to .32f, 9 to .14f, 12 to .04f, 14 to 0f),
        careful = level >= 9,
        noise = rise(level, 1 to 12f, 6 to 6f, 12 to 2f, 16 to 0f),
        samples = if (level < 16) 0 else rise(level, 16 to 12f, 22 to 40f, 30 to 120f).toInt(),
        ms = rise(level, 16 to 250f, 30 to 900f).toInt()
    )

    /** The computer's move. A beginner plays any tile that fits; then it learns to shed heavy tiles and keep choices; higher up it remembers who could not play and tries out each choice against many guesses of the hidden tiles. */
    fun think(s: DominoesState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int = think(round(s), strength, s.seed * 7919 + s.moves.size * 104729 + s.round * 31, stop)
    fun think(r: DominoesRound, strength: Int, salt: Int, stop: () -> Boolean = { false }): Int {
        val all = r.legal(); if (all.size <= 1) return all.firstOrNull() ?: PASS
        val p = plan(strength); val rng = Random(salt)
        if (rng.nextFloat() < p.careless) return all[rng.nextInt(all.size)]
        if (p.samples == 0) return greedy(r, p.careful, rng, p.noise)
        val clock = SearchClock(p.ms, stop); val me = r.turn; val sum = DoubleArray(all.size); var done = 0
        for (k in 0 until p.samples) {
            if (k > 4 && clock.late()) break
            val world = guess(r, rng)
            for ((i, m) in all.withIndex()) { val w = world.copyRound(); w.play(m); sum[i] += playout(w, me, Random(salt + k * 977 + i)).toDouble() }
            done++
        }
        if (done == 0) return greedy(r, true, rng, 0f)
        return all.indices.maxBy { sum[it] + feel(r, all[it], true) * .05 * done }.let { all[it] }
    }
    fun hint(s: DominoesState, stop: () -> Boolean = { false }) = think(s.copy(seed = s.seed), 28, stop)

    fun play(s: DominoesState, m: Int) = s.copy(moves = s.moves + m)
    /** After a round: points to the winner, and the next deal. */
    fun nextRound(s: DominoesState, seed: Int): DominoesState {
        val r = round(s); val scores = s.scores.toMutableList(); if (r.winner >= 0) scores[r.winner] += r.points
        return s.copy(seed = seed, moves = emptyList(), scores = scores, round = s.round + 1, opener = if (r.winner >= 0) r.winner else s.opener, helps = s.helps)
    }
    /** Takes back to the person's last play (and the draws that led to it). */
    fun undo(s: DominoesState): DominoesState {
        val who = movers(s); var i = s.moves.indices.lastOrNull { (s.friend || who[it] == 0) && s.moves[it] < DRAW } ?: return s
        while (i > 0 && who[i - 1] == who[i] && s.moves[i - 1] == DRAW) i--
        return s.copy(moves = s.moves.take(i), helps = if (s.friend) s.helps else s.helps + 1)
    }
    fun canUndo(s: DominoesState): Boolean { val who = movers(s); return s.moves.indices.any { (s.friend || who[it] == 0) && s.moves[it] < DRAW } }

    fun targetFor(level: Int) = when { level <= 4 -> 50; level <= 12 -> 75; else -> 100 }
    fun new(level: Int, seed: Int, players: Int, endless: Boolean = false, friend: Boolean = false, strength: Int = level) =
        DominoesState(level, players = if (friend) 2 else players.coerceIn(2, 4), seed = seed, target = if (friend) 100 else targetFor(level), endless = endless, friend = friend, strength = strength)
    fun stars(s: DominoesState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: DominoesState, level: Int = s.level) = 100 + level * 40 + s.scores[0] - (1 until s.players).maxOf { s.scores[it] } / 2 - s.helps.coerceAtMost(8) * 10
}
