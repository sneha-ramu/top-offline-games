package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** One player. Seat 0 is you. [put] is what this player has paid into the pot this hand. */
@Serializable
data class TeenSeat(val who: Int, val chips: Int, val cards: List<Card> = emptyList(), val seen: Boolean = false, val folded: Boolean = false, val put: Int = 0, val said: String = "") {
    val live get() = !folded && cards.isNotEmpty()
}

/**
 * Teen Patti. Every hand starts with the boot; then players go round paying a chaal: a blind player pays the [stake] (or twice it, raising),
 * a player who has seen pays twice the stake (or four times, raising). The hand ends when one player is left, at a show between the last two,
 * or when the pot reaches its limit and everyone still in shows. [ask] is a side show asked of you by computer player [ask].
 */
@Serializable
data class TeenState(
    val level: Int, val endless: Boolean = false, val seed: Long, val seats: List<TeenSeat>, val hand: Int = 0, val button: Int = 0,
    val playing: Boolean = false, val stake: Int = TeenPatti.BOOT, val pot: Int = 0, val toAct: Int = -1, val moves: Int = 0, val ask: Int = -1,
    val winner: Int = -1, val how: String = "", val shown: List<Int> = emptyList(), val loans: Int = 0, val best: Int = TeenPatti.START, val nextWho: Int = 0
) { val you get() = seats[0] }

/** What a computer player knows: its own cards once it has looked, and what everyone has done. */
class TeenView(val cards: List<Card>, val seen: Boolean, val stake: Int, val pot: Int, val live: Int, val seenOthers: Int, val style: Int, val skill: Int, val round: Int, val canShow: Boolean, val canSide: Boolean, val luck: Long)

object TeenPatti {
    const val START = 500; const val LOAN = 500; const val BOOT = 5
    const val HIGH = 0; const val PAIR = 1; const val COLOUR = 2; const val SEQUENCE = 3; const val PURE = 4; const val TRAIL = 5
    val Words = listOf("High card", "Pair", "Colour", "Sequence", "Pure sequence", "Trail")
    /** The pot stops growing here and everyone still in shows. The stake for a blind player stops at [MAX_STAKE]. */
    const val POT_LIMIT = BOOT * 160; const val MAX_STAKE = BOOT * 16

    fun rivals(level: Int) = if (level <= 2) 2 else if (level <= 5) 3 else 4
    fun skill(level: Int) = min(10, 2 + level / 2)
    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25

    // ==================== RANKS ====================

    private fun high(c: Card) = if (c.rank == 1) 14 else c.rank
    /**
     * The worth of three cards: kind in the high bits, then what breaks ties. Sequences run A-K-Q highest, then A-2-3, then K-Q-J down to 4-3-2.
     */
    fun value(cards: List<Card>): Int {
        val r = cards.map { high(it) }.sortedDescending(); val flush = cards.map { it.suit }.distinct().size == 1
        val seq = when { r == listOf(14, 13, 12) -> 15; r == listOf(14, 3, 2) -> 14; r[0] - r[1] == 1 && r[1] - r[2] == 1 -> r[0]; else -> 0 }
        return when {
            r[0] == r[2] -> TRAIL shl 20 or r[0]
            seq > 0 && flush -> PURE shl 20 or seq
            seq > 0 -> SEQUENCE shl 20 or seq
            flush -> COLOUR shl 20 or (r[0] shl 8) or (r[1] shl 4) or r[2]
            r[0] == r[1] || r[1] == r[2] -> { val pair = r[1]; val kick = if (r[0] == r[1]) r[2] else r[0]; PAIR shl 20 or (pair shl 4) or kick }
            else -> (r[0] shl 8) or (r[1] shl 4) or r[2]
        }
    }
    fun kind(v: Int) = v shr 20
    fun name(v: Int): String { val k = kind(v); val rank = listOf("", "", "twos", "threes", "fours", "fives", "sixes", "sevens", "eights", "nines", "tens", "jacks", "queens", "kings", "aces")
        return when (k) { TRAIL -> "Trail of ${rank[v and 15]}"; PAIR -> "Pair of ${rank[v shr 4 and 15]}"; else -> Words[k] } }

    // ==================== TABLE ====================

    fun new(level: Int, endless: Boolean, seed: Long): TeenState {
        val n = rivals(level); val order = Cards.shuffled((0 until 6).map { Card(it) }, seed + 5).map { it.id }
        return TeenState(level, endless, seed, listOf(TeenSeat(-1, START)) + (0 until n).map { TeenSeat(order[it], 1_000_000) }, button = (seed and 0xFF).toInt() % (n + 1))
    }
    private fun deck(s: TeenState) = Cards.shuffled(Cards.deck(), s.seed * 41 + s.hand * 7919L)
    private fun TeenState.set(i: Int, f: (TeenSeat) -> TeenSeat) = copy(seats = seats.mapIndexed { k, x -> if (k == i) f(x) else x })
    private fun next(s: TeenState, from: Int): Int { val n = s.seats.size; for (k in 1..n) { val i = (from + k) % n; if (s.seats[i].live) return i }; return -1 }
    private fun prev(s: TeenState, from: Int): Int { val n = s.seats.size; for (k in 1..n) { val i = (from - k + n * 2) % n; if (s.seats[i].live) return i }; return -1 }
    fun live(s: TeenState) = s.seats.count { it.live }

    /** The boot goes in, three cards each, and the player after the dealer starts. Out of chips, the house lends you more. */
    fun deal(s0: TeenState): TeenState {
        if (s0.playing) return s0
        var s = s0; if (s.you.chips < BOOT * 4) s = s.copy(loans = s.loans + 1).set(0) { it.copy(chips = it.chips + LOAN) }
        val d = deck(s.copy(hand = s.hand + 1)); var k = 0
        val button = (s.button + 1) % s.seats.size
        s = s.copy(hand = s.hand + 1, button = button, playing = true, stake = BOOT, ask = -1, winner = -1, how = "", shown = emptyList(), moves = 0,
            seats = s.seats.map { it.copy(cards = listOf(d[k++], d[k++], d[k++]), seen = false, folded = false, put = BOOT, said = "Boot", chips = it.chips - BOOT) })
        return s.copy(pot = BOOT * s.seats.size, toAct = (button + 1) % s.seats.size)
    }

    /** What the player to act pays to stay in: the stake when blind, twice it once seen. */
    fun chaal(s: TeenState, i: Int = s.toAct) = if (i < 0) 0 else if (s.seats[i].seen) s.stake * 2 else s.stake
    fun canRaise(s: TeenState) = s.toAct >= 0 && s.stake * 2 <= MAX_STAKE
    fun canShow(s: TeenState) = s.toAct >= 0 && live(s) == 2
    /** A side show: you have seen, three or more are in, and the player before you has seen too. */
    fun canSide(s: TeenState) = s.toAct >= 0 && s.seats[s.toAct].seen && live(s) >= 3 && s.seats[prev(s, s.toAct)].seen

    fun see(s: TeenState, i: Int = 0) = if (!s.playing || s.seats[i].seen || !s.seats[i].live) s else s.set(i) { it.copy(seen = true, said = if (i == 0) it.said else "Seen") }.copy(moves = s.moves + 1)
    private fun pay(s: TeenState, i: Int, amount: Int, words: String): TeenState {
        val a = if (i == 0) min(amount, s.seats[0].chips) else amount
        return s.set(i) { it.copy(chips = it.chips - a, put = it.put + a, said = words) }.copy(pot = s.pot + a, moves = s.moves + 1)
    }
    private fun onward(s: TeenState): TeenState {
        if (live(s) == 1) return finish(s, s.seats.indexOfFirst { it.live }, "fold", emptyList())
        if (s.pot >= POT_LIMIT) return showAll(s)
        return s.copy(toAct = next(s, s.toAct))
    }
    fun pack(s: TeenState): TeenState { if (s.toAct < 0) return s; return onward(s.set(s.toAct) { it.copy(folded = true, said = "Pack") }.copy(moves = s.moves + 1)) }
    fun call(s: TeenState): TeenState {
        if (s.toAct < 0) return s
        // Short of chips, you put in what you have and everyone still in shows.
        if (s.toAct == 0 && s.you.chips < chaal(s)) return showAll(pay(s, 0, s.you.chips, "All in"))
        return onward(pay(s, s.toAct, chaal(s), "Chaal ${chaal(s)}"))
    }
    fun raise(s: TeenState): TeenState { if (!canRaise(s) || s.toAct == 0 && s.you.chips < chaal(s) * 2) return call(s); val t = s.copy(stake = s.stake * 2); return onward(pay(t, s.toAct, chaal(t), "Raise ${chaal(t)}")) }
    /** Pay and see both last hands; the better wins, and on equal hands the one who asked loses. */
    fun show(s: TeenState): TeenState {
        if (!canShow(s)) return s
        val i = s.toAct; val j = next(s, i); val t = pay(s, i, chaal(s), "Show")
        val vi = value(t.seats[i].cards); val vj = value(t.seats[j].cards)
        return finish(t, if (vi > vj) i else j, "show", listOf(i, j))
    }
    /** Ask the player before for a side show. A computer answers at once; you answer with [answer]. */
    fun side(s: TeenState): TeenState {
        if (!canSide(s)) return s
        val i = s.toAct; val j = prev(s, i); val t = pay(s, i, chaal(s), "Side show")
        if (j == 0) return t.copy(ask = i)
        return if (accepts(view(t, j))) compare(t, i, j) else onward(t.set(j) { it.copy(said = "No side show") })
    }
    /** Your answer to a side show asked of you. */
    fun answer(s: TeenState, yes: Boolean): TeenState { if (s.ask < 0) return s; val i = s.ask; val t = s.copy(ask = -1); return if (yes) compare(t, i, 0) else onward(t.set(0) { it.copy(said = "No side show") }) }
    private fun compare(s: TeenState, asker: Int, other: Int): TeenState {
        val lose = if (value(s.seats[asker].cards) > value(s.seats[other].cards)) other else asker
        return onward(s.set(lose) { it.copy(folded = true, said = "Lost side show") }.copy(shown = listOf(asker, other)))
    }
    private fun showAll(s: TeenState): TeenState { val ins = s.seats.indices.filter { s.seats[it].live }; return finish(s, ins.maxBy { value(s.seats[it].cards) }, "limit", ins) }
    private fun finish(s: TeenState, w: Int, how: String, shown: List<Int>): TeenState {
        val t = s.set(w) { it.copy(chips = it.chips + s.pot) }.copy(playing = false, toAct = -1, winner = w, how = how, shown = shown, ask = -1)
        return t.copy(best = max(t.best, t.you.chips))
    }

    fun reached(s: TeenState) = !s.endless && !s.playing && s.hand > 0 && s.you.chips >= goal(s.level)
    fun stars(s: TeenState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
    fun showing(s: TeenState, i: Int) = i == 0 && s.you.seen || !s.playing && s.hand > 0 && (i in s.shown || i == s.winner && s.how != "fold") || i == 0 && !s.playing && s.hand > 0

    // ==================== THE COMPUTER PLAYERS ====================

    fun view(s: TeenState, i: Int): TeenView { val x = s.seats[i]
        return TeenView(if (x.seen) x.cards else emptyList(), x.seen, s.stake, s.pot, live(s), s.seats.count { it.live && it.seen } - if (x.seen) 1 else 0, if (x.who < 0) 3 else x.who, skill(s.level), s.moves / max(1, live(s)),
            live(s) == 2, x.seen && live(s) >= 3 && s.seats[prev(s, i)].seen, s.seed * 131 + s.hand * 977L + s.moves * 31L + i) }

    /** How often three cards beat [rivals] unknown hands. */
    fun strength(cards: List<Card>, rivals: Int, luck: Long, tries: Int = 300): Double {
        if (rivals <= 0) return 1.0
        val mine = value(cards); val rest = Cards.deck().filter { c -> cards.none { it.id % 52 == c.id % 52 } }.toMutableList(); val r = Random(luck); var score = 0.0
        repeat(tries) { for (k in 0 until 3 * rivals) { val j = k + r.nextInt(rest.size - k); val t = rest[k]; rest[k] = rest[j]; rest[j] = t }
            var beaten = false; var tie = 1; for (o in 0 until rivals) { val v = value(rest.subList(o * 3, o * 3 + 3)); if (v > mine) { beaten = true; break } else if (v == mine) tie++ }; if (!beaten) score += 1.0 / tie }
        return score / tries
    }
    private val Bold = doubleArrayOf(.8, 1.3, 1.1, 1.0, 1.15, .85)
    private val Bluff = doubleArrayOf(.03, .08, .22, .06, .12, .04)
    /** A move: 0 pack, 1 chaal, 2 raise, 3 show, 4 side show, 5 look at the cards first. */
    fun decide(v: TeenView): Int {
        val r = Random(v.luck); val st = v.style.coerceIn(0, 5)
        if (!v.seen) {
            // Blind players stay blind a little while, the bold ones longer; looking is free.
            val stay = (1 + 3 * Bold[st]).toInt()
            return if (v.round < stay && r.nextDouble() < .8) (if (r.nextDouble() < .12 * Bold[st] && v.stake * 2 <= MAX_STAKE) 2 else 1) else 5
        }
        val e = (strength(v.cards, v.live - 1, v.luck, 200) + (r.nextDouble() - .5) * (.4 - v.skill * .03)).coerceIn(0.0, 1.0)
        val fair = 1.0 / v.live; val edge = e / fair
        if (v.canShow && (edge > 1.15 || v.pot > POT_LIMIT * .6 && edge > .9)) return 3
        if (edge * Bold[st] > 1.7 && v.stake * 2 <= MAX_STAKE && r.nextDouble() < .45) return 2
        if (edge * Bold[st] > .85 || r.nextDouble() < Bluff[st]) return if (v.canSide && edge < 1.2 && r.nextDouble() < .3) 4 else 1
        return 0
    }
    /** Whether a computer agrees to a side show: when it feels strong enough. */
    fun accepts(v: TeenView) = v.seen && strength(v.cards, v.live - 1, v.luck, 160) > .42 / Bold[v.style.coerceIn(0, 5)]
    fun play(s: TeenState, m: Int) = when (m) { 0 -> pack(s); 2 -> raise(s); 3 -> if (canShow(s)) show(s) else call(s); 4 -> if (canSide(s)) side(s) else call(s); 5 -> see(s, s.toAct); else -> call(s) }
    /** The computer player to act takes its turn (looking at its cards counts as part of the turn). */
    fun bot(s: TeenState): TeenState { if (s.toAct <= 0 || s.ask >= 0) return s; val m = decide(view(s, s.toAct)); return if (m == 5) see(s, s.toAct) else play(s, m) }
    /** For your hint: your chance against the players still in, once you have seen. */
    fun advice(s: TeenState): Pair<Double, Int> { val v = view(s, 0); if (!v.seen) return -1.0 to 1; val e = strength(v.cards, v.live - 1, v.luck, 600); val fair = 1.0 / v.live
        return e to when { v.canShow && e > .5 -> 3; e > fair * 1.6 && canRaise(s) -> 2; e > fair * .75 -> 1; else -> 0 } }
}
