package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Baccarat from an eight-pack shoe. [bets] holds the chips on Player, Banker and Tie (in that order) for the coming hand;
 * [last] the bets of the hand before, for Rebet. After [deal] the hand is played out at once by the fixed rules and paid:
 * [player], [banker] and [won] say what happened, and [road] keeps the winners for the bead plate (0 Player, 1 Banker, 2 Tie).
 */
@Serializable
data class BaccaratState(
    val level: Int, val endless: Boolean = false, val seed: Long, val shoe: Int = 0, val next: Int = 0,
    val chips: Int = Baccarat.START, val chip: Int = 25, val bets: List<Int> = listOf(0, 0, 0), val last: List<Int> = listOf(0, 0, 0),
    val dealt: Boolean = false, val player: List<Card> = emptyList(), val banker: List<Card> = emptyList(), val winner: Int = -1, val won: Int = 0, val staked: Int = 0,
    val road: List<Int> = emptyList(), val hands: Int = 0, val loans: Int = 0, val best: Int = Baccarat.START, val shuffled: Boolean = false
)

object Baccarat {
    const val START = 500; const val LOAN = 500; const val PACKS = 8
    const val PLAYER = 0; const val BANKER = 1; const val TIE = 2
    val Chips = listOf(5, 25, 100, 500)
    val Names = listOf("Player", "Banker", "Tie")

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = BaccaratState(level, endless, seed)

    /** Card values: ace one, tens and faces nothing. */
    fun value(c: Card) = if (c.rank >= 10) 0 else c.rank
    fun points(cards: List<Card>) = cards.sumOf { value(it) } % 10

    /**
     * The fixed drawing rules. Player draws on 0 to 5. If the player stood, the banker draws on 0 to 5.
     * If the player drew, the banker draws on 0 to 2; on 3 unless the player's third card is an 8; on 4 against 2 to 7; on 5 against 4 to 7; on 6 against 6 or 7; never on 7.
     */
    fun bankerDraws(banker: Int, third: Card?): Boolean {
        if (third == null) return banker <= 5
        val p = value(third)
        return when (banker) { 0, 1, 2 -> true; 3 -> p != 8; 4 -> p in 2..7; 5 -> p in 4..7; 6 -> p in 6..7; else -> false }
    }
    /** Plays a hand from [cards] in order: player, banker, player, banker, then third cards. Returns the two hands. */
    fun play(cards: List<Card>): Pair<List<Card>, List<Card>> {
        var k = 0; val p = mutableListOf(cards[k++]); val b = mutableListOf(cards[k++]); p += cards[k++]; b += cards[k++]
        if (points(p) >= 8 || points(b) >= 8) return p to b
        var third: Card? = null
        if (points(p) <= 5) { third = cards[k++]; p += third }
        if (bankerDraws(points(b), third)) b += cards[k++]
        return p to b
    }
    fun winner(p: List<Card>, b: List<Card>) = points(p).let { x -> points(b).let { y -> if (x > y) PLAYER else if (y > x) BANKER else TIE } }
    fun natural(cards: List<Card>) = cards.size == 2 && points(cards) >= 8

    /** What a bet of [amount] on [spot] brings back in all, stake included. Banker wins pay 19 to 20; a tie gives Player and Banker bets back. */
    fun back(spot: Int, amount: Int, winner: Int) = when {
        amount == 0 -> 0
        winner == TIE -> if (spot == TIE) amount * 9 else amount
        spot == winner -> if (spot == BANKER) amount + amount * 19 / 20 else amount * 2
        else -> 0
    }

    private fun shoe(s: BaccaratState) = Cards.shuffled(Cards.deck(PACKS), s.seed * 31 + s.shoe * 7919L)
    /** Cards left before the cut card. */
    fun left(s: BaccaratState) = PACKS * 52 - 16 - s.next

    fun chip(s: BaccaratState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    private fun open(s: BaccaratState) = if (s.dealt) s.copy(dealt = false, player = emptyList(), banker = emptyList(), winner = -1, won = 0, staked = 0, shuffled = false) else s
    fun canPlace(s: BaccaratState, spot: Int) = spot in 0..2 && open(s).let { t -> t.bets.sum() + t.chip <= maxOf(t.chips, if (t.chips < Chips[0] && t.bets.sum() == 0) LOAN else 0) }
    /** Puts the chosen chip on [spot]. Out of chips, the house lends more first. */
    fun place(s0: BaccaratState, spot: Int): BaccaratState {
        var s = open(s0); if (spot !in 0..2) return s
        if (s.chips < Chips[0] && s.bets.sum() == 0) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1)
        val room = s.chips - s.bets.sum(); val add = Chips.lastOrNull { it <= minOf(s.chip, room) } ?: return s
        return s.copy(bets = s.bets.mapIndexed { i, b -> if (i == spot) b + add else b })
    }
    fun clear(s: BaccaratState) = open(s).copy(bets = listOf(0, 0, 0))
    fun canRebet(s: BaccaratState) = s.last.sum() > 0 && open(s).bets.sum() == 0
    fun rebet(s0: BaccaratState): BaccaratState { var s = open(s0); if (!canRebet(s0)) return s; if (s.chips < s.last.sum()) { if (s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1) }; return if (s.chips >= s.last.sum()) s.copy(bets = s.last) else s }
    fun canDeal(s: BaccaratState) = !s.dealt && s.bets.sum() in 1..s.chips

    /** Deals and settles the hand at once. A new shoe starts when the cut card is reached. */
    fun deal(s0: BaccaratState): BaccaratState {
        if (!canDeal(s0)) return s0
        var s = s0; var fresh = false
        if (left(s) < 6) { s = s.copy(shoe = s.shoe + 1, next = 0); fresh = true }
        val cards = shoe(s).drop(s.next).take(6); val (p, b) = play(cards); val w = winner(p, b)
        val staked = s.bets.sum(); val back = (0..2).sumOf { back(it, s.bets[it], w) }
        val chips = s.chips - staked + back
        return s.copy(next = s.next + p.size + b.size, dealt = true, player = p, banker = b, winner = w, won = back, staked = staked, chips = chips, last = s.bets, bets = listOf(0, 0, 0),
            road = (s.road + w).takeLast(72), hands = s.hands + 1, best = maxOf(s.best, chips), shuffled = fresh)
    }

    fun reached(s: BaccaratState) = !s.endless && s.dealt && s.chips >= goal(s.level)
    fun stars(s: BaccaratState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
