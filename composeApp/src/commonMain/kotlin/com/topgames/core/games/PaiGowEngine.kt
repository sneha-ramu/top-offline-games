package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.max

enum class PaiGowPhase { BET, SET, PAID }

/**
 * Pai Gow Poker: seven cards from a pack of 52 and one joker, set into a five-card hand and a two-card hand, the two-card hand lower.
 * The dealer sets the house way. Win both hands and the bet pays 19 to 20; win one and it is a push; a copy goes to the dealer.
 * [low] holds the places in [you] of the two cards you have put in your two-card hand.
 */
@Serializable
data class PaiGowState(
    val level: Int, val endless: Boolean = false, val seed: Long, val round: Int = 0,
    val chips: Int = ChanceBank.START, val chip: Int = 20, val bet: Int = 0, val lastBet: Int = 0,
    val phase: PaiGowPhase = PaiGowPhase.BET, val you: List<Card> = emptyList(), val dealer: List<Card> = emptyList(), val low: List<Int> = emptyList(), val dealerLow: List<Int> = emptyList(),
    val high: Int = 0, val two: Int = 0, val won: Int = 0, val staked: Int = 0,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0, val hints: Int = 0, val housed: Int = 0
)

object PaiGow {
    /** The joker is the 53rd card. It counts as an ace, or completes a straight or a flush. */
    val JOKER = Card(52)
    fun joker(c: Card) = c.id == 52
    const val FIVE_ACES = 10
    /** Every chip is a multiple of 20, so 19 to 20 always pays whole chips. */
    val Chips = listOf(20, 100, 500, 1000)

    fun goal(level: Int) = ChanceBank.goal(level)
    fun new(level: Int, endless: Boolean, seed: Long) = PaiGowState(level, endless, seed)

    // ==================== HANDS ====================

    private val Bends = setOf(PokerHands.STRAIGHT, PokerHands.FLUSH, PokerHands.STRAIGHT_FLUSH, PokerHands.ROYAL)
    /** A five-card hand, on PokerHands' scale, with five aces above a royal flush. */
    fun five(c: List<Card>): Int {
        val j = c.indexOfFirst { joker(it) }; if (j < 0) return PokerHands.value(c)
        val rest = c.filterIndexed { i, _ -> i != j }
        if (rest.count { it.rank == 1 } == 4) return FIVE_ACES shl 20
        var top = -1
        for (s in 0..3) { val a = Cards.of(1, s); if (rest.none { it.id == a.id }) top = max(top, PokerHands.value(rest + a)) }
        for (id in 0 until 52) { val x = Card(id); if (x.rank == 1 || rest.any { it.id == id }) continue; val v = PokerHands.value(rest + x); if (PokerHands.kind(v) in Bends) top = max(top, v) }
        return top
    }
    /** A two-card hand on the same scale: a pair, or two high cards. The joker is an ace here. */
    fun two(c: List<Card>): Int {
        val r = c.map { if (joker(it)) 14 else PokerHands.high(it) }.sortedDescending()
        return if (r[0] == r[1]) PokerHands.PAIR shl 20 or (r[0] shl 16) else (r[0] shl 16) or (r[1] shl 12)
    }
    fun kind(v: Int) = v ushr 20
    fun fiveName(v: Int) = if (kind(v) == FIVE_ACES) "Five aces" else PokerHands.name(v)
    fun twoName(v: Int): String {
        fun one(r: Int) = when (r) { 14 -> "ace"; 13 -> "king"; 12 -> "queen"; 11 -> "jack"; else -> "$r" }
        val a = v shr 16 and 15; return if (kind(v) == PokerHands.PAIR) PokerHands.name(v) else "${one(a).replaceFirstChar { it.uppercase() }}, ${one(v shr 12 and 15)}"
    }

    fun split(cards: List<Card>, low: List<Int>) = cards.filterIndexed { i, _ -> i !in low } to low.map { cards[it] }
    /** The five-card hand must beat the two-card hand. */
    fun valid(cards: List<Card>, low: List<Int>): Boolean { if (low.size != 2 || cards.size != 7) return false; val (h, l) = split(cards, low); return five(h) > two(l) }

    private class Way(val low: List<Int>, val hi: Int, val lo: Int)
    /** The house way: how the dealer sets seven cards, and what the House way button shows you. */
    fun houseWay(cards: List<Card>): List<Int> {
        val ways = buildList { for (a in 0 until 7) for (b in a + 1 until 7) { val (h, l) = split(cards, listOf(a, b)); val hi = five(h); val lo = two(l); if (hi > lo) add(Way(listOf(a, b), hi, lo)) } }
        fun pick(test: (Way) -> Boolean) = ways.filter(test).maxWithOrNull(compareBy<Way>({ it.lo }, { it.hi }))?.low
        val count = IntArray(15); for (c in cards) count[if (joker(c)) 14 else PokerHands.high(c)]++
        val pairs = (14 downTo 2).filter { count[it] == 2 }; val trips = (14 downTo 2).filter { count[it] == 3 }; val quads = (14 downTo 2).filter { count[it] == 4 }
        fun pairOf(w: Way, r: Int = -1) = kind(w.lo) == PokerHands.PAIR && (r < 0 || (w.lo shr 16 and 15) == r)
        val chosen = when {
            count[14] == 5 -> if (pairs.isNotEmpty()) pick { pairOf(it) && kind(it.hi) == FIVE_ACES } else pick { pairOf(it, 14) }
            quads.isNotEmpty() -> { val q = quads[0]
                when { pairs.isNotEmpty() || trips.isNotEmpty() -> pick { pairOf(it) && kind(it.hi) >= PokerHands.FOUR }
                    q <= 6 || q <= 10 && count[14] == 1 -> pick { kind(it.hi) >= PokerHands.FOUR }
                    else -> pick { pairOf(it, q) } } }
            trips.size == 2 || trips.size == 1 && pairs.isNotEmpty() -> pick { pairOf(it) && kind(it.hi) >= PokerHands.THREE }
            pairs.size == 3 -> pick { pairOf(it) && kind(it.hi) >= PokerHands.TWO_PAIR }
            trips.size == 1 -> if (trips[0] == 14) pick { !pairOf(it) && (it.lo shr 16 and 15) == 14 && kind(it.hi) == PokerHands.PAIR } else pick { kind(it.hi) >= PokerHands.THREE }
            pairs.size == 2 -> if (pairs[0] < 14 && pairs[0] <= 11 && count[14] == 1) pick { kind(it.hi) >= PokerHands.TWO_PAIR } else pick { pairOf(it, pairs[1]) }
            pairs.size == 1 -> pick { kind(it.hi) >= PokerHands.STRAIGHT && pairOf(it) } ?: pick { kind(it.hi) >= PokerHands.PAIR }
            else -> pick { kind(it.hi) >= PokerHands.STRAIGHT } ?: pick { true }
        }
        return chosen ?: pick { true } ?: listOf(5, 6)
    }

    // ==================== A ROUND ====================

    fun chip(s: PaiGowState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    fun open(s: PaiGowState) = if (s.phase == PaiGowPhase.PAID) s.copy(phase = PaiGowPhase.BET, you = emptyList(), dealer = emptyList(), low = emptyList(), dealerLow = emptyList(), high = 0, two = 0, won = 0, staked = 0) else s
    fun place(s0: PaiGowState): PaiGowState {
        var s = open(s0); if (s.phase != PaiGowPhase.BET) return s
        if (s.chips < Chips[0] && s.bet == 0) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val add = Chips.lastOrNull { it <= s.chip && s.bet + it <= s.chips } ?: return s
        return s.copy(bet = s.bet + add)
    }
    fun clear(s: PaiGowState) = open(s).copy(bet = 0)
    fun canRebet(s: PaiGowState) = s.lastBet > 0 && open(s).bet == 0
    fun rebet(s0: PaiGowState): PaiGowState {
        var s = open(s0); if (!canRebet(s0)) return s
        if (s.chips < s.lastBet && s.chips < Chips[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        return if (s.chips >= s.lastBet) s.copy(bet = s.lastBet) else s
    }
    fun canDeal(s: PaiGowState) = s.phase == PaiGowPhase.BET && s.bet in 1..s.chips

    /** Your seven come sorted, the joker first, then high to low, so pairs sit together. */
    fun sorted(cards: List<Card>) = cards.sortedWith(compareByDescending<Card> { if (joker(it)) 15 else PokerHands.high(it) }.thenBy { it.suit })
    fun deal(s: PaiGowState): PaiGowState {
        if (!canDeal(s)) return s
        val pack = Cards.shuffled(Cards.deck() + JOKER, s.seed * 61 + s.round * 7919L + 23)
        val dealer = sorted(pack.subList(7, 14))
        return s.copy(round = s.round + 1, chips = s.chips - s.bet, you = sorted(pack.subList(0, 7)), dealer = dealer, dealerLow = houseWay(dealer), low = emptyList(), lastBet = s.bet, phase = PaiGowPhase.SET)
    }
    /** Moves card [i] into your two-card hand, or back out of it. */
    fun toggle(s: PaiGowState, i: Int): PaiGowState {
        if (s.phase != PaiGowPhase.SET || i !in s.you.indices) return s
        return when { i in s.low -> s.copy(low = s.low - i); s.low.size < 2 -> s.copy(low = s.low + i); else -> s.copy(low = listOf(s.low[1], i)) }
    }
    fun house(s: PaiGowState) = if (s.phase != PaiGowPhase.SET) s else s.copy(low = houseWay(s.you), housed = s.housed + 1)

    /** Shows the dealer's hands. +1 a hand you win, -1 a hand you lose (a copy loses). */
    fun play(s: PaiGowState): PaiGowState {
        if (s.phase != PaiGowPhase.SET || !valid(s.you, s.low)) return s
        val (h, l) = split(s.you, s.low); val (dh, dl) = split(s.dealer, s.dealerLow)
        val upper = if (five(h) > five(dh)) 1 else -1; val lower = if (two(l) > two(dl)) 1 else -1
        val won = when { upper > 0 && lower > 0 -> s.bet + s.bet * 19 / 20; upper + lower == 0 -> s.bet; else -> 0 }
        val chips = s.chips + won
        return s.copy(phase = PaiGowPhase.PAID, high = upper, two = lower, won = won, staked = s.bet, chips = chips, bet = 0, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, won - s.bet))
    }

    fun reached(s: PaiGowState) = !s.endless && s.phase == PaiGowPhase.PAID && s.chips >= goal(s.level)
    fun stars(s: PaiGowState) = ChanceBank.stars(s.loans)
}
