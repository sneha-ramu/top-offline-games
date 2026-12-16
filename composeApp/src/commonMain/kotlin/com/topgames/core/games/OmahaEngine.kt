package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Pot-limit Omaha against two to five computer players. It shares its seats, pots and streets with Hold'em Club, but every player
 * has four cards and must use exactly two of them with exactly three from the board, and no bet may be larger than the pot.
 */
@Serializable
data class OmahaState(
    val level: Int, val endless: Boolean = false, val seed: Long, val seats: List<HoldemSeat>, val hand: Int = 0, val button: Int = 0,
    val street: HoldemStreet = HoldemStreet.WAIT, val board: List<Card> = emptyList(), val used: Int = 0, val toAct: Int = -1,
    val current: Int = 0, val minRaise: Int = 10, val raises: Int = 0, val pots: List<HoldemPot> = emptyList(), val moves: Int = 0,
    val loans: Int = 0, val hints: Int = 0, val best: Int = Omaha.START, val nextWho: Int = 0
) { val you get() = seats[0]; val pot get() = seats.sumOf { it.total } }

class OmahaView(
    val cards: List<Card>, val board: List<Card>, val pot: Int, val toCall: Int, val chips: Int, val bet: Int, val current: Int, val minRaise: Int, val big: Int, val potTo: Int,
    val rivals: Int, val street: HoldemStreet, val style: Int, val skill: Int, val canRaise: Boolean, val luck: Long
)

object Omaha {
    const val START = 500; const val LOAN = 500; const val HOLE = 4
    val Blinds = listOf(5, 10, 15, 25, 40, 60, 100, 150, 250, 400, 600, 1000)
    const val RISE = 6

    /** Two computer players at first, then three, four and five as the levels rise. */
    fun rivals(level: Int) = when { level <= 2 -> 2; level <= 5 -> 3; level <= 9 -> 4; else -> 5 }
    fun skill(level: Int) = min(10, 2 + level / 2)
    fun small(s: OmahaState) = if (s.endless) 5 else Blinds[min(Blinds.lastIndex, (s.hand - 1).coerceAtLeast(0) / RISE)]
    fun big(s: OmahaState) = small(s) * 2

    private val Twos = listOf(0 to 1, 0 to 2, 0 to 3, 1 to 2, 1 to 3, 2 to 3)
    private val Threes = (0 until 5).flatMap { a -> (a + 1 until 5).flatMap { b -> (b + 1 until 5).map { c -> Triple(a, b, c) } } }
    /** The best hand from exactly two of [hole] and exactly three of [board] (three to five cards), with the five cards used. */
    fun best(hole: List<Card>, board: List<Card>): Pair<Int, List<Card>> {
        var top = -1; var five = emptyList<Card>(); val pick = ArrayList<Card>(5)
        for ((a, b) in Twos) { if (b >= hole.size) continue
            for ((x, y, z) in Threes) { if (z >= board.size) continue
                pick.clear(); pick.add(hole[a]); pick.add(hole[b]); pick.add(board[x]); pick.add(board[y]); pick.add(board[z])
                val v = PokerHands.value(pick); if (v > top) { top = v; five = pick.toList() } } }
        return top to five
    }
    private fun value(hole: List<Card>, board: List<Card>): Int {
        var top = -1; val pick = ArrayList<Card>(5)
        for ((a, b) in Twos) for ((x, y, z) in Threes) { pick.clear(); pick.add(hole[a]); pick.add(hole[b]); pick.add(board[x]); pick.add(board[y]); pick.add(board[z]); val v = PokerHands.value(pick); if (v > top) top = v }
        return top
    }

    fun new(level: Int, endless: Boolean, seed: Long): OmahaState {
        val n = rivals(level); val order = Cards.shuffled((0 until 6).map { Card(it) }, seed).map { it.id }
        val seats = listOf(HoldemSeat(-1, START)) + (0 until n).map { HoldemSeat(order[it], START) }
        return OmahaState(level, endless, seed, seats, button = (seed and 0xFFFF).toInt() % (n + 1), nextWho = n)
    }

    private fun deck(s: OmahaState) = Cards.shuffled(Cards.deck(), s.seed * 37 + s.hand * 7919L + 5)
    private fun next(s: OmahaState, from: Int, test: (HoldemSeat) -> Boolean): Int { val n = s.seats.size; for (k in 1..n) { val i = (from + k) % n; if (test(s.seats[i])) return i }; return -1 }
    private fun OmahaState.set(i: Int, f: (HoldemSeat) -> HoldemSeat) = copy(seats = seats.mapIndexed { k, x -> if (k == i) f(x) else x })
    private fun needs(s: OmahaState, x: HoldemSeat) = x.live && !x.allIn && (!x.acted || x.bet < s.current)

    fun over(s: OmahaState) = !s.endless && s.street == HoldemStreet.WAIT && (s.you.out || s.seats.drop(1).all { it.out })
    fun won(s: OmahaState) = !s.endless && s.street == HoldemStreet.WAIT && !s.you.out && s.seats.drop(1).all { it.out }
    fun lost(s: OmahaState) = !s.endless && s.street == HoldemStreet.WAIT && s.you.out
    fun stars(s: OmahaState) = if (s.hand <= 30) 3 else if (s.hand <= 60) 2 else 1

    /** Starts the next hand: the button moves, the blinds go in, four cards each. */
    fun deal(s0: OmahaState): OmahaState {
        if (s0.street != HoldemStreet.WAIT || over(s0)) return s0
        var s = s0
        if (s.endless) {
            if (s.you.chips <= 0) s = s.copy(loans = s.loans + 1).set(0) { it.copy(chips = LOAN, out = false) }
            var who = s.nextWho
            s = s.copy(seats = s.seats.mapIndexed { i, x -> if (i > 0 && x.chips <= 0) HoldemSeat(Cards.shuffled((0 until 6).map { Card(it) }, s.seed).map { it.id }[who++ % 6], START) else x }, nextWho = who)
        }
        s = s.copy(hand = s.hand + 1, seats = s.seats.map { it.copy(cards = emptyList(), bet = 0, total = 0, folded = false, allIn = false, acted = false, capped = false, said = "", out = it.chips <= 0) }, board = emptyList(), pots = emptyList())
        val live = s.seats.count { !it.out }; if (live < 2) return s
        val button = next(s, s.button) { !it.out }; s = s.copy(button = button)
        val sb = if (live == 2) button else next(s, button) { !it.out }; val bb = next(s, sb) { !it.out }
        val d = deck(s); var used = 0
        s = s.copy(seats = s.seats.map { if (it.out) it else it.copy(cards = List(HOLE) { d[used++] }) }, used = used)
        s = post(s, sb, small(s), "Small blind"); s = post(s, bb, big(s), "Big blind")
        val first = next(s, bb) { needs(s, it) }
        return s.copy(street = HoldemStreet.PRE, current = big(s), minRaise = big(s), toAct = first, raises = 0).let { if (first < 0) finishStreet(it) else it }
    }
    private fun post(s: OmahaState, i: Int, amount: Int, words: String): OmahaState { val a = min(amount, s.seats[i].chips); return s.set(i) { it.copy(chips = it.chips - a, bet = a, total = a, allIn = it.chips - a == 0, said = words) } }

    // ==================== MOVES ====================

    fun toCall(s: OmahaState, i: Int = s.toAct) = if (i < 0) 0 else min(s.current - s.seats[i].bet, s.seats[i].chips)
    fun canCheck(s: OmahaState) = s.toAct >= 0 && s.current == s.seats[s.toAct].bet
    fun canRaise(s: OmahaState): Boolean { if (s.toAct < 0) return false; val x = s.seats[s.toAct]; return !x.capped && x.chips > s.current - x.bet && s.seats.count { it.live && !it.allIn } > 1 }
    /** The largest bet the pot allows, as the total for the street: call, then raise by the whole pot. */
    fun potTo(s: OmahaState, i: Int = s.toAct) = if (i < 0) 0 else s.current + s.pot + (s.current - s.seats[i].bet)
    fun minTo(s: OmahaState) = if (s.toAct < 0) 0 else min(s.current + s.minRaise, s.seats[s.toAct].bet + s.seats[s.toAct].chips)
    fun maxTo(s: OmahaState) = if (s.toAct < 0) 0 else min(potTo(s), s.seats[s.toAct].bet + s.seats[s.toAct].chips)

    /** Folds, even when a check is free: the rules allow it, so the player may. */
    fun fold(s: OmahaState): OmahaState { if (s.toAct < 0) return s; return after(s.set(s.toAct) { it.copy(folded = true, acted = true, said = "Fold") }) }
    fun check(s: OmahaState): OmahaState { if (s.toAct < 0) return s; if (!canCheck(s)) return call(s); return after(s.set(s.toAct) { it.copy(acted = true, said = "Check") }) }
    fun call(s: OmahaState): OmahaState {
        if (s.toAct < 0) return s; if (canCheck(s)) return check(s)
        val a = toCall(s); return after(s.set(s.toAct) { it.copy(chips = it.chips - a, bet = it.bet + a, total = it.total + a, acted = true, allIn = it.chips == a, said = if (it.chips == a) "All in" else "Call") })
    }
    /** Raise (or bet) so this player's bet for the street is [to], held between the smallest raise and the size of the pot. */
    fun raise(s: OmahaState, to0: Int): OmahaState {
        if (!canRaise(s)) return call(s)
        val i = s.toAct; val x = s.seats[i]; val to = to0.coerceIn(minTo(s), maxTo(s)); val a = to - x.bet; val all = a == x.chips
        val full = to - s.current >= s.minRaise
        val words = if (all) "All in" else if (to == potTo(s)) "Pot" else if (s.current == 0) "Bet" else "Raise"
        var t = s.set(i) { it.copy(chips = it.chips - a, bet = to, total = it.total + a, acted = true, allIn = all, said = words) }.copy(raises = s.raises + 1)
        t = if (full) t.copy(current = to, minRaise = to - s.current, seats = t.seats.mapIndexed { k, y -> if (k != i && y.live && !y.allIn) y.copy(acted = false, capped = false) else y })
        else t.copy(current = max(s.current, to), seats = t.seats.mapIndexed { k, y -> if (k != i && y.live && !y.allIn && y.acted && y.bet < to) y.copy(acted = false, capped = true) else y })
        return after(t)
    }

    private fun after(s0: OmahaState): OmahaState {
        val s = s0.copy(moves = s0.moves + 1)
        if (s.seats.count { it.live } <= 1) return showdown(s)
        val n = next(s, s.toAct) { needs(s, it) }
        return if (n >= 0) s.copy(toAct = n) else finishStreet(s)
    }
    private fun finishStreet(s0: OmahaState): OmahaState {
        var s = s0.copy(seats = s0.seats.map { it.copy(bet = 0, acted = false, capped = false) }, current = 0, minRaise = big(s0), toAct = -1, raises = 0)
        val d = deck(s); var used = s.used
        fun burn(k: Int): List<Card> { used++; return (0 until k).map { d[used++] } }
        val street = when (s.street) { HoldemStreet.PRE -> { s = s.copy(board = burn(3)); HoldemStreet.FLOP }; HoldemStreet.FLOP -> { s = s.copy(board = s.board + burn(1)); HoldemStreet.TURN }; HoldemStreet.TURN -> { s = s.copy(board = s.board + burn(1)); HoldemStreet.RIVER }; else -> return showdown(s.copy(used = used)) }
        s = s.copy(street = street, used = used, seats = s.seats.map { if (it.live && !it.allIn) it.copy(said = "") else it })
        val first = next(s, s.button) { needs(s, it) }
        return if (first < 0 || s.seats.count { it.live && !it.allIn } <= 1) finishStreet(s) else s.copy(toAct = first)
    }

    /** Shares out the main pot and side pots. The odd chip goes to the first winner left of the button. */
    private fun showdown(s: OmahaState): OmahaState {
        val n = s.seats.size; val left = s.seats.map { it.total }.toIntArray(); val got = IntArray(n); val pots = mutableListOf<HoldemPot>()
        val contest = s.seats.count { it.live } > 1
        val values = s.seats.map { if (it.live && contest) best(it.cards, s.board) else 0 to emptyList() }
        while (left.any { it > 0 }) {
            val cap = (0 until n).filter { s.seats[it].live && left[it] > 0 }.minOfOrNull { left[it] } ?: left.maxOrNull()!!
            val able = (0 until n).filter { s.seats[it].live && left[it] >= cap }
            var amount = 0; var givers = 0; for (i in 0 until n) { val a = min(left[i], cap); amount += a; left[i] -= a; if (a > 0) givers++ }
            if (amount == 0) break
            if (givers == 1 && able.size == 1) { got[able[0]] += amount; continue }
            val who = if (able.isEmpty()) pots.lastOrNull()?.winners ?: listOf(0) else { val top = able.maxOf { values[it].first }; able.filter { values[it].first == top } }
            val order = (1..n).map { (s.button + it) % n }.filter { it in who }
            order.forEachIndexed { k, i -> got[i] += amount / who.size + if (k < amount % who.size) 1 else 0 }
            val w = who.first(); val last = pots.lastOrNull()
            if (last != null && last.winners == who) pots[pots.lastIndex] = last.copy(amount = last.amount + amount) else pots += HoldemPot(amount, who, values[w].first, values[w].second, contest)
        }
        val seats = s.seats.mapIndexed { i, x -> x.copy(chips = x.chips + got[i], bet = 0, acted = false) }.map { it.copy(out = it.chips <= 0 && !s.endless || it.out) }
        val done = s.copy(seats = seats, street = HoldemStreet.WAIT, toAct = -1, pots = pots, current = 0)
        return done.copy(best = max(done.best, done.you.chips))
    }

    fun showing(s: OmahaState, i: Int) = i == 0 || s.street == HoldemStreet.WAIT && s.pots.any { it.shown } && s.seats[i].live

    // ==================== THE COMPUTER PLAYERS ====================

    fun view(s: OmahaState, i: Int): OmahaView {
        val x = s.seats[i]
        return OmahaView(x.cards, s.board, s.pot, toCall(s, i), x.chips, x.bet, s.current, s.minRaise, big(s), min(potTo(s, i), x.bet + x.chips), s.seats.count { it.live } - 1, s.street,
            if (x.who < 0) 3 else x.who, skill(s.level), !x.capped && s.raises < 4 && x.chips > s.current - x.bet && s.seats.count { it.live && !it.allIn } > 1, s.seed * 137 + s.hand * 977L + s.moves * 31L + i)
    }

    /** How often these four cards win against [rivals] unknown hands of four, by dealing the rest out many times. */
    fun strength(cards: List<Card>, board: List<Card>, rivals: Int, luck: Long, tries: Int = 120): Double {
        if (rivals <= 0) return 1.0
        val known = (cards + board).map { it.id % 52 }.toSet(); val rest = (0 until 52).filter { it !in known }.map { Card(it) }.toMutableList(); val r = Random(luck); var score = 0.0
        val need = HOLE * rivals + 5 - board.size
        repeat(tries) {
            for (k in 0 until need) { val j = k + r.nextInt(rest.size - k); val t = rest[k]; rest[k] = rest[j]; rest[j] = t }
            val full = board + rest.subList(0, 5 - board.size); var k = 5 - board.size
            val mine = value(cards, full); var tie = 1; var beaten = false
            for (o in 0 until rivals) { val v = value(rest.subList(k, k + HOLE), full); k += HOLE; if (v > mine) { beaten = true; break } else if (v == mine) tie++ }
            if (!beaten) score += 1.0 / tie
        }
        return score / tries
    }

    /** The same six personalities as Hold'em Club: Rosa careful, Max bold, Kit tricky, Ivy steady, Bo lively, Sam patient. */
    private val Loose = doubleArrayOf(.80, 1.2, 1.0, .95, 1.12, .85)
    private val Aggro = doubleArrayOf(.85, 1.15, 1.05, .95, 1.2, .9)
    private val Bluff = doubleArrayOf(.02, .06, .18, .05, .10, .03)

    data class Move(val kind: Int, val to: Int = 0)

    fun decide(v: OmahaView): Move {
        val r = Random(v.luck); val st = v.style.coerceIn(0, 5)
        val raw = strength(v.cards, v.board, v.rivals, v.luck, if (v.street == HoldemStreet.PRE) 70 else 110)
        val e = (raw + (r.nextDouble() - .5) * (.40 - v.skill * .033)).coerceIn(0.0, 1.0)
        // Omaha hands run close together, so a fair share counts for more than in Hold'em.
        val fair = 1.0 / (v.rivals + 1); val odds = if (v.toCall == 0) 0.0 else v.toCall.toDouble() / (v.pot + v.toCall); val edge = e / fair
        val b = v.big.coerceAtLeast(1)
        val size = { k: Double -> (v.current + max(v.minRaise.toDouble(), (v.pot + v.toCall) * k)).toInt().let { (it / b) * b }.coerceIn(v.current + v.minRaise, max(v.current + v.minRaise, v.potTo)) }
        if (v.canRaise && edge * Aggro[st] > 1.9 && r.nextDouble() < .5 + .1 * Aggro[st]) return Move(2, if (edge > 2.6 && r.nextDouble() < .45) v.potTo else size(.5 + r.nextDouble() * .4))
        if (v.canRaise && edge * Aggro[st] > 1.4 && r.nextDouble() < .3) return Move(2, size(.5))
        if (v.toCall == 0) return if (v.canRaise && r.nextDouble() < Bluff[st] * (if (v.rivals <= 2) 1.6 else 1.0)) Move(2, size(.6)) else Move(1)
        if (e * Loose[st] >= odds * 1.05 || (v.street == HoldemStreet.PRE && v.toCall <= v.big && edge * Loose[st] > .8)) return Move(1)
        if (v.canRaise && r.nextDouble() < Bluff[st] * .5 && v.toCall <= v.big * 3) return Move(2, size(.75))
        return Move(0)
    }

    /** A computer player's move: a fold that could be a free check checks instead. */
    fun play(s: OmahaState, m: Move) = when (m.kind) { 0 -> if (canCheck(s)) check(s) else fold(s); 1 -> if (canCheck(s)) check(s) else call(s); else -> raise(s, m.to) }
    fun bot(s: OmahaState) = if (s.toAct <= 0) s else play(s, decide(view(s, s.toAct)))

    /** Your chance against the hands still in, and what it suggests. */
    fun advice(s: OmahaState): Pair<Double, Move> {
        val v = view(s, 0); val e = strength(v.cards, v.board, v.rivals, v.luck, 300); val odds = if (v.toCall == 0) 0.0 else v.toCall.toDouble() / (v.pot + v.toCall); val fair = 1.0 / (v.rivals + 1)
        val m = when { canRaise(s) && e > fair * 1.8 -> Move(2, min(maxTo(s), max(minTo(s), s.current + (s.pot * .6).toInt()))); v.toCall == 0 || e >= odds -> Move(1); else -> Move(0) }
        return e to m
    }
}
