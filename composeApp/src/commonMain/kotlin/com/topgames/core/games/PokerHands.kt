package com.topgames.core.games

/**
 * Poker hands of five cards and the best five out of six or seven, as in Hold'em. Ace counts high, and low only in 5-4-3-2-A.
 * [value] gives one number per hand: a better hand always has a larger number, equal hands have equal numbers.
 */
object PokerHands {
    const val HIGH = 0; const val PAIR = 1; const val TWO_PAIR = 2; const val THREE = 3; const val STRAIGHT = 4
    const val FLUSH = 5; const val FULL = 6; const val FOUR = 7; const val STRAIGHT_FLUSH = 8; const val ROYAL = 9
    val Words = listOf("High card", "Pair", "Two pair", "Three of a kind", "Straight", "Flush", "Full house", "Four of a kind", "Straight flush", "Royal flush")

    /** 2 to 14: the ace is the highest. */
    fun high(c: Card) = if (c.rank == 1) 14 else c.rank

    /** Strength of exactly five cards: the kind of hand times 2^20, then the ranks that break ties, four bits each. */
    fun value(cards: List<Card>): Int {
        require(cards.size == 5)
        val count = IntArray(15); for (c in cards) count[high(c)]++
        val flush = cards.all { it.suit == cards[0].suit }
        // Ranks by how often they appear, then by height: a full house of kings over twos reads K K K 2 2.
        val order = (14 downTo 2).filter { count[it] > 0 }.sortedByDescending { count[it] }
        val wheel = order == listOf(14, 5, 4, 3, 2)
        val straight = order.size == 5 && (order[0] - order[4] == 4 || wheel)
        val top = if (wheel) 5 else order[0]
        val most = count[order[0]]
        val kind = when {
            straight && flush -> if (top == 14) ROYAL else STRAIGHT_FLUSH
            most == 4 -> FOUR
            most == 3 && order.size == 2 -> FULL
            flush -> FLUSH
            straight -> STRAIGHT
            most == 3 -> THREE
            most == 2 && order.size == 3 -> TWO_PAIR
            most == 2 -> PAIR
            else -> HIGH
        }
        var ties = 0
        if (straight) ties = top shl 16 else order.forEachIndexed { i, r -> ties = ties or (r shl (16 - 4 * i)) }
        return kind shl 20 or ties
    }

    fun kind(value: Int) = value ushr 20

    /** The best five of five to seven cards and their value. */
    fun best(cards: List<Card>): Pair<Int, List<Card>> {
        require(cards.size in 5..7)
        var bestValue = -1; var bestFive = cards; val n = cards.size
        // Every way to leave out n - 5 cards.
        for (a in 0 until n) for (b in a until n) {
            if (n == 5 && (a > 0 || b > 0) || n == 6 && b != a || n == 7 && b == a) continue
            val five = if (n == 5) cards else cards.filterIndexed { i, _ -> i != a && i != b }
            val v = value(five); if (v > bestValue) { bestValue = v; bestFive = five }
        }
        return bestValue to bestFive
    }

    /** Words for a hand, such as "Pair of kings" or "Ace high". */
    fun name(value: Int): String {
        val k = kind(value); val r1 = value shr 16 and 15; val r2 = value shr 12 and 15
        fun many(r: Int) = listOf("", "", "twos", "threes", "fours", "fives", "sixes", "sevens", "eights", "nines", "tens", "jacks", "queens", "kings", "aces")[r]
        fun one(r: Int) = when (r) { 14 -> "Ace"; 13 -> "King"; 12 -> "Queen"; 11 -> "Jack"; else -> "$r" }
        return when (k) {
            HIGH -> "${one(r1)} high"; PAIR -> "Pair of ${many(r1)}"; TWO_PAIR -> "${many(r1).replaceFirstChar { it.uppercase() }} and ${many(r2)}"
            THREE -> "Three ${many(r1)}"; STRAIGHT -> "Straight to the ${one(r1).lowercase()}"; FLUSH -> "${one(r1)} high flush"
            FULL -> "${many(r1).replaceFirstChar { it.uppercase() }} full of ${many(r2)}"; FOUR -> "Four ${many(r1)}"; STRAIGHT_FLUSH -> "Straight flush"; else -> "Royal flush"
        }
    }
}
