package com.topgames.core.games

import kotlinx.serialization.Serializable

/** One hand of the player. [back] is what the house returned for it, stake included; -1 while it is still open. */
@Serializable
data class Club21Hand(val cards: List<Card>, val bet: Int, val doubled: Boolean = false, val split: Boolean = false, val stood: Boolean = false, val back: Int = -1)

enum class Club21Phase { BET, INSURE, PLAY, HOUSE, PAID }

/**
 * Club 21: blackjack from a shoe of four packs. [seed] and [next] say which card comes next, so a saved game goes on with the same cards.
 * [chips] are the player's own, [bet] lies on the table before the deal; during a round the stakes are in [hands].
 */
@Serializable
data class Club21State(
    val level: Int, val endless: Boolean = false, val seed: Long, val next: Int = 0, val chips: Int = Club21.START, val bet: Int = 0, val lastBet: Int = 0, val chipsDown: List<Int> = emptyList(),
    val phase: Club21Phase = Club21Phase.BET, val hands: List<Club21Hand> = emptyList(), val active: Int = 0, val dealer: List<Card> = emptyList(), val insured: Int = 0, val insuredBack: Int = -1,
    val loans: Int = 0, val rounds: Int = 0, val wins: Int = 0, val hints: Int = 0, val best: Int = Club21.START, val history: List<Int> = emptyList()
)

object Club21 {
    const val START = 500; const val LOAN = 500; const val LEAST = 5; const val PACKS = 4; const val MOST_HANDS = 3
    val Chips = listOf(5, 25, 100, 500)

    /** Chips to reach. Starts gently and never ends. */
    fun goal(level: Int) = if (level <= 10) 525 + level * 25 else if (level <= 50) 775 + (level - 10) / 2 * 25 else 1275 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean = false, seed: Long) = Club21State(level, endless, seed)

    private fun shoe(seed: Long) = Cards.shuffled(Cards.deck(PACKS), seed)
    /** How much of the shoe is left, 0..1. */
    fun full(s: Club21State) = 1f - s.next / (PACKS * 52f)

    fun worth(c: Card) = if (c.rank == 1) 11 else minOf(c.rank, 10)
    /** The best total, and whether an ace still counts eleven in it. */
    fun total(cards: List<Card>): Pair<Int, Boolean> { var t = cards.sumOf { worth(it) }; var aces = cards.count { it.rank == 1 }; while (t > 21 && aces > 0) { t -= 10; aces-- }; return t to (aces > 0) }
    fun natural(h: Club21Hand) = !h.split && h.cards.size == 2 && total(h.cards).first == 21
    private fun natural(cards: List<Card>) = cards.size == 2 && total(cards).first == 21
    fun closed(h: Club21Hand) = h.stood || total(h.cards).first >= 21

    // ---------- betting ----------
    fun canBet(s: Club21State, chip: Int) = s.phase == Club21Phase.BET && s.bet + chip <= s.chips && s.chipsDown.size < 40
    fun put(s: Club21State, chip: Int) = if (canBet(s, chip)) s.copy(bet = s.bet + chip, chipsDown = s.chipsDown + chip) else s
    fun take(s: Club21State) = if (s.phase == Club21Phase.BET && s.chipsDown.isNotEmpty()) s.copy(bet = s.bet - s.chipsDown.last(), chipsDown = s.chipsDown.dropLast(1)) else s
    /** [amount] in as few chips as possible. */
    fun stack(amount: Int): List<Int> { var a = amount; return buildList { for (c in Chips.reversed()) while (a >= c) { add(c); a -= c } } }

    // ---------- the round ----------
    fun deal(s0: Club21State): Club21State {
        if (s0.phase != Club21Phase.BET || s0.bet < LEAST || s0.bet > s0.chips) return s0
        val s = if (s0.next > PACKS * 52 * 3 / 4) s0.copy(seed = CardRandom(s0.seed).bits(), next = 0) else s0
        val c = shoe(s.seed); val n = s.next
        val t = s.copy(next = n + 4, chips = s.chips - s.bet, lastBet = s.bet, hands = listOf(Club21Hand(listOf(c[n], c[n + 2]), s.bet)), dealer = listOf(c[n + 1], c[n + 3]), active = 0, insured = 0, insuredBack = -1, rounds = s.rounds + 1)
        return if (t.dealer[0].rank == 1 && t.chips >= s.bet / 2 && s.bet >= 10) t.copy(phase = Club21Phase.INSURE) else looked(t)
    }
    /** The dealer looks at the hidden card when an ace or a ten lies open. */
    private fun looked(s: Club21State) = if (worth(s.dealer[0]) >= 10 && natural(s.dealer) || natural(s.hands[0])) s.copy(phase = Club21Phase.HOUSE) else s.copy(phase = Club21Phase.PLAY)
    fun insure(s: Club21State, yes: Boolean): Club21State {
        if (s.phase != Club21Phase.INSURE) return s
        val cost = if (yes) s.hands[0].bet / 2 else 0; val t = looked(s.copy(chips = s.chips - cost, insured = cost)); return if (cost > 0 && !natural(t.dealer)) t.copy(insuredBack = 0) else t
    }

    fun canHit(s: Club21State) = s.phase == Club21Phase.PLAY && s.active in s.hands.indices
    fun canDouble(s: Club21State) = canHit(s) && s.hands[s.active].let { it.cards.size == 2 && s.chips >= it.bet }
    fun canSplit(s: Club21State) = canHit(s) && s.hands.size < MOST_HANDS && s.hands[s.active].let { it.cards.size == 2 && worth(it.cards[0]) == worth(it.cards[1]) && s.chips >= it.bet }

    private fun change(s: Club21State, h: Club21Hand) = s.copy(hands = s.hands.toMutableList().also { it[s.active] = h })
    /** Goes on to the next open hand, or lets the dealer play. */
    private fun on(s: Club21State): Club21State { val i = s.hands.indexOfFirst { !closed(it) }; return if (i >= 0) s.copy(active = i) else s.copy(phase = Club21Phase.HOUSE) }

    fun hit(s: Club21State): Club21State { if (!canHit(s)) return s; val h = s.hands[s.active]; return on(change(s.copy(next = s.next + 1), h.copy(cards = h.cards + shoe(s.seed)[s.next]))) }
    fun stand(s: Club21State) = if (!canHit(s)) s else on(change(s, s.hands[s.active].copy(stood = true)))
    fun double(s: Club21State): Club21State { if (!canDouble(s)) return s; val h = s.hands[s.active]; return on(change(s.copy(next = s.next + 1, chips = s.chips - h.bet), h.copy(cards = h.cards + shoe(s.seed)[s.next], bet = h.bet * 2, doubled = true, stood = true))) }
    /** Two hands from a pair; split aces get one card each. */
    fun split(s: Club21State): Club21State {
        if (!canSplit(s)) return s
        val h = s.hands[s.active]; val c = shoe(s.seed); val aces = h.cards[0].rank == 1
        val a = Club21Hand(listOf(h.cards[0], c[s.next]), h.bet, split = true, stood = aces); val b = Club21Hand(listOf(h.cards[1], c[s.next + 1]), h.bet, split = true, stood = aces)
        return on(s.copy(next = s.next + 2, chips = s.chips - h.bet, hands = s.hands.take(s.active) + a + b + s.hands.drop(s.active + 1)))
    }

    /** True while the dealer must take another card: under 17, and only if some hand is still in the game. */
    fun mustDraw(s: Club21State) = s.phase == Club21Phase.HOUSE && total(s.dealer).first < 17 && s.hands.any { total(it.cards).first <= 21 && !natural(it) }
    fun draw(s: Club21State) = if (mustDraw(s)) s.copy(dealer = s.dealer + shoe(s.seed)[s.next], next = s.next + 1) else s
    fun settle(s: Club21State): Club21State {
        if (s.phase != Club21Phase.HOUSE || mustDraw(s)) return s
        val house = total(s.dealer).first; val bj = natural(s.dealer)
        val hands = s.hands.map { h -> val t = total(h.cards).first; h.copy(back = when { t > 21 -> 0; natural(h) && !bj -> h.bet + (h.bet * 3 + 1) / 2; bj && !natural(h) -> 0; house > 21 || t > house -> h.bet * 2; t == house -> h.bet; else -> 0 }) }
        val extra = if (s.insured > 0 && bj) s.insured * 3 else 0; val chips = s.chips + hands.sumOf { it.back } + extra; val net = hands.sumOf { it.back - it.bet }
        return s.copy(hands = hands, chips = chips, insuredBack = if (s.insured > 0) extra else -1, phase = Club21Phase.PAID, wins = s.wins + if (net > 0) 1 else 0, best = maxOf(s.best, chips), history = (listOf(if (net > 0) 1 else if (net < 0) -1 else 0) + s.history).take(12))
    }
    /** Won or lost in this round, insurance included. */
    fun net(s: Club21State) = s.hands.sumOf { it.back - it.bet } + if (s.insured > 0) maxOf(s.insuredBack, 0) - s.insured else 0
    fun reached(s: Club21State) = !s.endless && s.phase == Club21Phase.PAID && s.chips >= goal(s.level)
    /** Clears the table. Without chips the house lends some more; the same bet is laid out again if there is enough. */
    fun again(s: Club21State): Club21State {
        if (s.phase != Club21Phase.PAID) return s
        val broke = s.chips < LEAST; val chips = if (broke) s.chips + LOAN else s.chips; val bet = if (s.lastBet <= chips && !broke) s.lastBet else minOf(25, chips / 5 * 5)
        return s.copy(phase = Club21Phase.BET, hands = emptyList(), dealer = emptyList(), active = 0, insured = 0, insuredBack = -1, chips = chips, loans = s.loans + if (broke) 1 else 0, bet = bet, chipsDown = stack(bet))
    }
    fun stars(s: Club21State) = if (s.loans == 0) 3 else if (s.loans == 1) 2 else 1

    enum class Move { HIT, STAND, DOUBLE, SPLIT }
    /** What the well-known table of best play says, from the player's cards and the dealer's open card alone. */
    fun advice(s: Club21State): Move? {
        if (!canHit(s)) return null
        val h = s.hands[s.active]; val up = worth(s.dealer[0]); val (t, soft) = total(h.cards); val dbl = canDouble(s)
        if (canSplit(s)) { val v = worth(h.cards[0]); if (when (v) { 11, 8 -> true; 2, 3, 7 -> up in 2..7; 6 -> up in 2..6; 9 -> up in 2..9 && up != 7; 4 -> up in 5..6; else -> false }) return Move.SPLIT }
        if (soft) return when { t >= 19 -> Move.STAND; t == 18 -> if (up in 3..6 && dbl) Move.DOUBLE else if (up <= 8) Move.STAND else Move.HIT; t == 17 -> if (up in 3..6 && dbl) Move.DOUBLE else Move.HIT; t >= 15 -> if (up in 4..6 && dbl) Move.DOUBLE else Move.HIT; t >= 13 -> if (up in 5..6 && dbl) Move.DOUBLE else Move.HIT; else -> Move.HIT }
        return when { t >= 17 -> Move.STAND; t >= 13 -> if (up <= 6) Move.STAND else Move.HIT; t == 12 -> if (up in 4..6) Move.STAND else Move.HIT; t == 11 -> if (dbl && up != 11) Move.DOUBLE else Move.HIT; t == 10 -> if (dbl && up <= 9) Move.DOUBLE else Move.HIT; t == 9 -> if (dbl && up in 3..6) Move.DOUBLE else Move.HIT; else -> Move.HIT }
    }
}
