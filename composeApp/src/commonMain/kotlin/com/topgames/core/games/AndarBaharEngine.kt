package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Andar Bahar from one fresh pack each round. The middle card is turned up; then cards go to Andar and Bahar in turn, Andar first,
 * until one matches the middle card's rank. That side wins. [bets]: 0 Andar, 1 Bahar, 2..7 how many cards it takes (the match included).
 * The whole round is settled the moment it is dealt; the screen only shows it card by card.
 */
@Serializable
data class AndarBaharState(
    val level: Int, val endless: Boolean = false, val seed: Long, val round: Int = 0,
    val chips: Int = ChanceBank.START, val chip: Int = 50, val bets: List<Int> = List(8) { 0 }, val last: List<Int> = List(8) { 0 },
    val dealt: Boolean = false, val joker: Card? = null, val cards: List<Card> = emptyList(), val winner: Int = -1, val won: Int = 0, val staked: Int = 0,
    val road: List<Int> = emptyList(), val counts: List<Int> = emptyList(), val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object AndarBahar {
    const val ANDAR = 0; const val BAHAR = 1; const val SPOTS = 8
    /** Chips of ten and more, so nine to ten always pays whole chips. */
    val Chips = listOf(10, 50, 100, 500)
    val Names = listOf("Andar", "Bahar")
    /** How many cards are dealt to the two sides, the match included. */
    val Ranges = listOf(1..5, 6..10, 11..15, 16..25, 26..35, 36..49)
    val RangeWords = listOf("1-5", "6-10", "11-15", "16-25", "26-35", "36+")
    /** What each spot pays, as winnings to stake: Andar 9 to 10, Bahar 1 to 1, then the counts. */
    val Pays: List<Pair<Int, Int>> = listOf(9 to 10, 1 to 1, 5 to 2, 7 to 2, 9 to 2, 7 to 2, 9 to 1, 35 to 1)
    fun payWords(spot: Int) = Pays[spot].let { (a, b) -> "$a to $b" }

    fun goal(level: Int) = ChanceBank.goal(level)
    fun new(level: Int, endless: Boolean, seed: Long) = AndarBaharState(level, endless, seed)

    /** How likely the match comes on card [k] (1..49): the first of the three cards of that rank among the 51 left. */
    fun chanceAt(k: Int): Double = if (k !in 1..49) 0.0 else ((51 - k) * (50 - k) / 2).toDouble() / (51 * 50 * 49 / 6)
    fun chance(spot: Int): Double = when (spot) {
        ANDAR -> (1..49 step 2).sumOf { chanceAt(it) }
        BAHAR -> (2..48 step 2).sumOf { chanceAt(it) }
        else -> Ranges[spot - 2].sumOf { chanceAt(it) }
    }
    /** What a spot pays back for each chip bet, on average. */
    fun returns(spot: Int) = chance(spot) * (1.0 + Pays[spot].first.toDouble() / Pays[spot].second)

    /** What a bet brings back in all, stake included. */
    fun back(spot: Int, amount: Int, winner: Int, count: Int): Int {
        if (amount == 0) return 0
        val hit = when (spot) { ANDAR, BAHAR -> spot == winner; else -> count in Ranges[spot - 2] }
        return if (hit) amount + amount * Pays[spot].first / Pays[spot].second else 0
    }

    fun chip(s: AndarBaharState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    /** Back to betting after a round: the cards are gathered, the result is cleared. */
    fun open(s: AndarBaharState) = if (s.dealt) s.copy(dealt = false, joker = null, cards = emptyList(), winner = -1, won = 0, staked = 0) else s
    fun place(s0: AndarBaharState, spot: Int): AndarBaharState {
        var s = open(s0); if (spot !in 0 until SPOTS) return s
        if (s.chips < Chips[0] && s.bets.sum() == 0) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val room = s.chips - s.bets.sum(); val add = Chips.lastOrNull { it <= minOf(s.chip, room) } ?: return s
        return s.copy(bets = s.bets.mapIndexed { i, b -> if (i == spot) b + add else b })
    }
    fun clear(s: AndarBaharState) = open(s).copy(bets = List(SPOTS) { 0 })
    fun canRebet(s: AndarBaharState) = s.last.sum() > 0 && open(s).bets.sum() == 0
    fun rebet(s0: AndarBaharState): AndarBaharState {
        var s = open(s0); if (!canRebet(s0)) return s
        if (s.chips < s.last.sum() && s.chips < Chips[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        return if (s.chips >= s.last.sum()) s.copy(bets = s.last) else s
    }
    fun canDeal(s: AndarBaharState) = !s.dealt && s.bets.sum() in 1..s.chips

    /** Shuffles a fresh pack, turns up the middle card and deals until the match. */
    fun deal(s: AndarBaharState): AndarBaharState {
        if (!canDeal(s)) return s
        val pack = Cards.shuffled(Cards.deck(), s.seed * 41 + s.round * 7919L + 3)
        val joker = pack[0]; val cards = ArrayList<Card>()
        for (k in 1 until 52) { cards += pack[k]; if (pack[k].rank == joker.rank) break }
        val n = cards.size; val w = if (n % 2 == 1) ANDAR else BAHAR
        val staked = s.bets.sum(); val back = (0 until SPOTS).sumOf { back(it, s.bets[it], w, n) }; val chips = s.chips - staked + back
        return s.copy(round = s.round + 1, dealt = true, joker = joker, cards = cards, winner = w, won = back, staked = staked, chips = chips, last = s.bets, bets = List(SPOTS) { 0 },
            road = (s.road + w).takeLast(60), counts = (s.counts + n).takeLast(60), best = maxOf(s.best, chips), biggest = maxOf(s.biggest, back - staked))
    }

    /** Which side card [i] (0..) of a round goes to. */
    fun side(i: Int) = if (i % 2 == 0) ANDAR else BAHAR
    fun reached(s: AndarBaharState) = !s.endless && s.dealt && s.chips >= goal(s.level)
    fun stars(s: AndarBaharState) = ChanceBank.stars(s.loans)
}
